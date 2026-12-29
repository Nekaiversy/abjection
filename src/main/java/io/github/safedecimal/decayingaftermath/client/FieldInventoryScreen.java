package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.client.mixin.GuiPointerAccessor;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.BackpackActionPayload;
import io.github.safedecimal.decayingaftermath.network.BriefcaseAction;
import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.BACK;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.LEFT;
import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.RIGHT;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.item.ItemStack;

import static io.github.safedecimal.decayingaftermath.client.FieldLayout.*;

/** The InventoryMenu stays active while inspecting the character and treating injuries. */
public final class FieldInventoryScreen extends MedicalInventoryScreen {
    private static final int[] MOUNTS={BACK,LEFT,RIGHT};
    private final GripSwing grip=new GripSwing();
    private FieldLayout view;
    private Screen procedure;
    private boolean open,latched,rotating,turned;
    private int source=-1,hover=-1;
    private final Set<Integer> craftTargets = new LinkedHashSet<>();
    private int craftButton = -1;
    private ItemStack craftStack = ItemStack.EMPTY;
    private ItemStack held=ItemStack.EMPTY;
    private double pressX,pressY,rotationStart;
    private long lastFrame;
    private float glow,turn,targetTurn,itemYaw;
    private BodyPart focus,pressedPart;

    public FieldInventoryScreen(Player player) {super(player);}
    @Override protected void init() {
        super.init();
        cancelCraft();
        view=FieldLayout.fit(inventoryWidth(),height);
        for(int i=0;i<=4;i++)position(i,cx(i)-8,cy(i)-8);
        updateSlotWidgets();
        // Minecraft lays the entire book (including search and tabs) out from its virtual centre.
        recipeBook.init(2*(BOOK_X+86)+BOOK_W,2*BOOK_Y+BOOK_H,minecraft);
        if(recipeBook.isVisible())open=false;
        rotating=false;
        if(procedure!=null)procedure.resize(width,height);
        lastFrame=System.nanoTime();
    }
    @Override protected SlotWidget getHoveredSlot() {
        if (view == null || procedure != null || source >= 0) return null;
        var window = minecraft.getWindow();
        double x = view.x(minecraft.mouseHandler.getScaledXPos(window));
        double y = view.y(minecraft.mouseHandler.getScaledYPos(window));
        int id = slot(x,y,open,true);
        return id >= 0 && menu.getSlot(id).isActive() ? widget(menu.getSlot(id)) : null;
    }

