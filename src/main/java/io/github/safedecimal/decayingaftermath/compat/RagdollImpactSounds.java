package io.github.safedecimal.decayingaftermath.compat;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class RagdollImpactSounds {
    private static final String API = "com.raiiiden.ragdollified.api.";
    private static final double MIN_SPEED = 2.4;
    private static final Map<UUID, Long> READY_AT = new HashMap<>();
    private static boolean broken;

    private RagdollImpactSounds() {}

    public static void register() {
        if (!OptionalMedicalCompatibility.ragdollifiedSupported()) return;
        try {
            var api = Class.forName(API + "RagdollifiedApi");
            var listener = Class.forName(API + "RagdollCollisionListener");
            var collision = Class.forName(API + "RagdollCollision");
            var terrain = collision.getMethod("isTerrain");
            var speed = collision.getMethod("impactSpeed");
            var entity = collision.getMethod("entityId");
            var position = collision.getMethod("position");
            var player = api.getMethod("getPlayerUUID", int.class);
            var callback = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == args[0];
                    case "toString": return "Abjection ragdoll impact listener";
                    case "onRagdollCollision":
                        if (broken) return null;
                        try {
                            Object event = args[0];
                            if ((boolean)terrain.invoke(event)) {
                                double impact = (double)speed.invoke(event);
                                if (Double.isFinite(impact) && impact >= MIN_SPEED)
                                    schedule(player, (int)entity.invoke(event), (Vec3)position.invoke(event), impact);
                            }
                        } catch (ReflectiveOperationException | LinkageError error) { disable(error); }
                        return null;
                    default: throw new UnsupportedOperationException(method.toString());
                }
            });
            api.getMethod("addCollisionListener", listener, double.class).invoke(null, callback, MIN_SPEED);
        } catch (ReflectiveOperationException | LinkageError error) { disable(error); }
    }

    private static void schedule(Method player, int entityId, Vec3 position, double impact) {
        var client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level == null) return;
        client.execute(() -> {
            if (client.level != level || client.player == null || client.player.distanceToSqr(position) > 24 * 24) return;
            try {
                if (player.invoke(null, entityId) instanceof Optional<?> owner && owner.orElse(null) instanceof UUID id) {
                    long now = level.getGameTime();
                    if (now < READY_AT.getOrDefault(id, Long.MIN_VALUE)) return;
                    READY_AT.values().removeIf(expiry -> expiry <= now);
                    READY_AT.put(id, now + 7);
                    level.playLocalSound(position.x, position.y, position.z, MedicalInjurySounds.IMPACT, SoundSource.PLAYERS,
                            (float)Math.clamp(impact / 10, .22, .85), .92f + level.getRandom().nextFloat() * .18f, false);
                }
            } catch (ReflectiveOperationException | LinkageError error) { disable(error); }
        });
    }

    public static void reset() { READY_AT.clear(); }

    private static void disable(Throwable error) {
        if (!broken) DecayingAftermath.LOGGER.warn("Ragdollified impact sounds unavailable", error);
        broken = true;
    }
}
