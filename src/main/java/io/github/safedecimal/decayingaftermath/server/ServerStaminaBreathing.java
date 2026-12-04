package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.medical.PlayerVoice;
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
        boolean female;
        String lastClip;
    }

    private ServerStaminaBreathing() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> SESSIONS.clear());
    }

    public static void preference(ServerPlayer player, boolean female) {
        // Changing a preference never resets the cadence or permits a second concurrent clip.
        SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session()).female = female;
    }

    public static void tick(ServerPlayer player, BodySnapshot body) {
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        boolean allowed = player.isAlive() && !player.isRemoved() && !player.isCreative() && !player.isSpectator()
                && !player.isSleeping() && !player.isUnderWater() && !player.isPassenger()
                && !ServerAftermathSystem.active(player)
                && !io.github.safedecimal.decayingaftermath.network.SelfHarmNetwork.isActive(player);
        boolean moving = player.getDeltaMovement().horizontalDistance() > .01
                || player.position().subtract(player.oldPosition()).horizontalDistance() > .01;
        var breath = session.breathing.tick(body, moving, player.isSprinting(), allowed);
        if (breath == null) return;
        String voice = PlayerVoice.forPlayer(player.getUUID(), session.female);
        var clips = StaminaSounds.clips(voice, breath);
        if (clips.isEmpty()) return;
        int index = player.getRandom().nextInt(clips.size());
        if (clips.size() > 1 && clips.get(index).id().equals(session.lastClip))
            index = (index + 1 + player.getRandom().nextInt(clips.size() - 1)) % clips.size();
        var clip = clips.get(index);
        session.lastClip = clip.id();
        session.breathing.played(clip.durationTicks());
        float volume = switch (breath.intensity()) {
            case LIGHT -> .22f;
            case MEDIUM -> .34f;
            case HEAVY -> .48f;
        };
        MedicalInjurySounds.play(player, clip.event(), volume, 1f);
    }

    public static void reset(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null) { session.breathing.reset(); session.lastClip = null; }
    }

    public static void disconnect(ServerPlayer player) { SESSIONS.remove(player.getUUID()); }
}