    FieldLayout layout(){return view;}
    Screen procedure(){return procedure;}
    @Override void beginProcedure(Screen next) {
        if(procedure!=null)endProcedure(procedure);
        release();
        rotating=false;
        focus=null;
        procedure=next;
        next.init(width,height);
    }
    void endProcedure(Screen child) {
        if(child==null||procedure!=child)return;
        procedure=null;
        child.removed();
    }
    @Override protected void containerTick() {
        super.containerTick();
        if(procedure!=null)procedure.tick();
    }
    @Override public void extractBackground(GuiGraphicsExtractor g) {
        FieldArt.backdrop(g,width,height);
    }
    private void validateGrip() {
        if(!BackpackClient.equipped())open=false;
        if (craftButton >= 0 && (!minecraft.isWindowActive() || !ItemStack.matches(craftStack, floatingStack())
                || ClientMedicalState.snapshot().mode() == BodySnapshot.Mode.UNCONSCIOUS)) cancelCraft();
        if(!minecraft.isWindowActive()){
            rotating=false;
            pressedPart=null;
            if(!latched)release();
        }
        if(source>=0&&(!ItemStack.matches(held,menu.getSlot(source).getItem())||!menu.getCarried().isEmpty()
                ||!menu.getSlot(source).isActive()||ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS))release();
    }
    private void release(){cancelCraft();held=ItemStack.EMPTY;source=-1;latched=false;itemYaw=0;}
    private boolean slim(){return MedicalInventoryAppearance.slim(minecraft.player.getSkin());}
    private boolean front(){return Math.abs(turn)<5;}
    private boolean back(){return Math.abs(turn)>155;}
    private boolean onPack(double x,double y) {
        return BackpackClient.equipped()&&back()&&(PACK.contains(x,y)||!open&&PACK_LABEL.contains(x,y));
    }
    private boolean draggingCase() {
        return source>=36&&source<=44&&held.is(SurvivalItems.GMAN_BRIEFCASE);
    }
    private int onCase(double x,double y) {
        if(rotating||(!front()&&!back()))return 0;
        int worn=ServerBriefcases.worn(minecraft.player);
        for(int mount:MOUNTS)
            if((worn&mount)!=0&&(mount!=BACK||back())&&caseLabel(mount,back()).contains(x,y))return mount;
        return caseAt(x,y,back(),false)&worn;
    }
    private void drawCases(GuiGraphicsExtractor g,double x,double y) {
        if(!front()&&!back())return;
        int worn=ServerBriefcases.worn(minecraft.player);
        int selected=onCase(x,y);
        String title=tr("item.abjection.gman_briefcase");
        int split=title.indexOf(' ');
        for(int mount:MOUNTS) {
            if((worn&mount)==0||mount==BACK&&!back())continue;
            var b=caseBox(mount,back());
            var p=caseLabel(mount,back());
            boolean left=p.x()<CENTER;
            int color=selected==mount?FieldArt.OK:FieldArt.MUTED;
            FieldArt.leader(g,mount==BACK?CENTER+24:b.x()+b.width()/2,mount==BACK?94:b.y()+20,
                    left?p.x()+p.width():p.x()-1,p.y()+12,color);
            FieldArt.label(g,p.x(),p.y(),p.width(),p.height());
            FieldIcons.briefcase(g,mount,p.x()+3,p.y()+4);
            if(split>0) {
                FieldAnatomy.fit(g,font,title.substring(0,split),p.x()+23,p.y()+4,43,FieldArt.TEXT);
                FieldAnatomy.fit(g,font,title.substring(split+1),p.x()+23,p.y()+14,43,color);
            } else FieldAnatomy.fit(g,font,title,p.x()+23,p.y()+9,43,FieldArt.TEXT);
        }
    }
    private boolean available(int mount) {
        if((ServerBriefcases.worn(minecraft.player)&mount)!=0)return false;
        if(mount==BACK)return !BackpackClient.equipped();
        return !ClientMedicalState.snapshot().part(mount==LEFT?BodyPart.LEFT_LEG:BodyPart.RIGHT_LEG).amputated();
    }
    private void drawMounts(GuiGraphicsExtractor g,double x,double y) {
        if(!front()&&!back())return;
        int selected=caseAt(x,y,back(),true);
        for(int mount:MOUNTS) {
            var b=caseBox(mount,back());
            boolean free=available(mount),active=selected==mount;
            int color=free?FieldArt.OK:FieldArt.RED;
            int u=b.x(),v=b.y(),w=b.width(),h=b.height();
            g.fill(u,v,u+w,v+h,(color&0xFFFFFF)|(active?0x60000000:0x24000000));
            for(int i:new int[]{-1,1})for(int j:new int[]{-1,1}) {
                int a=i<0?u:u+w-1,c=j<0?v:v+h-1;
                g.fill(Math.min(a,a-6*i),c,Math.max(a,a-6*i)+1,c+1,color);
                g.fill(a,Math.min(c,c-6*j),a+1,Math.max(c,c-6*j)+1,color);
            }
            String symbol=free?"+":"×";
            g.text(font,symbol,u+(w-font.width(symbol))/2,v+h/2-4,color,true);
            if(active) {
                String label=mount==BACK?"back":mount==LEFT?"left":"right";
                g.setTooltipForNextFrame(Component.translatable("abjection.briefcase."+label)
                        .append(" · ").append(Component.translatable(free?"abjection.briefcase.attach":"abjection.briefcase.blocked"))
                        .withColor(color&0xFFFFFF),g.mouseX(),g.mouseY());
            }
        }
    }
    private BodyPart pointed(double x,double y) {
        if(!front()||rotating)return null;
        return inspectAt(x,y,slim(),ClientMedicalState.snapshot());
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g) {
        validateGrip();
        long now=System.nanoTime();
        double dt=Math.clamp((now-lastFrame)*1e-9,0,.1);lastFrame=now;
        double x=view.x(g.mouseX()), y=view.y(g.mouseY());
        float ease=(float)(1-Math.exp(-17*dt));
        turn+=(targetTurn-turn)*ease;
        if(Math.abs(targetTurn-turn)<.1f)turn=targetTurn;
        hover=procedure==null?slot(x,y,open,true):-1;
        var body=ClientMedicalState.snapshot();
        MedicalPanelRenderer.extract(g,view.monitor());
        g.pose().pushMatrix();
        g.pose().translate(view.left(),view.top());g.pose().scale(view.scale(),view.scale());
        drawReadouts(g,body,x,y);
        if(procedure==null) {
            var part=pointed(x,y);
            if(part!=null&&part!=focus){focus=part;glow=0;}
            glow+=((part==null?0:1)-glow)*ease;
            FieldAvatar.draw(g,view,minecraft.player,x,y,turn,onPack(x,y),onCase(x,y));
            MedicalOrgan organ=null;
            if(front()) {
                organ=FieldAnatomy.draw(g,font,body,part,focus,slim(),x,y,glow,source<0&&menu.getCarried().isEmpty(),now);
            } else if(back()&&BackpackClient.equipped()) {
                if(open)FieldArt.leader(g,CENTER+24,94,415,105,FieldArt.OK);
                else {
                    FieldArt.leader(g,CENTER+24,94,334,93,FieldArt.MUTED);
                    FieldArt.label(g,PACK_LABEL.x(),PACK_LABEL.y(),PACK_LABEL.width(),PACK_LABEL.height());
                    FieldIcons.pack(g,337,85,17);
                    FieldAnatomy.fit(g,font,tr("abjection.backpack.title"),358,90,41,FieldArt.TEXT);
                }
            }
            drawCases(g,x,y);
            if(draggingCase())drawMounts(g,x,y);
            else if(onCase(x,y)!=0&&source<0&&menu.getCarried().isEmpty())
                g.setTooltipForNextFrame(Component.translatable("abjection.briefcase.worn"),g.mouseX(),g.mouseY());
            else if(onPack(x,y))g.setTooltipForNextFrame(Component.translatable(open?"abjection.backpack.close":"abjection.backpack.open"),g.mouseX(),g.mouseY());
            String direction=front()&&BackpackClient.equipped()?"abjection.field.to_pack":front()?"abjection.field.rotate":"abjection.field.front";
            button(g,TURN,FieldArt.ROTATE,direction,x,y);
            if(TURN.contains(x,y))g.setTooltipForNextFrame(Component.translatable("abjection.field.drag"),g.mouseX(),g.mouseY());
            drawStorage(g,x,y);
            if(recipeBook.isVisible())drawBook(g,x,y);
            else if(!open&&part!=null&&source<0&&menu.getCarried().isEmpty())
                FieldAnatomy.details(g,font,body,part,organ,now);
        }
        Hotbar3dRenderer.draw(g,CENTER,HOTBAR,STEP,hover,source);
        if(procedure==null) {
            if(hover>=0&&source<0&&menu.getCarried().isEmpty()&&menu.getSlot(hover).hasItem())
                g.setTooltipForNextFrame(font,menu.getSlot(hover).getItem(),g.mouseX(),g.mouseY());
            ItemStack floating=source>=0?held:jei?ItemStack.EMPTY:menu.getCarried();
            if(!floating.isEmpty()){
                grip.update(x,y,dt);
                var hand=new InventoryScene.Group(InventoryScene.Surface.GRIP);
                float yaw=itemYaw+36+12*(float)Math.sin((now%4_000_000_000L)*Math.PI/2e9);
                hand.item(floating,44+grip.offsetX(),44+grip.offsetY(),36,22,yaw,grip.degrees());
                hand.render(g,(float)x-44,(float)y-44,88,88);
            }
        }
        g.pose().popMatrix();
        if(procedure!=null)procedure.extractRenderState(g);
        else {
            // JEI attaches its container foreground to this vanilla pass in 26.4.
            if (jei) extractCarriedItem(g);
            MedicalPanelRenderer.extractTooltip(g,view.monitor(),g.mouseX(),g.mouseY());
        }
    }

