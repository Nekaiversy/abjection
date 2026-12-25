package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.BackpackActionPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;

/** Physical inventory viewport. Menu operations still go through the real InventoryMenu. */
public final class FieldInventoryScreen extends MedicalInventoryScreen {
    private final GripSwing grip=new GripSwing();
    private FieldLayout view;
    private boolean open,crafting,latched;
    private int source=-1,hover=-1;
    private ItemStack held=ItemStack.EMPTY;
    private double pressX,pressY;
    private long lastFrame;
    private float packLift,glow,turn;
    private boolean back;
    private static final net.minecraft.client.model.geom.ModelPart PLATE=InventoryScene.bake(
            net.minecraft.client.model.geom.builders.CubeListBuilder.create()
                    .texOffs(0,96).addBox(-10,-1.5f,-.5f,20,3,1)
                    .texOffs(96,0).addBox(-10,-1.5f,-.8f,.35f,3,.5f));
    private BodyPart focus;
    private final ItemStack packItem=new ItemStack(SurvivalItems.BACKPACK);

    public FieldInventoryScreen(Player player) {super(player);}
    @Override protected void init() {
        super.init();
        view=FieldLayout.fit(width,height);
        lastFrame=System.nanoTime();
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        extractTransparentBackground(g);
        g.fill(0,0,width,height,0x4411191A);
    }
    private void validateGrip() {
        if(!BackpackClient.equipped())open=false;
        if(source>=0&&(!ItemStack.matches(held,menu.getSlot(source).getItem())||!menu.getCarried().isEmpty()
                ||!menu.getSlot(source).isActive()||ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS))release();
    }
    private void release(){held=ItemStack.EMPTY;source=-1;latched=false;}
    private boolean slim(){return MedicalInventoryAppearance.slim(minecraft.player.getSkin());}
    private BodyPart pointed(double x,double y) {
        if(turn>.1f)return null;
        BodyPart p=part(x,y,slim());
        if(p!=null&&ClientMedicalState.snapshot().part(p).amputated()&&y>box(p,slim()).y()+14)return null;
        return p;
    }

