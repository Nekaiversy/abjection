package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.client.mixin.EntityBoundSoundAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;
import java.util.function.Function;
import java.util.Collections;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;

/** Actor-scoped cancellation never stops another player's identically named recording. */
public final class ActorVoicePlayback {
    private static final Set<UUID> SILENT = new HashSet<>();
    private static final Set<SoundInstance> CANCELLED = Collections.newSetFromMap(new WeakHashMap<>());
    private ActorVoicePlayback() {}

    public static boolean isVoice(Identifier id) {
        return id != null && id.getNamespace().equals("abjection")
                && (id.getPath().startsWith("injury.") || id.getPath().startsWith("stamina.")
                        || id.getPath().equals("player_scream"));
    }

    public static boolean allowed(SoundInstance sound) {
        if (sound instanceof DistortedEcho echo) return allowed(echo.original());
        if (CANCELLED.contains(sound)) return false;
        UUID actor = actor(sound);
        return actor == null || !SILENT.contains(actor);
    }

    public static void update(Minecraft client, UUID actor, boolean silent) {
        if (!silent) { SILENT.remove(actor); return; }
        SILENT.add(actor);
        var manager = client.getSoundManager();
        var engine = ((SoundManagerAccessor) manager).decayingAftermath$engine();
        var access = (SoundEngineAccessor) engine;
        for (var sound : cancelled(actor, access.decayingAftermath$channels().keySet(),
                access.abjection$queuedSounds().keySet(), ActorVoicePlayback::actor)) {
            CANCELLED.add(sound);
            // stop(instance) only stops a native channel; delayed map entries need explicit removal.
            access.abjection$queuedSounds().remove(sound);
            manager.stop(sound);
        }
        if (client.player != null && actor.equals(client.player.getUUID())) SurvivalVision.clearBreath();
    }

    public static void clear() { SILENT.clear(); CANCELLED.clear(); }

    static Set<SoundInstance> cancelled(UUID actor, Collection<SoundInstance> active,
            Collection<SoundInstance> queued, Function<SoundInstance, UUID> actorOf) {
        Set<SoundInstance> result = new HashSet<>();
        for (var sound : active) if (actor.equals(actorOf.apply(sound))) result.add(sound);
        for (var sound : queued) if (actor.equals(actorOf.apply(sound))) result.add(sound);
        return result;
    }

    private static UUID actor(SoundInstance sound) {
        if (sound instanceof DistortedEcho echo) return actor(echo.original());
        if (sound == null || !isVoice(sound.getIdentifier())) return null;
        if (sound instanceof EntityBoundSoundAccessor bound) return bound.abjection$actor().getUUID();
        return null;
    }
}
