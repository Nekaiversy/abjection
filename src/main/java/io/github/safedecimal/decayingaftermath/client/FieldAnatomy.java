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

    /** Use one clock for all six outlines, their labels and the cutaway, including frames with no hover. */
    static MedicalOrgan draw(GuiGraphicsExtractor g, Font font, BodySnapshot body, BodyPart pointed, BodyPart focus,
                             boolean slim, double mx, double my, float glow, boolean cutaway, long now) {
        var flash=CriticalInjury.Flash.at(now);
        MedicalOrgan organ=null;
        if(focus!=null && glow>.03f)
            organ=inspect(g,body,focus,slim,mx,my,glow,cutaway,flash);
        for (var part:BodyPart.values()) {
            var b=visibleBox(part,slim,body);
            var p=callout(part);
            int x=p.x(), y=p.y(), w=p.width();
            var condition=body.part(part);
            var issues=PartCallouts.issues(body,part);
            boolean active=part==pointed;
            if(active)label(g,x,y,w,p.height());else panel(g,x,y,w,p.height());
            boolean inspected=part==focus && cutaway && glow>=.25f && !condition.amputated();
            boolean critical=warning(g,body,part,slim,inspected,flash);
            boolean left=x<CENTER;
            int anchorX=left?b.x()+4:b.x()+b.width()-4;
            int anchorY=b.y()+(condition.amputated()?6:part==BodyPart.HEAD?12:part==BodyPart.TORSO?13:b.height()/2);
            int color=critical?flash.color():issues.isEmpty()?OK:issues.getFirst().critical()?RED:AMBER;
            leader(g,anchorX,anchorY,left?x+w:x-1,y+12,critical?flash.color():active?TEXT:0xFF8F9D92);
            int textWidth=MedicalStatusIcons.plate(g,condition,p)-9;
            String name=Component.translatable(part.translationKey()).getString();
            OrganCallouts.text(g,font,name,x+5,y+4,textWidth,8,critical?flash.color():active?0xFFFFFFFF:TEXT);
            // An injured organ can trigger the alert with the surrounding tissue still at 100%.
            MedicalOrgan cause=critical && (issues.isEmpty() || !issues.getFirst().critical())
                    ? criticalOrgan(body,part) : null;
            if(cause!=null) {
                String detail=Component.translatable(cause==MedicalOrgan.HEART && body.cardiacArrest()
                        ? "abjection.callout.no_pulse" : cause.titleKey()).getString();
                OrganCallouts.text(g,font,detail,x+5,y+14,textWidth,8,color);
            } else if(issues.isEmpty()) {
                int hp=Math.clamp(Math.round(100*condition.integrity()),0,100);
                String value=hp+"%";
                int valueX=x+5+textWidth-font.width(value);
                int bar=Math.clamp(valueX-x-9,0,31);
                if(bar>0) {
                    g.fill(x+5,y+17,x+5+bar,y+19,0xFF424C46);
                    g.fill(x+5,y+17,x+5+Math.round(hp*bar/100f),y+19,color);
                }
                g.text(font,value,valueX,y+14,color,false);
            } else {
                String detail=issues.getFirst().description().getString();
                String more=" +"+(issues.size()-1);
                if(issues.size()>1 && font.width(detail+more)*.65f<=textWidth)detail+=more;
                OrganCallouts.text(g,font,detail,x+5,y+14,textWidth,8,color);
            }
        }
        return organ;
    }

    static MedicalOrgan criticalOrgan(BodySnapshot body,BodyPart part) {
        if(!part.isVital())return null;
        for(var organ:MedicalOrgan.values())
            if(organ.part()==part && CriticalInjury.organ(body,organ))return organ;
        return null;
    }

    static boolean warning(GuiGraphicsExtractor g,BodySnapshot body,BodyPart part,boolean slim,boolean inspected,
                           CriticalInjury.Flash flash) {
        if(!CriticalInjury.part(body,part))return false;
        var b=visibleBox(part,slim,body);
        CriticalInjury.outline(g,b,flash,inspected);
        // Leave the centre of a hovered organ open for inspection.
        if(inspected)b=new MinecraftBodyLayout.Box(b.x(),b.y()+b.height()-12,b.width(),12);
        CriticalInjury.marks(g,b,flash);
        var p=callout(part);
        g.fill(p.x()+1,p.y()+1,p.x()+p.width()-1,p.y()+p.height()-1,
                flash.color()==CriticalInjury.RED?0x523D0000:0x25FFFFFF);
        MinecraftBodyRenderer.outline(g,p,flash.color());
        return true;
    }

    static void fit(GuiGraphicsExtractor g, Font font, String text, int x,int y,int width,int color) {
        float s=Math.clamp(width/(float)Math.max(1,font.width(text)),.72f,1f);
        g.pose().pushMatrix();
        g.pose().translate(x,y);
        g.pose().scale(s,s);
        g.text(font,font.plainSubstrByWidth(text,(int)(width/s)),0,0,color,false);
        g.pose().popMatrix();
    }

    private static MedicalOrgan inspect(GuiGraphicsExtractor g, BodySnapshot body, BodyPart part,
                                boolean slim, double x, double y, float glow, boolean cutaway,CriticalInjury.Flash flash) {
        var b=box(part,slim);
        int h=visibleBox(part,slim,body).height();
        int tint=(Math.round(glow*180)<<24)|0x9DEAB4;
        g.fill(b.x(),b.y(),b.x()+b.width(),b.y()+h,(Math.round(glow*42)<<24)|0x75E59A);
        for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}){
            int u=b.x()+(i<0?-1:b.width()),v=b.y()+(j<0?-1:h);
            g.fill(Math.min(u,u-i*5),v,Math.max(u,u-i*5)+1,v+1,tint);
            g.fill(u,Math.min(v,v-j*5),u+1,Math.max(v,v-j*5)+1,tint);
        }
        if(glow<.25f||!cutaway||body.part(part).amputated())return null;
        double vx=(x-CENTER)/1.5+110,vy=(y-15)/1.5+20;
        // Clip before rotating the horizontal muscle drawing into the field
        // pose so both arms keep the shoulder end and lose the hand end.
        boolean clip=h<b.height();
        if(clip)g.enableScissor(b.x(),b.y(),b.x()+b.width(),b.y()+h);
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
        MedicalOrganOverlay.extract(g,body,vx,vy,part,slim,flash.color());
        g.pose().popMatrix();
        if(clip)g.disableScissor();
        return MedicalOrganOverlay.hover(body,vx,vy,part);
    }

    static void details(GuiGraphicsExtractor g, Font font, BodySnapshot body, BodyPart part, MedicalOrgan organ, long now) {
        var lines=new java.util.ArrayList<Component>();
        var issues=PartCallouts.issues(body,part);
        boolean critical=CriticalInjury.part(body,part);
        int color=critical?CriticalInjury.Flash.at(now).color():TEXT;
        CriticalInjury.warnings(lines,body,part,color);
        for(var issue:issues)if(!critical||!issue.critical())
            lines.add(issue.description().copy().withColor(issue.critical()?0xFF8780:0xF2C382));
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
        FieldIcons.head(g,421,94,17);
        g.text(font,Component.translatable(part.translationKey()),444,99,color,false);
        g.fill(424,113,582,114,0xFF4C5850);
        g.pose().pushMatrix();
        g.pose().translate(424,119);
        g.pose().scale(.92f,.92f);
        for(int row=0;row<rows;row++)g.text(font,wrapped.get(row),0,row*11,TEXT,false);
        g.pose().popMatrix();
    }
}
