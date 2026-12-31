package io.github.safedecimal.decayingaftermath.blooda;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.world.phys.Vec3;

/** Only paint occupied texels on flat generated item models, not custom 3D meshes. */
public interface BladeFilm {
    void abjection$setPigment(int rgb);

    static void submit(ItemQuads quads,int rgb,PoseStack pose,SubmitNodeCollector out) {
        if(quads==null || quads.isEmpty())return;
        for(var face:quads.all()) {
            if(face.direction()!=net.minecraft.core.Direction.SOUTH)continue;
            if(Math.abs(face.position0().z()-.53125f)>.001f)continue;
            var sprite=face.materialInfo().sprite().contents();
            if(sprite.width()!=sprite.height() || sprite.width()<16 || sprite.width()>128)return;
            int size=sprite.width();
            var mesh=new BloodMesh(Vec3.ZERO,null);
            var tint=BloodColor.shades(BloodPalette.map(rgb),40,225);
            for(int y=0;y<size/2;y++)for(int x=size/2;x<size;x++) {
                int u=x*16/size,v=y*16/size;
                if(u+v<11 || u+v>18 || (u*7+v*13)%5==0 || sprite.isTransparent(0,x,y))continue;
                mesh.bladePixel(x,size-y-1,size,(u+v)%3==0?tint.deep():tint.body());
            }
            if(!mesh.empty())out.submitCustomGeometry(pose,RenderTypes.debugQuads(),mesh);
            return;
        }
    }
}
