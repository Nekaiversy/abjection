package io.github.safedecimal.decayingaftermath.afterlife;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** A detached R15 figure. The same joints go from supine to weightless without stretching skin. */
public final class EchoPose {
    private static final float PX=.9375f/16;
    private final List<Segment> bones=new ArrayList<>(15);
    private final Vec3 hip;
    private final Quaternionf frame;

    private EchoPose(Vec3 ground,float yaw,double lift,double spread,int bits) {
        float flat=(float)(1-lift);
        frame=new Quaternionf().rotationY(yaw).rotateX(-flat*(float)Math.PI/2);
        // Offset the hip so the torso passes through the camera's focal point.
        hip=ground.add(0,2.25*PX+lift*2.23,0).add(offset(frame,0,-3*flat,0));
        // The jacket rests 2.25 pixels from the spine. A gently turned head
        // rests on the hat layer, about three pixels above that same spine.
        Vec3 waist=point(0,6,0), neck=point(0,12,3*flat);
        bone("lower_torso",BodyPart.TORSO,-1,hip,frame,8,6,4,true);
        bone("upper_torso",BodyPart.TORSO,0,waist,frame,8,6,4,true);
        var head=new Quaternionf(frame).rotateX((float)(.06*flat+.16*lift)).rotateY(flat*((bits&1)==0?.20f:-.20f));
        bone("head",BodyPart.HEAD,1,neck,head,8,8,8,true);
        for(int side:new int[]{1,-1}) {
            boolean left=side==1;
            float bend=(float)(.09+((bits>>>(left?9:14))&7)*.08);
            float armAngle=(float)(flat*(.23+spread*bend)+lift*.25);
            var arm=new Quaternionf(frame).rotateZ(side*armAngle).rotateX((float)(-.13*lift));
            var forearm=new Quaternionf(arm).rotateZ((float)(side*flat*(bend-.28))).rotateX((float)(-.16*lift));
            var leg=new Quaternionf(frame).rotateZ((float)(side*(.04+flat*bend*.27)));
            var shin=new Quaternionf(leg).rotateZ(-side*bend*.2f*flat);
            String prefix=left?"left_":"right_";
            // Keep the inner corner of each upper arm against the chest as it
            // swings out. Rotating around a fixed cap centre opens a gap.
            Vec3 shoulder=point(side*(4+2*Math.cos(armAngle)),12,0);
            limb(prefix,left?BodyPart.LEFT_ARM:BodyPart.RIGHT_ARM,1,shoulder,arm,forearm);
            limb(prefix,left?BodyPart.LEFT_LEG:BodyPart.RIGHT_LEG,0,point(side*2,0,0),leg,shin);
        }
    }

    public static List<Segment> pose(Vec3 at,float yaw,double rise,int bits) {
        return List.copyOf(new EchoPose(at,yaw,Math.clamp(rise,0,1),.65+((bits>>>6)&7)*.19,bits).bones);
    }
    private Vec3 point(double x,double y,double z) { return hip.add(offset(frame,x,y,z)); }
    private static Vec3 offset(Quaternionf q,double x,double y,double z) {
        var v=q.transform((float)x*PX,(float)y*PX,(float)z*PX,new org.joml.Vector3f());
        return new Vec3(v.x,v.y,v.z);
    }
    private void limb(String name,BodyPart part,int parent,Vec3 at,Quaternionf first,Quaternionf second) {
        Vec3 elbow=bone(name+(part.isArm()?"upper_arm":"thigh"),part,parent,at,first,4,6,4,false);
        Vec3 wrist=bone(name+(part.isArm()?"lower_arm":"shin"),part,bones.size()-1,elbow,second,4,4,4,false);
        bone(name+(part.isArm()?"hand":"foot"),part,bones.size()-1,wrist,second,4,2,4,false);
    }
    private Vec3 bone(String name,BodyPart part,int parent,Vec3 pivot,Quaternionf q,int w,int h,int d,boolean up) {
        Vec3 length=offset(q,0,up?h:-h,0);
        bones.add(new Segment(name,part,parent,pivot.add(length.scale(.5)),new Vec3(w,h,d).scale(PX/2),q));
        return pivot.add(length);
    }
}
