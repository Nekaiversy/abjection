package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.compat.CruorVisualCompatibility;
import io.github.safedecimal.decayingaftermath.compat.OptionalMedicalCompatibility;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.DamageKind;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SurvivalFeedbackClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(client -> client.player != null && !client.player.isCreative() && ClientMedicalState.received());
            context.runOnClient(client -> {
                int originalFood = client.player.getFoodData().getFoodLevel();
                client.player.getFoodData().setFoodLevel(0);
                try {
                    if (!sprintGate(client.player)) throw new AssertionError("Hidden food level still blocks sprinting");
                } finally {
                    client.player.getFoodData().setFoodLevel(originalFood);
                }
                for (var effect : List.of(SurvivalVision.PIXELS, SurvivalVision.STRONG_PIXELS,
                        SurvivalVision.AIR_BLUR, SurvivalVision.DEPRESSION, SurvivalVision.DEEP_DEPRESSION,
                        Identifier.parse("abjection:consciousness_drift"), Identifier.parse("abjection:unconscious_vision"))) {
                    if (client.getShaderManager().getPostChain(effect, LevelTargetBundle.MAIN_TARGETS) == null) {
                        throw new AssertionError("Missing post-processing chain: " + effect);
                    }
                }
                for (var event : List.of(MedicalInjurySounds.SCREAM, MedicalInjurySounds.AMPUTATION, MedicalInjurySounds.IMPACT)) {
                    var sounds = client.getSoundManager().getSoundEvent(event.location());
                    if (sounds == null || sounds.getWeight() < 1) throw new AssertionError("Unresolved audio: " + event);
                }
            });
            if (OptionalMedicalCompatibility.cruorSupported()) {
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    ServerMedicalSystem.get(player).damage(BodyPart.LEFT_ARM, 4, DamageKind.CUT);
                    ServerMedicalSystem.syncNow(player);
                });
                context.waitFor(client -> nativeBleeding(client.player.getId()) > 0);
                context.runOnClient(client -> {
                    if (!CruorVisualCompatibility.usesNativeBleeding(client.level)) throw new AssertionError("Cruor bridge didn't acquire this level");
                });
                world.getServer().runOnServer(server -> ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
                context.waitFor(client -> nativeBleeding(client.player.getId()) <= 0);
                System.out.println("CRUOR_ANATOMICAL_BLEED_CLIENT_PASS");
            }
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var survival = ServerMedicalSystem.get(player).survival();
                survival.adminSetSurvival(1, .68f, 37, 0, 0, 0);
                player.getFoodData().setFoodLevel(0);
                player.getFoodData().tick(player);
                if (player.getFoodData().getFoodLevel() != 13) throw new AssertionError("Food mirror did not follow medical nutrition");

                var hand = InteractionHand.MAIN_HAND;
                var bread = new ItemStack(Items.BREAD, 4);
                player.setItemInHand(hand, bread);
                for (int meal = 0; meal < 3; meal++) {
                    player.getFoodData().tick(player);
                    if (!bread.use(player.level(), player, hand).consumesAction()) throw new AssertionError("Fresh food refused");
                    bread.get(DataComponents.CONSUMABLE).onConsume(player.level(), player, bread);
                    player.stopUsingItem();
                }
                player.getFoodData().tick(player);
                if (bread.use(player.level(), player, hand) != InteractionResult.FAIL || bread.getCount() != 1
                        || player.isUsingItem()) throw new AssertionError("Repeated bread was not refused before consumption");
                survival.adminSetSurvival(1, .25f, 37, 0, 0, 0);
                player.getFoodData().tick(player);
                if (!bread.use(player.level(), player, hand).consumesAction()) throw new AssertionError("Hungry player could not eat");
                player.stopUsingItem();
                survival.adminSetSurvival(1, 1, 40.5f, 0, 0, 0);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> client.gameRenderer.getRequestedPostEffects().contains(SurvivalVision.STRONG_PIXELS));
            context.takeScreenshot("survival-heat-pixels");
            System.out.println("SURVIVAL_FEEDBACK_CLIENT_PASS");
        }
    }

    private static float nativeBleeding(int playerId) {
        try {
            Object bodyBlood = Class.forName("com.raiiiden.cruor.client.ClientBlood").getField("BODIES").get(null);
            var bodies = bodyBlood.getClass().getDeclaredField("bodies");
            bodies.setAccessible(true);
            Object body = ((Map<?, ?>)bodies.get(bodyBlood)).get(playerId);
            if (body == null) return 0;
            var value = body.getClass().getDeclaredField("bleed");
            value.setAccessible(true);
            return value.getFloat(body);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    private static boolean sprintGate(LocalPlayer player) {
        try {
            var method = LocalPlayer.class.getDeclaredMethod("isSprintingPossible", boolean.class);
            method.setAccessible(true);
            return (boolean) method.invoke(player, true);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }
}
