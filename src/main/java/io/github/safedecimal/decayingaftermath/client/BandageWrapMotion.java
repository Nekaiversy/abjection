package io.github.safedecimal.decayingaftermath.client;

/** A roll is paid for in 20 degree steps. Retracing the same arc never spends material twice. */
public final class BandageWrapMotion {
    private double angle,previous,highWater;
    private int paidSteps;
    private boolean dragged,tracking;
    private double rollX,rollY;

    /** Keep the small windlass interaction separate from the bandage's larger orbit. */
    public void grab(double x,double y) { previous=polar(x,y); }
    public double advance(double x,double y) {
        return sweep(x,y,20.00001);
    }

    public void grabRoll(double x,double y) {
        rollX=x;rollY=y;
        dragged=tracking=true;
        grab(x,y);
    }
    public void releaseRoll() { dragged=tracking=false; }

    /** Only direct pointer samples with the primary button down can move the dressing.
     * A shortcut through the limb breaks the arc and starts a new one on the far side. */
    public double dragRoll(double x,double y) {
        if(!dragged||!Double.isFinite(x)||!Double.isFinite(y))return 0;
        double radius=Math.hypot(x-128,y-128);
        if(radius<1){tracking=false;return 0;}
        double factor=Math.clamp(radius,66,102)/radius;
        rollX=128+(x-128)*factor;
        rollY=128+(y-128)*factor;
        if(radius<42){tracking=false;return 0;}
        if(!tracking){grab(rollX,rollY);tracking=true;return 0;}
        // Input can arrive in fairly large jumps at low frame rates.
        return sweep(rollX,rollY,75);
    }

    private double sweep(double x,double y,double limit) {
        double next=polar(x,y),delta=normalize(next-previous);previous=next;
        if(Math.abs(delta)>limit)return 0;
        angle=Math.max(0,angle+delta);highWater=Math.max(highWater,angle);
        int steps=(int)Math.floor((highWater+.00001)/20),newSteps=steps-paidSteps;paidSteps=steps;
        return newSteps/18.0;
    }
    public double rollX(){return rollX;}
    public double rollY(){return rollY;}
    public double angle() {return angle;}
    public int turns() {return paidSteps/18;}
    /** Only spent cloth stays on the skin, independently of the current hand position. */
    public float coverage() {return Math.min(1,paidSteps/18f);}
    public float sizeMultiplier() {return Math.min(1.15f,.9f+Math.max(0,paidSteps-18)*.0015f);}
    public static double polar(double x,double y) {return (Math.toDegrees(Math.atan2(x-128,128-y))+360)%360;}
    public static double normalize(double angle) {return (angle+540)%360-180;}
}
