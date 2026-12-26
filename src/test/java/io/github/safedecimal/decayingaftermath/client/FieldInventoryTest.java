package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;

class FieldInventoryTest {
    @Test void caseTargetsMirrorWithTheCharacterAndLeaveTreatmentAccessible() {
        for(boolean rear:new boolean[]{true,false}) {
            assertEquals(1,caseAt(275,100,rear,true));
            assertEquals(rear?1:0,caseAt(275,100,rear,false));
            for(int x:new int[]{239,309}) {
                int expected=(x>CENTER)!=rear?2:4;
                assertEquals(expected,caseAt(x,169,rear,true));
                assertEquals(expected,caseAt(x,169,rear,false));
                int limb=x>CENTER?285:264;
                assertEquals(expected,caseAt(limb,169,rear,true));
                assertEquals(0,caseAt(limb,169,rear,false));
            }
            for(int slot=36;slot<=44;slot++)assertEquals(0,caseAt(cx(slot),cy(slot),rear,true));
        }
    }
    @Test void hiddenSlotsAreNotTargetsAtAnyScale() {
        for(int width:new int[]{320,427,640,960}) {
            var v=fit(width,240);
            for(int i=0;i<45;i++) {
                if(i>=5&&i<9)continue;
                double x=v.x(v.sx(cx(i))),y=v.y(v.sy(cy(i)));
                assertEquals(i,slot(x,y,true,true));
                assertEquals(i>=36?i:-1,slot(x,y,false,false));
                assertNull(part(x,y,false));
                assertFalse(PACK.contains(x,y));
            }
        }
    }
    @Test void guiScaleTwoRemainsNativeAndBookClearsCharacter() {
        for(int[] screen:new int[][]{{1920,1080},{960,540},{854,480},{640,360},{427,240},{320,240}}){
            var v=fit(screen[0],screen[1]);
            assertTrue(v.scale()<=1);
            if(screen[0]>=WIDTH)assertEquals(1,v.scale());
            assertTrue(v.sx(WIDTH)<=screen[0]+1&&v.sy(HEIGHT)<=screen[1]+1);
            for(var part:io.github.safedecimal.decayingaftermath.medical.BodyPart.values()){
                var b=box(part,false);
                var l=callout(part);
                assertTrue(l.x()+l.width()<=BOOK.x());
                assertTrue(b.x()+b.width()<BOOK.x());
                assertTrue(v.monitor().x()+v.monitor().width()<v.sx(l.x()));
                assertSame(part,labelAt(l.x()+1,l.y()+1));
            }
        }
    }
    @Test void clickJitterDoesNotTurnTheTorsoAndBothDragDirectionsReachThePack() {
        for(double start:new double[]{0,180,-180})
            for(double dx:new double[]{-2.99,0,2.99})assertEquals(start,dragTurn(start,dx),.001);
        for(int direction:new int[]{-1,1}){
            assertEquals(direction*178.2,dragTurn(0,direction*108),.01);
            assertEquals(-direction*162,dragTurn(0,direction*120),.01);
        }
        assertTrue(PACK_LABEL.x()+PACK_LABEL.width()<BOOK.x());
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
