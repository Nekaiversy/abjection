package io.github.safedecimal.decayingaftermath.client;

/** Damped angular motion around the actual picked point, in canvas units. */
final class GripSwing {
    private double dx,dy,lastX,lastY,angle,speed;
    void grab(double x,double y,double cx,double cy) {
        dx=cx-x;dy=cy-y;lastX=x;lastY=y;angle=speed=0;
    }
    void update(double x,double y,double dt) {
        double impulse=(y-lastY)*offsetX()-(x-lastX)*offsetY();
        speed-=Math.clamp(impulse*.018,-4,4);
        lastX=x;lastY=y;
        for(double time=Math.min(.08,dt);time>0;time-=.008) {
            double step=Math.min(time,.008);
            speed+=(offsetX()*9-5*speed)*step;
            angle+=speed*step;
        }
    }
    double offsetX(){return dx*Math.cos(angle)-dy*Math.sin(angle);}
    double offsetY(){return dx*Math.sin(angle)+dy*Math.cos(angle);}
    float degrees(){return (float)Math.toDegrees(angle);}
}
