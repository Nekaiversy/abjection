package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CoopPatientLayoutTest {
    @Test void patientItemsAndEquipmentUseTheSamePositionsAsSelfInventory() {
        for(int index=0;index<41;index++) {
            int self=index<27?index+9:index<36?index+9:index==40?45:44-index;
            assertEquals(MedicalInventoryLayout.slot(self),CoopPatientLayout.patientSlot(index));
        }
        assertEquals(MedicalInventoryLayout.slot(6),CoopPatientLayout.patientSlot(38));
        assertEquals(MedicalInventoryLayout.slot(45),CoopPatientLayout.patientSlot(40));
    }
    @Test void nativePatientAndHelperSlotsDoNotCoverEachOtherOrTheAnatomicalBody() {
        for(int i=0;i<77;i++) {
            var a=slot(i);
            assertTrue(a.x()>=1&&a.y()>=0&&a.x()+17<=CoopPatientLayout.WIDTH&&a.y()+17<=CoopPatientLayout.HEIGHT);
            for(int j=i+1;j<77;j++) {
                var b=slot(j);
                assertFalse(overlap(a.x()-1,a.y()-1,18,18,b.x()-1,b.y()-1,18,18),i+" overlaps "+j);
            }
            for(boolean slim:new boolean[]{false,true})for(BodyPart part:BodyPart.values()) {
                var body=MinecraftBodyLayout.box(part,slim);
                assertFalse(overlap(a.x()-1,a.y()-1,18,18,body.x(),body.y(),body.width(),body.height()),i+" covers "+part);
            }
        }
    }
    @Test void monitorBodyAndHelperSidebarFitEverySupportedGuiScale() {
        for(int[] size:new int[][]{{1920,1080},{960,540},{640,360},{480,270},{320,180}}) {
            var view=CoopPatientLayout.forScreen(size[0],size[1]);
            assertTrue(view.scale()>0&&view.scale()<=1);
            assertTrue(view.x()>=view.panel().x()+view.panel().width()+MedicalPanelLayout.GAP);
            assertTrue(view.x()+CoopPatientLayout.WIDTH*view.scale()<=size[0]);
            assertTrue(view.y()+CoopPatientLayout.HEIGHT*view.scale()<=size[1]);
            assertEquals(110,view.localX(view.x()+110*view.scale()),.0001);
            assertEquals(76,view.localY(view.y()+76*view.scale()),.0001);
        }
    }
    private static MedicalInventoryLayout.Position slot(int index) {
        return index<41?CoopPatientLayout.patientSlot(index):CoopPatientLayout.helperSlot(index);
    }
    private static boolean overlap(int x,int y,int w,int h,int bx,int by,int bw,int bh) {
        return x<bx+bw&&x+w>bx&&y<by+bh&&y+h>by;
    }
}
