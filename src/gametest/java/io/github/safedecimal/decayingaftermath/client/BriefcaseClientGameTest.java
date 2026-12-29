package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BriefcaseCargo;
import io.github.safedecimal.decayingaftermath.medical.BriefcaseMenu;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import io.github.safedecimal.decayingaftermath.network.BriefcaseAction;
import io.github.safedecimal.decayingaftermath.server.InventoryMass;
import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static io.github.safedecimal.decayingaftermath.server.ServerBriefcases.*;

/** In a fresh world, follow the same case from its original hotbar slot to the back and back to the hand. */
public final class BriefcaseClientGameTest implements FabricClientGameTest {
    private static final int INVENTORY = BriefcaseCargo.SIZE, HOTBAR = INVENTORY + 27;

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received()
                    && !c.player.isCreative() && BackpackClient.equipped());
            float baseline = server.computeOnServer(s -> InventoryMass.carried(s.getPlayerList().getPlayers().getFirst()));
            server.runCommand("give @a abjection:gman_briefcase 3");
            context.waitFor(c -> c.player.getMainHandItem().is(SurvivalItems.GMAN_BRIEFCASE)
                    && c.player.inventoryMenu.getSlot(38).getItem().is(SurvivalItems.GMAN_BRIEFCASE));
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                if (InventoryMass.carried(p) != baseline) throw new AssertionError("Empty case added mass");
                for (int i = 9; i < 25; i++) p.inventoryMenu.getSlot(i).set(new ItemStack(Items.DIAMOND, 64));
                p.inventoryMenu.getSlot(25).set(new ItemStack(Items.EMERALD, 7));
                p.inventoryMenu.broadcastChanges();
            });
            context.waitFor(c -> c.player.inventoryMenu.getSlot(25).getItem().getCount() == 7);
            useHeld(context);
            context.waitFor(c -> menu(c).getSlot(INVENTORY + 16).hasItem());
            quickMove(context, INVENTORY, 16);
            context.waitFor(c -> menu(c).count(0) == 1000 && menu(c).count(1) == 24);
            context.runOnClient(c -> {
                var menu = menu(c);
                if (menu.getSlot(0).getItem().getCount() != 1 || !menu.getSlot(0).getItem().is(Items.DIAMOND))
                    throw new AssertionError("Unexpected native sample for 1000 diamonds");
                for (int i = INVENTORY; i < INVENTORY + 16; i++)
                    if (menu.getSlot(i).hasItem()) throw new AssertionError("Duplicated source stack");
            });

            // A normal pickup is capped at the native maximum, a secondary pickup takes exactly one.
            for (int button : new int[]{1, 3}) {
                int expected = button == 1 ? 64 : 1;
                clickCell(context, button);
                context.waitFor(c -> menu(c).getCarried().getCount() == expected && menu(c).count(0) == 1000 - expected);
                clickCell(context, button);
                context.waitFor(c -> menu(c).getCarried().isEmpty() && menu(c).count(0) == 1000);
            }
            page(context, 2, 1);
            context.waitFor(c -> menu(c).pageCount() == 2 && !menu(c).getSlot(0).hasItem());
            quickMove(context, INVENTORY + 16, 1);
            context.waitFor(c -> menu(c).count(0) == 7 && menu(c).getSlot(0).getItem().is(Items.EMERALD));
            page(context, 1, 0);
            context.waitFor(c -> menu(c).count(0) == 1000 && menu(c).pageCount() == 2);
            // Let vanilla recipe and advancement toasts clear the model preview.
            context.waitTicks(140);
            context.takeScreenshot("briefcase-logo");
            turnPreview(context);
            context.takeScreenshot("briefcase-portrait");
            close(context);

            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                if (InventoryMass.carried(p) != baseline) throw new AssertionError("Held case contents added mass");
                var key = p.getMainHandItem().get(DataComponents.CUSTOM_DATA).copyTag().getStringOr("abjection_briefcase_id", "");
                var ops = p.registryAccess().createSerializationContext(NbtOps.INSTANCE);
                var encoded = BriefcaseCargo.CODEC.encodeStart(ops, ServerBriefcases.read(p, key)).getOrThrow();
                var restored = BriefcaseCargo.CODEC.parse(ops, encoded).getOrThrow();
                if (restored.last() != 1 || restored.read(0)[0].count() != 1000 || restored.read(0)[1].count() != 24
                        || restored.read(1)[0].count() != 7 || !restored.read(1)[0].sample().is(Items.EMERALD))
                    throw new AssertionError("Storage failed to round-trip through the world codec");
                var preview=restored.withdraw(stack->stack.is(Items.DIAMOND),1010,true);
                if (preview.cargo()!=restored || preview.count()!=1010) throw new AssertionError("Probe changed cargo");
                var used=restored.withdraw(stack->stack.is(Items.DIAMOND),1010,false);
                if (used.count()!=1010 || used.cargo().read(0)[0]!=null || used.cargo().read(0)[1].count()!=14
                        || used.cargo().read(1)[0].count()!=7 || restored.read(0)[0].count()!=1000)
                    throw new AssertionError("Invalid multi-cell withdrawal");
                if (ServerBriefcases.withdraw(p,stack->stack.is(Items.EMERALD),64,true)!=7)
                    throw new AssertionError("Missing ammo on the second page");
                if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("tacz"))
                    TaczGameCheck.ammo(p,key);
            });

            System.out.println("BRIEFCASE_STORAGE_PASS pages stack-1000 persistence zero-mass");
            field(context);
            // Check both the client drop target and the server's independent conflict checks.
            context.runOnClient(c -> {
                var screen = (FieldInventoryScreen)c.gui.screen();
                var v = screen.layout();
                screen.mouseClicked(new MouseButtonEvent(v.sx(FieldLayout.cx(36)), v.sy(FieldLayout.cy(36)),
                        new MouseButtonInfo(1, 0)), false);
            });
            context.waitTicks(5);
            context.takeScreenshot("briefcase-mounts");
            context.runOnClient(c -> {
                var screen = (FieldInventoryScreen)c.gui.screen();
                var v = screen.layout();
                screen.mouseReleased(new MouseButtonEvent(v.sx(275), v.sy(100), new MouseButtonInfo(1, 0)));
                ClientPlayNetworking.send(new BriefcaseAction(BACK, 36));
            });
            context.waitTicks(5);
            context.runOnClient(c -> {
                if (worn(c.player) != 0 || !BackpackClient.equipped() || !c.player.inventoryMenu.getSlot(36).hasItem())
                    throw new AssertionError("Case displaced the backpack");
            });
            rotate(context);
            select(context, 275, 100, 3);
            context.waitFor(c -> !BackpackClient.equipped() && c.player.inventoryMenu.getSlot(39).getItem().is(SurvivalItems.BACKPACK));
            rotate(context);
            mount(context, 36, 275, 100);
            context.waitFor(c -> worn(c.player) == BACK);
            mount(context, 37, 309, 169);
            context.waitFor(c -> worn(c.player) == (BACK | LEFT));
            context.runOnClient(c -> ClientPlayNetworking.send(new BriefcaseAction(LEFT, 38)));
            mount(context, 38, 240, 169);
            context.waitFor(c -> worn(c.player) == (BACK | LEFT | RIGHT) && !c.player.inventoryMenu.getSlot(38).hasItem());
            server.runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                if (ServerBackpackSystem.equip(p, p.inventoryMenu.getSlot(39).getItem()))
                    throw new AssertionError("Backpack displaced the case");
                if (InventoryMass.carried(p) != baseline) throw new AssertionError("Worn case contents added mass");
            });
            context.waitTicks(5);
            context.takeScreenshot("briefcase-front");
            rotate(context);
            context.takeScreenshot("briefcase-rear");
            select(context, 275, 100, 1);
            context.waitForScreen(BriefcaseScreen.class);
            context.waitFor(c -> menu(c).count(0) == 1000 && menu(c).count(1) == 24 && menu(c).pageCount() == 2);
            page(context, 3, 1);
            context.waitFor(c -> menu(c).count(0) == 7);
            page(context, 0, 0);
            context.waitFor(c -> menu(c).count(0) == 1000);
            // Only the eight free hotbar slots are legal while the backpack is detached.
            quickMove(context, 0, 1);
            context.waitFor(c -> menu(c).count(0) == 1000 - 8 * 64);
            context.runOnClient(c -> {
                var menu = menu(c);
                for (int i = INVENTORY; i < HOTBAR; i++)
                    if (menu.getSlot(i).hasItem() || menu.getSlot(i).isActive()) throw new AssertionError("Locked row used");
                for (int i = HOTBAR; i < HOTBAR + 9; i++) {
                    var stack = menu.getSlot(i).getItem();
                    if (i == HOTBAR + 3 ? !stack.is(SurvivalItems.BACKPACK) : !stack.is(Items.DIAMOND) || stack.getCount() != 64)
                        throw new AssertionError("Unsafe withdrawal into slot " + i);
                }
            });
            quickMove(context, HOTBAR, 3);
            quickMove(context, HOTBAR + 4, 5);
            context.waitFor(c -> menu(c).count(0) == 1000 && menu(c).count(1) == 24);
            close(context);

            field(context);
            select(context, 309, 169, 1);
            context.waitForScreen(BriefcaseScreen.class);
            context.waitTicks(4);
            context.runOnClient(c -> {
                if (menu(c).count(0) != 0 || menu(c).pageCount() != 1) throw new AssertionError("Two cases shared storage");
            });
            close(context);
            field(context);
            rotate(context);
            select(context, 275, 100, 3);
            context.waitFor(c -> worn(c.player) == (LEFT | RIGHT) && c.player.getMainHandItem().is(SurvivalItems.GMAN_BRIEFCASE));
            rotate(context);
            select(context, 309, 169, 3);
            context.waitFor(c -> worn(c.player) == RIGHT);
            select(context, 240, 169, 3);
            context.waitFor(c -> worn(c.player) == 0 && c.player.inventoryMenu.getSlot(38).getItem().is(SurvivalItems.GMAN_BRIEFCASE));
            close(context);
            useHeld(context);
            context.waitFor(c -> menu(c).count(0) == 1000 && menu(c).count(1) == 24 && menu(c).pageCount() == 2);
            close(context);
            server.runCommand("gamemode creative @a");
            context.waitFor(c -> c.player.isCreative());
            context.getInput().holdKey(o -> o.keyShift);
            try {
                context.waitTicks(3);
                context.runOnClient(c -> System.out.println("BRIEFCASE_CREATIVE sneak="+c.options.keyShift.isDown()
                        +" menu="+c.player.containerMenu+" screen="+c.gui.screen()));
                context.getInput().pressKey(o -> o.keyInventory);
                context.waitTicks(4);
                context.runOnClient(c -> {
                    if (!(c.gui.screen() instanceof FieldInventoryScreen))
                        throw new AssertionError("Creative shortcut opened "+c.gui.screen());
                });
            } finally {
                context.getInput().releaseKey(o -> o.keyShift);
            }
            close(context);
            System.out.println("BRIEFCASE_PASS give use pages stack-1000 persistence zero-mass three-mounts conflicts locked-rows creative");
        }
    }

    private static BriefcaseMenu menu(Minecraft c) { return (BriefcaseMenu)c.player.containerMenu; }

    private static void useHeld(ClientGameTestContext context) {
        context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
        context.waitForScreen(BriefcaseScreen.class);
        context.getInput().setCursorPos(2, 2);
    }

    private static void field(ClientGameTestContext context) {
        context.getInput().pressKey(o -> o.keyInventory);
        context.waitForScreen(FieldInventoryScreen.class);
        context.getInput().setCursorPos(2, 2);
        context.waitTicks(3);
    }

    private static void close(ClientGameTestContext context) {
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitFor(c -> c.gui.screen() == null && c.player.containerMenu == c.player.inventoryMenu);
        context.waitTicks(3);
    }

    private static void quickMove(ClientGameTestContext context, int first, int length) {
        context.runOnClient(c -> {
            for (int i = first; i < first + length; i++)
                c.gameMode.handleContainerInput(menu(c).containerId, i, 0, ContainerInput.QUICK_MOVE, c.player);
        });
    }

    private static void select(ClientGameTestContext context, int x, int y, int button) {
        context.runOnClient(c -> {
            var screen = (FieldInventoryScreen)c.gui.screen();
            var v = screen.layout();
            var event = new MouseButtonEvent(v.sx(x), v.sy(y), new MouseButtonInfo(button, 0));
            screen.mouseClicked(event, false);
            screen.mouseReleased(event);
        });
    }

    private static void mount(ClientGameTestContext context, int slot, int x, int y) {
        context.runOnClient(c -> {
            var screen = (FieldInventoryScreen)c.gui.screen();
            var v = screen.layout();
            var info = new MouseButtonInfo(1, 0);
            screen.mouseClicked(new MouseButtonEvent(v.sx(FieldLayout.cx(slot)), v.sy(FieldLayout.cy(slot)), info), false);
            screen.mouseReleased(new MouseButtonEvent(v.sx(x), v.sy(y), info));
        });
    }

    private static void rotate(ClientGameTestContext context) {
        select(context, 275, 222, 1);
        context.waitTicks(14);
    }

    private static void caseClick(ClientGameTestContext context, int x, int y, int button) {
        context.runOnClient(c -> {
            var screen = (BriefcaseScreen)c.gui.screen();
            var event = new MouseButtonEvent((screen.width - 308) / 2 + x, (screen.height - 218) / 2 + y,
                    new MouseButtonInfo(button, 0));
            if (!screen.mouseClicked(event, false)) throw new AssertionError("Missed briefcase control at " + x + ", " + y);
            screen.mouseReleased(event);
        });
    }

    private static void page(ClientGameTestContext context, int control, int expected) {
        int[] centers = {16, 36, 140, 160};
        caseClick(context, centers[control], 13, 1);
        context.waitFor(c -> menu(c).page() == expected);
    }

    private static void clickCell(ClientGameTestContext context, int button) {
        caseClick(context, 16, 34, button);
    }

    private static void turnPreview(ClientGameTestContext context) {
        caseClick(context, 244, 80, 1);
        context.waitTicks(18);
    }
}
