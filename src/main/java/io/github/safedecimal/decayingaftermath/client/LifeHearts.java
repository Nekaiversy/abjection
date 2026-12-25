package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Shared vanilla heart artwork, including physically separated halves. Coordinates are GUI pixels. */
final class LifeHearts {
    private static final Identifier EMPTY=Identifier.withDefaultNamespace("hud/heart/container");
    private static final Identifier FULL=Identifier.withDefaultNamespace("hud/heart/full");
    private static final Identifier GOLD=Identifier.withDefaultNamespace("hud/heart/absorbing_full");
    private LifeHearts() {}
    static double ease(double t) {t=Math.clamp(t,0,1);return t*t*(3-2*t);}
    static void heart(GuiGraphicsExtractor g,float x,float y,float size,boolean full,float alpha,boolean plus) {
        if(alpha<=.005f||size<=0)return;
        int tint=(Math.clamp(Math.round(alpha*255),1,255)<<24)|0xFFFFFF;
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(size/9,size/9);
        g.blitSprite(GuiPipeline.TEXTURED,EMPTY,0,0,9,9,tint);
        if(full)g.blitSprite(GuiPipeline.TEXTURED,FULL,0,0,9,9,tint);
        if(plus) {
            int color=(Math.clamp(Math.round(alpha*255),1,255)<<24)|0xCC9999;
            g.fill(4,2,5,7,color);g.fill(2,4,7,5,color);
        }
        g.pose().popMatrix();
    }
    static void broken(GuiGraphicsExtractor g,float x,float y,float size,boolean full,double age) {
        double t=Math.max(0,age);float drop=(float)(t*t*100),spread=(float)(t*18);
        float opacity=(float)Math.clamp(1-t/2.4,0,1);
        for(int half=0;half<2;half++) {
            float sign=half==0?-1:1;
            g.pose().pushMatrix();g.pose().translate(x+size/2+sign*spread,y+size/2+drop);
            g.pose().rotate(sign*(float)t*.7f);
            g.enableScissor(half==0?-(int)Math.ceil(size/2):0,-(int)Math.ceil(size/2),
                    half==0?0:(int)Math.ceil(size/2),(int)Math.ceil(size/2));
            heart(g,-size/2,-size/2,size,full,opacity,false);
            g.disableScissor();g.pose().popMatrix();
        }
    }
    static void golden(GuiGraphicsExtractor g,float x,float y,float size){
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(size/9,size/9);
        g.blitSprite(GuiPipeline.TEXTURED,EMPTY,0,0,9,9);
        g.blitSprite(GuiPipeline.TEXTURED,GOLD,0,0,9,9);g.pose().popMatrix();
    }
    /** Separated halves stay suspended and return along the same horizontal path. */
    static void refused(GuiGraphicsExtractor g,float x,float y,float size,double age){
        double split=age<.7?ease(age/.7):1-ease((age-1.7)/1.0);
        if(age>=2.7){golden(g,x,y,size);return;}
        for(int half=0;half<2;half++){
            float offset=(half==0?-1:1)*(float)split*size*.7f;
            g.pose().pushMatrix();g.pose().translate(x+offset,y);
            g.enableScissor(half==0?0:(int)(size/2),0,half==0?(int)(size/2):(int)Math.ceil(size),(int)Math.ceil(size));
            heart(g,0,0,size,true,1,false);g.disableScissor();g.pose().popMatrix();
        }
    }
    static void counter(GuiGraphicsExtractor g,float x,float y,int count) {
        counter(g,x,y,count,1);
    }
    static void counter(GuiGraphicsExtractor g,float x,float y,int count,float alpha) {
        if(alpha<.01f)return;
        heart(g,x,y,11,true,alpha,false);
        int tint=(Math.clamp(Math.round(alpha*255),1,255)<<24)|0xF0D0D0;
        g.text(Minecraft.getInstance().font,"+"+count,(int)x+15,(int)y+2,tint,true);
    }
}
