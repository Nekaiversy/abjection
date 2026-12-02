package io.github.safedecimal.decayingaftermath.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Scaled mouse coordinates must still operate the real inventory and crafting menu. */
public final class InventoryTodoClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        int originalScale = context.computeOnClient(c -> c.options.guiScale().get());
        try (var world = context.worldBuilder().create()) {
            context.waitFor(c -> c.player != null && c.gui.screen() == null);
            for (int scale : new int[]{1, 2, 0}) {
                world.getServer().runOnServer(s -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    p.inventoryMenu.getSlot(9).set(new ItemStack(Items.DIRT, 8));
                    p.inventoryMenu.getSlot(10).set(ItemStack.EMPTY);
                    p.inventoryMenu.getSlot(11).set(new ItemStack(Items.OAK_PLANKS, 4));
                    p.inventoryMenu.getSlot(12).set(ItemStack.EMPTY);
                    p.inventoryMenu.broadcastChanges();
                });
                context.waitFor(c -> c.player.inventoryMenu.getSlot(9).getItem().getCount() == 8
                        && c.player.inventoryMenu.getSlot(11).getItem().getCount() == 4);
                var screen = context.computeOnClient(c -> {
                    c.options.guiScale().set(scale);
                    c.resizeGui();
                    var inventory = new MedicalInventoryScreen(c.player);
                    c.gui.setScreen(inventory);
                    return inventory;
                });
                clickSlot(context, screen, 9, 1);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.DIRT));
                clickSlot(context, screen, 10, 1);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty()
                        && c.player.inventoryMenu.getSlot(10).getItem().getCount() == 8
                        && c.player.inventoryMenu.getSlot(9).getItem().isEmpty());
                clickSlot(context, screen, 11, 1);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.OAK_PLANKS));
                for (int slot : new int[]{1, 2, 3, 4}) clickSlot(context, screen, slot, 3);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty()
                        && c.player.inventoryMenu.getSlot(0).getItem().is(Items.CRAFTING_TABLE));
                clickSlot(context, screen, 0, 1);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().is(Items.CRAFTING_TABLE));
                clickSlot(context, screen, 12, 1);
                context.waitFor(c -> c.player.inventoryMenu.getCarried().isEmpty()
                        && c.player.inventoryMenu.getSlot(12).getItem().is(Items.CRAFTING_TABLE));
                context.runOnClient(c -> {
                    var book = (net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent)field(screen, "recipeBook");
                    if (book.isVisible()) throw new AssertionError("Recipe book unexpectedly open");
                    click(screen, MedicalInventoryLayout.RECIPE_X + 7, MedicalInventoryLayout.RECIPE_Y + 7, 1);
                    if (!book.isVisible()) throw new AssertionError("Scaled recipe button did not open the recipe book");
                });
                context.waitTicks(3);
                context.takeScreenshot("todo-inventory-craft-scale-" + scale);
                context.runOnClient(c -> {
                    click(screen, MedicalInventoryLayout.RECIPE_X + 7, MedicalInventoryLayout.RECIPE_Y + 7, 1);
                    var book = (net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent)field(screen, "recipeBook");
                    if (book.isVisible()) throw new AssertionError("Cannot close recipe book");
                });
                world.getServer().runOnServer(s -> {
                    var p = s.getPlayerList().getPlayers().getFirst();
                    if (!p.inventoryMenu.getCarried().isEmpty() || p.inventoryMenu.getSlot(10).getItem().getCount() != 8
                            || !p.inventoryMenu.getSlot(12).getItem().is(Items.CRAFTING_TABLE))
                        throw new AssertionError("Server disagrees with mouse-driven inventory/craft result");
                    for (int slot : new int[]{1, 2, 3, 4})
                        if (!p.inventoryMenu.getSlot(slot).getItem().isEmpty()) throw new AssertionError("Craft inputs not consumed");
                });
                System.out.println("REAL_TODO_INVENTORY_PASS: requested_gui_scale=" + scale + ";dimensions=" + screen.width + "x" + screen.height
                        + ";LMB_stack_transfer;RMB_split_into_2x2;craft_output;recipe_book_toggle;server_verified");
                context.runOnClient(c -> c.gui.setScreen(null));
            }
        } finally {
            context.runOnClient(c -> {c.options.guiScale().set(originalScale);c.resizeGui();});
        }
    }

    private static Object field(Object value, String name) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(value);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static void clickSlot(ClientGameTestContext context, MedicalInventoryScreen screen, int slot, int button) {
        var point = MedicalInventoryLayout.slot(slot);
        context.runOnClient(c -> click(screen, point.x() + 8, point.y() + 8, button));
        context.waitTicks(2);
    }

    private static void click(MedicalInventoryScreen screen, double x, double y, int button) {
        float scale = (float)field(screen, "scale");
        var event = new MouseButtonEvent((int)field(screen, "originX") + x * scale,
                (int)field(screen, "originY") + y * scale, new MouseButtonInfo(button, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }
}
