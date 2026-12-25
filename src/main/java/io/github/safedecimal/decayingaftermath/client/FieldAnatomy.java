package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;
import static io.github.safedecimal.decayingaftermath.client.FieldArt.*;

/** Leaders and the cutaway share the same anatomy projection as drops and clicks. */
final class FieldAnatomy {
    private FieldAnatomy() {}

    static void plates(GuiGraphicsExtractor g, Font font, BodySnapshot body, BodyPart focus, boolean slim) {
        for (var part:BodyPart.values()) {
            var b=box(part,slim);
            var p=callout(part);
            int x=p.x(), y=p.y(), w=p.width();
            var issues=PartCallouts.issues(body,part);
            boolean active=part==focus;
            boolean critical=!issues.isEmpty()&&issues.getFirst().critical();
            boolean left=x<CENTER;
            int anchorX=left?b.x()+4:b.x()+b.width()-4;
            int anchorY=b.y()+(body.part(part).amputated()?6:part==BodyPart.HEAD?12:part==BodyPart.TORSO?13:b.height()/2);
            int color=critical?RED:issues.isEmpty()?OK:AMBER;
            leader(g,anchorX,anchorY,left?x+w:x-1,y+12,active?TEXT:critical?RED:0xFF8F9D92);
            if(active)label(g,x,y,w,25);else panel(g,x,y,w,25);
            int hp=Math.clamp(Math.round(100*body.part(part).integrity()),0,100);
            if(body.part(part).amputated())hp=0;
            String name=Component.translatable(part.translationKey()).getString();
            fit(g,font,name,x+5,y+4,w-9,active?0xFFFFFFFF:TEXT);
            if(issues.isEmpty()) {
                g.fill(x+5,y+17,x+36,y+19,0xFF424C46);
                g.fill(x+5,y+17,x+5+Math.round(hp*.31f),y+19,color);
                String value=hp+"%";
                g.text(font,value,x+w-5-font.width(value),y+14,color,false);
            } else {
                var issue=issues.getFirst();
                String detail=issue.description().getString();
                if(issues.size()>1)detail+=" +"+(issues.size()-1);
                fit(g,font,detail,x+5,y+14,w-9,color);
            }
        }
    }

    static void fit(GuiGraphicsExtractor g, Font font, String text, int x,int y,int width,int color) {
        float s=Math.clamp(width/(float)Math.max(1,font.width(text)),.72f,1f);
        g.pose().pushMatrix();
        g.pose().translate(x,y);
        g.pose().scale(s,s);
        g.text(font,font.plainSubstrByWidth(text,(int)(width/s)),0,0,color,false);
        g.pose().popMatrix();
    }

    static MedicalOrgan inspect(GuiGraphicsExtractor g, BodySnapshot body, BodyPart part,
                                boolean slim, double x, double y, float glow, boolean cutaway) {
        var b=box(part,slim);
        int h=body.part(part).amputated()?18:b.height();
        int tint=(Math.round(glow*180)<<24)|0x9DEAB4;
        g.fill(b.x(),b.y(),b.x()+b.width(),b.y()+h,(Math.round(glow*42)<<24)|0x75E59A);
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            int u=b.x()+(i<0?-1:b.width()),v=b.y()+(j<0?-1:h);
            g.fill(Math.min(u,u-i*5),v,Math.max(u,u-i*5)+1,v+1,tint);
            g.fill(u,Math.min(v,v-j*5),u+1,Math.max(v,v-j*5)+1,tint);
        }
        if(glow<.25f||!cutaway)return null;
        double vx=(x-CENTER)/1.5+110,vy=(y-15)/1.5+20;
        g.pose().pushMatrix();
        if(part.isArm()) {
            var original=MinecraftBodyLayout.box(part,slim);
            g.pose().translate(b.x()+b.width()*.5f,b.y()+b.height()*.5f);
            g.pose().rotate((float)(part==BodyPart.LEFT_ARM?Math.PI/2:-Math.PI/2));
            g.pose().scale(1.5f,1.5f);
            g.pose().translate(-original.x()-original.width()*.5f,-original.y()-original.height()*.5f);
        } else {
            g.pose().translate(CENTER-165,-15);
            g.pose().scale(1.5f,1.5f);
        }
        MedicalOrganOverlay.extract(g,body,vx,vy,part,slim);
        g.pose().popMatrix();
        return MedicalOrganOverlay.hover(body,vx,vy,part);
    }

    static void details(GuiGraphicsExtractor g, Font font, BodySnapshot body, BodyPart part, MedicalOrgan organ) {
        var lines=new java.util.ArrayList<Component>();
        var issues=PartCallouts.issues(body,part);
        for(var issue:issues)lines.add(issue.description().copy().withColor(issue.critical()?0xFF8780:0xF2C382));
        if(organ!=null)lines.addAll(organ.tooltip(body));
        var muscles=MedicalInventoryScreen.muscleTooltip(part,body);
        if(organ==null)lines.addAll(muscles);
        else if(muscles.size()>=5) {
            lines.add(muscles.get(0));
            lines.addAll(muscles.subList(2,5));
        }
        if(!issues.isEmpty())lines.addAll(MedicalInventoryScreen.bodyTooltip(part,body.part(part)));
        var wrapped=lines.stream().flatMap(c->font.split(c,171).stream()).toList();
        int rows=Math.min(17,wrapped.size());
        panel(g,415,90,176,33+rows*10);
        icon(g,AID,421,94);
        g.text(font,Component.translatable(part.translationKey()),444,99,TEXT,false);
        g.fill(424,113,582,114,0xFF4C5850);
        g.pose().pushMatrix();
        g.pose().translate(424,119);
        g.pose().scale(.92f,.92f);
        for(int row=0;row<rows;row++)g.text(font,wrapped.get(row),0,row*11,TEXT,false);
        g.pose().popMatrix();
    }
}
