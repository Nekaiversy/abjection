package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.InjurySounds;
import io.github.safedecimal.decayingaftermath.medical.InjuryVoiceState;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.network.PlayerVoicePayload;
import io.github.safedecimal.decayingaftermath.network.ActorVoiceStatePayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;

/** Breaths and injury voices share UUID identity and one spatial playback lane. */
public final class ServerPlayerVoice {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final VoiceRoster VOICES = new VoiceRoster();
    private static boolean registered;
    private static final class Session {
        final InjuryVoiceState state = new InjuryVoiceState();
        final ServerPlayer owner;
        boolean female;
        String lastInjury;
        boolean breathingVisual;
        Boolean silent;
        Session(ServerPlayer owner) { this.owner = owner; }
    }
    private ServerPlayerVoice() {}
    private static Session session(ServerPlayer player) {
        Session current = SESSIONS.get(player.getUUID());
        if (current == null || current.owner != player) {
            Session next = new Session(player);
            next.female = current != null && current.female;
            SESSIONS.put(player.getUUID(), next);
            return next;
        }
        return current;
    }
    public static void register() {
        if (registered) return;
        registered = true;
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { SESSIONS.clear(); VOICES.clear(); });
    }
    public static void preference(ServerPlayer player, boolean female) {
        session(player).female = female;
        VOICES.assign(player.getUUID(), female);
    }
    static VoiceRoster.Profile profile(ServerPlayer player) {
        return VOICES.assign(player.getUUID(), session(player).female);
    }
    public static String voice(ServerPlayer player) {
        return profile(player).voice();
    }
    public static boolean canBreathe(ServerPlayer player) {
        return allowed(player, ServerMedicalSystem.get(player).snapshot())
                && session(player).state.canBreathe(player.level().getGameTime());
    }
    public static void damage(ServerPlayer player, BodySnapshot before, BodySnapshot after,
            DamageSource source, float amount) {
        if (!synchronize(player, after)) return;
        var session = session(player);
        session.state.burning(activeBurn(player, after));
        long tick = player.level().getGameTime();
        var cue = session.state.damage(tick, before, after, amount, source.is(DamageTypeTags.IS_FIRE),
                source.is(DamageTypes.LAVA), source.is(DamageTypes.IN_FIRE), source.getEntity() != null
                        || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_EXPLOSION),
                player.getRandom().nextFloat());
        session.state.request(cue, tick);
        tick(player, after);
    }
    public static void amputation(ServerPlayer player, BodySnapshot before, BodySnapshot after) {
        if (!synchronize(player, after)) return;
        if (InjuryVoiceState.suddenPain(before, after))
            session(player).state.request(InjuryVoiceState.Cue.INCAPACITATED_PAIN, player.level().getGameTime());
        tick(player, after);
    }
    public static void trauma(ServerPlayer player, float damage) {
        var body = ServerMedicalSystem.get(player).snapshot();
        if (!synchronize(player, body) || damage < 5) return;
        session(player).state.request(InjuryVoiceState.Cue.TRAUMA, player.level().getGameTime());
        tick(player, body);
    }
    public static void tick(ServerPlayer player, BodySnapshot body) {
        if (!synchronize(player, body)) return;
        var session = session(player);
        session.state.burning(activeBurn(player, body));
        long tick = player.level().getGameTime();
        var cue = session.state.ready(tick);
        if (cue == null) return;
        var clips = InjurySounds.clips(voice(player), cue);
        // Excluded/missing categories stay silent; never borrow a different player's voice.
        if (clips.isEmpty()) return;
        int index = player.getRandom().nextInt(clips.size());
        if (clips.size() > 1 && clips.get(index).id().equals(session.lastInjury))
            index = (index + 1 + player.getRandom().nextInt(clips.size() - 1)) % clips.size();
        var clip = clips.get(index);
        session.lastInjury = clip.id();
        play(player, clip.id(), clip.event(), clip.durationTicks(), 0,
                cue == InjuryVoiceState.Cue.BURN_PAIN || cue == InjuryVoiceState.Cue.TRAUMA ? .7f : 1f, cue);
    }
    public static boolean breath(ServerPlayer player, String id, SoundEvent event, int duration, int phase, float volume) {
        if (!synchronize(player, ServerMedicalSystem.get(player).snapshot()) || !canBreathe(player)) return false;
        if (!id.startsWith("stamina." + voice(player) + ".") || !event.location().getPath().equals(id)) return false;
        play(player, id, event, duration, phase, volume, null);
        return true;
    }
    private static void play(ServerPlayer player, String id, SoundEvent event, int duration, int phase,
            float volume, InjuryVoiceState.Cue cue) {
        var profile = profile(player);
        duration = profile.duration(duration);
        session(player).state.played(player.level().getGameTime(), duration, cue);
        MedicalInjurySounds.play(player, event, volume, profile.pitch());
        timing(player, id, duration, phase);
    }
    private static void timing(ServerPlayer player, String id, int duration, int phase) {
        session(player).breathingVisual = phase != 0;
        if (ServerPlayNetworking.canSend(player, PlayerVoicePayload.TYPE))
            ServerPlayNetworking.send(player, new PlayerVoicePayload(id, duration, phase));
    }
    private static boolean allowed(ServerPlayer player, BodySnapshot body) {
        return InjuryVoiceState.canVocalize(body) && player.isAlive() && !player.isSleeping()
                && !player.isRemoved() && !player.isCreative() && !player.isSpectator()
                && !ServerAftermathSystem.active(player);
    }
    private static boolean synchronize(ServerPlayer player, BodySnapshot body) {
        var session = session(player);
        boolean silent = !allowed(player, body);
        if (session.silent == null || session.silent != silent) {
            session.silent = silent;
            if (silent) {
                session.state.silence();
                session.lastInjury = null;
                if (session.breathingVisual) timing(player, "", 0, 0);
            }
            var payload = new ActorVoiceStatePayload(player.getUUID(), silent);
            // Include previous listeners even if the actor moved out of hearing range since playback.
            for (var listener : player.level().getServer().getPlayerList().getPlayers()) {
                if (ServerPlayNetworking.canSend(listener, ActorVoiceStatePayload.TYPE))
                    ServerPlayNetworking.send(listener, payload);
            }
        }
        return !silent;
    }
    private static boolean activeBurn(ServerPlayer player, BodySnapshot body) {
        return allowed(player, body) && !player.fireImmune()
                && (player.isOnFire() || player.isInLava());
    }
    public static void reset(ServerPlayer player) {
        var session = SESSIONS.get(player.getUUID());
        if (session != null) {
            session = session(player);
            session.state.reset(); session.lastInjury = null;
            if (session.breathingVisual) timing(player, "", 0, 0);
        }
    }
    public static void disconnect(ServerPlayer player) {
        var current = SESSIONS.get(player.getUUID());
        if (current != null && current.owner == player) {
            SESSIONS.remove(player.getUUID());
            VOICES.disconnect(player.getUUID());
        }
    }
}
