package io.github.safedecimal.decayingaftermath.ragdola;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** A level-local, 4-block grid. Client and integrated server publish separate immutable snapshots. */
public final class RagSpace {
    private static final int MAX_CELLS = 256;
    private static final ConcurrentHashMap<Level, Grid> GRIDS = new ConcurrentHashMap<>();
    private record Grid(Long2ObjectOpenHashMap<List<RagBody>> cells, List<RagBody> all, List<RagBody> large) {}

    private RagSpace() {}

    public static void clear(Level world) {
        if (world != null) GRIDS.remove(world);
    }

    private static int cell(double pos) {
        return (int) Math.floor(pos * .25);
    }

    private static boolean large(AABB box) {
        return (1.0 + cell(box.maxX) - cell(box.minX)) * (1.0 + cell(box.maxY) - cell(box.minY))
                * (1.0 + cell(box.maxZ) - cell(box.minZ)) > MAX_CELLS;
    }

    public static void rebuild(Level world, Collection<RagBody> bodies) {
        if (bodies.isEmpty()) {
            clear(world);
            return;
        }
        var grid = new Grid(new Long2ObjectOpenHashMap<>(), List.copyOf(bodies), new ArrayList<>());
        for (RagBody body : grid.all) {
            AABB b = body.bounds().inflate(.1);
            if (large(b)) {
                grid.large.add(body);
                continue;
            }
            for (int x = cell(b.minX); x <= cell(b.maxX); x++)
                for (int y = cell(b.minY); y <= cell(b.maxY); y++)
                    for (int z = cell(b.minZ); z <= cell(b.maxZ); z++) {
                        long key = BlockPos.asLong(x, y, z);
                        var bucket = grid.cells.get(key);
                        if (bucket == null) {
                            bucket = new ArrayList<>(2);
                            grid.cells.put(key, bucket);
                        }
                        bucket.add(body);
                    }
        }
        GRIDS.put(world, grid);
    }

    /** Never walk an unbounded range of cells for long projectile rays or unusually large entities. */
    public static Collection<RagBody> near(Level world, AABB box) {
        Grid grid = GRIDS.get(world);
        if (grid == null) return List.of();
        if (large(box)) {
            List<RagBody> matches = new ArrayList<>();
            for (RagBody body : grid.all) if (body.bounds().intersects(box)) matches.add(body);
            return matches;
        }
        LinkedHashSet<RagBody> found = null;
        for (int x = cell(box.minX); x <= cell(box.maxX); x++)
            for (int y = cell(box.minY); y <= cell(box.maxY); y++)
                for (int z = cell(box.minZ); z <= cell(box.maxZ); z++) {
                    var bucket = grid.cells.get(BlockPos.asLong(x, y, z));
                    if (bucket == null) continue;
                    for (RagBody body : bucket) if (body.bounds().intersects(box)) {
                        if (found == null) found = new LinkedHashSet<>();
                        found.add(body);
                    }
                }
        for (RagBody body : grid.large) if (body.bounds().intersects(box)) {
            if (found == null) found = new LinkedHashSet<>();
            found.add(body);
        }
        return found == null ? List.of() : found;
    }
}
