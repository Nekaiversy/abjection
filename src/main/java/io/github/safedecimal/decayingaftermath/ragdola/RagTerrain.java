package io.github.safedecimal.decayingaftermath.ragdola;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.PositionCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3d;

/** Gather voxel boxes once per tick. Use the same planes on each projection pass and substep. */
final class RagTerrain {
    // Keep contact outside the rounding error of RagFrame's 1/2048-block coordinates.
    private static final double SKIN = .001;
    private static final CollisionContext CONTACT = new PositionCollisionContext(0) {
        @Override public VoxelShape getCollisionShape(BlockState state, CollisionGetter world, BlockPos pos) {
            // Walking sinks one layer into snow. A prone limb rests on the visible surface.
            return state.getBlock() instanceof SnowLayerBlock ? state.getShape(world, pos)
                    : CollisionContext.empty().getCollisionShape(state, world, pos);
        }
    };
    private final ArrayList<AABB> boxes = new ArrayList<>();
    private double enter, exit, minimum;
    private int face, nearest;

    void addBox(AABB box) { boxes.add(box); }

    void collect(ServerLevel level, AABB area) {
        boxes.clear();
        // Vanilla's collision iterator calls getChunkForCollisions(..., create=false).
        for (var shape : level.getBlockCollisionsFromContext(CONTACT, area)) {
            shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> addBox(new AABB(x0, y0, z0, x1, y1, z1)));
        }
        int minX = (int) Math.floor(area.minX) >> 4, maxX = (int) Math.floor(area.maxX) >> 4;
        int minZ = (int) Math.floor(area.minZ) >> 4, maxZ = (int) Math.floor(area.maxZ) >> 4;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            if (level.getChunkSource().getChunkNow(x, z) == null)
                boxes.add(new AABB(x * 16, area.minY - 2, z * 16, x * 16 + 16, area.maxY + 2, z * 16 + 16));
        }
        var border = level.getWorldBorder();
        double x0 = border.getMinX(), x1 = border.getMaxX();
        double z0 = border.getMinZ(), z1 = border.getMaxZ();
        if (area.minX < x0) boxes.add(new AABB(area.minX-2, area.minY, area.minZ, x0, area.maxY, area.maxZ));
        if (area.maxX > x1) boxes.add(new AABB(x1, area.minY, area.minZ, area.maxX+2, area.maxY, area.maxZ));
        if (area.minZ < z0) boxes.add(new AABB(area.minX, area.minY, area.minZ-2, area.maxX, area.maxY, z0));
        if (area.maxZ > z1) boxes.add(new AABB(area.minX, area.minY, z1, area.maxX, area.maxY, area.maxZ+2));
    }

    // A crouched foot can start below the floor, even entirely inside a single layer of snow.
    // Seat it from above before the first sweep, without adding velocity or climbing a wall.
    void seat(RagBone b, double feetY) {
        var owner = b.owner();
        b.followOwner();
        var p = b.p;
        var r = b.extent;
        for (var box : boxes) {
            if (box.maxY > feetY + .125 + SKIN || box.maxY <= p.y - r.y || box.minY >= p.y + r.y) continue;
            if (p.x + r.x > box.minX && p.x - r.x < box.maxX && p.z + r.z > box.minZ && p.z - r.z < box.maxZ) {
                owner.p.y += box.maxY + r.y + SKIN - p.y;
                b.followOwner();
            }
        }
    }

    static double water(ServerLevel world, RagBone b) {
        var pos = BlockPos.containing(b.p.x, b.p.y - b.extent.y + .005, b.p.z);
        var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return 0;
        var fluid = chunk.getFluidState(pos);
        if (!fluid.is(FluidTags.WATER)) return 0;
        if (chunk.getFluidState(pos.above()).is(FluidTags.WATER)) return 1;
        double depth = pos.getY() + fluid.getOwnHeight() - b.p.y + b.extent.y;
        return Math.clamp(depth / (2 * b.extent.y), 0, 1);
    }

    /** A resting body only needs to wake when its physical surroundings change. */
    long signature() {
        long h = 1;
        for (AABB box : boxes) h = 31 * h + box.hashCode();
        return h;
    }

    // Signed distance from the moving box to one obstacle plane. Track the interval where
    // all six planes overlap, including motion that crosses a thin obstacle in a single step.
    private boolean plane(double old, double now, int normal) {
        if (old >= 0) {
            if (now >= 0) return false;
            double t = old / (old - now);
            if (t >= enter) {
                enter = t;
                face = normal;
            }
        } else if (now >= 0) {
            exit = Math.min(exit, old / (old - now));
        }
        if (-now < minimum) {
            minimum = -now;
            nearest = normal;
        }
        return enter <= exit;
    }

    void project(RagBone b, boolean torque) {
        var owner = b.owner();
        b.followOwner();
        Vector3d p = b.p, r = b.extent, start = b.previous, h = b.previousExtent;
        for (int i = 0; i < boxes.size(); i++) {
            AABB v = boxes.get(i);
            if (Math.min(start.y-h.y, p.y-r.y) >= v.maxY || Math.max(start.y+h.y, p.y+r.y) <= v.minY
                    || Math.min(start.x-h.x, p.x-r.x) >= v.maxX || Math.max(start.x+h.x, p.x+r.x) <= v.minX
                    || Math.min(start.z-h.z, p.z-r.z) >= v.maxZ || Math.max(start.z+h.z, p.z+r.z) <= v.minZ) continue;
            enter = 0;
            exit = 1;
            minimum = Double.POSITIVE_INFINITY;
            face = 0;
            if (!plane(start.x-h.x-v.maxX, p.x-r.x-v.maxX, 1)
                    || !plane(v.minX-start.x-h.x, v.minX-p.x-r.x, -1)
                    || !plane(start.y-h.y-v.maxY, p.y-r.y-v.maxY, 2)
                    || !plane(v.minY-start.y-h.y, v.minY-p.y-r.y, -2)
                    || !plane(start.z-h.z-v.maxZ, p.z-r.z-v.maxZ, 3)
                    || !plane(v.minZ-start.z-h.z, v.minZ-p.z-r.z, -3)) continue;
            if (face == 0) {
                // Starting overlap (e.g. block placement): leave freely, otherwise use the closest exit.
                if (minimum <= 0) continue;
                face = nearest;
            }
            double penetration = switch (face) {
                case 1 -> v.maxX - p.x + r.x;
                case -1 -> p.x + r.x - v.minX;
                case 2 -> v.maxY - p.y + r.y;
                case -2 -> p.y + r.y - v.minY;
                case 3 -> v.maxZ - p.z + r.z;
                default -> p.z + r.z - v.minZ;
            };
            if (torque && penetration > SKIN) {
                owner.tilt(b, face == 1 ? 1 : face == -1 ? -1 : 0, face == 2 ? 1 : face == -2 ? -1 : 0,
                        face == 3 ? 1 : face == -3 ? -1 : 0, penetration);
                b.followOwner();
            }
            // A collider can be offset from the bone. Move their shared physical body.
            switch (face) {
                case 1 -> owner.p.x += v.maxX + r.x + SKIN - p.x;
                case -1 -> owner.p.x += v.minX - r.x - SKIN - p.x;
                case 2 -> {
                    owner.p.y += v.maxY + r.y + SKIN - p.y;
                    owner.grounded = true;
                }
                case -2 -> owner.p.y += v.minY - r.y - SKIN - p.y;
                case 3 -> owner.p.z += v.maxZ + r.z + SKIN - p.z;
                case -3 -> owner.p.z += v.minZ - r.z - SKIN - p.z;
            }
            b.followOwner();
        }
    }
}