    private String tr(String key){return Component.translatable(key).getString();}
    private void button(GuiGraphicsExtractor g,MinecraftBodyLayout.Box rect,int icon,String key,double x,double y) {
        boolean active=procedure==null&&rect.contains(x,y);
        if(active)FieldArt.label(g,rect.x(),rect.y(),rect.width(),rect.height());
        else FieldArt.panel(g,rect.x(),rect.y(),rect.width(),rect.height());
        int mid=rect.y()+rect.height()/2;
        if(icon==FieldArt.SLEEP)FieldIcons.sleep(g,rect.x()+4,mid-8,17);
        else FieldArt.icon(g,icon,rect.x()+4,mid-8);
        FieldAnatomy.fit(g,font,tr(key),rect.x()+25,mid-4,rect.width()-30,active?FieldArt.OK:FieldArt.TEXT);
    }
    private void drawReadouts(GuiGraphicsExtractor g,BodySnapshot body,double x,double y) {
        var v=body.survival();
        float ratio=v.carriedMassKg()/Math.max(1,v.carryingCapacityKg());
        int color=ratio>=1.5?FieldArt.RED:ratio>1?FieldArt.AMBER:FieldArt.OK;
        FieldArt.panel(g,LOAD.x(),LOAD.y(),LOAD.width(),LOAD.height());
        FieldIcons.load(g,13,228,17);
        String load=Component.translatable("abjection.inventory.load",Math.round(v.carriedMassKg()),Math.round(v.carryingCapacityKg())).getString();
        FieldAnatomy.fit(g,font,load,35,228,100,FieldArt.TEXT);
        for(int i=0;i<20;i++)g.fill(35+5*i,242,39+5*i,246,i<Math.round(20*ratio)?color:0xFF3B4741);
        if(procedure==null&&LOAD.contains(x,y))g.setTooltipForNextFrame(font,loadTooltip(body).stream()
                .map(Component::getVisualOrderText).toList(),g.mouseX(),g.mouseY());
        if(procedure==null){
            button(g,SLEEP,FieldArt.SLEEP,"abjection.field.sleep",x,y);
            if(CoopFriendsClient.available())button(g,FRIENDS,FieldArt.FRIENDS,"abjection.field.friends",x,y);
        }
    }
    private void drawStorage(GuiGraphicsExtractor g,double x,double y) {
        FieldArt.panel(g,415,17,176,66);
        FieldIcons.crafting(g,421,18,17);
        g.text(font,tr("container.crafting"),442,23,FieldArt.TEXT,false);
        FieldArt.icon(g,FieldArt.ARROW,468,47);
        if(BOOK_BUTTON.contains(x,y)||recipeBook.isVisible())FieldArt.label(g,548,41,31,29);
        FieldArt.icon(g,FieldArt.BOOK,555,47);
        if(BOOK_BUTTON.contains(x,y))g.setTooltipForNextFrame(Component.translatable("gui.recipebook.tooltip"),g.mouseX(),g.mouseY());
        if(open){
            FieldArt.panel(g,415,90,176,92);
            FieldIcons.pack(g,422,96,17);
            g.text(font,tr("abjection.backpack.title"),445,101,FieldArt.TEXT,false);
            int count=0;
            for(int i=9;i<36;i++)if(menu.getSlot(i).hasItem())count++;
            String total=count+"/27";
            g.text(font,total,583-font.width(total),101,FieldArt.MUTED,false);
        }
        var group=new InventoryScene.Group(InventoryScene.Surface.CARGO);
        for(int id=0;id<(open?36:5);id++) {
            if(id>=5&&id<9)continue;
            int size=id==0?24:id<5?20:18;
            int u=cx(id),v=cy(id);
            FieldArt.tile(g,u-size/2,v-size/2,size,id==hover?1:id==0?2:0);
            if(id!=source)group.item(preview(id),u-415,v-17,size-4,22,id==hover?42:27,0);
        }
        recipeBook.extractGhostRecipe(g,0,0,false);
        group.render(g,415,17,176,166);
        g.nextStratum();
        for(int id=0;id<(open?36:5);id++) {
            if(id>=5&&id<9||id==source)continue;
            var item=preview(id);
            if(!item.isEmpty())g.itemDecorations(font,item,cx(id)-8,cy(id)-8);
        }
    }
    private void drawBook(GuiGraphicsExtractor g,double x,double y) {
        int mx=g.mouseX(),my=g.mouseY();
        var pointer=(GuiPointerAccessor)(Object)g;
        pointer.abjection$mouseX((int)x);pointer.abjection$mouseY((int)y);
        try{recipeBook.extractRenderState(g);}
        finally{pointer.abjection$mouseX(mx);pointer.abjection$mouseY(my);}
    }
    private void click(int index,int button,ContainerInput type) {
        clickCanvasSlot(index<0?null:menu.getSlot(index),index,button,type);
    }
    private ItemStack floatingStack() {
        return source >= 0 ? held : menu.getCarried();
    }

