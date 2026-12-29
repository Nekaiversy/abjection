package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import io.github.safedecimal.decayingaftermath.server.ServerBodyOwner;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import io.github.safedecimal.decayingaftermath.medical.*;

public final class BackpackClientGameTest implements FabricClientGameTest {
    private interface Factory {
        AbstractContainerMenu create(int id, Inventory inventory, Container contents);
    }
    private enum Storage {
        CHEST("chest-3","container.chest",27,ChestMenu::threeRows),
        DOUBLE("chest-6","container.chestDouble",54,ChestMenu::sixRows),
        HOPPER("hopper","container.hopper",5,HopperMenu::new),
        DISPENSER("dispenser","container.dispenser",9,DispenserMenu::new),
        SHULKER("shulker","container.shulkerBox",27,ShulkerBoxMenu::new);

        final String scene, title;
        final int size;
        final Factory factory;
        Storage(String scene,String title,int size,Factory factory) {
            this.scene=scene; this.title=title; this.size=size; this.factory=factory;
        }
    }
    private static void storage(net.minecraft.server.level.ServerPlayer player, Storage type) {
        var chest=new net.minecraft.world.SimpleContainer(type.size);
        chest.setItem(0,new ItemStack(Items.EMERALD,7));
        chest.setItem(type.size-1,new ItemStack(Items.BREAD,3));
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,viewer)->
                type.factory.create(id,inventory,chest),net.minecraft.network.chat.Component.translatable(type.title)));
    }
    private static void checkStorage(ClientGameTestContext context,Storage type,boolean locked) {
        context.waitFor(c->c.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>
                && c.player.containerMenu.slots.size()==type.size+36
                && c.player.containerMenu.getSlot(0).getItem().is(Items.EMERALD));
        context.getInput().setCursorPos(2,2);
        context.waitTicks(4);
        context.runOnClient(c->{
            var menu=c.player.containerMenu;
            var grid=StorageBackpack.lockedGrid(menu,c.player.getInventory());
            if((grid!=null)!=locked || locked && grid!=menu.getSlot(type.size)
                    || !menu.getSlot(type.size-1).getItem().is(Items.BREAD))
                throw new AssertionError("Wrong grid for "+type);
            for(int i=0;i<menu.slots.size();i++) {
                boolean blocked=locked && i>=type.size && i<type.size+27;
                if(menu.getSlot(i).isActive()==blocked)
                    throw new AssertionError(type+" unexpected slot activity at "+i);
            }
        });
        context.takeScreenshot(type.scene+(locked?"-locked":"-worn"));
        if (locked) {
            // A full hotbar must leave the stack in storage. Picking it up by
            // hand must still work, without dropping it through the hidden grid.
            context.runOnClient(c->c.gameMode.handleContainerInput(c.player.containerMenu.containerId,0,0,
                    ContainerInput.QUICK_MOVE,c.player));
            context.waitTicks(4);
            context.runOnClient(c->{
                var menu=c.player.containerMenu;
                if (menu.getSlot(0).getItem().getCount()!=7) throw new AssertionError("Quick move into hidden "+type+" grid");
                c.gameMode.handleContainerInput(menu.containerId,0,0,ContainerInput.PICKUP,c.player);
            });
            context.waitFor(c->c.player.containerMenu.getCarried().getCount()==7);
            context.runOnClient(c->c.gameMode.handleContainerInput(c.player.containerMenu.containerId,0,0,
                    ContainerInput.PICKUP,c.player));
            context.waitFor(c->c.player.containerMenu.getCarried().isEmpty()
                    && c.player.containerMenu.getSlot(0).getItem().getCount()==7);
        }
        context.runOnClient(c->c.gui.screen().onClose());
        context.waitFor(c->c.gui.screen()==null && c.player.containerMenu==c.player.inventoryMenu);
    }
    private static void drag(FieldInventoryScreen screen,int x,int y,int tx,int ty,int button) {
        var v=FieldLayout.fit(screen.width,screen.height);
        var info=new MouseButtonInfo(button,0);
        screen.mouseClicked(new MouseButtonEvent(v.sx(x),v.sy(y),info),false);
        screen.mouseReleased(new MouseButtonEvent(v.sx(tx),v.sy(ty),info));
    }
    private static void pointAt(ClientGameTestContext context,FieldInventoryScreen screen,int x,int y) {
        var cursor=context.computeOnClient(c -> {
            var v=FieldLayout.fit(screen.width,screen.height);
            return new double[]{v.sx(x)*c.getWindow().getScreenWidth()/(double)screen.width,
                    v.sy(y)*c.getWindow().getScreenHeight()/(double)screen.height};
        });
        context.getInput().setCursorPos(cursor[0],cursor[1]);
    }

    private static void move(ClientGameTestContext context,double x,double y) {
        context.runOnClient(c -> {
            var scene=(MedicalProcedureScreen)((FieldInventoryScreen)c.gui.screen()).procedure();
            c.gui.screen().mouseMoved(scene.screenX(x),scene.screenY(y));
        });
    }
    private static void press(ClientGameTestContext context,double x,double y,int button) {
        context.runOnClient(c -> {
            var scene=(MedicalProcedureScreen)((FieldInventoryScreen)c.gui.screen()).procedure();
            if(!c.gui.screen().mouseClicked(new MouseButtonEvent(scene.screenX(x),scene.screenY(y),new MouseButtonInfo(button,0)),false))
                throw new AssertionError("Missed tool");
        });
    }
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null);
            world.getServer().runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                p.setGameMode(GameType.SURVIVAL);
                if (!ServerBackpackSystem.hasBackpack(p)) throw new AssertionError("No starter");
                String nick=p.getGameProfile().name();
                var denied=p.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS);
                for(String cmd:java.util.List.of("suicide "+nick,"heal "+nick,"abjection "+nick+" status",
                        "abjection status "+nick,"abjection set energy 45 "+nick)) {
                    try {
                        s.getCommands().parseBox().parse(cmd,net.minecraft.commands.ParseContext.of(denied)).unpack();
                        throw new AssertionError("Non-OP target command allowed: "+cmd);
                    } catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) {}
                }
                var admin=s.createCommandSourceStack().withSuppressedOutput();
                s.getCommands().performPrefixedCommand(admin,"abjection set energy 45 "+nick);
                if(Math.abs(ServerMedicalSystem.get(p).snapshot().energy()-.45f)>.001f)
                    throw new AssertionError("Target after command failed");
                s.getCommands().performPrefixedCommand(admin,"abjection "+nick+" set energy 65");
                if(Math.abs(ServerMedicalSystem.get(p).snapshot().energy()-.65f)>.001f)
                    throw new AssertionError("Target before command failed");
                s.getCommands().performPrefixedCommand(admin,"heal "+nick);
                if(ServerMedicalSystem.get(p).snapshot().energy()!=1) throw new AssertionError("Target heal failed");
                System.out.println("OP_TARGET_COMMANDS_PASS");
                p.inventoryMenu.getSlot(9).set(new ItemStack(Items.DIRT, 8));
                p.inventoryMenu.getSlot(36).set(new ItemStack(Items.IRON_HELMET));
                p.inventoryMenu.getSlot(37).set(new ItemStack(Items.IRON_SWORD));
                p.inventoryMenu.getSlot(38).set(new ItemStack(MedicalItems.PRESSURE_DRESSING));
                p.inventoryMenu.getSlot(42).set(new ItemStack(MedicalItems.BANDAGE));
                p.inventoryMenu.getSlot(43).set(new ItemStack(Items.COOKED_BEEF,4));
                p.inventoryMenu.getSlot(44).set(new ItemStack(Items.IRON_PICKAXE));
                p.inventoryMenu.getSlot(14).set(new ItemStack(Items.OAK_LOG,3));
                p.inventoryMenu.getSlot(19).set(new ItemStack(Items.DIAMOND));
                p.inventoryMenu.getSlot(20).set(new ItemStack(Items.GOLD_INGOT,6));
                p.inventoryMenu.getSlot(13).set(new ItemStack(Items.BREAD));
                p.inventoryMenu.getSlot(39).set(new ItemStack(Items.APPLE,3));
                p.inventoryMenu.getSlot(41).set(new ItemStack(MedicalItems.ANTISEPTIC));
                p.inventoryMenu.getSlot(35).set(new ItemStack(Items.EMERALD,5));
                p.inventoryMenu.broadcastChanges();
            });
            context.waitFor(c -> BackpackClient.equipped() && c.player.inventoryMenu.getSlot(9).hasItem());
            context.waitTicks(105);
            context.takeScreenshot("hud");
            context.getInput().pressKey(o -> o.keyInventory);
            context.waitTicks(15);
            context.getInput().setCursorPos(2,2);
            context.waitTicks(8);
            context.takeScreenshot("pack");
            context.runOnClient(c -> {
                var dispatch=c.getEntityRenderDispatcher();
                var renderer=dispatch.getRenderer(c.player);
                var avatar=(net.minecraft.client.renderer.entity.state.AvatarRenderState)renderer.createRenderState(c.player,1);
                var model=dispatch.getRenderer(avatar).getModel();
                avatar.isSpectator=avatar.isInvisible=true;
                model.setupAnim(avatar);
                if(!model.body.visible || !model.rightArm.visible || !model.leftArm.visible
                        || !model.rightLeg.visible || !model.leftLeg.visible)
                    throw new AssertionError("Spectator is missing its body");
                avatar.isCrouching=avatar.isFallFlying=avatar.isPassenger=avatar.isUsingItem=true;
                avatar.swingAnimation=avatar.walkAnimationSpeed=avatar.swimAmount=.8f;
                avatar.xRot=avatar.yRot=55;
                FieldAvatar.idle(avatar,0);
                model.setupAnim(avatar);
                if(avatar.isCrouching || avatar.isFallFlying || avatar.isPassenger || avatar.isUsingItem ||
                        avatar.swingAnimation!=0 || avatar.walkAnimationSpeed!=0 || avatar.swimAmount!=0 ||
                        model.head.xRot!=0 || model.head.yRot!=0 || model.body.xRot!=0)
                    throw new AssertionError("World pose carried into inspection");
                var worldState=renderer.createRenderState(c.player,1);
                if(Boolean.TRUE.equals(worldState.getData(FieldAvatar.PREVIEW)))
                    throw new AssertionError("Inventory pose leaked into world rendering");
                System.out.println("ABJECTION_AVATAR_PASS spectator, idle, separate world state");
            });
            var screen=context.computeOnClient(c -> (FieldInventoryScreen)c.gui.screen());
            int actualScale=context.computeOnClient(c -> Math.round(c.getWindow().getScreenWidth()/(float)screen.width));
            System.out.println("FIELD_INVENTORY_START scale="+actualScale+" gui="+screen.width+"x"+screen.height);
            pointAt(context,screen,275,34);
            context.waitTicks(12);
            context.takeScreenshot("anatomy");
            pointAt(context,screen,278,85);
            context.waitTicks(10);
            context.takeScreenshot("organ-volume");
            pointAt(context,screen,240,92);
            context.waitTicks(10);
            context.takeScreenshot("muscle-volume");
            context.getInput().setCursorPos(2,2);
            context.runOnClient(c -> {
                drag(screen,563,55,563,55,1);
                var book=screen.recipeBook;
                if(!book.isVisible()||book.getX()!=FieldLayout.BOOK_X||book.getY()!=FieldLayout.BOOK_Y)
                    throw new AssertionError("Book outside craft area");
            });
            context.waitTicks(7);
            context.takeScreenshot("recipes");
            context.runOnClient(c -> drag(screen,505,110,505,110,1));
            context.getInput().pressKey(o -> o.keyInventory);
            context.waitTicks(2);
            context.runOnClient(c -> {
                if(c.gui.screen()!=screen||!screen.recipeBook.capturesInput())
                    throw new AssertionError("Inventory shortcut interrupted recipe search");
                drag(screen,563,55,563,55,1);
                var v=screen.layout();
                var info=new MouseButtonInfo(1,0);
                screen.mouseClicked(new MouseButtonEvent(v.sx(275),v.sy(90),info),false);
                var end=new MouseButtonEvent(v.sx(383),v.sy(90),info);
                screen.mouseDragged(end,108*v.scale(),0);
                screen.mouseReleased(end);
            });
            context.waitTicks(14);
            context.takeScreenshot("worn");
            context.runOnClient(c -> {
                drag(screen,249,262,275,90,1);
                drag(screen,449,129,449,129,1);
            });
            context.waitTicks(5);
            world.getServer().runOnServer(s -> {
                var menu=s.getPlayerList().getPlayers().getFirst().inventoryMenu;
                if(menu.getSlot(39).hasItem()||!menu.getSlot(10).getItem().is(Items.APPLE)||menu.getSlot(10).getItem().getCount()!=3)
                    throw new AssertionError("Opening the backpack lost the held stack");
            });
            context.runOnClient(c -> {
                drag(screen,449,129,249,262,1);
                drag(screen,275,90,275,90,1);
                drag(screen,275,90,275,90,1);
            });
            context.waitTicks(5);
            context.takeScreenshot("backpack-open");
            context.runOnClient(c -> drag(screen,431,129,275,262,1));
            context.waitTicks(5);
            context.runOnClient(c -> screen.mouseScrolled(0,0,0,1));
            context.waitTicks(14);
            context.runOnClient(c -> drag(screen,171,262,275,35,1));
            context.waitTicks(5);
            context.runOnClient(c -> {
                drag(screen,249,262,249,262,1);
                screen.mouseScrolled(0,0,0,2);
            });
            var inspection=context.computeOnClient(c -> new double[]{
                    screen.layout().sx(499)*c.getWindow().getScreenWidth()/(double)screen.width,
                    screen.layout().sy(218)*c.getWindow().getScreenHeight()/(double)screen.height});
            context.getInput().setCursorPos(inspection[0],inspection[1]);
            context.waitTicks(8);
            context.takeScreenshot("relief");
            context.runOnClient(c -> {
                drag(screen,249,262,249,262,1);
                if(!InventoryItemState.hasRelief(new ItemStack(Items.APPLE))||InventoryItemState.hasRelief(new ItemStack(Items.DIRT)))
                    throw new AssertionError("Invalid inventory item geometry");
            });
            context.getInput().setCursorPos(2,2);
            context.waitTicks(5);
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                if(!p.inventoryMenu.getSlot(5).hasItem()||p.inventoryMenu.getSlot(40).getItem().getCount()!=8)
                    throw new AssertionError("Armor or storage transfer failed");
            });
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                var body=io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem.get(p);
                body.damage(BodyPart.RIGHT_LEG,2,DamageKind.CUT);
                io.github.safedecimal.decayingaftermath.network.MedicalNetwork.sync(p,body.snapshot());
            });
            context.waitTicks(6);
            context.takeScreenshot("wound");
            context.runOnClient(c -> drag(screen,223,262,262,160,1));
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure() instanceof MedicalProcedureScreen);
            context.waitTicks(5);
            move(context,128,31);context.waitTicks(26);
            press(context,128,31,1);
            context.runOnClient(c -> screen.mouseScrolled(0,0,0,20));
            context.waitTicks(4);
            context.runOnClient(c -> {
                if(((MedicalProcedureScreen)screen.procedure()).wrapAngle()!=0)
                    throw new AssertionError("Wheel wound the dressing");
            });
            for(int i=1;i<=48;i++) {
                double a=i*Math.PI/18;
                move(context,128+95*Math.sin(a),128-95*Math.cos(a));
                context.waitTicks(2);
            }
            context.runOnClient(c -> {
                if(((MedicalProcedureScreen)screen.procedure()).wrapAngle()<360)
                    throw new AssertionError("Dressing did not follow the orbit");
            });
            context.takeScreenshot("bandage");
            context.runOnClient(c -> {
                var wound=(MedicalProcedureScreen)screen.procedure();
                double angle=wound.wrapAngle();
                double a=48*Math.PI/18;
                screen.mouseReleased(new MouseButtonEvent(wound.screenX(128+95*Math.sin(a)),
                        wound.screenY(128-95*Math.cos(a)),new MouseButtonInfo(1,0)));
                for(int i=49;i<=66;i++) {
                    double next=i*Math.PI/18;
                    screen.mouseMoved(wound.screenX(128+95*Math.sin(next)),wound.screenY(128-95*Math.cos(next)));
                }
                if(wound.wrapAngle()!=angle)throw new AssertionError("Released dressing followed the cursor");
            });
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                if(io.github.safedecimal.decayingaftermath.network.MedicalNetwork.remainingFill(p.inventoryMenu.getSlot(38).getItem())>=1)
                    throw new AssertionError("No bandage spent");
            });
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure()==null);
            context.waitFor(c -> ClientMedicalState.snapshot().part(BodyPart.RIGHT_LEG).bandaged());
            context.waitTicks(10);
            context.takeScreenshot("dressed");
            context.runOnClient(c -> drag(screen,327,262,287,160,1));
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure() instanceof MedicalProcedureScreen);
            context.waitTicks(6);
            press(context,128,31,1);
            for(int i=1;i<=10;i++) {
                double a=i*Math.PI/18;
                move(context,128+95*Math.sin(a),128-95*Math.cos(a));
                context.waitTicks(2);
            }
            context.takeScreenshot("gauze");
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure()==null);
            context.runOnClient(c -> drag(screen,301,262,262,160,1));
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure() instanceof MedicalProcedureScreen);
            context.waitTicks(5);
            move(context,63,106);context.waitTicks(35);
            press(context,63,106,1);
            context.runOnClient(c -> c.gui.screen().mouseScrolled(0,0,0,9));
            move(context,68,138);context.waitTicks(35);
            press(context,68,138,3);
            context.waitTicks(4);
            context.takeScreenshot("spray");
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                float fill=io.github.safedecimal.decayingaftermath.network.MedicalNetwork.remainingFill(p.inventoryMenu.getSlot(41).getItem());
                if(Math.abs(fill-.95f)>.001f)throw new AssertionError("Spray fill "+fill);
            });
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure()==null);
            context.runOnClient(c -> drag(screen,197,262,311,92,1));
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure() instanceof MedicalProcedureScreen);
            context.waitTicks(5);
            move(context,96,128);context.waitTicks(30);
            context.runOnClient(c -> c.gui.screen().mouseScrolled(0,0,0,9));
            press(context,96,128,1);
            for(int i=0;i<6;i++) {
                move(context,96,i%2==0?151:107);context.waitTicks(7);
            }
            context.runOnClient(c -> {
                if(!(((MedicalProcedureScreen)screen.procedure()).amputationProgress()>0))
                    throw new AssertionError("No progress from aligned saw strokes");
            });
            context.takeScreenshot("blade");
            context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            context.waitFor(c -> c.gui.screen()==screen&&screen.procedure()==null);
            context.runOnClient(c -> drag(screen,275,222,275,222,1));
            context.waitTicks(14);
            context.runOnClient(c -> drag(screen,275,90,275,90,3));
            context.waitFor(c -> !BackpackClient.equipped() && c.player.inventoryMenu.getSlot(36).getItem().is(SurvivalItems.BACKPACK));
            context.runOnClient(c -> c.gui.screen().onClose());
            world.getServer().runOnServer(s->{
                var inventory=s.getPlayerList().getPlayers().getFirst().getInventory();
                for(int i=0;i<9;i++)if(inventory.getItem(i).isEmpty())inventory.setItem(i,new ItemStack(Items.STICK));
            });
            for(var type:Storage.values()) {
                world.getServer().runOnServer(s->storage(s.getPlayerList().getPlayers().getFirst(),type));
                checkStorage(context,type,true);
            }
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                var inv=p.inventoryMenu;
                var pack=inv.getSlot(36).getItem();
                var cargo=pack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
                if(cargo.size()!=27||inv.getSlot(35).hasItem()||inv.getSlot(9).mayPlace(new ItemStack(Items.APPLE)))
                    throw new AssertionError("Storage did not lock or cargo lost");
                var overflow=new ItemStack(Items.BRICK);
                if(p.getInventory().add(overflow)||overflow.isEmpty())throw new AssertionError("Pickup into locked pack");
                s.getCommands().performPrefixedCommand(p.createCommandSourceStack(),"enableoldinventory");
            });
            context.waitFor(c -> BackpackClient.oldInventory());
            context.getInput().pressKey(o -> o.keyInventory);
            context.waitFor(c -> c.gui.screen()!=null && c.gui.screen().getClass()==MedicalInventoryScreen.class);
            context.waitTicks(3);
            context.takeScreenshot("locked");
            context.runOnClient(c -> c.gui.screen().onClose());
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                s.getCommands().performPrefixedCommand(p.createCommandSourceStack(),"disableoldinventory");
            });
            context.waitFor(c -> !BackpackClient.oldInventory());
            context.getInput().pressKey(o -> o.keyInventory);
            context.waitForScreen(FieldInventoryScreen.class);
            context.runOnClient(c -> drag((FieldInventoryScreen)c.gui.screen(),171,262,275,80,1));
            context.waitFor(c -> BackpackClient.equipped() && c.player.inventoryMenu.getSlot(35).getItem().getCount()==5);
            context.getInput().setCursorPos(2,2);
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                var base=ServerMedicalSystem.get(p).snapshot();
                var parts=base.parts();
                parts[BodyPart.RIGHT_ARM.ordinal()]=new BodySnapshot.PartSnapshot(.2f,.28f,.2f,true,false,false,false);
                ((ServerBodyOwner)(Object)p).decayingAftermath$setBody(BodyModel.restore(base.withParts(parts)));
                ServerMedicalSystem.syncNow(p);
            });
            context.waitFor(c -> CriticalInjury.part(ClientMedicalState.snapshot(),BodyPart.RIGHT_ARM));
            context.waitTicks(4);
            for(int phase=0;phase<2;phase++) {
                int color=phase==0?CriticalInjury.RED:CriticalInjury.WHITE;
                context.waitFor(c -> CriticalInjury.Flash.at(System.nanoTime()).color()==color);
                context.waitTicks(2);
                context.takeScreenshot("critical-"+phase);
            }
            context.runOnClient(c -> c.gui.screen().onClose());
            for(var type:Storage.values()) {
                world.getServer().runOnServer(s->storage(s.getPlayerList().getPlayers().getFirst(),type));
                checkStorage(context,type,false);
            }
            System.out.println("ABJECTION_STORAGE_PASS chest, double, hopper, dispenser, shulker: locked and worn, full hotbar and pickup");
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                p.level().getGameRules().set(GameRules.KEEP_INVENTORY,true,s);
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack(),"suicide "+p.getGameProfile().name());
                var drops=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(6),
                        e -> e.getItem().is(SurvivalItems.BACKPACK));
                if(!drops.isEmpty()) throw new AssertionError("Backpack dropped despite keepInventory");
                // Capture happens during respawn on the next tick. The original
                // must still own both the wearable and the five emeralds.
                if(p.isAlive() || !ServerBackpackSystem.hasBackpack(p)
                        || p.inventoryMenu.getSlot(35).getItem().getCount()!=5)
                    throw new AssertionError("Original lost the kept pack or cargo before respawn");
            });
            context.waitTicks(5);
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                ServerBackpackSystem.join(p);
                if(p.gameMode()!=GameType.ADVENTURE || !io.github.safedecimal.decayingaftermath.afterlife.AshPlain.contains(p.level()))
                    throw new AssertionError("Player did not enter the afterlife");
                if(ServerBackpackSystem.hasBackpack(p) || !p.getInventory().isEmpty())
                    throw new AssertionError("Backpack or cargo leaked into the afterlife");
            });
            System.out.println("FIELD_INVENTORY_PASS scale="+actualScale+" recipes storage orbit spray amputation respawn");
        }
    }
}
