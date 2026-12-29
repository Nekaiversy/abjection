package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import static io.github.safedecimal.decayingaftermath.client.MedicalOrganOverlay.*;

/** A voxel cutaway in the field avatar's skin frame. One depth-buffered mesh per inspection. */
final class TissueModel implements SubmitNodeCollector.CustomGeometryRenderer {
    private final int width,height;
    private final int[] colors;
    private final float[] depths;

    private TissueModel(int width,int height) {
        this.width=width;
        this.height=height;
        colors=new int[width*height];
        depths=new float[colors.length];
    }

    static void draw(GuiGraphicsExtractor g,MinecraftBodyLayout.Box box,int visible,BodySnapshot body,
                     BodyPart part,MedicalOrgan hovered,int flash) {
        var model=build(box.width()*2/3,visible*2/3,body,part,hovered,flash);
        var group=new InventoryScene.Group(InventoryScene.Surface.ANATOMY);
        group.draws.add((pose,out)->{
            pose.translate(box.width()*.5f,visible*.5f,-10);
            pose.scale(1.5f,1.5f,1.5f);
            // Small constant angle exposes the rim and fibre depth without following the pointer.
            pose.rotateDegrees(Axis.YP,-8);
            pose.rotateDegrees(Axis.XP,6);
            pose.translate(-model.width*.5f,-model.height*.5f,3);
            out.submitCustomGeometry(pose,RenderTypes.debugQuads(),model);
        });
        group.render(g,box.x(),box.y(),box.width(),visible);
        g.nextStratum();
    }

    static TissueModel build(int width,int height,BodySnapshot body,BodyPart part,MedicalOrgan hovered,int flash) {
        var mesh=new TissueModel(width,height);
        if (body.part(part).amputated()) return mesh;
        // Crop the distal end of a shortened limb without moving the joint.
        int full=part==BodyPart.HEAD ? 32 : 48;
        var muscles=body.survival().organs();
        float health=muscles.muscleCondition(part),fatigue=muscles.muscleFatigue(part);
        int alert=CriticalInjury.muscle(body,part) ? flash : 0;
        for(int y=2;y<full-2;y++) for(int x=2;x<width-2;x++) {
            int rim=Math.min(Math.min(x,width-1-x),Math.min(y,full-1-y));
            if (rim==2 && (x<4 || x>=width-4) && (y<4 || y>=full-4)) continue;
            mesh.cell(x,y,rim==2 ? 2 : 1,rim==2 ? 0xFF773D40 : 0xFF321E29);
        }
        if (part.isLimb()) {
            int joint=part.isArm()?24:26;
            int mid=width/2;
            for (int y=4;y<44;y++) for(int x=mid-2;x<=mid+1;x++)
                mesh.cell(x,y,2.5f,x==mid-2 ? 0xFFB69475 : 0xFFE8CFAB);
            mesh.bundle(2,3,mid-2,joint-4,health,fatigue,alert);
            mesh.bundle(mid,4,width-mid-2,joint-6,health,fatigue,alert);
            mesh.bundle(3,joint+1,width-6,44-joint,health,fatigue,alert);
        } else {
            boolean head=part==BodyPart.HEAD;
            for (int x:new int[]{1,width-5}) mesh.bundle(x,head?8:4,4,head?15:38,health,fatigue,alert);
            if (head) {
                for(int x:new int[]{6,18}) mesh.bundle(x,24,8,6,health,fatigue,alert);
            } else {
                for(int y=1;y<10;y++) for(int x=15;x<17;x++)
                    mesh.cell(x,y,3,y%2==0 ? 0xFFCCA58D : 0xFFEED6B4);
                for(int n=0;n<4;n++) {
                    mesh.cell(14-n,6+n,3,0xFFD1B195);
                    mesh.cell(17+n,6+n,3,0xFFD1B195);
                }
            }
            // Same contours and overlap order as hit testing, with individual volumes.
            for(var glyph:GLYPHS) if (glyph.part()==part) {
                boolean highlight=hovered==glyph.organ(), critical=CriticalInjury.organ(body,glyph.organ());
                float condition=glyph.organ().function(body);
                float base=glyph.organ()==MedicalOrgan.HEART ? 5 : 3;
                var rows=glyph.rows();
                for(int row=0;row<rows.length;row++) {
                    String pixels=rows[row];
                    for(int col=0;col<pixels.length();col++) {
                        char pixel=pixels.charAt(col);
                        if(pixel=='.') continue;
                        int color=glyph.palette().color(pixel,highlight);
                        if (critical && (pixel=='o' || pixel=='h')) color=flash;
                        else if (!highlight) color=organColor(color,condition);
                        float relief=switch(pixel) {
                            case 'o' -> 0; case 's' -> .65f; case 'h' -> 2.25f; case 'v' -> 1.8f; default -> 1.5f;
                        };
                        mesh.cell(glyph.x()+col-94,glyph.y()+row-(head?20:52),base+relief,color);
                    }
                }
            }
        }
        return mesh;
    }

    private void bundle(int x,int y,int w,int h,float health,float fatigue,int alert) {
        for (int i=0;i<h;i++) {
            double curve=Math.sin(Math.PI*(i+.5)/h);
            double radius=w*(.21+.29*curve);
            for (int j=0;j<w;j++) {
                double across=(j+.5-w*.5)/radius;
                if (Math.abs(across)>1) continue;
                boolean edge=Math.abs(across)>.7;
                int tint=curve<.18 ? 0xFFE1B498 : edge ? 0xFF792E3C :
                        (j+i/7)%3==0 ? 0xFFEF9383 : 0xFFBA5156;
                float depth=3+(float)(curve*Math.sqrt(1-across*across)*3);
                cell(x+j,y+i,depth,edge && alert!=0 ? alert : muscleColor(tint,health,fatigue));
            }
        }
    }

    private void cell(int x,int y,float depth,int color) {
        if(x<0 || y<0 || x>=width || y>=height) return;
        int index=y*width+x;
        depths[index]=depth;
        colors[index]=color;
    }

    float depth(int x,int y) {
        return x<0 || y<0 || x>=width || y>=height ? 0 : depths[y*width+x];
    }

    @Override public void render(PoseStack.Pose pose,VertexConsumer out) {
        for(int y=0;y<height;y++) for(int x=0;x<width;x++) {
            float d=depth(x,y);
            if(d==0) continue;
            int color=colors[y*width+x];
            out.addVertex(pose,x,y,-d).setColor(color);
            out.addVertex(pose,x,y+1,-d).setColor(color);
            out.addVertex(pose,x+1,y+1,-d).setColor(color);
            out.addVertex(pose,x+1,y,-d).setColor(color);
            int shade=0xFF000000 | (color & 0xFEFEFE)>>1;
            wall(pose,out,x,y,x+1,y,d,depth(x,y-1),shade);
            wall(pose,out,x+1,y,x+1,y+1,d,depth(x+1,y),shade);
            wall(pose,out,x+1,y+1,x,y+1,d,depth(x,y+1),shade);
            wall(pose,out,x,y+1,x,y,d,depth(x-1,y),shade);
        }
    }

    private static void wall(PoseStack.Pose pose,VertexConsumer out,int x,int y,int u,int v,float face,float back,int color) {
        if (back>=face) return;
        out.addVertex(pose,x,y,-face).setColor(color);
        out.addVertex(pose,u,v,-face).setColor(color);
        out.addVertex(pose,u,v,-back).setColor(color);
        out.addVertex(pose,x,y,-back).setColor(color);
    }
}
