package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;

class FieldInventoryTest {
    @Test void hiddenSlotsAreNotTargetsAtAnyScale() {
        for(int width:new int[]{320,427,640,960}) {
            var v=fit(width,240);
            for(int i=0;i<45;i++) {
                if(i>=5&&i<9)continue;
                double x=v.x(v.sx(cx(i))),y=v.y(v.sy(cy(i)));
                assertEquals(i,slot(x,y,true,true));
                assertEquals(i>=36?i:-1,slot(x,y,false,false));
                assertNull(part(x,y,false));
                assertFalse(pack(x,y));
            }
        }
    }
    @Test void hangingItemKeepsItsGripRadiusAndFallsDown() {
        var left=new GripSwing();
        var right=new GripSwing();
        left.grab(5,10,10,10);right.grab(15,10,10,10);
        for(int i=0;i<200;i++){left.update(5,10,.016);right.update(15,10,.016);}
        assertEquals(5,Math.hypot(left.offsetX(),left.offsetY()),1e-6);
        assertTrue(left.offsetY()>4.99);
        assertEquals(-left.degrees(),right.degrees(),.01);
    }
    @Test void nozzleRequiresBothDirectionAndRange() {
        assertTrue(ProcedureMotion.aimed(66,138,90));
        assertFalse(ProcedureMotion.aimed(66,138,0));
        assertFalse(ProcedureMotion.aimed(66,138,-90));
        assertFalse(ProcedureMotion.aimed(121,138,90));
        assertFalse(ProcedureMotion.aimed(10,138,90));
        assertTrue(ProcedureMotion.aimed(128,198,0));
    }
    @Test void cuttingRequiresAlignmentContactAndReversals() {
        for(boolean arm:new boolean[]{true,false}) {
            var motion=new ProcedureMotion();
            double angle=arm?90:0;
            for(int step:new int[]{128,155,127,91})
                assertEquals(0,motion.stroke(arm,angle+30,96,arm?96:step,arm?step:96));
            assertFalse(motion.engaged());
            assertEquals(0,motion.stroke(arm,angle,96,arm?96:128,arm?128:96));
            assertTrue(motion.engaged());
            assertEquals(0,motion.stroke(arm,angle,96,arm?96:158,arm?158:96));
            assertEquals(0,motion.stroke(arm,angle,96,arm?96:156,arm?156:96));
            assertTrue(motion.stroke(arm,angle,96,arm?96:128,arm?128:96)>0);
            assertEquals(0,motion.stroke(arm,angle,96,150,150));
            assertFalse(motion.engaged());
        }
    }
}
