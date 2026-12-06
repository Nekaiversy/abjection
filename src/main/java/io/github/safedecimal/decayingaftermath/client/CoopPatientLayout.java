package io.github.safedecimal.decayingaftermath.client;

/** The normal anatomical inventory canvas, with care controls/helper supplies beside it. */
public final class CoopPatientLayout {
    public static final int WIDTH=454,HEIGHT=MedicalInventoryLayout.HEIGHT;
    public static final int SIDE_X=270,SIDE_WIDTH=176;
    private CoopPatientLayout() {}

    public static MedicalInventoryLayout.Position patientSlot(int menuIndex) {
        if(menuIndex<0||menuIndex>=41)throw new IllegalArgumentException("Not a patient slot: "+menuIndex);
        int nativeIndex=menuIndex<27?menuIndex+9:menuIndex<36?menuIndex+9:menuIndex==40?45:44-menuIndex;
        return MedicalInventoryLayout.slot(nativeIndex);
    }
    public static MedicalInventoryLayout.Position helperSlot(int menuIndex) {
        int index=menuIndex-41;
        if(index<0||index>=36)throw new IllegalArgumentException("Not a helper slot: "+menuIndex);
        return index<27?new MedicalInventoryLayout.Position(278+index%9*18,90+index/9*18)
                :new MedicalInventoryLayout.Position(278+(index-27)*18,152);
    }
    public static View forScreen(int width,int height) {
        int gap=MedicalPanelLayout.GAP;
        float scale=Math.min(1f,Math.min(Math.max(1,width-3f*gap)/(MedicalPanelLayout.SOURCE_WIDTH+WIDTH),
                Math.max(1,height-2f*gap)/HEIGHT));
        int panelWidth=Math.max(1,(int)Math.ceil(MedicalPanelLayout.SOURCE_WIDTH*scale));
        var panel=new MedicalPanelLayout.Box(gap,gap,panelWidth,
                Math.max(1,(int)Math.ceil(MedicalPanelLayout.SOURCE_HEIGHT*scale)),false,scale);
        int left=gap+panelWidth+gap;
        int x=left+(int)Math.max(0,(width-left-gap-WIDTH*scale)/2);
        int y=Math.max(gap,(int)((height-HEIGHT*scale)/2));
        return new View(x,y,scale,panel);
    }
    public record View(int x,int y,float scale,MedicalPanelLayout.Box panel) {
        public double localX(double screenX){return (screenX-x)/scale;}
        public double localY(double screenY){return (screenY-y)/scale;}
    }
}
