package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Original pixel artwork. Stretch the inset, keeping the thin edges at native GUI scale. */
final class FieldArt {
    static final int TEXT=0xFFE1E5DA, MUTED=0xFF9EADA2, OK=0xFF8DE2A8, AMBER=0xFFF2C382, RED=0xFFFF8780;
    static final int ROTATE=0, PACK=2, TOOLS=3, SLEEP=4, FRIENDS=5, BOOK=6, AID=7, ARROW=9;
    private static final Identifier TEXTURE=Identifier.fromNamespaceAndPath("abjection","textures/gui/field/field.png");
    private static final Identifier SHADE=Identifier.fromNamespaceAndPath("abjection","textures/gui/field/shade.png");
    private FieldArt(){}
    static void backdrop(GuiGraphicsExtractor g,int w,int h) {
        g.blit(GuiPipeline.TEXTURED,SHADE,0,0,0,0,w,h,384,216,384,216);
    }
    static void icon(GuiGraphicsExtractor g,int index,int x,int y) {
        crop(g,x,y,17,17,index*18,156,17,17);
    }
    static void shadow(GuiGraphicsExtractor g,int x,int y) {crop(g,x-54,y-7,108,15,0,180,108,15);}
    static void panel(GuiGraphicsExtractor g,int x,int y,int w,int h) {frame(g,x,y,w,h,0,99);}
    static void label(GuiGraphicsExtractor g,int x,int y,int w,int h) {frame(g,x,y,w,h,100,32);}
    static void tile(GuiGraphicsExtractor g,int x,int y,int size,int style) {
        crop(g,x,y,size,size,20*style,132,20,20);
    }
    private static void crop(GuiGraphicsExtractor g,int x,int y,int w,int h,int u,int v,int sw,int sh) {
        g.blit(GuiPipeline.TEXTURED,TEXTURE,x,y,u,v,w,h,sw,sh,256,256);
    }
    private static void frame(GuiGraphicsExtractor g,int x,int y,int w,int h,int v,int sh) {
        for(int row=0;row<3;row++)for(int col=0;col<3;col++) {
            int dx=col==0?0:col==1?3:w-3,dy=row==0?0:row==1?3:h-3;
            crop(g,x+dx,y+dy,col==1?w-6:3,row==1?h-6:3,
                    col==0?0:col==1?3:173,v+(row==0?0:row==1?3:sh-3),
                    col==1?Math.min(w-6,170):3,row==1?Math.min(h-6,sh-6):3);
        }
    }
    static void leader(GuiGraphicsExtractor g,int x,int y,int tx,int ty,int color) {
        // Native one-pixel horizontal run and a short diagonal elbow at the anchor.
        int dx=Integer.signum(tx-x),dy=Integer.signum(ty-y);
        int span=Math.min(Math.abs(tx-x)-2,Math.abs(ty-y));
        int elbow=x+dx*span;
        for(int i=0;i<span;i++)g.fill(x+i*dx,y+i*dy,x+i*dx+1,y+i*dy+1,color);
        g.fill(elbow,Math.min(y+span*dy,ty),elbow+1,Math.max(y+span*dy,ty)+1,color);
        g.fill(Math.min(elbow,tx),ty,Math.max(elbow,tx)+1,ty+1,color);
        g.fill(x-2,y-2,x+3,y+3,0xFF101B18);
        g.fill(x-1,y-1,x+2,y+2,color);
    }
}
