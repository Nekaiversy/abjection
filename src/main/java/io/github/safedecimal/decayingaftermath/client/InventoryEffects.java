package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BerserkEffects;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectUtil;

/** Native inventory effect sprites in a dedicated strip beside the medical canvas. */
final class InventoryEffects {
    static final int WIDTH=48;
    private InventoryEffects(){}
    static void extract(GuiGraphicsExtractor g,int x,int y,float scale,int height){
        var client=Minecraft.getInstance();
        if(client.player==null)return;
        var effects=client.player.getActiveEffects().stream().filter(e->e.showIcon()).sorted().toList();
        int rows=Math.max(1,(effects.size()+1)/2);
        float cell=Math.min(24,height/(float)rows);
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);
        for(int i=0;i<effects.size();i++){
            var effect=effects.get(i);int ex=(i%2)*24,ey=Math.round((i/2)*cell);
            g.blitSprite(GuiPipeline.TEXTURED,Identifier.withDefaultNamespace("container/inventory/effect_background"),ex,ey,24,(int)cell);
            int size=Math.min(18,(int)cell-4);
            g.blitSprite(GuiPipeline.TEXTURED,Hud.getMobEffectSprite(effect.getEffect()),ex+(24-size)/2,ey+2,size,size);
        }
        g.pose().popMatrix();
        double mx=(g.mouseX()-x)/scale,my=(g.mouseY()-y)/scale;
        if(mx<0||mx>=WIDTH||my<0||my>=rows*cell)return;
        int index=(int)(my/cell)*2+(int)(mx/24);
        if(index>=effects.size())return;
        var effect=effects.get(index);var lines=new ArrayList<Component>();
        var name=effect.getEffect().value().getDisplayName().copy();
        if(effect.getAmplifier()>0)name.append(" ").append(Component.translatable("potion.potency."+effect.getAmplifier()));
        lines.add(name);
        lines.add(MobEffectUtil.formatDuration(effect,1f,20f).copy().withColor(0xAAAAAA));
        if(effect.is(BerserkEffects.MAXIMUM)){
            lines.add(Component.translatable("effect.abjection.berserk_maximum.description").withColor(0xFFD43B));
        }
        g.setComponentTooltipForNextFrame(client.font,lines,g.mouseX(),g.mouseY());
    }
}