    private void cancelCraft() {
        craftTargets.clear();
        craftButton = -1;
        craftStack = ItemStack.EMPTY;
    }

    private void beginCraft(int index, int button) {
        craftButton = button;
        craftStack = floatingStack().copy();
        addCraftTarget(index);
    }

    private boolean acceptsCraft(int index) {
        if (index < 1 || index > 4) return false;
        var target = menu.getSlot(index);
        return target.isActive() && target.mayPlace(craftStack) && menu.canDragTo(target)
                && target.getItem().getCount() < target.getMaxStackSize(craftStack)
                && AbstractContainerMenu.canItemQuickReplace(target, craftStack, true);
    }

    private void addCraftTarget(int index) {
        if (craftTargets.size() < craftStack.getCount() && acceptsCraft(index)) craftTargets.add(index);
    }

    private ItemStack preview(int index) {
        var target = menu.getSlot(index);
        if (!craftTargets.contains(index)) return target.getItem();
        int amount = craftButton == 1 ? 1 : craftStack.getCount() / craftTargets.size();
        return craftStack.copyWithCount(Math.min(target.getMaxStackSize(craftStack), target.getItem().getCount() + amount));
    }

    private void finishCraft(double x, double y) {
        int button = craftButton;
        int target = slot(x,y,open,true);
        if (craftTargets.size() < 2) {
            cancelCraft();
            if (source >= 0) dropAt(x,y,button);
            else if (target >= 0) click(target,button,ContainerInput.PICKUP);
            return;
        }

        // Commit only on release, using the vanilla server-validated quick craft protocol.
        if (!craftTargets.stream().allMatch(this::acceptsCraft)) { cancelCraft(); return; }
        if (source >= 0) {
            if (!menu.getSlot(source).mayPickup(minecraft.player)) { release(); return; }
            click(source,0,ContainerInput.PICKUP);
        }
        if (ItemStack.matches(craftStack, menu.getCarried())) {
            click(-999, AbstractContainerMenu.getQuickcraftMask(0,button), ContainerInput.QUICK_CRAFT);
            for (int id : craftTargets)
                click(id, AbstractContainerMenu.getQuickcraftMask(1,button), ContainerInput.QUICK_CRAFT);
            click(-999, AbstractContainerMenu.getQuickcraftMask(2,button), ContainerInput.QUICK_CRAFT);
        }
        release();
    }

