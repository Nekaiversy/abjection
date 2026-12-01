package io.github.safedecimal.decayingaftermath.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class MoodApparitions {
    private static final List<EntityType<? extends Mob>> FIGURES = List.of(EntityTypes.ENDERMAN, EntityTypes.HUSK, EntityTypes.STRAY);
    private static ClientLevel level;
    private static Mob apparition;
    private static int cooldown;
    private static int lifetime;
    private static int age;

    private MoodApparitions() {}

    static void tick(Minecraft client) {
        int mood = SurvivalPerception.mood(client);
        if (!SurvivalPerception.distorted(mood) || UnconsciousPresentationPolicy.hintsHiddenNow()) {
            reset();
            return;
        }
        if (level != client.level) {
            reset();
            level = client.level;
            cooldown = 35;
        }
        if (client.isPaused()) return;
        var player = client.player;
        if (apparition != null) {
            age++;
            apparition.tickCount++;
            var sight = apparition.getEyePosition().subtract(player.getEyePosition());
            if (age >= lifetime || sight.lengthSqr() < 12.25 || (age > 8 && player.getLookAngle().dot(sight.normalize()) > .992)) {
                apparition = null;
                cooldown = 130 + level.getRandom().nextInt(120) + (mood + 100) * 4;
            }
            return;
        }
        if (cooldown-- > 0) return;
        var random = level.getRandom();
        var type = FIGURES.get(random.nextInt(FIGURES.size()));
        var figure = type.create(level, EntitySpawnReason.COMMAND);
        if (figure == null) {
            cooldown = 50;
            return;
        }
        for (int attempt = 0; attempt < 12; attempt++) {
            float side = (random.nextBoolean() ? 1 : -1) * (26 + random.nextFloat() * 14);
            var point = player.position().add(Vec3.directionFromRotation(0, player.getYRot() + side).scale(7 + random.nextDouble() * 7));
            var column = BlockPos.containing(point);
            if (!level.hasChunk(column.getX() >> 4, column.getZ() >> 4)) continue;
            for (int offset = 2; offset >= -4; offset--) {
                var feet = column.offset(0, offset, 0);
                var floor = feet.below();
                if (!level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                        || !level.getFluidState(feet).isEmpty()) continue;
                var position = new Vec3(point.x, feet.getY(), point.z);
                var face = player.position().subtract(position);
                float yaw = (float) Math.toDegrees(Math.atan2(-face.x, face.z));
                figure.snapTo(position, yaw, 0);
                figure.setYHeadRot(yaw);
                figure.setYBodyRot(yaw);
                if (!level.noCollision(figure.getBoundingBox())) continue;
                var clip = new ClipContext(player.getEyePosition(), figure.getEyePosition(), ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, player);
                if (level.clip(clip).getType() != HitResult.Type.MISS) continue;
                int id = -21_000_000;
                while (level.getEntity(id) != null) id--;
                figure.setId(id);
                apparition = figure;
                lifetime = 32 + random.nextInt(23);
                age = 0;
                return;
            }
        }
        cooldown = 25;
    }

    static Mob current() { return apparition; }

    static EntityRenderState extract(Minecraft client, float partial) {
        var figure = apparition;
        if (figure == null || level != client.level || !SurvivalPerception.distorted(SurvivalPerception.mood(client))) return null;
        var state = client.getEntityRenderDispatcher().extractEntity(figure, partial);
        state.shadowPieces.clear();
        state.shadowRadius = 0;
        state.nameTag = null;
        return state;
    }

    private static void reset() {
        apparition = null;
        level = null;
        cooldown = lifetime = age = 0;
    }
}
