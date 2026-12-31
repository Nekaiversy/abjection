package io.github.safedecimal.decayingaftermath.blooda;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static io.github.safedecimal.decayingaftermath.blooda.BloodSurfaceMaterial.*;
import static org.junit.jupiter.api.Assertions.*;

class BloodSurfaceMaterialTest {
    @Test void absorptionAndRunoffAreIndependent() {
        assertEquals(WOOL,byPath("white_wool"));
        assertEquals(GLASS,byPath("tinted_glass"));
        assertEquals(ICE,byPath("packed_ice"));
        assertEquals(EARTH,byPath("dirt_path"));
        assertEquals(WOOD,byPath("oak_planks"));
        assertEquals(STONE,byPath("sandstone"));
        assertEquals(STONE,byPath("lattice"));
        assertTrue(WOOL.spread>STONE.spread && WOOL.wetTicks<EARTH.wetTicks);
        assertTrue(ICE.reach(8)>GLASS.reach(8) && GLASS.reach(8)>WOOD.reach(8));
        assertTrue(WOOD.reach(8)>WOOL.reach(8));
        for(var type:values())assertTrue(type.lifetime(1200)<=1200);
    }
    @Test void supportIsInsideSolidRatherThanAirAtBoundary() {
        var p=new Vec3(-2,1,-1.5);
        assertEquals(new BlockPos(-2,0,-2),support(p,Direction.UP));
        assertEquals(new BlockPos(-2,1,-2),support(p,Direction.DOWN));
        assertEquals(new BlockPos(-3,1,-2),support(p,Direction.EAST));
    }
    @Test void locomotionDeterminesTracks() {
        assertEquals(BloodDelta.PAW,BloodFloor.footprint("wolf",true));
        assertEquals(BloodDelta.HOOF,BloodFloor.footprint("horse",false));
        assertEquals(BloodDelta.LEFT,BloodFloor.footprint("player",true));
        assertEquals(BloodDelta.RIGHT,BloodFloor.footprint("player",false));
    }
}
