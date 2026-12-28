package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.client.mixin.SlotPositionAccessor;
import io.github.safedecimal.decayingaftermath.medical.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.RecipeDisplay;

/** Real InventoryMenu slots around a front-view cubic Minecraft player using their skin. */
public class MedicalInventoryScreen extends CanvasContainerScreen<InventoryMenu> implements RecipeUpdateListener {
    private static final int CANVAS_W=MedicalInventoryLayout.WIDTH, CANVAS_H=MedicalInventoryLayout.HEIGHT;
    private static final float CURSOR_SCALE=.28f;
    private static final Identifier SLEEP_BACK = Identifier.fromNamespaceAndPath("abjection", "textures/gui/medical/sleep_button_back.png");
    private static final Identifier SLEEP_ICON = Identifier.fromNamespaceAndPath("abjection", "textures/gui/medical/sleep_button.png");
    private static final Identifier FRIENDS_ICON = Identifier.fromNamespaceAndPath("abjection", "textures/gui/medical/add_friend.png");
    private int[][] originalPositions;
    protected final CraftingRecipeBookComponent recipeBook;
    private final ProcedureCursor cursor=new ProcedureCursor();
    private final HandAxisRotation cursorRotation=HandAxisRotation.shared();
    private float scale=1;
    private int originX,originY;
    private int pendingSlot=-1;
    private double pressX,pressY;
    private boolean moved;
    private boolean clickCarry;
    private boolean consumeMedicalRelease;
    private ItemStack dragged=ItemStack.EMPTY;
    private BodyPart selected;

    public MedicalInventoryScreen(Player player) {
        super(player.inventoryMenu,player.getInventory(),Component.translatable("abjection.inventory.title"),CANVAS_W,CANVAS_H);
        recipeBook=new CraftingRecipeBookComponent(menu);
    }

    @Override protected void init() {
        cursorRotation.cancel();
        super.init(); leftPos=topPos=0;
        // The outgoing screen has restored the shared menu by now. Don't recapture on resize.
        if(originalPositions==null) {
            originalPositions=new int[menu.slots.size()][2];
            for(int i=0;i<menu.slots.size();i++) {
                originalPositions[i][0]=menu.slots.get(i).x;
                originalPositions[i][1]=menu.slots.get(i).y;
            }
        }
        var panel=MedicalPanelLayout.forScreen(width,height);
        int gap=MedicalPanelLayout.GAP;
        int inventoryLeft=panel.x()+panel.width()+gap;
        scale=panel.scale();
        int canvasWidth=CoopFriendsClient.available()?MedicalInventoryLayout.FRIENDS_X+MedicalInventoryLayout.FRIENDS_SIZE:CANVAS_W;
        scale=Math.min(scale,Math.max(1,width-inventoryLeft-2*gap)/(float)(canvasWidth+InventoryEffects.WIDTH));
        originX=inventoryLeft+(int)Math.max(0,(width-inventoryLeft-gap-(canvasWidth+InventoryEffects.WIDTH)*scale)/2);
        originY=Math.max(gap,(int)((height-CANVAS_H*scale)/2));
        for(int i=0;i<menu.slots.size();i++) {
            var p=MedicalInventoryLayout.slot(i);position(i,p.x(),p.y());
        }
        updateSlotWidgets();
        recipeBook.init(width,height,minecraft);
    }

