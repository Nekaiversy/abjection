package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.ItemContainerContents;
import io.github.safedecimal.decayingaftermath.medical.*;

public final class BackpackClientGameTest implements FabricClientGameTest {
    private static void drag(FieldInventoryScreen screen,int x,int y,int tx,int ty,int button) {
        var v=FieldLayout.fit(screen.width,screen.height);
        var info=new MouseButtonInfo(button,0);
        screen.mouseClicked(new MouseButtonEvent(v.sx(x),v.sy(y),info),false);
        screen.mouseReleased(new MouseButtonEvent(v.sx(tx),v.sy(ty),info));
    }
    private static void move(ClientGameTestContext context,double x,double y) {
        context.runOnClient(c -> {
            var scene=(MedicalProcedureScreen)c.gui.screen();
            scene.mouseMoved(scene.screenX(x),scene.screenY(y));
        });
    }
    private static void press(ClientGameTestContext context,double x,double y,int button) {
        context.runOnClient(c -> {
            var scene=(MedicalProcedureScreen)c.gui.screen();
            if(!scene.mouseClicked(new MouseButtonEvent(scene.screenX(x),scene.screenY(y),new MouseButtonInfo(button,0)),false))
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
                p.inventoryMenu.getSlot(9).set(new ItemStack(Items.DIRT, 8));
                p.inventoryMenu.getSlot(36).set(new ItemStack(Items.IRON_HELMET));
                p.inventoryMenu.getSlot(37).set(new ItemStack(Items.IRON_SWORD));
                p.inventoryMenu.getSlot(38).set(new ItemStack(MedicalItems.BANDAGE));
                p.inventoryMenu.getSlot(39).set(new ItemStack(Items.APPLE,3));
                p.inventoryMenu.getSlot(41).set(new ItemStack(MedicalItems.ANTISEPTIC));
                p.inventoryMenu.getSlot(35).set(new ItemStack(Items.EMERALD,5));
                p.inventoryMenu.broadcastChanges();
            });
            context.waitFor(c -> BackpackClient.equipped() && c.player.inventoryMenu.getSlot(9).hasItem());
            context.waitTicks(105);
            context.getInput().pressKey(o -> o.keyInventory);
            context.waitTicks(15);
            context.takeScreenshot("pack");
            var screen=context.computeOnClient(c -> (FieldInventoryScreen)c.gui.screen());
            var cursor=context.computeOnClient(c -> {
                var v=FieldLayout.fit(screen.width,screen.height);
                return new double[]{v.sx(224)*c.getWindow().getScreenWidth()/(double)screen.width,
                        v.sy(34)*c.getWindow().getScreenHeight()/(double)screen.height};
            });
            context.getInput().setCursorPos(cursor[0],cursor[1]);
            context.waitTicks(12);
            context.takeScreenshot("anatomy");
            context.getInput().setCursorPos(2,2);
            context.runOnClient(c -> screen.mouseScrolled(0,0,0,-1));
            context.waitTicks(14);
            context.takeScreenshot("worn");
            context.runOnClient(c -> screen.mouseScrolled(0,0,0,1));
            context.waitTicks(12);
            context.runOnClient(c -> drag(screen,318,59,318,59,1));
            context.waitTicks(4);
            context.takeScreenshot("backpack-open");
            context.runOnClient(c -> drag(screen,112,218,224,35,1));
            context.waitTicks(4);
            context.runOnClient(c -> drag(screen,289,116,224,218,1));
            context.waitTicks(5);
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                if(!p.inventoryMenu.getSlot(5).hasItem()||p.inventoryMenu.getSlot(40).getItem().getCount()!=8)
                    throw new AssertionError("Armor or storage transfer failed");
            });
            context.runOnClient(c -> drag(screen,168,218,214,130,1));
            context.waitForScreen(MedicalProcedureScreen.class);
            context.waitTicks(5);
            move(context,128,31);context.waitTicks(26);
            press(context,128,31,1);
            for(int i=1;i<=48;i++) {
                double a=i*Math.PI/18;
                move(context,128+95*Math.sin(a),128-95*Math.cos(a));
                context.waitTicks(2);
            }
            context.takeScreenshot("bandage");
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                if(io.github.safedecimal.decayingaftermath.network.MedicalNetwork.remainingFill(p.inventoryMenu.getSlot(38).getItem())>=1)
                    throw new AssertionError("No bandage spent");
            });
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitForScreen(FieldInventoryScreen.class);
            context.runOnClient(c -> drag(screen,252,218,214,130,1));
            context.waitForScreen(MedicalProcedureScreen.class);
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
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitForScreen(FieldInventoryScreen.class);
            context.runOnClient(c -> drag(screen,140,218,254,86,1));
            context.waitForScreen(MedicalProcedureScreen.class);
            context.waitTicks(5);
            move(context,96,128);context.waitTicks(30);
            context.runOnClient(c -> c.gui.screen().mouseScrolled(0,0,0,9));
            press(context,96,128,1);
            for(int i=0;i<6;i++) {
                move(context,96,i%2==0?151:107);context.waitTicks(7);
            }
            context.runOnClient(c -> {
                if(!(((MedicalProcedureScreen)c.gui.screen()).amputationProgress()>0))
                    throw new AssertionError("No progress from aligned saw strokes");
            });
            context.takeScreenshot("blade");
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitForScreen(FieldInventoryScreen.class);
            context.runOnClient(c -> drag(screen,318,59,318,59,3));
            context.waitFor(c -> !BackpackClient.equipped() && c.player.inventoryMenu.getSlot(36).getItem().is(SurvivalItems.BACKPACK));
            context.runOnClient(c -> c.gui.screen().onClose());
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                var inv=p.inventoryMenu;
                var pack=inv.getSlot(36).getItem();
                var cargo=pack.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
                if(cargo.size()!=27||inv.getSlot(35).hasItem()||inv.getSlot(9).mayPlace(new ItemStack(Items.APPLE)))
                    throw new AssertionError("Storage did not lock or cargo lost");
                for(int i=0;i<9;i++)if(p.getInventory().getItem(i).isEmpty())p.getInventory().setItem(i,new ItemStack(Items.STICK));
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
            context.runOnClient(c -> drag((FieldInventoryScreen)c.gui.screen(),112,218,224,74,1));
            context.waitFor(c -> BackpackClient.equipped() && c.player.inventoryMenu.getSlot(35).getItem().getCount()==5);
            context.runOnClient(c -> c.gui.screen().onClose());
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                p.level().getGameRules().set(GameRules.KEEP_INVENTORY,true,s);
                io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
                var drops=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(6),
                        e -> e.getItem().is(SurvivalItems.BACKPACK));
                if(drops.size()!=1||p.inventoryMenu.getSlot(35).hasItem()
                        ||drops.getFirst().getItem().getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).size()!=27)
                    throw new AssertionError("Expected exactly one filled pack on death");
                ServerBackpackSystem.join(p);
                if(ServerBackpackSystem.hasBackpack(p))throw new AssertionError("Second starter");
            });
            context.waitTicks(5);
            world.getServer().runOnServer(s -> {
                var p=s.getPlayerList().getPlayers().getFirst();
                ServerBackpackSystem.join(p);
                if(!p.isSpectator())throw new AssertionError("Aftermath did not respawn");
                if(ServerBackpackSystem.hasBackpack(p))throw new AssertionError("Starter after respawn");
            });
        }
    }
}
