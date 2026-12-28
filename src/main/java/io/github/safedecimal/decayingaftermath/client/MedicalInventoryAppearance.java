package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** One anatomical inventory presentation for the local player and a consenting patient. */
final class MedicalInventoryAppearance {
    private static final Identifier INVENTORY = Identifier.withDefaultNamespace("textures/gui/container/inventory.png");
    private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
    private MedicalInventoryAppearance() {}

    static void slot(GuiGraphicsExtractor graphics,int x,int y) {
        graphics.blit(GuiPipeline.TEXTURED,INVENTORY,x-1,y-1,7f,83f,18,18,256,256);
    }
    static void hotbar(GuiGraphicsExtractor graphics) {
        graphics.blitSprite(GuiPipeline.TEXTURED,HOTBAR,
                MedicalInventoryLayout.HOTBAR_X,MedicalInventoryLayout.HOTBAR_Y,182,22);
    }
    static boolean slim(PlayerSkin skin) {return skin!=null&&skin.model()==PlayerModelType.SLIM;}

    static void body(GuiGraphicsExtractor graphics,Font font,BodySnapshot body,PlayerSkin skin,BodyPart selected,double mouseX,double mouseY) {
        body(graphics,font,body,skin,selected,mouseX,mouseY,CriticalInjury.Flash.at(System.nanoTime()));
    }

    static void body(GuiGraphicsExtractor graphics,Font font,BodySnapshot body,PlayerSkin skin,BodyPart selected,
            double mouseX,double mouseY,CriticalInjury.Flash flash) {
        boolean slim=slim(skin);
        for(BodyPart part:BodyPart.values()) {
            var condition=body.part(part);
            var b=MinecraftBodyLayout.visibleBox(part,slim,condition.amputated());
            if(condition.amputated()) {
                int right=b.x()+b.width(),bottom=b.y()+b.height();
                int cap=condition.bandaged()
                        ?(condition.bandageSoak()>=.15f||condition.bleeding()>.002f?0xFFA83A3E:0xFFE0DDD4):0xFFEAE4D3;
                graphics.fill(b.x(),b.y(),right,bottom,0xFF6B1016);
                int boneY=b.y()+b.height()/2-2,boneX=b.x()+b.width()/2-2;
                if(part==BodyPart.RIGHT_ARM)
                    graphics.fill(b.x()+1,condition.bandaged()?b.y()+1:boneY,b.x()+5,condition.bandaged()?bottom-1:boneY+4,cap);
                else if(part==BodyPart.LEFT_ARM)
                    graphics.fill(right-5,condition.bandaged()?b.y()+1:boneY,right-1,condition.bandaged()?bottom-1:boneY+4,cap);
                else graphics.fill(condition.bandaged()?b.x()+1:boneX,bottom-5,condition.bandaged()?right-1:boneX+4,bottom-1,cap);
            } else {
                int channel=Math.round(150+105*condition.integrity());
                int tint=0xFFFF0000|channel<<8|channel;
                if(skin==null) graphics.fill(b.x(),b.y(),b.x()+b.width(),b.y()+b.height(),0xFF303030);
                else MinecraftBodyRenderer.part(graphics,part,b.x(),b.y(),b.width(),b.height(),tint,skin);
            }
        }
        BodyPart inspected=MedicalOrganOverlay.inspectedPart(body,mouseX,mouseY,selected,slim);
        MedicalOrganOverlay.extract(graphics,body,mouseX,mouseY,inspected,slim,flash.color());
        for(BodyPart part:BodyPart.values()) {
            var condition=body.part(part);
            var b=MinecraftBodyLayout.visibleBox(part,slim,condition.amputated());
            boolean critical = CriticalInjury.part(body,part);
            boolean inspecting = critical && part == inspected && !condition.amputated();
            if(!inspecting && !condition.amputated() && condition.bandaged()) {
                int color=condition.bandageSoak()>=.15f||condition.bleeding()>.002f?0xCCF08A8E:0xCCE8E5DC;
                graphics.fill(b.x(),b.y()+b.height()/3,b.x()+b.width(),b.y()+b.height()*2/3,color);
            }
            if (critical) CriticalInjury.outline(graphics,b,flash,inspecting);
            else MinecraftBodyRenderer.outline(graphics,b,selected==part?0xFFFFFFFF:0xFFB8B8B8);
        }
        if (font != null) {
            var organs = OrganCallouts.layout(body);
            var parts = PartCallouts.layout(body,organs);
            OrganCallouts.draw(graphics,font,body,organs,MedicalOrganOverlay.hover(body,mouseX,mouseY,inspected),mouseX,mouseY,flash);
            PartCallouts.draw(graphics,font,body,parts,slim,mouseX,mouseY,flash);
        }
        // Leaders run across the shoulders. Paint every status icon above them, then add !!! last.
        for (BodyPart part : BodyPart.values()) {
            var condition=body.part(part);
            var box=MinecraftBodyLayout.visibleBox(part,slim,condition.amputated());
            boolean critical=CriticalInjury.part(body,part);
            var icons=condition.amputated() ? stumpIcons(part,slim,box) : box;
            MedicalStatusIcons.body(graphics,condition,icons,critical && !condition.amputated());
            if (critical) CriticalInjury.marks(graphics,box,flash);
        }
    }

    /** Keep the tiny stump free for the warning. Its missing limb leaves a clear strip for status icons. */
    static MinecraftBodyLayout.Box stumpIcons(BodyPart part, boolean slim, MinecraftBodyLayout.Box stump) {
        var full = MinecraftBodyLayout.box(part,slim);
        if (part.isArm()) {
            int x = part == BodyPart.RIGHT_ARM ? full.x() : stump.x()+stump.width()+2;
            return new MinecraftBodyLayout.Box(x,full.y(),full.width()-stump.width()-2,full.height());
        }
        if (part.isLeg()) return new MinecraftBodyLayout.Box(full.x(),stump.y()+stump.height()+2,
                full.width(),full.height()-stump.height()-2);
        return full;
    }
}
