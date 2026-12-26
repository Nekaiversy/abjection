package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.Arrays;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static io.github.safedecimal.decayingaftermath.blooda.BloodDelta.*;

/** Camera-relative, depth-tested coloured quads, grouped into a single translucent draw. */
final class BloodMesh implements SubmitNodeCollector.CustomGeometryRenderer {
    private static final Vec3 X=new Vec3(1,0,0),Y=new Vec3(0,1,0),Z=new Vec3(0,0,1);
    private final Vec3 camera;
    private final Frustum frustum;
    private float[] xyz=new float[12*64];
    private int[] rgba=new int[64];
    private int count;
    BloodMesh(Vec3 camera,Frustum frustum) { this.camera=camera;this.frustum=frustum; }
    boolean visible(AABB box) { return frustum==null || frustum.isVisible(box); }
    boolean empty() { return count==0; }

    @Override public void render(PoseStack.Pose pose,VertexConsumer out) {
        for (int i=0,j=0;i<count;i++) {
            for (int k=0;k<4;k++,j+=3) out.addVertex(pose,xyz[j],xyz[j+1],xyz[j+2]).setColor(rgba[i]);
        }
    }
    private void corner(int i,Vec3 p,Vec3 u,Vec3 v,double a,double b) {
        xyz[i]=(float)(p.x-camera.x+u.x*a+v.x*b);
        xyz[i+1]=(float)(p.y-camera.y+u.y*a+v.y*b);
        xyz[i+2]=(float)(p.z-camera.z+u.z*a+v.z*b);
    }
    private void quad(Vec3 p,Vec3 u,Vec3 v,double x0,double y0,double x1,double y1,int color) {
        if (count>=8192 || (color>>>24)<2) return;
        if (count==rgba.length) {
            xyz=Arrays.copyOf(xyz,xyz.length*2);
            rgba=Arrays.copyOf(rgba,rgba.length*2);
        }
        int i=count*12;
        corner(i,p,u,v,x0,y0);corner(i+3,p,u,v,x1,y0);
        corner(i+6,p,u,v,x1,y1);corner(i+9,p,u,v,x0,y1);
        rgba[count++]=color;
    }
    private static int blood(int rgb,long age,int alpha) {
        // Dry toward dark red-brown, retaining some of the color of the original droplet.
        return (alpha<<24)|BloodColor.aged(rgb,age);
    }
    private static Vec3 tangent(Vec3 n) { return (Math.abs(n.y)>.8 ? X:Y.cross(n)).normalize(); }

    void wound(Segment s,Wound w,boolean player,long now,float opacity) {
        Vec3 n=w.face().getUnitVec3(),u=tangent(n),v=n.cross(u);
        Vec3 local=w.position().multiply(s.half());
        double x=Math.abs(u.dot(s.half())),y=Math.abs(v.dot(s.half()));
        double r=Math.min(.031+w.size()*.004, Math.min(x,y)*.93);
        if (r<=0) return;
        // Only player skins have an overlay extending 1/8 of the half-depth beyond the box.
        double shift=.002+(player?s.half().z*.125:0);
        double dx=local.dot(u), dy=local.dot(v);
        Vec3 centre=local.add(u.scale(Math.clamp(dx,-x+r,x-r)-dx)).add(v.scale(Math.clamp(dy,-y+r,y-r)-dy));
        Vec3 p=s.toWorld(centre.add(n.scale(shift)));
        u=s.rotate(u).scale(r);v=s.rotate(v).scale(r);
        int alpha=(int)(opacity*238);
        int stain=blood(w.rgb(),w.pressure()>0?0:now-w.born(),alpha);
        switch(w.kind()) {
            case CUT -> {
                quad(p,u,v,-1,-.45,-.26,-.13,stain);
                quad(p,u,v,-.45,-.24,.47,.17,(alpha<<24)|BloodColor.mix(stain&0xffffff,0x190507,.55));
                quad(p,u,v,.33,.01,1,.36,stain);
                quad(p,u,v,-.49,-.7,-.32,-.28,stain);
            }
            case PUNCTURE -> {
                quad(p,u,v,-.54,-.37,.54,.37,stain);
                quad(p,u,v,-.31,-.56,.31,.54,stain);
                quad(p,u,v,-.2,-.26,.17,.26,(alpha<<24)|BloodColor.mix(stain&0xffffff,0x190507,.68));
            }
            case SCRAPE -> {
                for (int i=-1;i<=1;i++) quad(p,u,v,-.8+i*.15,i*.42-.12,.83-Math.abs(i)*.22,i*.42+.1,stain);
            }
            case BRUISE, BURN -> {
                int color=w.kind()==BURN?0x73341E:0x692C4C;
                quad(p,u,v,-.95,-.55,.88,.53,((alpha*3/5)<<24)|color);
                quad(p,u,v,-.57,-.9,.68,.84,((alpha*3/4)<<24)|color);
                quad(p,u,v,-.28,-.38,.47,.24,(alpha<<24)|(w.kind()==BURN?0x341A17:0x58273A));
            }
        }
    }
    void mark(Mark m,long now,int lifetime) {
        double d=camera.distanceToSqr(m.point());
        if (!visible(AABB.ofSize(m.point(),1.4,1.4,1.4))) return;
        long age=Math.max(0,now-m.touched());
        float fade=Math.clamp((lifetime-age)/(float)Math.min(140,lifetime/3),0,1);
        int alpha=Math.round(m.strength()*fade*(m.kind()==SLIME?.92f:.98f));
        if (alpha<1) return;
        double r=m.size();
        Vec3 n=m.face().getUnitVec3();
        Vec3 p=m.point().add(n.scale(.0025+(m.id()&7)*.0002));
        Vec3 u=tangent(n).scale(r),v=n.cross(u);
        int color=m.kind()==SLIME ? (alpha<<24)|m.rgb():blood(m.rgb(),age,alpha);
        if (m.kind()==LEFT || m.kind()==RIGHT) {
            u=X.yRot(m.yaw()).scale(r);v=Z.yRot(m.yaw()).scale(-r);
            double side=m.kind()==LEFT?1:-1;
            quad(p,u,v,-.48,-1,.48,-.1,color);
            quad(p,u,v,-.3+side*.16,-.1,.3+side*.16,.32,color);
            quad(p,u,v,-.37,.44,.37,.94,color);
        } else {
            // Staggered pixel rows give puddles an asymmetric contour on any block face.
            double skew=((m.id()&3)-1.5)*.085;
            if (d>22*22 || r<.046) {
                quad(p,u,v,-.82,-.8,.81,.8,color);
                return;
            }
            quad(p,u,v,-.45+skew,-1,.53+skew,-.69,color);
            quad(p,u,v,-.81,-.69,.85,-.4,color);
            quad(p,u,v,-1,-.4,.97,.38,color);
            quad(p,u,v,-.72+skew,.38,.82+skew,.77,color);
            quad(p,u,v,-.44,.77,.5,.97,color);
            if (age<160 && r>.09) {
                int glint=m.kind()==SLIME?0xFFBC94:BloodColor.mix(m.rgb(),0xb38273,.35);
                quad(p,u,v,.14,-.7,.55,-.56,((alpha/4)<<24)|glint);
            }
        }
    }
    void drop(Vec3 p,float radius,int rgb) {
        if (frustum!=null && !frustum.pointInFrustum(p.x,p.y,p.z)) return;
        Vec3 n=camera.subtract(p).normalize(),u=tangent(n).scale(radius);
        quad(p,u,n.cross(u),-1,-1.35,1,1.35,0xEB000000|rgb);
    }
}
