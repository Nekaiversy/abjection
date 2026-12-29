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
        if(clip!=null){
            // Upward marks use X and -Z axes. Intersect each coloured row with
            // the top faces once, before emitting any vertices.
            for(var box:clip){
                double left=Math.max(x0,(box.minX-p.x)/u.x),right=Math.min(x1,(box.maxX-p.x)/u.x);
                double low=Math.max(y0,(box.maxZ-p.z)/v.z),high=Math.min(y1,(box.minZ-p.z)/v.z);
                if(left<right&&low<high)emit(p,u,v,left,low,right,high,color);
            }
        }else emit(p,u,v,x0,y0,x1,y1,color);
    }
    private java.util.List<AABB> clip;
    private void emit(Vec3 p,Vec3 u,Vec3 v,double x0,double y0,double x1,double y1,int color){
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
    private static Vec3 tangent(Vec3 n) { return (Math.abs(n.y)>.8 ? X:Y.cross(n)).normalize(); }

    void wound(Segment s,Wound w,boolean player,long now,float opacity) {
        Vec3 n=w.face().getUnitVec3(),u=tangent(n),v=n.cross(u);
        Vec3 local=w.position().multiply(s.half());
        double x=Math.abs(u.dot(s.half())),y=Math.abs(v.dot(s.half()));
        double r=w.kind()==STUMP ? Math.min(x,y)*.99 : Math.min(.031+w.size()*.004, Math.min(x,y)*.93);
        if (w.stream()==CAPILLARY && w.kind()!=STUMP) r=Math.min(.035,r);
        if (w.kind()==STUMP && s.part()!=w.part()) r=Math.min(.12,r);
        if (r<=0) return;
        // Only player skins have an overlay extending 1/8 of the half-depth beyond the box.
        double shift=.002+(player?s.half().z*.125:0);
        double dx=local.dot(u), dy=local.dot(v);
        Vec3 centre=local.add(u.scale(Math.clamp(dx,-x+r,x-r)-dx)).add(v.scale(Math.clamp(dy,-y+r,y-r)-dy));
        Vec3 p=s.toWorld(centre.add(n.scale(shift)));
        u=s.rotate(u).scale(r);v=s.rotate(v).scale(r);
        int alpha=(int)(opacity*238);
        var tint=BloodColor.shades(w.rgb(),w.pressure()>0?0:now-w.born(),alpha);
        switch(w.kind()) {
            case STUMP -> {
                // The cut face covers the cropped UV cap. Uneven tissue and the short shaft
                // are geometry in the bone frame, so both ends remain readable edge-on.
                Vec3 axis=s.rotate(n).scale(r);
                quad(p,u,v,-1,-1,1,1,tint.deep());
                quad(p.add(axis.scale(.012)),u,v,-.93,-.89,.88,.86,tint.body());
                voxel(p,u,v,axis,-.9,-.87,-.46,-.16,.18,tint.film(),tint.deep());
                voxel(p,u,v,axis,.42,-.66,.97,.29,.24,tint.body(),tint.deep());
                voxel(p,u,v,axis,-.51,.51,.36,.98,.15,tint.film(),tint.deep());
                int bone=(alpha<<24)|0xE4CFAD,shadow=(alpha<<24)|0xB88F73;
                voxel(p,u,v,axis,-.24,-.23,.21,.2,.49,bone,shadow);
                voxel(p,u,v,axis,-.2,-.21,.037,.18,.61,bone,shadow);
            }
            case CUT -> {
                quad(p,u,v,-1,-.45,-.26,-.13,tint.body());
                quad(p,u,v,-.45,-.24,.47,.17,tint.deep());
                quad(p,u,v,.33,.01,1,.36,tint.film());
                quad(p,u,v,-.49,-.7,-.32,-.28,tint.film());
            }
            case PUNCTURE -> {
                quad(p,u,v,-.54,-.37,.54,.37,tint.film());
                quad(p,u,v,-.31,-.56,.31,.54,tint.body());
                quad(p,u,v,-.2,-.26,.17,.26,tint.deep());
            }
            case SCRAPE -> {
                for (int i=-1;i<=1;i++) quad(p,u,v,-.8+i*.15,i*.42-.12,.83-Math.abs(i)*.22,i*.42+.1,
                        i<0?tint.body():i==0?tint.deep():tint.film());
            }
            case BRUISE, BURN -> {
                int color=w.kind()==BURN?0x73341E:0x692C4C;
                quad(p,u,v,-.95,-.55,.88,.53,((alpha*3/5)<<24)|color);
                quad(p,u,v,-.57,-.9,.68,.84,((alpha*3/4)<<24)|color);
                quad(p,u,v,-.28,-.38,.47,.24,(alpha<<24)|(w.kind()==BURN?0x341A17:0x58273A));
            }
        }
    }
    private void voxel(Vec3 p,Vec3 u,Vec3 v,Vec3 n,double x0,double y0,double x1,double y1,
                       double depth,int top,int side) {
        quad(p.add(n.scale(depth)),u,v,x0,y0,x1,y1,top);
        quad(p.add(v.scale(y0)),u,n,x0,0,x1,depth,side);
        quad(p.add(v.scale(y1)),n,u,0,x0,depth,x1,side);
        quad(p.add(u.scale(x0)),n,v,0,y0,depth,y1,side);
        quad(p.add(u.scale(x1)),v,n,y0,0,y1,depth,side);
    }

    void film(Segment s, SurfaceFlow.Spot spot, boolean player, long now, float opacity) {
        long age=Math.max(0,now-spot.time());
        int alpha=(int)(opacity*215*Math.clamp((SurfaceFlow.LIFETIME-age)/60f,0,1));
        if (alpha<=0) return;
        Vec3 n=spot.face().getUnitVec3(),u=tangent(n),v=n.cross(u);
        Vec3 local=spot.unit().multiply(s.half());
        double x=Math.abs(u.dot(s.half())),y=Math.abs(v.dot(s.half()));
        double radius=Math.min(spot.radius(),Math.min(x,y));
        double dx=local.dot(u),dy=local.dot(v);
        Vec3 p=s.toWorld(local.add(n.scale(.003+(player?s.half().z*.125:0))));
        quad(p,s.rotate(u),s.rotate(v),Math.max(-radius,-x-dx),Math.max(-radius,-y-dy),
                Math.min(radius,x-dx),Math.min(radius,y-dy),(alpha<<24)|BloodColor.aged(spot.rgb(),age));
    }
    void mark(Mark m,long now,int lifetime) {
        if(m.face()==net.minecraft.core.Direction.UP&&(m.kind()==POOL||m.kind()==SLIME||m.kind()==STAIN)){
            if(!visible(AABB.ofSize(m.point(),1.4,1.4,1.4))||m.size()<=0)return;
            var world=net.minecraft.client.Minecraft.getInstance().level;
            if(world==null)return;
            clip=BloodSurface.tops(world,m.point(),m.size());
        }
        try{drawMark(m,now,lifetime);}finally{clip=null;}
    }
    private void drawMark(Mark m,long now,int lifetime) {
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
        boolean slime=m.kind()==SLIME;
        // Client splashes already carry their parent drop's tint.
        int rgb=m.kind()==POOL ? BloodColor.deposit(m.rgb(),m.id()) : m.rgb();
        if(m.kind()==RUNOFF){
            var tint=BloodColor.shades(rgb,age,alpha);
            double reach=Math.min(m.yaw(),.01+age*.047);
            double top=.008;
            // V = normal cross tangent points up along a vertical face.
            quad(p,u,Y,-1,-reach*.23,1,top,tint.body());
            quad(p,u,Y,-.72,-reach,.32,-reach*.23,tint.deep());
            quad(p,u,Y,.48,-reach*.62,.87,-reach*.23,tint.film());
            quad(p,u,Y,-.8,-reach,.43,-reach+.019,tint.body());
            return;
        }
        if (m.kind()==LEFT || m.kind()==RIGHT) {
            var tint=BloodColor.shades(rgb,age,alpha);
            u=X.yRot(m.yaw()).scale(r);v=Z.yRot(m.yaw()).scale(-r);
            double side=m.kind()==LEFT?1:-1;
            quad(p,u,v,-.48,-1,.48,-.1,tint.body());
            quad(p,u,v,-.3+side*.16,-.1,.3+side*.16,.32,tint.film());
            quad(p,u,v,-.37,.44,.37,.94,tint.deep());
            return;
        }
        if (d>22*22 || r<.046) {
            quad(p,u,v,-.82,-.8,.81,.8,(alpha<<24)|(slime?rgb:BloodColor.aged(rgb,age)));
            return;
        }
        int flat=(alpha<<24)|rgb;
        var tint=slime ? new BloodColor.Shades(flat,flat,flat) : BloodColor.shades(rgb,age,alpha);
        // Split the widest rows into contiguous pixels so the centre is irregular, without
        // stacking translucent layers or paying for extra quads on distant marks.
        double skew=((m.id()&3)-1.5)*.085;
        quad(p,u,v,-.45+skew,-1,.53+skew,-.69,tint.body());
        if (!slime && r>.09 && d<14*14) {
            quad(p,u,v,-.81,-.69,-.23+skew,-.4,tint.film());
            quad(p,u,v,-.23+skew,-.69,.85,-.4,tint.body());
            quad(p,u,v,-1,-.4,-.57+skew,.38,tint.body());
            quad(p,u,v,-.57+skew,-.4,.31+skew,.38,tint.deep());
            quad(p,u,v,.31+skew,-.4,.97,.38,tint.body());
        } else {
            quad(p,u,v,-.81,-.69,.85,-.4,tint.body());
            quad(p,u,v,-1,-.4,.97,.38,tint.deep());
        }
        quad(p,u,v,-.72+skew,.38,.82+skew,.77,tint.body());
        quad(p,u,v,-.44,.77,.5,.97,tint.film());
        if (age<160 && r>.09) {
            int glint=slime?0xFFBC94:BloodColor.mix(tint.film(),0xFFFFFF,.42);
            quad(p,u,v,.14,-.7,.55,-.56,((alpha/4)<<24)|glint);
        }
    }
    void drop(Vec3 p,float radius,int rgb) {
        if (frustum!=null && !frustum.pointInFrustum(p.x,p.y,p.z)) return;
        Vec3 n=camera.subtract(p).normalize(),u=tangent(n).scale(radius);
        quad(p,u,n.cross(u),-1,-1.35,1,1.35,0xEB000000|rgb);
    }
}