    private boolean onPack(double x,double y) {
        return BackpackClient.equipped() && (turn<.5f ? pack(x,y) : Math.abs(x-CENTER)<25&&Math.abs(y-82)<30);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        validateGrip();
        long now=System.nanoTime();
        double dt=Math.clamp((now-lastFrame)*1e-9,0,.1);lastFrame=now;
        double x=view.x(g.mouseX()), y=view.y(g.mouseY());
        boolean packHover=onPack(x,y);
        float ease=(float)(1-Math.exp(-15*dt));
        turn+=((back?1:0)-turn)*ease;
        packLift+=((packHover?1:0)-packLift)*ease;
        hover=slot(x,y,open,crafting);
        var part=pointed(x,y);
        if(part!=null&&part!=focus){focus=part;glow=0;}
        glow+=((part==null?0:1)-glow)*ease;
        var body=ClientMedicalState.snapshot();
        g.pose().pushMatrix();
        g.pose().translate(view.left(),view.top());g.pose().scale(view.scale(),view.scale());
        g.fill(191,175,257,179,0x50101212);
        g.fill(198,174,250,180,0x55101212);
        var avatar=(AvatarRenderState)minecraft.getEntityRenderDispatcher().getRenderer(minecraft.player)
                .createRenderState(minecraft.player,1);
        avatar.shadowPieces.clear();avatar.nameTag=null;avatar.scoreText=null;avatar.outlineColor=0;
        avatar.bodyRot=180*(1-turn);avatar.yRot=(float)Math.clamp((CENTER-x)*.065,-10,10);
        avatar.xRot=(float)Math.clamp((y-36)*.045,-6,9);
        avatar.walkAnimationSpeed=0;avatar.scale=1;avatar.isCrouching=false;
        avatar.rightHandItemState.clear();avatar.leftHandItemState.clear();
        g.entity(avatar,view.scale()*80/.9375f,new Vector3f(0,.9375f,0),
                new Quaternionf().rotateZ((float)Math.PI),new Quaternionf(),view.sx(150),view.sy(3),view.sx(298),view.sy(189));
        g.nextStratum();
        if(focus!=null&&glow>.025f)inspect(g,body,x,y);
        var props=new InventoryScene.Group();
        if(BackpackClient.equipped()) {
            if(packLift>.02f) {
                int tint=(Math.round(packLift*140)<<24)|0xFAD693;
                if(turn<.5f)g.fill(298,88,338,89,tint);
                else g.outline(CENTER-25,55,50,57,tint);
            }
            if(turn<.5f)props.item(packItem,318,59-3*packLift,52+6*packLift,-9,156+14*packLift,-4+4*packLift);
            if(packHover)g.setTooltipForNextFrame(Component.translatable(open?"abjection.backpack.close":"abjection.backpack.open"),g.mouseX(),g.mouseY());
        }
        props.item(new ItemStack(Items.CRAFTING_TABLE),25,218,16,-25,32,0);
        props.item(new ItemStack(Items.STRAW_BED),54,218,17,-24,25,0);
        if(CoopFriendsClient.available())props.item(new ItemStack(Items.PLAYER_HEAD),82,218,16,-8,15,0);
        if(crafting)props.item(new ItemStack(Items.KNOWLEDGE_BOOK),113,114,15,-10,12,0);
        props.render(g,0,0,360,238);
        g.nextStratum();
        if(y>=204&&y<233&&x>=11&&x<96) {
            String key=x<40?"container.crafting":x<69?"abjection.sleep.button":"abjection.coop.friends";
            if(x<69||CoopFriendsClient.available())g.setTooltipForNextFrame(Component.translatable(key),g.mouseX(),g.mouseY());
        }
        if(open) {
            var vitals=body.survival();
            var load=Component.translatable("abjection.inventory.load",Math.round(vitals.carriedMassKg()),Math.round(vitals.carryingCapacityKg()));
            g.text(font,load,280,94,vitals.carriedMassKg()>vitals.carryingCapacityKg()?0xFFFFAC78:0xFFE1ECE5,true);
            for(int i=9;i<36;i++)drawSlot(g,i);
        }
        if(crafting) {
            g.text(font,Component.translatable("container.crafting"),26,82,0xFFECE5D5,true);
            for(int i=0;i<5;i++)drawSlot(g,i);
            g.text(font,">",68,110,0xFFD7B57B,true);
        }
        Hotbar3dRenderer.draw(g,CENTER,HOTBAR,28,hover,source);
        if(hover>=0&&source<0&&menu.getCarried().isEmpty()&&menu.getSlot(hover).hasItem())
            g.setTooltipForNextFrame(font,menu.getSlot(hover).getItem(),g.mouseX(),g.mouseY());
        ItemStack floating=source>=0?held:menu.getCarried();
        if(!floating.isEmpty()){
            grip.update(x,y,dt);
            var hand=new InventoryScene.Group();
            hand.item(floating,32+grip.offsetX(),32+grip.offsetY(),32,-12,22,grip.degrees());
            hand.render(g,(float)x-32,(float)y-32,64,64);
        }
        g.pose().popMatrix();
        if(recipeBook.isVisible())recipeBook.extractRenderState(g);
    }

    private void drawSlot(GuiGraphicsExtractor g,int id) {
        int x=cx(id)-8,y=cy(id)-8;
        g.fill(x-1,y-1,x+16,y+16,hover==id?0xA8978767:0x88141D1D);
        g.fill(x-1,y+15,x+16,y+16,0x77819B94);
        ItemStack stack=menu.getSlot(id).getItem();
        if(id!=source&&!stack.isEmpty()){g.item(stack,x,y);g.itemDecorations(font,stack,x,y);}
    }

