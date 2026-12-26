package io.github.safedecimal.decayingaftermath.anatomy;

import net.minecraft.world.phys.Vec3;

/** World-space hit shared by physical response, anatomical damage and persistent wounds. */
public record Impact(Segment segment, Vec3 point, Vec3 normal) {}
