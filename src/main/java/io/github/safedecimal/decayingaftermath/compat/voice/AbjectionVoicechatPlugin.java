package io.github.safedecimal.decayingaftermath.compat.voice;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.opus.OpusEncoderMode;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.SpeechImpairmentPolicy;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Optional server plugin. The voice chat API is linked only when Simple Voice Chat loads this entrypoint. */
public final class AbjectionVoicechatPlugin implements VoicechatPlugin {
    private static final ConcurrentHashMap<UUID, Condition> CONDITIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, VoiceState> VOICES = new ConcurrentHashMap<>();
    private static final AtomicLong SERVER_LIFECYCLE = new AtomicLong();
    private volatile VoicechatApi api;

    @Override public String getPluginId() { return "abjection"; }

    @Override public void initialize(VoicechatApi api) {
        this.api = api;
        ServerTickEvents.END_SERVER_TICK.register(this::refreshConditions);
        ServerPlayerEvents.LEAVE.register(player -> release(player.getUUID()));
    }

    @Override public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
        registration.registerEvent(VoicechatServerStoppedEvent.class, ignored -> releaseAll());
    }

    private void refreshConditions(MinecraftServer server) {
        Set<UUID> online = ConcurrentHashMap.newKeySet();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID uuid = player.getUUID();
            online.add(uuid);
            BodySnapshot snapshot = ServerMedicalSystem.get(player).snapshot();
            Condition condition = new Condition(SpeechImpairmentPolicy.severity(snapshot),
                    SpeechImpairmentPolicy.sleepingOrUnconscious(snapshot) || player.isSleeping());
            if (!condition.impaired()) {
                CONDITIONS.remove(uuid);
                VoiceState previous = VOICES.remove(uuid);
                close(previous);
            } else {
                CONDITIONS.put(uuid, condition);
            }
        }
        CONDITIONS.keySet().removeIf(uuid -> !online.contains(uuid));
        VOICES.keySet().removeIf(uuid -> {
            if (online.contains(uuid)) return false;
            close(VOICES.remove(uuid));
            return true;
        });
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        VoicechatApi currentApi = api;
        if (currentApi == null || event.getSenderConnection() == null) return;
        Object playerObject = event.getSenderConnection().getPlayer().getPlayer();
        if (!(playerObject instanceof ServerPlayer player)) return;
        UUID uuid = player.getUUID();
        Condition condition = CONDITIONS.get(uuid);
        if (condition == null || !condition.impaired()) return;

        long lifecycle = SERVER_LIFECYCLE.get();
        VoiceState state = VOICES.compute(uuid, (ignored, previous) -> {
            if (SERVER_LIFECYCLE.get() != lifecycle) return previous;
            if (previous != null && previous.lifecycle == lifecycle && !previous.closed) return previous;
            close(previous);
            return create(currentApi, lifecycle);
        });
        if (state == null) return;
        if (SERVER_LIFECYCLE.get() != lifecycle || state.lifecycle != lifecycle) {
            if (state.lifecycle == lifecycle) {
                VOICES.remove(uuid, state);
                close(state);
            }
            return;
        }
        synchronized (state) {
            if (state.closed) return;
            if (SERVER_LIFECYCLE.get() != lifecycle) {
                VOICES.remove(uuid, state);
                close(state);
                return;
            }
            try {
                short[] decoded = state.decoder.decode(event.getPacket().getOpusEncodedData());
                short[] impaired = state.pcm.process(decoded, condition.severity(), condition.sleepingOrUnconscious());
                event.getPacket().setOpusEncodedData(state.encoder.encode(impaired));
            } catch (RuntimeException failure) {
                VOICES.remove(uuid, state);
                close(state);
                // Fail open: preserve the original packet if the optional codec cannot process it.
            }
        }
    }

    private static VoiceState create(VoicechatApi api, long lifecycle) {
        OpusDecoder decoder = null;
        OpusEncoder encoder = null;
        try {
            decoder = api.createDecoder();
            encoder = api.createEncoder(OpusEncoderMode.VOIP);
            return new VoiceState(decoder, encoder, lifecycle);
        } catch (RuntimeException failure) {
            if (decoder != null) decoder.close();
            if (encoder != null) encoder.close();
            return null;
        }
    }

    private static void release(UUID uuid) {
        CONDITIONS.remove(uuid);
        close(VOICES.remove(uuid));
    }

    private static void releaseAll() {
        SERVER_LIFECYCLE.incrementAndGet();
        CONDITIONS.clear();
        VOICES.forEach((uuid, state) -> close(state));
        VOICES.clear();
    }

    private static void close(VoiceState state) {
        if (state == null) return;
        synchronized (state) {
            if (state.closed) return;
            state.closed = true;
            state.decoder.close();
            state.encoder.close();
            state.pcm.reset();
        }
    }

    private record Condition(float severity, boolean sleepingOrUnconscious) {
        boolean impaired() { return sleepingOrUnconscious || Float.isFinite(severity) && severity > 0; }
    }

    private static final class VoiceState {
        final OpusDecoder decoder;
        final OpusEncoder encoder;
        final VoicechatPcmPolicy pcm = new VoicechatPcmPolicy();
        final long lifecycle;
        volatile boolean closed;

        VoiceState(OpusDecoder decoder, OpusEncoder encoder, long lifecycle) {
            this.decoder = decoder;
            this.encoder = encoder;
            this.lifecycle = lifecycle;
        }
    }
}