    private void inspect(GuiGraphicsExtractor g,BodySnapshot body,double x,double y) {
        var b=box(focus,slim());
        int color=(Math.round(glow*120)<<24)|0xA8EBD6;
        g.outline(b.x()-1,b.y()-1,b.width()+2,b.height()+2,color);
        g.fill(b.x(),b.y(),b.x()+b.width(),b.y()+b.height(),(Math.round(glow*48)<<24)|0x75D5BA);
        if(glow<.22f||source>=0||!menu.getCarried().isEmpty())return;
        MedicalOrgan organ=null;
        if(focus.isArm()) {
            var original=MinecraftBodyLayout.box(focus,slim());
            g.pose().pushMatrix();
            g.pose().translate(b.x()+b.width()*.5f,b.y()+b.height()*.5f);
            g.pose().rotate((float)(focus==BodyPart.LEFT_ARM?Math.PI/2:-Math.PI/2));
            g.pose().scale(1.25f,1.25f);
            g.pose().translate(-original.x()-original.width()*.5f,-original.y()-original.height()*.5f);
            MedicalOrganOverlay.extract(g,body,0,0,focus,slim());
            g.pose().popMatrix();
        } else {
            double vx=(x-224)/1.25+110,vy=(y-16)/1.25+20;
            g.pose().pushMatrix();g.pose().translate(86.5f,-9);g.pose().scale(1.25f,1.25f);
            MedicalOrganOverlay.extract(g,body,vx,vy,focus,slim());
            organ=MedicalOrganOverlay.hover(body,vx,vy,focus);
            g.pose().popMatrix();
        }
        var lines=new java.util.ArrayList<>(inspectionTooltip(body,focus,organ));
        if(organ!=null)lines.addAll(muscleTooltip(focus,body));
        if(crafting)return;
        int tx=12,ty=44;
        var label=new InventoryScene.Group();
        label.model(PLATE,Backpack3dRenderer.ATLAS,87,17,0,129,-14,6*(1-glow),0);
        label.render(g,2,5,174,36);
        g.nextStratum();
        g.text(font,Component.translatable(focus.translationKey()),17,18,0xFFF3DFB6,true);
        int health=Math.round(body.part(focus).integrity()*100);
        g.text(font,health+"%",134,18,health<35?0xFFFF8B72:0xFF9CDFBE,true);
        g.pose().pushMatrix();g.pose().translate(tx-6*(1-glow),ty);g.pose().scale(.88f,.88f);
        int row=0;
        for(var line:lines)for(var text:font.split(line,182)) {
            if(row>=164)break;
            g.fill(-4,row-2,186,row+9,0xA112191B);
            g.text(font,text,0,row,0xFFF4F0E8,true);row+=11;
        }
        g.pose().popMatrix();
    }

