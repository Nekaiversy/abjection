package io.github.safedecimal.decayingaftermath.client;

/** Coordinates shared by the instrument meshes, guides and contact tests. */
final class ProcedureMotion {
    private boolean engaged;
    private double last,extreme;
    private int direction;

    static boolean aimed(double x,double y,double tilt) {
        double a=Math.toRadians(tilt);
        double dx=128-x,dy=138-y;
        double reach=dx*Math.sin(a)-dy*Math.cos(a);
        return reach>=22&&reach<=96&&Math.abs(dx*Math.cos(a)+dy*Math.sin(a))<=9;
    }

    static boolean aligned(boolean arm,double degrees) {
        double delta=Math.toRadians(degrees-(arm?90:0));
        return Math.abs(Math.sin(delta))<=.14;
    }

    void reset(){engaged=false;direction=0;}
    boolean engaged(){return engaged;}

    double stroke(boolean arm,double degrees,double cut,double x,double y) {
        double along=arm?y:x,across=arm?x:y,center=arm?138:128;
        if(!aligned(arm,degrees)||Math.abs(across-cut)>12||Math.abs(along-center)>59) {
            reset();return 0;
        }
        if(!engaged) {
            if(Math.abs(along-center)<=18){engaged=true;last=extreme=along;}
            return 0;
        }
        double delta=along-last;
        last=along;
        if(direction==0) {
            if(Math.abs(along-extreme)>=12){direction=along>extreme?1:-1;extreme=along;}
            return 0;
        }
        if(direction*(along-extreme)>=0){extreme=along;return 0;}
        if(Math.abs(along-extreme)<12)return 0;
        direction=-direction;extreme=along;
        return Math.min(36,12+Math.abs(delta));
    }
}
