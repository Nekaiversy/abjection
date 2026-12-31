package io.github.safedecimal.decayingaftermath.blooda;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Flat film response. Wet time controls transfer; lifetime controls removal. */
enum BloodSurfaceMaterial {
    STONE(1,1,450,1), WOOL(1.14f,.18f,75,.85f), EARTH(.82f,.42f,130,.9f),
    WOOD(.93f,.78f,225,.95f), GLASS(.76f,1.35f,360,1), ICE(.67f,1.65f,450,1),
    WATER(0,0,0,0), LAVA(0,0,0,0);

    final float spread,runoff,retention;
    final int wetTicks;
    BloodSurfaceMaterial(float spread,float runoff,int wetTicks,float retention) {
        this.spread=spread; this.runoff=runoff; this.wetTicks=wetTicks; this.retention=retention;
    }
    int lifetime(int ticks) { return Math.round(ticks*retention); }
    double reach(long age) { return .01+Math.max(0,age)*.047*runoff; }
    static BlockPos support(Vec3 point,Direction face) {
        return BlockPos.containing(point.subtract(face.getUnitVec3().scale(.001)));
    }
    static BloodSurfaceMaterial at(Level level,Vec3 point,Direction face) {
        var pos=support(point,face);
        return level.hasChunkAt(pos)?of(level.getBlockState(pos)):STONE;
    }
    static BloodSurfaceMaterial of(BlockState state) {
        var fluid=state.getFluidState();
        if (!fluid.isEmpty()) {
            if (fluid.is(FluidTags.WATER)) return WATER;
            if (fluid.is(FluidTags.LAVA)) return LAVA;
        }
        if (state.is(BlockTags.WOOL)||state.is(BlockTags.WOOL_CARPETS)||state.is(BlockTags.WOOL_SLABS)
                ||state.is(BlockTags.WOOL_STAIRS)) return WOOL;
        if (state.is(BlockTags.DIRT)||state.is(BlockTags.SAND)) return EARTH;
        if (state.is(BlockTags.ICE)) return ICE;
        if (state.is(BlockTags.LOGS)||state.is(BlockTags.PLANKS)||state.is(BlockTags.WOODEN_STAIRS)
                || state.is(BlockTags.WOODEN_SLABS)) return WOOD;
        return byPath(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
    }
    static BloodSurfaceMaterial byPath(String path) {
        if(path.endsWith("_wool")||path.endsWith("_carpet"))return WOOL;
        if(path.endsWith("_log")||path.endsWith("_planks")||path.endsWith("_wood"))return WOOD;
        if(path.endsWith("_ice")||path.equals("ice"))return ICE;
        if(path.endsWith("_glass")||path.endsWith("_glass_pane")||path.equals("glass")||path.equals("glass_pane"))return GLASS;
        return switch(path) {
            case "sand","gravel","mud","dirt","farmland","dirt_path","coarse_dirt" -> EARTH;
            default -> STONE;
        };
    }
}