    private void click(int index,int button,ContainerInput type) {
        clickCanvasSlot(index<0?null:menu.getSlot(index),index,button,type);
    }
    private void dropAt(double x,double y,int button) {
        int target=slot(x,y,open,crafting);
        var part=pointed(x,y);
        if(part!=null) {
            if(source>=36&&held.is(SurvivalItems.BACKPACK)&&!BackpackClient.equipped()&&part==BodyPart.TORSO) {
                ClientPlayNetworking.send(new BackpackActionPayload(source));release();return;
            }
            if(source>=9&&(MedicalItems.isDefibrillator(held)||MedicalItems.treatment(held)!=null||MedicalItems.isAmputationTool(held))) {
                var origin=menu.getSlot(source);release();startProcedure(part,origin);return;
            }
            target=armor(part,y);
            if(part.isLeg())target=menu.getSlot(8).mayPlace(held)?8:7;
            if(!menu.getSlot(target).mayPlace(held)) {release();return;}
        }
        if(target<0&&x>=0&&x<WIDTH&&y>=0&&y<HEIGHT){release();return;}
        int from=source;release();
        if(target==from)return;
        click(from,0,ContainerInput.PICKUP);
        if(menu.getCarried().isEmpty())return;
        click(target<0?-999:target,button,ContainerInput.PICKUP);
        if(!menu.getCarried().isEmpty()&&menu.getSlot(from).mayPlace(menu.getCarried()))click(from,0,ContainerInput.PICKUP);
    }

    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        validateGrip();
        if(ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS)return true;
        if(recipeBook.isVisible()&&recipeBook.mouseClicked(e,twice))return true;
        if(e.button()!=1&&e.button()!=3)return true;
        double x=view.x(e.x()),y=view.y(e.y());
        int button=e.button()==3?1:0;
        int index=slot(x,y,open,crafting);
        var part=pointed(x,y);
        if(onPack(x,y)) {
            if(button==1&&source<0&&menu.getCarried().isEmpty()) ClientPlayNetworking.send(new BackpackActionPayload(-1));
            else if(button==0)open=!open;
            return true;
        }
        if(source>=0){dropAt(x,y,button);return true;}
        if(y>=204&&y<233&&x>=11&&x<96) {
            if(x<40){crafting=!crafting;if(!crafting&&recipeBook.isVisible())recipeBook.toggleVisibility();}
            else if(menu.getCarried().isEmpty()) {
                if(x<69){
                    if(ClientMedicalState.snapshot().canSleep()){ClientMedicalState.startSleep();onClose();}
                    else ThoughtTyper.enqueue(Component.translatable("abjection.sleep.too_awake").getString());
                }else if(CoopFriendsClient.available())CoopFriendsClient.open(this);
            }
            return true;
        }
        if(crafting&&Math.abs(x-113)<10&&Math.abs(y-114)<10){recipeBook.toggleVisibility();return true;}
        if(!menu.getCarried().isEmpty()){
            if(part!=null)index=armor(part,y);
            if(index>=0||x<0||x>=WIDTH||y<0||y>=HEIGHT)click(index<0?-999:index,button,ContainerInput.PICKUP);
            return true;
        }
        if(part!=null){
            var injury=ClientMedicalState.snapshot().part(part);
            if(button==1&&e.hasShiftDown()&&injury.tourniquet())ClientMedicalState.removeTourniquet(part);
            else if(button==1&&e.hasShiftDown()&&injury.splinted())ClientMedicalState.removeSplint(part);
            else if(button==1)click(armor(part,y),0,ContainerInput.PICKUP);
            else if(injury.dislocated())minecraft.gui.setScreen(new DislocationProcedureScreen(this,part));
            grip.grab(x,y,x,y);
            return true;
        }
        if(index<0&&turn>.1f)back=false;
        if(index<0||!menu.getSlot(index).hasItem()||!menu.getSlot(index).mayPickup(minecraft.player))return true;
        if(e.hasShiftDown()||button==1||index<9) {
            grip.grab(x,y,x,y);
            click(index,button,e.hasShiftDown()?ContainerInput.QUICK_MOVE:ContainerInput.PICKUP);
        } else {
            source=index;held=menu.getSlot(index).getItem().copy();
            pressX=x;pressY=y;latched=false;
            grip.grab(x,y,cx(index),cy(index));
        }
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent e) {
        validateGrip();
        if(source>=0&&!latched&&e.button()==1) {
            double x=view.x(e.x()),y=view.y(e.y());
            if(Math.hypot(x-pressX,y-pressY)<3)latched=true;
            else dropAt(x,y,0);
        }
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){return source>=0;}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(source>=0||!menu.getCarried().isEmpty()||dy==0)return false;
        back=dy<0;
        return true;
    }
    @Override public boolean keyPressed(KeyEvent e){
        if(e.key()==InputConstants.KEY_ESCAPE&&source>=0){release();return true;}
        if(recipeBook.isVisible()&&recipeBook.keyPressed(e))return true;
        if(minecraft.options.keyInventory.matches(e)||e.key()==InputConstants.KEY_ESCAPE){onClose();return true;}
        if(hover>=0&&source<0&&menu.getCarried().isEmpty()&&!e.repeat()&&menu.getSlot(hover).isActive()){
            if(minecraft.options.keyDrop.matches(e))click(hover,e.hasControlDown()?1:0,ContainerInput.THROW);
            if(minecraft.options.keySwapOffhand.matches(e))click(hover,40,ContainerInput.SWAP);
            for(int i=0;i<9;i++)if(minecraft.options.keyHotbarSlots[i].matches(e))click(hover,i,ContainerInput.SWAP);
        }
        return true;
    }
    @Override public void removed(){release();super.removed();}
}
