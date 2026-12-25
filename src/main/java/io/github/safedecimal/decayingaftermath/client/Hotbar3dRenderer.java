package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;

/** All nine stones and their contents share a single render pass. */
public final class Hotbar3dRenderer {
    private static final ModelPart STONE = rock(false), LIT = rock(true);
    private Hotbar3dRenderer() {}

    private static ModelPart rock(boolean lit) {
        return InventoryScene.bake(CubeListBuilder.create()
                .texOffs(96,32).addBox(-6,-1,-4,12,4,8)
                .texOffs(0,64).addBox(-5,-2,-4,10,1,7)
                .texOffs(96,32).addBox(-7,0,-3,14,2,5)
                .texOffs(lit?96:0,lit?0:64).addBox(-4,0,-4.3f,8,1,1));
    }

    public static void draw(GuiGraphicsExtractor g,int cx,int y,int step,int hover,int hidden) {
        var client=Minecraft.getInstance();
        var inv=client.player.getInventory();
        var group=new InventoryScene.Group();
        int left=cx-step*5;
        for(int i=0;i<9;i++) {
            int x=step*(1+i);
            boolean highlight=hover==36+i;
            boolean lit=highlight||inv.getSelectedSlot()==i;
            group.model(lit?LIT:STONE,Backpack3dRenderer.ATLAS,x,step*1.15f,0,step*1.04f,
                    -25,(i*7%15)-7,(i*11%7)-3);
            if(i+36!=hidden) group.item(inv.getItem(i),x,step*(highlight?.55f:.71f),
                    step*(highlight?.91f:.72f),highlight?-6:-23,highlight?-6:17,(i*13%23)-11);
        }
        group.render(g,left,y-step,step*10,step*1.6f);
        g.nextStratum();
        for(int i=0;i<9;i++) {
            int x=left+step*(1+i);
            if(inv.getSelectedSlot()==i)g.fill(x-5,y+step/3,x+5,y+step/3+1,0xFFFFD084);
            if(i+36!=hidden&&!inv.getItem(i).isEmpty())g.itemDecorations(client.font,inv.getItem(i),x-8,y-10);
        }
    }
}