    protected final void position(int index,int x,int y) {
        SlotPositionAccessor position=(SlotPositionAccessor)(Object)menu.slots.get(index);
        position.decayingAftermath$setX(x); position.decayingAftermath$setY(y);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX=graphics.mouseX(), mouseY=graphics.mouseY(); float partialTick=graphics.partialTicks();
        if(!minecraft.isWindowActive()) cursorRotation.cancel();
        if(cursorRotation.active()) {mouseX=(int)cursorRotation.anchorX();mouseY=(int)cursorRotation.anchorY();}
        var handPose=HandPositionPose.at(mouseX,mouseY,width,height,false);
        validateMedicalCarry();
        var panel=MedicalPanelLayout.forScreen(width,height);
        MedicalPanelRenderer.extract(graphics,panel);
        BodySnapshot body=ClientMedicalState.snapshot();
        graphics.pose().pushMatrix(); graphics.pose().translate(originX,originY); graphics.pose().scale(scale,scale);
        extractCanvas(graphics,(int)virtualX(mouseX),(int)virtualY(mouseY));
        Slot grabSource=grabSourceAt(mouseX,mouseY,body);
        if(grabSource!=null) extractGrabMarker(graphics,grabSource);
        for(var button:selected==null?List.<DeviceRemovalControls.Button>of():DeviceRemovalControls.buttons(body.part(selected))) {
            boolean hover=button.contains(virtualX(mouseX),virtualY(mouseY));
            graphics.fill(button.x(),button.y(),button.x()+button.width(),button.y()+button.height(),hover?0xFF363636:0xFF1B1B1B);
            graphics.text(font,Component.translatable(button.translationKey()),button.x()+3,button.y()+1,0xFFE3E3E3,false);
        }
        graphics.pose().popMatrix();
        extractHandDebug(graphics,panel,handPose);
        extractBodyTooltip(graphics,body,mouseX,mouseY);
        if(pendingSlot>=0) {
            graphics.item(dragged,mouseX-8,mouseY-8);
            MedicalSupplyOverlay.extract(graphics,dragged,mouseX-8,mouseY-8);
        }
        if(recipeBook.isVisible()) {
            recipeBook.extractRenderState(graphics);
        }
        // Medical foreground is extracted once at the end of Gui.extractRenderState.
        MedicalPanelRenderer.extractTooltip(graphics,panel,mouseX,mouseY);
        int effectsX=originX+Math.round((CoopFriendsClient.available()?270:CANVAS_W)*scale);
        InventoryEffects.extract(graphics,effectsX,originY,scale,CANVAS_H);
        if(minecraft.gui.screen()==this&&minecraft.isWindowActive()) {
            graphics.nextStratum();
            graphics.pose().pushMatrix();
            graphics.pose().translate(mouseX,mouseY);
            graphics.pose().scale(CURSOR_SCALE,CURSOR_SCALE);
            CuMedicalHand.extract(graphics,0,0,handPose,cursorRotation.angle(),pendingSlot>=0||!menu.getCarried().isEmpty());
            graphics.pose().popMatrix();
            cursor.hide(minecraft.getWindow().handle());
        } else cursor.restore();
    }

