package io.github.safedecimal.decayingaftermath.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Exercise the transformed native FOV method, not a duplicated approximation. */
public final class MovementFovClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && !c.player.isCreative() && c.gui.screen() == null);
            context.runOnClient(c -> {
                var player = c.player;
                var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
                var extraSpeed = new AttributeModifier(Identifier.fromNamespaceAndPath("abjection", "fov_test_speed"),
                        .2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                boolean flying = player.getAbilities().flying, sprinting = player.isSprinting();
                var hand = player.getMainHandItem().copy();
                try {
                    player.setSprinting(false);
                    player.getAbilities().flying = false;
                    float ordinary = player.getFieldOfViewModifier(false, 1);
                    double walking = speed.getValue();
                    player.setSprinting(true);
                    if (speed.getValue() <= walking) throw new AssertionError("Sprint no longer accelerates the player");
                    equal(ordinary, player.getFieldOfViewModifier(false, 1), "Sprint widened FOV");
                    speed.addTransientModifier(extraSpeed);
                    equal(ordinary, player.getFieldOfViewModifier(false, 1), "Movement speed widened FOV");
                    player.getAbilities().flying = true;
                    equal(ordinary * 1.1f, player.getFieldOfViewModifier(false, 1), "Flight FOV was lost");
                    player.getAbilities().flying = false;
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SPYGLASS));
                    player.startUsingItem(InteractionHand.MAIN_HAND);
                    equal(.1f, player.getFieldOfViewModifier(true, 1), "Spyglass zoom was lost");
                    System.out.println("REAL_MOVEMENT_FOV_PASS: sprint_accelerates;movement_lens_neutral;flight_1.1_preserved;spyglass_0.1_preserved");
                } finally {
                    player.stopUsingItem();
                    player.setItemInHand(InteractionHand.MAIN_HAND, hand);
                    speed.removeModifier(extraSpeed);
                    player.setSprinting(sprinting);
                    player.getAbilities().flying = flying;
                }
            });
            world.getServer().runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
                player.inventoryMenu.getSlot(9).set(new ItemStack(Items.ARROW, 8));
                player.inventoryMenu.broadcastChanges();
            });
            context.waitFor(c -> c.player.getMainHandItem().is(Items.BOW)
                    && c.player.inventoryMenu.getSlot(9).getItem().is(Items.ARROW));
            context.getInput().holdKey(options -> options.keyUse);
            try {
                context.waitFor(c -> c.player.isUsingItem() && c.player.getTicksUsingItem() >= 20);
                context.runOnClient(c -> equal(.85f, c.player.getFieldOfViewModifier(false, 1), "Bow zoom was lost"));
                System.out.println("REAL_BOW_FOV_PASS: native_item_use;fully_drawn_lens_0.85_preserved");
            } finally {
                context.getInput().releaseKey(options -> options.keyUse);
            }
        }
    }

    private static void equal(float expected, float actual, String message) {
        if (Math.abs(expected - actual) > .00001f) throw new AssertionError(message + ": " + expected + " != " + actual);
    }
}