    private void dropAt(double x,double y,int button) {
        if((front()||back())&&source>=36&&source<=44) {
            int mount=caseAt(x,y,back(),true);
            if(draggingCase()&&mount!=0) {
                if(available(mount))ClientPlayNetworking.send(new BriefcaseAction(mount,source));
                release();return;
            }
            if(held.is(SurvivalItems.BACKPACK)&&mount==BACK&&available(BACK)) {
                ClientPlayNetworking.send(new BackpackActionPayload(source));release();return;
            }
        }
        // A drag onto the closed pack reveals its slots. Keep the item attached until a slot is chosen.
        if(button==0&&onPack(x,y)&&!open){
            togglePack(0);
            latched=true;
            return;
        }
        int target=slot(x,y,open,true);
        var part=pointed(x,y);
        if(part!=null) {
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

    private MouseButtonEvent local(MouseButtonEvent e) {
        return new MouseButtonEvent(view.x(e.x()),view.y(e.y()),e.buttonInfo());
    }
    private void togglePack(int button) {
        if(button==1)ClientPlayNetworking.send(new BackpackActionPayload(-1));
        else {
            if(recipeBook.isVisible())recipeBook.toggleVisibility();
            open=!open;
        }
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean twice) {
        if(procedure!=null)return procedure.mouseClicked(e,twice);
        validateGrip();
        if(ClientMedicalState.snapshot().mode()==BodySnapshot.Mode.UNCONSCIOUS)return true;
        double x=view.x(e.x()),y=view.y(e.y());
        if(recipeBook.isVisible()&&source<0&&menu.getCarried().isEmpty()){
            if(recipeBook.mouseClicked(local(e),twice))return true;
            recipeBook.setFocused(false);
        }
        if (jei && e.x() >= inventoryWidth()) return false;
        if(e.button()!=1&&e.button()!=3)return true;
        int button=e.button()==3?1:0;
        int index=slot(x,y,open,true);
        var part=pointed(x,y);
        if(TURN.contains(x,y)){
            targetTurn=front()?180:0;
            return true;
        }
        if (craftButton >= 0) return true;
        if (index >= 1 && index <= 4 && !floatingStack().isEmpty()) {
            beginCraft(index, button);
            return true;
        }
        if(source>=0){dropAt(x,y,button);return true;}
        if(!menu.getCarried().isEmpty()){
            if(button==0&&onPack(x,y)&&!open){togglePack(0);return true;}
            if(part!=null)index=armor(part,y);
            if(index>=0||x<0||x>=WIDTH||y<0||y>=HEIGHT)click(index<0?-999:index,button,ContainerInput.PICKUP);
            return true;
        }
        if(BOOK_BUTTON.contains(x,y)){open=false;recipeBook.toggleVisibility();return true;}
        if(SLEEP.contains(x,y)){
            if(ClientMedicalState.snapshot().canSleep()){ClientMedicalState.startSleep();onClose();}
            else ThoughtTyper.enqueue(Component.translatable("abjection.sleep.too_awake").getString());
            return true;
        }
        if(FRIENDS.contains(x,y)&&CoopFriendsClient.available()){CoopFriendsClient.open(this);return true;}
        int mount=onCase(x,y);
        if(mount!=0) {
            ClientPlayNetworking.send(new BriefcaseAction(mount,button==0?BriefcaseAction.OPEN:BriefcaseAction.DETACH));
            return true;
        }
        if(onPack(x,y)&&(button==1||PACK_LABEL.contains(x,y))){togglePack(button);return true;}
        if(button==0&&Math.abs(x-CENTER)<56&&y>=10&&y<211) {
            rotating=true;turned=false;pressX=x;pressY=y;rotationStart=turn;pressedPart=part;
            return true;
        }
        if(part!=null) {
            usePart(part,y,button,e.hasShiftDown());
            return true;
        }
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

    private void usePart(BodyPart part,double y,int button,boolean shift) {
        var injury=ClientMedicalState.snapshot().part(part);
        if(button==1&&shift&&injury.tourniquet())ClientMedicalState.removeTourniquet(part);
        else if(button==1&&shift&&injury.splinted())ClientMedicalState.removeSplint(part);
        else if(button==1)click(armor(part,y),0,ContainerInput.PICKUP);
        else if(injury.dislocated())beginProcedure(new DislocationProcedureScreen(this,part));
        grip.grab(CENTER,y,CENTER,y);
    }
    @Override public boolean mouseReleased(MouseButtonEvent e) {
        if(procedure!=null)return procedure.mouseReleased(e);
        validateGrip();
        double x=view.x(e.x()),y=view.y(e.y());
        if(rotating&&e.button()==1) {
            rotating=false;
            if(!turned&&Math.hypot(x-pressX,y-pressY)<3){
                if(onPack(pressX,pressY)&&onPack(x,y))togglePack(0);
                else if(pressedPart!=null)usePart(pressedPart,y,0,false);
            } else {
                turn=dragTurn(rotationStart,x-pressX);
                float a=Math.abs(turn);
                targetTurn=a<32?0:a>148?Math.copySign(180,turn):turn;
            }
            pressedPart=null;
            return true;
        }
        if (craftButton >= 0) {
            if (e.button() == (craftButton == 0 ? 1 : 3)) {
                addCraftTarget(slot(x,y,open,true));
                finishCraft(x,y);
            }
            return true;
        }
        if(source>=0&&!latched&&e.button()==1) {
            if(Math.hypot(x-pressX,y-pressY)<3)latched=true;
            else dropAt(x,y,0);
        } else if(recipeBook.isVisible())recipeBook.mouseReleased(local(e));
        return true;
    }
    @Override public void mouseMoved(double x,double y) {
        if(procedure!=null)procedure.mouseMoved(x,y);
    }
    @Override public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){
        if(procedure!=null)return procedure.mouseDragged(e,dx,dy);
        if(rotating&&e.button()==1){
            double distance=view.x(e.x())-pressX;
            turned|=Math.abs(distance)>=3;
            if(turned)turn=targetTurn=dragTurn(rotationStart,distance);
            return true;
        }
        validateGrip();
        int index = slot(view.x(e.x()), view.y(e.y()), open, true);
        if (craftButton >= 0) {
            if (e.button() == (craftButton == 0 ? 1 : 3)) addCraftTarget(index);
            return true;
        }
        if (source >= 0 && !latched && e.button() == 1 && index >= 1 && index <= 4) {
            beginCraft(index, 0);
            return true;
        }
        if(source<0&&recipeBook.isVisible())return recipeBook.mouseDragged(local(e),dx/view.scale(),dy/view.scale());
        return source>=0;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(procedure!=null){procedure.mouseScrolled(x,y,dx,dy);return true;}
        if (jei && x >= inventoryWidth()) return false;
        if(source>=0||!menu.getCarried().isEmpty()){itemYaw+=dy*18;return true;}
        if(recipeBook.isVisible()&&BOOK.contains(view.x(x),view.y(y)))
            return recipeBook.mouseScrolled(view.x(x),view.y(y),dx,dy);
        if(dy==0||rotating)return false;
        targetTurn=dy<0?Math.copySign(180,turn):0;
        return true;
    }
    @Override public boolean charTyped(CharacterEvent e){
        return procedure!=null?procedure.charTyped(e):super.charTyped(e);
    }
    @Override public boolean isInputCaptured(){
        return super.isInputCaptured()||procedure==null&&recipeBook.isVisible()&&recipeBook.capturesInput();
    }
    @Override public boolean keyReleased(KeyEvent e){
        if(procedure!=null)return procedure.keyReleased(e);
        if(recipeBook.isVisible()&&recipeBook.keyReleased(e))return true;
        return super.keyReleased(e);
    }
    @Override public boolean keyPressed(KeyEvent e){
        if(procedure!=null) {
            if(e.key()==InputConstants.KEY_ESCAPE)procedure.onClose();
            else procedure.keyPressed(e);
            return true;
        }
        if (craftButton >= 0 && e.isEscape()) { release(); return true; }
        if(e.key()==InputConstants.KEY_ESCAPE&&source>=0){release();return true;}
        if(recipeBook.isVisible()){
            if(e.isEscape()&&recipeBook.closeOverlay())return true;
            if(minecraft.options.keyChat.matches(e)&&recipeBook.focusSearchBox())return true;
            if(recipeBook.keyPressed(e)||recipeBook.capturesInput())return true;
        }
        if(minecraft.options.keyInventory.matches(e)||e.key()==InputConstants.KEY_ESCAPE){onClose();return true;}
        if(hover>=0&&source<0&&menu.getCarried().isEmpty()&&!e.repeat()&&menu.getSlot(hover).isActive()){
            if(minecraft.options.keyDrop.matches(e))click(hover,e.hasControlDown()?1:0,ContainerInput.THROW);
            if(minecraft.options.keySwapOffhand.matches(e))click(hover,40,ContainerInput.SWAP);
            for(int i=0;i<9;i++)if(minecraft.options.keyHotbarSlots[i].matches(e))click(hover,i,ContainerInput.SWAP);
        }
        return true;
    }
    @Override public void removed(){
        endProcedure(procedure);
        release();
        super.removed();
    }
}
