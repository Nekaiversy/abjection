package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** All local procedures share the inventory's projection, instrument space and notes column. */
record FieldProcedureView(FieldLayout layout) {
    private static final int TEXT=0xFFE1E5DA, MUTED=0xFF9EADA2, OK=0xFF8DE2A8, WARNING=0xFFF2C382;
    int left(){return layout.sx(155);}
    int top(){return layout.sy(8);}
    float scale(){return layout.scale()*240/256;}
    void clip(GuiGraphicsExtractor g){
        g.enableScissor(layout.sx(145),layout.sy(6),layout.sx(405),layout.sy(251));
    }

    private static void fittedLine(GuiGraphicsExtractor g,Font font,Component text,int y,int color){
        float scale=Math.clamp(156f/Math.max(1,font.width(text)),.75f,1);
        g.pose().pushMatrix();
        g.pose().translate(10,y);
        g.pose().scale(scale,scale);
        g.text(font,font.plainSubstrByWidth(text.getString(),(int)(156/scale)),0,0,color,false);
        g.pose().popMatrix();
    }

    void notes(GuiGraphicsExtractor g, Font font, Component title, BodyPart part, Component guide,
               Component status, float amount, Component alert, Component exit) {
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(layout.sx(415),layout.sy(20));
        g.pose().scale(layout.scale(),layout.scale());
        var instructions=font.split(guide,156);
        var cancel=font.split(exit,156);
        var warning=alert==null?java.util.List.<net.minecraft.util.FormattedCharSequence>of():font.split(alert,156);
        int rows=instructions.size()+cancel.size()+warning.size();
        int lineHeight=Math.clamp(131/Math.max(1,rows),9,11);
        int height=84+lineHeight*rows;
        FieldArt.panel(g,0,0,176,height);
        FieldArt.label(g,3,3,170,19);
        fittedLine(g,font,title,9,TEXT);
        g.text(font,Component.translatable(part.translationKey()),10,30,MUTED,false);
        int y=48;
        for(var line:instructions){
            g.text(font,line,10,y,TEXT,false);
            y+=lineHeight;
        }
        y+=6;
        int color=alert==null?OK:WARNING;
        g.fill(10,y,166,y+2,0xFF404B45);
        g.fill(10,y,10+Math.round(156*Math.clamp(amount,0,1)),y+2,color);
        fittedLine(g,font,status,y+7,color);
        y+=20;
        for(var line:warning){
            g.text(font,line,10,y,WARNING,false);
            y+=lineHeight;
        }
        y+=4;
        for(var line:cancel){
            g.text(font,line,10,y,MUTED,false);
            y+=lineHeight;
        }
        g.pose().popMatrix();
    }
}
