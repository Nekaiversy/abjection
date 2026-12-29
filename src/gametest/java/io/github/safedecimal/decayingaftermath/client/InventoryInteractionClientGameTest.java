package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.client.mixin.ContainerScreenAccessor;
import io.github.safedecimal.decayingaftermath.medical.MedicalItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

public final class InventoryInteractionClientGameTest implements FabricClientGameTest {
    private static MouseButtonEvent at(FieldLayout v, int slot, int button) {
        return new MouseButtonEvent(v.sx(FieldLayout.cx(slot)), v.sy(FieldLayout.cy(slot)), new MouseButtonInfo(button,0));
    }

    private static void spread(FieldInventoryScreen screen, int button) {
        var v = screen.layout();
        var start = at(v,36,1);
        screen.mouseClicked(start,false);
        if (button == 3) {
            screen.mouseReleased(start);
            screen.mouseClicked(at(v,1,3),false);
        }
        for (int i : new int[]{1,2,2,4,3}) screen.mouseDragged(at(v,i,button),0,0);
        screen.mouseReleased(at(v,3,button));
    }

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null);
            for (int button : new int[]{1,3}) {
                world.getServer().runOnServer(s -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    p.setGameMode(GameType.SURVIVAL);
                    p.inventoryMenu.getSlot(36).set(new ItemStack(Items.OAK_PLANKS, 9));
                    p.inventoryMenu.broadcastChanges();
                });
                context.waitFor(c -> c.player.inventoryMenu.getSlot(36).getItem().getCount() == 9);
                var screen = context.computeOnClient(c -> {
                    var field = new FieldInventoryScreen(c.player);
                    c.gui.setScreen(field);
                    return field;
                });
                context.waitTicks(8);
                context.takeScreenshot("field-inventory-" + button);
                context.runOnClient(c -> spread(screen, button));
                context.waitTicks(6);
                world.getServer().runOnServer(s -> {
                    var menu = s.getPlayerList().getPlayers().getFirst().inventoryMenu;
                    int perSlot = button == 1 ? 2 : 1;
                    for (int i=1; i<=4; i++) if (menu.getSlot(i).getItem().getCount() != perSlot)
                        throw new AssertionError("Incorrect spread at " + i + " for button " + button);
                    if (menu.getCarried().getCount() != 9 - 4*perSlot || menu.getSlot(36).hasItem()
                            || !menu.getSlot(0).getItem().is(Items.CRAFTING_TABLE)) throw new AssertionError("Incorrect remainder/output");
                });
                context.runOnClient(c -> screen.onClose());
                context.waitTicks(5);
            }

            world.getServer().runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                var pos = p.blockPosition().offset(0,0,2);
                var state = MedicalItems.CHEMICAL_WORKBENCH_BLOCK.defaultBlockState();
                p.level().setBlockAndUpdate(pos,state);
                p.level().setBlockAndUpdate(pos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                p.inventoryMenu.getSlot(36).set(new ItemStack(Items.GLASS_BOTTLE));
                p.inventoryMenu.getSlot(37).set(new ItemStack(MedicalItems.CHEMICAL_WORKBENCH));
                p.inventoryMenu.broadcastChanges();
            });
            context.runOnClient(c -> {
                c.player.setYRot(0);
                c.player.setXRot(22);
            });
            context.getInput().pressKey(InputConstants.KEY_F1);
            context.waitTicks(15);
            context.takeScreenshot("workbench-model");
            context.getInput().pressKey(InputConstants.KEY_F1);
            world.getServer().runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                var pos = p.blockPosition().offset(0,0,2);
                var state = p.level().getBlockState(pos);
                p.openMenu(state.getMenuProvider(p.level(),pos));
            });
            context.waitFor(c -> c.gui.screen() instanceof ChemicalWorkbenchScreen);
            for (int step=0; step<3; step++) {
                context.waitTicks(4);
                context.takeScreenshot("chem-layout-" + step);
                context.runOnClient(c -> {
                    var screen = (ChemicalWorkbenchScreen)c.gui.screen();
                    var bounds = (ContainerScreenAccessor)(Object)screen;
                    int x = bounds.decayingAftermath$getLeft(), y = bounds.decayingAftermath$getTop();
                    int count = 0;
                    for (var child : screen.children()) if (child instanceof SlotGroup group) {
                        for (var w : group.children()) {
                            if (!w.isMouseOver(x + w.slot().x + 8, y + w.slot().y + 8))
                                throw new AssertionError("Slot outside its frame: " + w.slot().index);
                            count++;
                        }
                    }
                    if (count != 38) throw new AssertionError("Expected 38 slots, got " + count);
                    screen.mouseClicked(new MouseButtonEvent(x+14,y+32,new MouseButtonInfo(1,0)),false);
                });
            }
            context.runOnClient(c -> c.gui.screen().onClose());
            context.waitTicks(5);
            if (FabricLoader.getInstance().isModLoaded("jei")) {
                context.getInput().pressKey(o -> o.keyInventory);
                context.waitFor(c -> c.gui.screen() instanceof FieldInventoryScreen);
                var cursor = context.computeOnClient(c -> {
                    var field = (FieldInventoryScreen)c.gui.screen();
                    var point = at(field.layout(),37,1);
                    return new double[]{point.x()*c.getWindow().getScreenWidth()/field.width,
                            point.y()*c.getWindow().getScreenHeight()/field.height};
                });
                context.getInput().setCursorPos(cursor[0],cursor[1]);
                context.waitTicks(6);
                context.takeScreenshot("jei-field");
                context.getInput().pressKey(InputConstants.KEY_R);
                context.waitTicks(8);
                context.takeScreenshot("jei-recipe");
                context.runOnClient(c -> {
                    if (!c.gui.screen().getClass().getName().startsWith("mezz.jei."))
                        throw new AssertionError("JEI recipe key did not open recipes");
                });
                context.getInput().pressKey(InputConstants.KEY_ESCAPE);
                context.waitFor(c -> c.gui.screen() instanceof FieldInventoryScreen);
                context.waitTicks(4);
                var planks = context.computeOnClient(c -> {
                    var field = (FieldInventoryScreen)c.gui.screen();
                    return new double[]{(field.inventoryWidth() + 14d) * c.getWindow().getScreenWidth()/field.width,
                            81d * c.getWindow().getScreenHeight()/field.height};
                });
                context.getInput().setCursorPos(planks[0], planks[1]);
                context.waitTicks(3);
                context.takeScreenshot("jei-sidebar");
                context.getInput().pressMouse(1);
                context.waitTicks(6);
                context.takeScreenshot("jei-click");
                context.runOnClient(c -> {
                    if (!c.gui.screen().getClass().getName().startsWith("mezz.jei."))
                        throw new AssertionError("JEI sidebar click did not open a recipe");
                });
            }
            System.out.println("INVENTORY_INTERACTIONS_PASS jei=" + FabricLoader.getInstance().isModLoaded("jei"));
        }
    }
}
