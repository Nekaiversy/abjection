package io.github.safedecimal.decayingaftermath.anatomy;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.squid.Squid;
import org.joml.Matrix4f;

/** Renderer pivots and local joint angles shared by picking, projectile tracing and death poses. */
record AquaticPose(Kind kind, boolean inWater, boolean baby, boolean moving,
                   float pitch, float roll, float tentacles) {
    enum Kind { SQUID, COD, SALMON, TROPICAL, PUFFER, TADPOLE, DOLPHIN }

    static AquaticPose sample(LivingEntity entity, String id, float partial) {
        if (entity instanceof Squid squid) {
            return new AquaticPose(Kind.SQUID, squid.isInWater(), squid.isBaby(), false,
                    Mth.lerp(partial, squid.xBodyRotO, squid.xBodyRot),
                    Mth.lerp(partial, squid.zBodyRotO, squid.zBodyRot),
                    Mth.lerp(partial, squid.oldTentacleAngle, squid.tentacleAngle));
        }
        Kind kind = switch (id) {
            case "cod" -> Kind.COD;
            case "salmon" -> Kind.SALMON;
            case "tropical_fish" -> Kind.TROPICAL;
            case "pufferfish" -> Kind.PUFFER;
            case "tadpole" -> Kind.TADPOLE;
            case "dolphin" -> Kind.DOLPHIN;
            default -> null;
        };
        return kind == null ? null : new AquaticPose(kind, entity.isInWater(), entity.isBaby(),
                entity.getDeltaMovement().horizontalDistanceSqr() > 1e-7, 0, 0, 0);
    }

    private float wave(float age) {
        float rate = kind == Kind.SALMON && !inWater ? 1.7f : 1;
        return Mth.sin(rate * .6f * age);
    }

    void rotateBody(Matrix4f root, float age) {
        // ModelRig has already factored out the renderer's 180° Y rotation. Conjugation
        // reverses X/Z translations and rotations here, but does not change the Y axis.
        switch (kind) {
            case SQUID -> root.translate(0, baby ? .25f : .5f, 0)
                    .rotateX(-pitch * Mth.DEG_TO_RAD).rotateY(roll * Mth.DEG_TO_RAD)
                    .translate(0, baby ? -.6f : -1.2f, 0);
            case COD, TROPICAL, SALMON -> {
                float amount = kind == Kind.SALMON && !inWater ? 1.3f : 1;
                root.rotateY(amount * 4.3f * wave(age) * Mth.DEG_TO_RAD);
                if (!inWater) root.translate(kind == Kind.COD ? -.1f : -.2f, .1f,
                        kind == Kind.COD ? .1f : 0).rotateZ(-Mth.HALF_PI);
            }
            case PUFFER -> root.translate(0, .08f * Mth.cos(age * .05f), 0);
            default -> {}
        }
    }

    void rotatePart(Matrix4f transform, String name, ModelRig.Motion motion, float x, float y, float z) {
        float age = motion.age();
        switch (kind) {
            case SQUID -> { if (name.startsWith("tentacle")) x = tentacles; }
            case COD, TROPICAL -> {
                if (name.equals("tail_fin") || name.equals("tail")) y = -(inWater ? 1 : 1.5f) * .45f * wave(age);
            }
            case SALMON -> { if (name.equals("body_back")) y = -(inWater ? 1 : 1.3f) * .25f * wave(age); }
            case TADPOLE -> { if (name.equals("tail")) y = -(inWater ? 1 : 1.5f) * .25f * Mth.sin(.3f * age); }
            case PUFFER -> {
                if (name.equals("right_fin") || name.equals("right_blue_fin")) z = -.2f + .4f * Mth.sin(age * .2f);
                if (name.equals("left_fin") || name.equals("left_blue_fin")) z = .2f - .4f * Mth.sin(age * .2f);
            }
            case DOLPHIN -> {
                float swim = Mth.cos(.3f * age);
                if (name.equals("body")) {
                    x = motion.headPitch() + (moving ? -.05f - .05f * swim : 0);
                    y = motion.headYaw();
                } else if (moving && name.equals("tail")) x = -.1f * swim;
                else if (moving && name.equals("tail_fin")) x = -.2f * swim;
            }
        }
        transform.rotateZYX(z, y, x);
    }
}
