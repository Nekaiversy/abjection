package io.github.safedecimal.decayingaftermath.server;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Connected indoor space, or null when enclosure cannot be established within the scan budget. */
final class ShelterProbe {
    private static final int MAX_VOLUME = 4096;
    private static final int MAX_DISTANCE = 24;
    private static final Direction[] SIDES = Direction.values();
    private static final Map<ServerPlayer, Sample> CACHE = new WeakHashMap<>();

    private record Sample(ResourceKey<Level> dimension, long tick, BlockPos origin, Set<BlockPos> room) {}

    private ShelterProbe() {}

    static Set<BlockPos> room(ServerPlayer player, BlockPos eyes) {
        var level = player.level();
        long now = level.getGameTime();
        var last = CACHE.get(player);
        // Cache geometry only. A monster entering the room must count on the very next tick.
        if (last != null && last.dimension == level.dimension() && now >= last.tick && now - last.tick < 10
                && (last.origin.equals(eyes) || (last.room != null && last.room.contains(eyes)))) {
            return last.room;
        }
        var room = scan(level, eyes);
        CACHE.put(player, new Sample(level.dimension(), now, eyes, room));
        return room;
    }

    private static Set<BlockPos> scan(Level level, BlockPos origin) {
        // Cheap escape for open sky, including dimensions without skylight.
        for (int dy = 1; dy <= MAX_DISTANCE; dy++) {
            BlockPos above = origin.above(dy);
            if (!level.isLoaded(above)) return null;
            if (!passable(level, above)) break;
            if (dy == MAX_DISTANCE) return null;
        }

        var inside = new HashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        inside.add(origin);
        pending.push(origin);
        while (!pending.isEmpty()) {
            var current = pending.pop();
            for (Direction side : SIDES) {
                var next = current.relative(side);
                if (inside.contains(next)) continue;
                if (!level.isLoaded(next)) return null;
                if (!passable(level, next)) continue;
                if (inside.size() >= MAX_VOLUME || next.distChessboard(origin) > MAX_DISTANCE) return null;
                inside.add(next);
                pending.push(next);
            }
        }
        return inside;
    }

    private static boolean passable(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.isAir()) return true;
        // Open doors, gates and trapdoors still have a thin collision shape.
        if (state.hasProperty(BlockStateProperties.OPEN)) return state.getValue(BlockStateProperties.OPEN);
        return state.getCollisionShape(level, pos).isEmpty();
    }
}