    private void extractHandDebug(GuiGraphicsExtractor graphics,MedicalPanelLayout.Box panel,HandPositionPose handPose) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(panel.x(),panel.y()+panel.height()+3);
        graphics.pose().scale(panel.scale(),panel.scale());
        graphics.fill(0,0,MedicalPanelLayout.SOURCE_WIDTH,53,0xD910181B);
        graphics.text(font,Component.translatable("abjection.hand_debug.title"),4,2,0xFF9ED9BE,false);
        String degrees=String.format(java.util.Locale.ROOT,"%.1f",cursorRotation.degrees());
        graphics.text(font,Component.translatable("abjection.hand_debug.axial",degrees),4,13,0xFFE4E9E4,false);
        graphics.text(font,Component.translatable("abjection.hand_debug.position",
                String.format(java.util.Locale.ROOT,"%.0f",handPose.x()),
                String.format(java.util.Locale.ROOT,"%.0f",handPose.y())),4,24,0xFFE4E9E4,false);
        graphics.pose().pushMatrix();graphics.pose().translate(4,35);graphics.pose().scale(.65f,.65f);
        graphics.text(font,Component.translatable("abjection.hand_debug.pose",
                String.format(java.util.Locale.ROOT,"%.1f",Math.toDegrees(handPose.roll())),
                String.format(java.util.Locale.ROOT,"%.1f",handPose.pitch()),
                String.format(java.util.Locale.ROOT,"%.1f",handPose.yaw())),0,0,0xFFE4E9E4,false);
        graphics.pose().popMatrix();
        graphics.pose().pushMatrix();graphics.pose().translate(4,44);graphics.pose().scale(.75f,.75f);
        graphics.text(font,Component.translatable("abjection.hand_debug.controls"),0,0,0xFFADBDB5,false);
        graphics.pose().popMatrix();graphics.pose().popMatrix();
    }

    private Slot grabSourceAt(int mouseX,int mouseY,BodySnapshot body) {
        if(body.mode()==BodySnapshot.Mode.UNCONSCIOUS||pendingSlot>=0||!menu.getCarried().isEmpty()) return null;
        double x=virtualX(mouseX),y=virtualY(mouseY);
        if(partAt(x,y)!=null||selected!=null&&DeviceRemovalControls.at(body.part(selected),x,y)!=null) return null;
        Slot slot=slotAt(x,y);
        return slot!=null&&slot.hasItem()&&slot.mayPickup(minecraft.player)?slot:null;
    }

    private static void extractGrabMarker(GuiGraphicsExtractor graphics,Slot slot) {
        // Bracket the actual pickup hitbox without tinting the item itself.
        int color=0xFFE7E7E7;
        for(int dx=-4;dx<=4;dx+=8) for(int dy=-4;dy<=4;dy+=8) {
            int x=slot.x+(dx>0?-1:16),y=slot.y+(dy>0?-1:16);
            graphics.fill(Math.min(x,x+dx),y,Math.max(x,x+dx)+1,y+1,color);
            graphics.fill(x,Math.min(y,y+dy),x+1,Math.max(y,y+dy)+1,color);
        }
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        int mouseX=graphics.mouseX(), mouseY=graphics.mouseY(); float partialTick=graphics.partialTicks();
        extractTransparentBackground(graphics);
        // 26.3 extracts the background separately, BEFORE extractRenderState.
        // Use precisely the contents' canvas transform here too, not raw screen (0,0).
        graphics.pose().pushMatrix(); graphics.pose().translate(originX,originY); graphics.pose().scale(scale,scale);
        // Every slot background is a crop of Minecraft's original inventory texture.
        for(Slot slot:menu.slots) if(slot.index<36||slot.index>=45)
            graphics.blit(GuiPipeline.TEXTURED,INVENTORY_LOCATION,
                    slot.x-1,slot.y-1,7f,83f,18,18,256,256);
        if (!BackpackClient.equipped()) {
            graphics.fill(29,163,191,217,0xEF252728);
            graphics.centeredText(font,Component.translatable("abjection.backpack.required").getString(),110,186,0xFFDFD3BD);
        }
        graphics.blitSprite(GuiPipeline.TEXTURED,Identifier.withDefaultNamespace("hud/hotbar"),
                MedicalInventoryLayout.HOTBAR_X,MedicalInventoryLayout.HOTBAR_Y,182,22);
        BodySnapshot body=ClientMedicalState.snapshot();
        double hoverX=cursorRotation.active()?virtualX(cursorRotation.anchorX()):virtualX(mouseX);
        double hoverY=cursorRotation.active()?virtualY(cursorRotation.anchorY()):virtualY(mouseY);
        MedicalInventoryAppearance.body(graphics,font,body,minecraft.player==null?null:minecraft.player.getSkin(),selected,hoverX,hoverY);
        graphics.item(Items.KNOWLEDGE_BOOK.getDefaultInstance(),MedicalInventoryLayout.RECIPE_X,MedicalInventoryLayout.RECIPE_Y);
        boolean canSleep = ClientMedicalState.snapshot().canSleep();
        boolean sleepHover = virtualX(mouseX) >= MedicalInventoryLayout.SLEEP_X
                && virtualX(mouseX) < MedicalInventoryLayout.SLEEP_X + MedicalInventoryLayout.SLEEP_SIZE
                && virtualY(mouseY) >= MedicalInventoryLayout.SLEEP_Y
                && virtualY(mouseY) < MedicalInventoryLayout.SLEEP_Y + MedicalInventoryLayout.SLEEP_SIZE;
        int backTint = canSleep ? (sleepHover ? 0xFFFFFFFF : 0xFFD8D8D8) : 0xFF707070;
        int iconTint = canSleep ? (sleepHover ? 0xFFBCE6FF : 0xFFFFFFFF) : 0xFF888888;
        graphics.blit(GuiPipeline.TEXTURED, SLEEP_BACK,
                MedicalInventoryLayout.SLEEP_X, MedicalInventoryLayout.SLEEP_Y,
                0f, 0f, MedicalInventoryLayout.SLEEP_SIZE, MedicalInventoryLayout.SLEEP_SIZE, 32, 32, 32, 32, backTint);
        graphics.blit(GuiPipeline.TEXTURED, SLEEP_ICON,
                MedicalInventoryLayout.SLEEP_X + 3, MedicalInventoryLayout.SLEEP_Y + 4,
                0f, 0f, 18, 16, 26, 24, 26, 24, iconTint);
        if(CoopFriendsClient.available()) extractFriendsButton(graphics,virtualX(mouseX),virtualY(mouseY));
        graphics.pose().popMatrix();
    }
    private void extractFriendsButton(GuiGraphicsExtractor g,double mouseX,double mouseY) {
        int x=MedicalInventoryLayout.FRIENDS_X,y=MedicalInventoryLayout.FRIENDS_Y,s=MedicalInventoryLayout.FRIENDS_SIZE;
        boolean hover=mouseX>=x&&mouseX<x+s&&mouseY>=y&&mouseY<y+s;
        g.fill(x,y,x+s,y+s,hover?0xFF343434:0xFF171717);
        g.outline(x,y,s,s,hover?0xFFFFFFFF:0xFF929292);
        g.blit(GuiPipeline.TEXTURED,FRIENDS_ICON,x+1,y+1,0f,0f,s-2,s-2,40,40,40,40,0xFFFFFFFF);
        if(CoopFriendsClient.incoming()>0) g.fill(x+18,y+1,x+23,y+6,0xFFFF7777);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor graphics) {
        int mouseX=graphics.mouseX(), mouseY=graphics.mouseY();
        graphics.text(font,Component.translatable("container.crafting").getString(),215,19,0xFFFFFFFF,false);
        graphics.text(font,selected==null?Component.translatable("container.inventory")
                :Component.translatable("abjection.inventory.selected",Component.translatable("container.inventory"),pretty(selected)),30,153,0xFFFFFFFF,false);
        var body=ClientMedicalState.snapshot();
        float load=body.survival().carriedMassKg(),maximum=body.survival().carryingCapacityKg()*2;
        graphics.pose().pushMatrix();
        graphics.pose().translate(2,130);graphics.pose().scale(.8f,.8f);
        graphics.text(font,Component.translatable("abjection.inventory.load",decimal(load),Math.round(maximum)),0,0,
                load>maximum?0xFFFF7979:load>body.survival().carryingCapacityKg()?0xFFEEC27C:0xFFB8F5C6,false);
        graphics.text(font,Component.translatable("abjection.inventory.strength",Math.round(body.survival().organs().strength()*100)),0,12,0xFFB8F5C6,false);
        graphics.pose().popMatrix();
    }
    private void extractBodyTooltip(GuiGraphicsExtractor graphics,BodySnapshot body,int mouseX,int mouseY) {
        double vx = virtualX(mouseX), vy = virtualY(mouseY);
        if(CoopFriendsClient.available()&&vx>=MedicalInventoryLayout.FRIENDS_X&&vx<MedicalInventoryLayout.FRIENDS_X+MedicalInventoryLayout.FRIENDS_SIZE
                &&vy>=MedicalInventoryLayout.FRIENDS_Y&&vy<MedicalInventoryLayout.FRIENDS_Y+MedicalInventoryLayout.FRIENDS_SIZE) {
            graphics.setTooltipForNextFrame(font,List.of(Component.translatable("abjection.coop.friends").getVisualOrderText()),mouseX,mouseY);return;
        }
        if(vx>=0&&vx<92&&vy>=128&&vy<151) {
            setBodyTooltip(graphics,loadTooltip(body),mouseX,mouseY);return;
        }
        if (vx >= MedicalInventoryLayout.SLEEP_X && vx < MedicalInventoryLayout.SLEEP_X + MedicalInventoryLayout.SLEEP_SIZE
                && vy >= MedicalInventoryLayout.SLEEP_Y && vy < MedicalInventoryLayout.SLEEP_Y + MedicalInventoryLayout.SLEEP_SIZE) {
            String key = body.canSleep() ? "abjection.sleep.button" : "abjection.sleep.too_awake";
            graphics.setTooltipForNextFrame(font, List.of(Component.translatable(key).getVisualOrderText()), mouseX, mouseY);
            return;
        }
        BodyPart inspected=MedicalOrganOverlay.inspectedPart(body,vx,vy,selected,MinecraftBodyRenderer.slim());
        MedicalOrgan organ=MedicalOrganOverlay.hover(body,vx,vy,inspected);
        BodyPart hover=organ==null?partAt(vx,vy):organ.part();
        var details=hover==null ? PartCallouts.tooltip(body,vx,vy) : inspectionTooltip(body,hover,organ);
        if (!details.isEmpty()) OrganCallouts.tooltip(graphics,font,body,details,
                mouseX,mouseY,width,originY,scale);
    }

    static List<Component> inspectionTooltip(BodySnapshot body,BodyPart part,MedicalOrgan organ) {
        var details = new ArrayList<Component>();
        CriticalInjury.warnings(details,body,part,CriticalInjury.Flash.at(System.nanoTime()).color());
        details.addAll(organ != null ? organ.tooltip(body) : muscleTooltip(part,body));
        details.addAll(bodyTooltip(part,body.part(part)));
        return details;
    }

    private void setBodyTooltip(GuiGraphicsExtractor graphics,List<Component> details,int mouseX,int mouseY) {
        var lines=details.stream().flatMap(line->font.split(line,Math.max(80,Math.min(240,width-24))).stream()).toList();
        graphics.setTooltipForNextFrame(font,lines,mouseX,mouseY);
    }

    static List<Component> muscleTooltip(BodyPart part,BodySnapshot body) {
        var muscles=body.survival().organs();
        var lines=new ArrayList<Component>();
        lines.add(Component.translatable("abjection.muscle.title",Component.translatable(part.translationKey())).withColor(0x72E8BC));
        lines.add(Component.translatable("abjection.muscle.function."+(part.isArm()?"arm":part.isLeg()?"leg":part==BodyPart.HEAD?"head":"torso")).withColor(0xAAB8AE));
        if(body.part(part).amputated()) lines.add(Component.translatable("abjection.muscle.absent"));
        else {
            lines.add(Component.translatable("abjection.muscle.condition",Math.round(muscles.muscleCondition(part)*100)));
            lines.add(Component.translatable("abjection.muscle.fatigue",Math.round(muscles.muscleFatigue(part)*100)));
            lines.add(Component.translatable("abjection.muscle.function",Math.round(muscles.muscleFunction(part)*100)));
            lines.add(Component.translatable("abjection.muscle.recovery").withColor(0xAAB8AE));
        }
        return List.copyOf(lines);
    }

    static List<Component> loadTooltip(BodySnapshot body) {
        var s=body.survival();
        return List.of(Component.translatable("abjection.load.title").withColor(0x72E8BC),
                Component.translatable("abjection.load.current",decimal(s.carriedMassKg())),
                Component.translatable("abjection.load.comfortable",decimal(s.carryingCapacityKg())),
                Component.translatable("abjection.load.maximum",decimal(s.carryingCapacityKg()*2)),
                Component.translatable("abjection.inventory.strength",Math.round(s.organs().strength()*100)),
                Component.translatable("abjection.load.effect").withColor(0xAAB8AE));
    }

    private static String decimal(float value) {return String.format(java.util.Locale.ROOT,"%.1f",value);}
    static List<Component> bodyTooltip(BodyPart hover,BodySnapshot.PartSnapshot part) {
        var lines=new ArrayList<Component>();
        lines.add(Component.translatable("abjection.body_status",pretty(hover),
                (part.fractured()?Component.translatable("abjection.status.fractured").getString():"")
                +(part.dislocated()?Component.translatable("abjection.status.dislocated").getString():"")
                +(MedicalStatusIcons.hasExternalBleeding(part)?Component.translatable("abjection.status.bleeding").getString():"")
                +(part.infection()>=.25f?Component.translatable("abjection.status.infection").getString():"")
                +(part.disinfected()?Component.translatable("abjection.status.disinfected").getString():"")
                +(part.anesthetized()?Component.translatable("abjection.status.anesthetized").getString():"")
                +(part.burn()>.01f?Component.translatable("abjection.status.burn").getString():"")
                +(part.coldInjury()?Component.translatable("abjection.status.cold_injury").getString():"")
                +(part.foreignBody()?Component.translatable("abjection.status.foreign_body").getString():"")
                +(part.amputated()?Component.translatable("abjection.status.amputated").getString():"")
                +(part.tourniquet()?Component.translatable("abjection.status.remove_tourniquet").getString():"")
                +(part.splinted()?Component.translatable("abjection.status.remove_splint").getString():"")));
        if (part.limb().partial())
            lines.add(Component.translatable("abjection.callout."+PartCallouts.missingSegment(hover,part)));
        for(var type:MedicalStatusIcons.bleedingTypes(part)) lines.add(Component.translatable(type.translationKey));
        if (part.fractured()) {
            int progress = Math.min(99, (int) (part.boneRecovery() * 100));
            lines.add(Component.translatable("abjection.status.bone_recovery", progress));
        }
        if (part.dislocated()) {
            int progress = Math.min(99, Math.round(part.dislocationRecovery() * 100));
            lines.add(Component.translatable("abjection.status.dislocation_recovery", progress));
            lines.add(Component.translatable("abjection.dislocation.reduce_hint"));
        }
        return List.copyOf(lines);
    }
    @Override protected boolean hideSlot(Slot slot) { return slot.index==pendingSlot; }
    private static String pretty(BodyPart part) { return Component.translatable(part.translationKey()).getString(); }
    private static void cuText(GuiGraphicsExtractor graphics,String value,int x,int y) {
        MedicalPanelRenderer.text(graphics,value,x,y);
    }

    @Override protected double virtualX(double x) { return (x-originX)/scale; }
    @Override protected double virtualY(double y) { return (y-originY)/scale; }
    private static boolean rotationShiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }
    private MouseButtonEvent virtual(MouseButtonEvent event) {
        return new MouseButtonEvent(virtualX(event.x()),virtualY(event.y()),event.buttonInfo());
    }
    private Slot slotAt(double x,double y) {
        for(Slot slot:menu.slots) if(x>=slot.x-1&&x<slot.x+17&&y>=slot.y-1&&y<slot.y+17&&slot.isActive()) return slot;
        return null;
    }
    private BodyPart partAt(double x,double y) {
        var snapshot = ClientMedicalState.snapshot();
        return MinecraftBodyLayout.partAt(x,y,MinecraftBodyRenderer.slim(),part -> snapshot.part(part).amputated());
    }

    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        validateMedicalCarry();
        if(ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS) return true;
        if(cursorRotation.begin(event.button(),rotationShiftDown(),event.x(),event.y(),event.x(),event.y())) return true;
        if(cursorRotation.active()) return true;
        if(recipeBook.isVisible()&&recipeBook.mouseClicked(event,doubleClick)) return true;
        MouseButtonEvent e=virtual(event);
        if(event.button()==1&&pendingSlot<0&&menu.getCarried().isEmpty()&&CoopFriendsClient.available()
                &&e.x()>=MedicalInventoryLayout.FRIENDS_X&&e.x()<MedicalInventoryLayout.FRIENDS_X+MedicalInventoryLayout.FRIENDS_SIZE
                &&e.y()>=MedicalInventoryLayout.FRIENDS_Y&&e.y()<MedicalInventoryLayout.FRIENDS_Y+MedicalInventoryLayout.FRIENDS_SIZE) {
            clearMedicalCarry();CoopFriendsClient.open(this);return true;
        }
        if(selected!=null&&event.button()==1&&pendingSlot<0&&menu.getCarried().isEmpty()) {
            TreatmentKind remove=DeviceRemovalControls.at(ClientMedicalState.snapshot().part(selected),e.x(),e.y());
            if(remove!=null) {
                if(remove==TreatmentKind.TOURNIQUET)ClientMedicalState.removeTourniquet(selected);
                else ClientMedicalState.removeSplint(selected);
                consumeMedicalRelease=true;return true;
            }
        }
        if(e.x()>=MedicalInventoryLayout.RECIPE_X-2&&e.x()<MedicalInventoryLayout.RECIPE_X+18
                &&e.y()>=MedicalInventoryLayout.RECIPE_Y-2&&e.y()<MedicalInventoryLayout.RECIPE_Y+18) {
            clearMedicalCarry();recipeBook.toggleVisibility();return true;
        }
        if(event.button()==1 && pendingSlot<0 && menu.getCarried().isEmpty()
                && e.x()>=MedicalInventoryLayout.SLEEP_X && e.x()<MedicalInventoryLayout.SLEEP_X+MedicalInventoryLayout.SLEEP_SIZE
                && e.y()>=MedicalInventoryLayout.SLEEP_Y && e.y()<MedicalInventoryLayout.SLEEP_Y+MedicalInventoryLayout.SLEEP_SIZE) {
            clearMedicalCarry();
            if(ClientMedicalState.snapshot().canSleep()) {
                ClientMedicalState.startSleep();
                onClose();
            } else if(ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.CONSCIOUS) {
                ThoughtTyper.enqueue(Component.translatable("abjection.sleep.too_awake").getString());
            }
            return true;
        }
        BodyPart part=partAt(e.x(),e.y());
        if(part!=null&&event.button()==3&&(event.modifiers()&1)!=0&&menu.getCarried().isEmpty()
                &&(ClientMedicalState.snapshot().part(part).tourniquet()||ClientMedicalState.snapshot().part(part).splinted())) {
            clearMedicalCarry();
            if(ClientMedicalState.snapshot().part(part).tourniquet())ClientMedicalState.removeTourniquet(part);
            else ClientMedicalState.removeSplint(part);
            consumeMedicalRelease=true;return true;
        }
        if(clickCarry&&(event.button()==1||event.button()==3)&&event.modifiers()==0) {
            if(part!=null) return startProcedure(part);
            Slot target=slotAt(e.x(),e.y());
            if(target!=null||hasClickedOutside(e.x(),e.y())) {
                transferMedicalCarry(target,event.button()==3?1:0);consumeMedicalRelease=true;return true;
            }
            return true;
        }
        if(clickCarry) clearMedicalCarry();
        if(part!=null&&menu.getCarried().isEmpty()) {
            selected=selected==part?null:part;
            if(ClientMedicalState.snapshot().part(part).dislocated())
                beginProcedure(new DislocationProcedureScreen(this,part));
            return true;
        }
        Slot slot=slotAt(e.x(),e.y());
        if(slot==null&&menu.getCarried().isEmpty()) selected=null;
        // MouseButtonEvent uses SDL button IDs in 26.3: primary=1, NOT GLFW's 0.
        if(event.button()==1 && event.modifiers()==0 && menu.getCarried().isEmpty()
                &&slot!=null&&slot.index>=9&&slot.hasItem()
                &&(MedicalItems.treatment(slot.getItem())!=null||MedicalItems.isDefibrillator(slot.getItem())||MedicalItems.isAmputationTool(slot.getItem()))) {
            pendingSlot=slot.index;dragged=slot.getItem().copy();pressX=e.x();pressY=e.y();moved=false;clickCarry=false;return true;
        }
        return super.mouseClicked(e,doubleClick);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        if(cursorRotation.drag(event.x(),event.y(),rotationShiftDown())) return true;
        validateMedicalCarry();
        if(pendingSlot>=0) {if(!clickCarry) {MouseButtonEvent e=virtual(event);moved|=Math.hypot(e.x()-pressX,e.y()-pressY)>3;}return true;}
        return super.mouseDragged(virtual(event),dx/scale,dy/scale);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(cursorRotation.release(event.button())) return true;
        if(cursorRotation.active()) event=new MouseButtonEvent(cursorRotation.anchorX(),cursorRotation.anchorY(),event.buttonInfo());
        if(consumeMedicalRelease) {consumeMedicalRelease=false;return true;}
        validateMedicalCarry();
        if(pendingSlot>=0) {
            if(clickCarry) return true;
            if(event.button()!=1) return true;
            MouseButtonEvent e=virtual(event);
            moved|=Math.hypot(e.x()-pressX,e.y()-pressY)>3;
            clickCarry=true;
            BodyPart part=partAt(e.x(),e.y());
            if(moved&&part!=null) return startProcedure(part);
            if(moved) {Slot target=slotAt(e.x(),e.y());
                if(target!=null||hasClickedOutside(e.x(),e.y())) transferMedicalCarry(target,0);
            }
            return true;
        }
        return super.mouseReleased(virtual(event));
    }
    private void clearMedicalCarry() {pendingSlot=-1;dragged=ItemStack.EMPTY;clickCarry=false;moved=false;}
    private void validateMedicalCarry() {
        if(pendingSlot<0) return;
        ItemStack source=menu.getSlot(pendingSlot).getItem();
        if(!menu.getCarried().isEmpty()||source.isEmpty()||source.getCount()!=dragged.getCount()
                ||!ItemStack.isSameItemSameComponents(source,dragged)
                ||ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS) clearMedicalCarry();
    }
    void beginProcedure(net.minecraft.client.gui.screens.Screen procedure) {
        minecraft.gui.setScreen(procedure);
    }
    protected final boolean startProcedure(BodyPart part, Slot sourceSlot) {
        pendingSlot=sourceSlot.index;
        dragged=sourceSlot.getItem().copy();
        return startProcedure(part);
    }
    private boolean startProcedure(BodyPart part) {
        if(MedicalItems.isDefibrillator(dragged)) {
            // Pads go on the chest: only the torso accepts a defibrillator. The server opens the minigame.
            int source=pendingSlot;clearMedicalCarry();
            if(part==BodyPart.TORSO) {selected=part;ClientMedicalState.applyDefibrillator(source);}
            return true;
        }
        if(MedicalItems.isAmputationTool(dragged)) {
            int source=pendingSlot;clearMedicalCarry();
            if(!part.isLimb()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.cannot_amputate_vital").getString());
                return true;
            }
            if(ClientMedicalState.snapshot().part(part).amputated()) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.already_amputated").getString());
                return true;
            }
            selected=part;
            beginProcedure(new MedicalProcedureScreen(this,source,part,TreatmentKind.AMPUTATION));
            return true;
        }
        TreatmentKind kind=MedicalItems.treatment(dragged);
        if(kind==null) {clearMedicalCarry();return true;}
        if (kind == TreatmentKind.LOBOTOMY && part != BodyPart.HEAD) {
            clearMedicalCarry();
            ThoughtTyper.enqueue(Component.translatable("abjection.thought.lobotomy_head_only").getString());
            return true;
        }
        int source=pendingSlot;selected=part;clearMedicalCarry();
        beginProcedure(new MedicalProcedureScreen(this,source,part,kind));return true;
    }
    private void transferMedicalCarry(Slot target,int button) {
        int source=pendingSlot;ItemStack selectedStack=dragged;clearMedicalCarry();
        if(target!=null&&target.index==source) return;
        // ContainerInput uses left=0/right=1, unlike SDL MouseButtonEvent's left=1/right=3.
        clickCanvasSlot(menu.getSlot(source),source,0,ContainerInput.PICKUP);
        clickCanvasSlot(target,target==null?-999:target.index,button,ContainerInput.PICKUP);
        if(!menu.getCarried().isEmpty()&&ItemStack.isSameItemSameComponents(menu.getCarried(),selectedStack)) {
            clickCanvasSlot(menu.getSlot(source),source,0,ContainerInput.PICKUP);
            if(menu.getCarried().isEmpty()&&menu.getSlot(source).hasItem()) {
                pendingSlot=source;dragged=menu.getSlot(source).getItem().copy();clickCarry=true;
            }
        }
    }
    @Override protected boolean hasClickedOutside(double x,double y) {
        return x<0||y<0||x>=CANVAS_W||y>=CANVAS_H;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if(cursorRotation.scroll(vertical,rotationShiftDown())) return true;
        if(cursorRotation.active()) return true;
        // Bundle item selection and ordinary scrolling keep their existing priority.
        if(super.mouseScrolled(virtualX(x),virtualY(y),horizontal,vertical)) return true;
        return false;
    }
    @Override public void mouseMoved(double x,double y) {cursorRotation.drag(x,y,rotationShiftDown());}
    @Override public boolean keyPressed(KeyEvent event) {
        if(event.key()==InputConstants.KEY_LSHIFT||event.key()==InputConstants.KEY_RSHIFT) return super.keyPressed(event);
        if(pendingSlot>=0) {clearMedicalCarry();if(event.key()==256) return true;}
        if(ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS&&event.key()!=256) return true;
        return recipeBook.isVisible()&&recipeBook.keyPressed(event)||super.keyPressed(event);
    }
    @Override public boolean charTyped(CharacterEvent event) {return recipeBook.isVisible()&&recipeBook.charTyped(event);}
    @Override protected void slotClicked(net.minecraft.client.gui.components.inventory.SlotWidget slot,int id,int button,ContainerInput input) {
        super.slotClicked(slot,id,button,input);recipeBook.slotClicked(slot);
    }
    @Override protected void containerTick() {super.containerTick();validateMedicalCarry();recipeBook.tick();}
    @Override public void recipesUpdated() {recipeBook.recipesUpdated();}
    @Override public void fillGhostRecipe(RecipeDisplay display) {recipeBook.fillGhostRecipe(display);}
    @Override public void removed() {
        cursorRotation.cancel();
        cursor.restore();
        clearMedicalCarry();consumeMedicalRelease=false;
        if(originalPositions!=null)
            for(int i=0;i<originalPositions.length;i++) position(i,originalPositions[i][0],originalPositions[i][1]);
        super.removed();
    }
}
