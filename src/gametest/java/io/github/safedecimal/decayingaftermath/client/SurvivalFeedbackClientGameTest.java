package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.blooda.BloodaClient;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.DamageKind;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.medical.SurvivalMovementPolicy;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
                for (var effect : List.of(SurvivalVision.DYNAMIC,
                        SurvivalVision.DEPRESSION, SurvivalVision.DEEP_DEPRESSION,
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
            var leg = BodyPart.LEFT_LEG;
            double normalJump = context.computeOnClient(client -> client.player.getAttributeValue(Attributes.JUMP_STRENGTH));
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var body = ServerMedicalSystem.get(player);
                body.damage(leg, 8, DamageKind.BLUNT);
                body.adminSetPart(leg, "integrity", .35f);
                if (!body.treat(leg, TreatmentKind.SPLINT, 1)) throw new AssertionError("Could not splint the broken leg");
            });
            context.waitFor(client -> client.player.getAttributeValue(Attributes.JUMP_STRENGTH) < normalJump, 100);
            double injuredJump = context.computeOnClient(client -> client.player.getAttributeValue(Attributes.JUMP_STRENGTH));
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var body = ServerMedicalSystem.get(player);
                for (int tick = 0; tick < 20 * 60 * 2; tick++) body.tick(false, false);
                var healedLeg = body.snapshot().part(leg);
                if (healedLeg.fractured() || !healedLeg.splinted() || healedLeg.integrity() >= .9f) {
                    throw new AssertionError("Expected a healed bone with the splint and tissue damage still present: " + healedLeg);
                }
                ServerMedicalSystem.syncNow(player);
            });
            // The bone heals first. Residual muscle damage still reduces the jump impulse.
            context.waitFor(client -> {
                var body = ClientMedicalState.snapshot();
                double expected = client.player.getAttribute(Attributes.JUMP_STRENGTH).getBaseValue()
                        * (1 - (1 - SurvivalMovementPolicy.legMuscleFunction(body)) * .5);
                double actual = client.player.getAttributeValue(Attributes.JUMP_STRENGTH);
                return !body.part(leg).fractured() && actual > injuredJump && Math.abs(actual - expected) < .001;
            }, 100);
            context.runOnClient(client -> {
                var motion = client.player.getDeltaMovement();
                client.player.jumpFromGround();
                if (client.player.getDeltaMovement().y < client.player.getAttributeValue(Attributes.JUMP_STRENGTH) - 1e-6) {
                    throw new AssertionError("Healed leg still limits the actual jump impulse");
                }
                client.player.setDeltaMovement(motion);
            });
            world.getServer().runOnServer(server -> ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            System.out.println("FRACTURE_JUMP_RECOVERY_CLIENT_PASS");
            // The medical snapshot and BLooDA marks travel independently. Verify both on the
            // actual avatar renderer, including the removal packet after a full heal.
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).damage(BodyPart.LEFT_ARM, 4, DamageKind.CUT);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> ClientMedicalState.snapshot().part(BodyPart.LEFT_ARM).bleeding() > 0
                    && hasLeftArmWound(client), 100);
            world.getServer().runOnServer(server -> ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            context.waitFor(client -> ClientMedicalState.snapshot().part(BodyPart.LEFT_ARM).bleeding() == 0
                    && !hasLeftArmWound(client), 100);
            System.out.println("BLOODA_ANATOMICAL_BLEED_CLIENT_PASS");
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
            context.waitFor(client -> client.gameRenderer.getRequestedPostEffects().contains(SurvivalVision.DYNAMIC)
                    && SurvivalVision.currentValues().pixelSize() > 8.5f);
            context.takeScreenshot("survival-heat-pixels");
            var medicalSound = context.computeOnClient(client -> MedicalLoopSound.start("heartbeat", .5f, 1f));
            context.waitFor(client -> client.getSoundManager().isActive(medicalSound));
            context.runOnClient(client -> {
                if (hasEcho(client, medicalSound)) throw new AssertionError("Normal mood echoed a sound");
            });
            var phantomAndSkyShown = new AtomicBoolean();
            context.runOnClient(client -> LevelExtractionEvents.END_EXTRACTION.register(render -> {
                if (phantomAndSkyShown.get()) return;
                var figure = MoodApparitions.current();
                if (figure == null || !render.levelState().entityRenderStates.stream()
                        .anyMatch(state -> state.entityType == figure.getType() && Math.abs(state.x - figure.getX()) < .001
                                && Math.abs(state.z - figure.getZ()) < .001)) return;
                if (client.level.getEntity(figure.getId()) != null) throw new AssertionError("Apparition registered in the world");
                var sky = render.levelState().skyRenderState;
                if (sky.skyColor == null || sky.skyColor.x() < .82f) throw new AssertionError("Extreme mood did not brighten the sky");
                phantomAndSkyShown.set(true);
            }));
            world.getServer().runCommand("time set midnight");
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var survival = ServerMedicalSystem.get(player).survival();
                survival.adminSetSurvival(1, 1, 37, 0, 0, 0);
                survival.mental().adminSetMood(-1);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> SurvivalPerception.mood(client) <= -95);
            var vanillaSound = context.computeOnClient(client -> {
                var sound = SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.ENDER_DRAGON_GROWL), 1f, .7f);
                client.getSoundManager().play(sound);
                return sound;
            });
            context.waitFor(client -> hasEcho(client, medicalSound) && hasEcho(client, vanillaSound));
            context.waitFor(client -> phantomAndSkyShown.get());
            try {
                var screenshot = ImageIO.read(context.takeScreenshot("survival-extreme-mood").toFile());
                int skyPixel = screenshot.getRGB(screenshot.getWidth() / 2, screenshot.getHeight() / 7);
                if ((skyPixel >>> 8 & 255) < 150) throw new AssertionError("The rendered night sky is still dark");
            } catch (java.io.IOException error) {
                throw new AssertionError("Could not read the night-sky screenshot", error);
            }
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.healFully(player);
            });
            context.waitFor(client -> !SurvivalPerception.distorted(SurvivalPerception.mood(client))
                    && MoodApparitions.current() == null && !hasEcho(client, medicalSound));
            context.runOnClient(client -> medicalSound.close());
            System.out.println("REAL_MOOD_PERCEPTION: vanilla_and_mod_echo=true;unregistered_apparition=true;bright_night_sky=true;cleared=true");
            System.out.println("SURVIVAL_FEEDBACK_CLIENT_PASS");
        }
    }

    private static boolean hasEcho(Minecraft client, SoundInstance original) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                .anyMatch(sound -> sound instanceof DistortedEcho echo && echo.original() == original && engine.isActive(echo));
    }

    private static boolean hasLeftArmWound(Minecraft client) {
        var renderer = client.getEntityRenderDispatcher().getRenderer(client.player);
        var state = (AvatarRenderState) renderer.createRenderState(client.player, 1f);
        if (BloodaClient.hasSkin(state, BodyPart.RIGHT_ARM)) {
            throw new AssertionError("Left-arm wound also appeared on the healthy right arm");
        }
        return BloodaClient.hasSkin(state, BodyPart.LEFT_ARM);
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
