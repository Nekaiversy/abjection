package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.StaminaBreathing;
import io.github.safedecimal.decayingaftermath.medical.StaminaSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.server.level.ServerPlayer;

/** One cadence per connection; the voice variant is a permanent function of the actual player's UUID. */
public final class ServerStaminaBreathing {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static boolean registered;
    private static final class Session {
        final StaminaBreathing breathing = new StaminaBreathing();
        String lastClip;
    }

    private ServerStaminaBreathing() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ServerPlayerVoice.register();
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
    }

    public static void preference(ServerPlayer player, boolean female) {
        // Changing a preference never resets the cadence or permits a second concurrent clip.
        ServerPlayerVoice.preference(player, female);
    }

    public static void tick(ServerPlayer player, BodySnapshot body) {
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        ServerPlayerVoice.tick(player, body);
        boolean allowed = player.isAlive() && !player.isRemoved() && !player.isCreative() && !player.isSpectator()
                && !player.isSleeping() && !player.isUnderWater() && !player.isPassenger()
                && !ServerAftermathSystem.active(player)
                && !io.github.safedecimal.decayingaftermath.network.SelfHarmNetwork.isActive(player);
        boolean moving = player.getDeltaMovement().horizontalDistance() > .01
                || player.position().subtract(player.oldPosition()).horizontalDistance() > .01;
        // Keep exertion evolving during injury speech, while preserving the next actual breath phase.
        if (!ServerPlayerVoice.canBreathe(player)) session.breathing.played(1);
        var breath = session.breathing.tick(body, moving, player.isSprinting(), allowed);
        if (breath == null) return;
        String voice = ServerPlayerVoice.voice(player);
        var clips = StaminaSounds.clips(voice, breath);
        if (clips.isEmpty()) return;
        int index = player.getRandom().nextInt(clips.size());
        if (clips.size() > 1 && clips.get(index).id().equals(session.lastClip))
            index = (index + 1 + player.getRandom().nextInt(clips.size() - 1)) % clips.size();
        var clip = clips.get(index);
        float volume = switch (breath.intensity()) {
            case LIGHT -> .22f;
            case MEDIUM -> .34f;
            case HEAVY -> .48f;
        };
        if (ServerPlayerVoice.breath(player, clip.id(), clip.event(), clip.durationTicks(),
                breath.phase() == StaminaBreathing.Phase.INHALE ? 1 : 2, volume)) {
            session.lastClip = clip.id();
            session.breathing.played(clip.durationTicks());
        }
    }

    public static void reset(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null) { session.breathing.reset(); session.lastClip = null; }
        ServerPlayerVoice.reset(player);
    }

    public static void disconnect(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        ServerPlayerVoice.disconnect(player);
    }
}
