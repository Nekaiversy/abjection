package io.github.safedecimal.decayingaftermath.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;
import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;

public final class DecayingAftermathClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER,
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(io.github.safedecimal.decayingaftermath.medical.SeveredLimb.TYPE),
                (net.minecraft.client.renderer.entity.EntityRendererProvider<io.github.safedecimal.decayingaftermath.medical.SeveredLimb>)SeveredLimbRenderer::new);
        ClientMedicalState.register();
        BackpackClient.registerTooltips();
        CoopFriendsClient.register();
        CoopPatientScreen.register();
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(io.github.safedecimal.decayingaftermath.medical.BriefcaseMenu.TYPE),
                (net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<io.github.safedecimal.decayingaftermath.medical.BriefcaseMenu, BriefcaseScreen>) BriefcaseScreen::new);
        CoopInteractionClient.register();
        CoopActivityHud.register();
        DefibScreen.register();
        SelfHarmScreen.register();
        SuicideClient.register();
        New3dSystem.register();
        net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry.register(ctx -> new InventoryScene());
        ClientMedicalVisuals.register();
        io.github.safedecimal.decayingaftermath.compat.RagdollImpactSounds.register();
        MedicalClient.register();
        AftermathClient.register();
        LifeClient.register();
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, flags, lines) -> {
            if (!stack.isEmpty() && io.github.safedecimal.decayingaftermath.medical.SurvivalConfig.get().encumbrance) {
                float mass = io.github.safedecimal.decayingaftermath.server.InventoryMass.mass(stack);
                lines.add(net.minecraft.network.chat.Component.translatable("abjection.tooltip.mass",
                        String.format(java.util.Locale.ROOT,"%.2f",mass)).withColor(0xAAB8AE));
            }
        });
        LevelExtractionEvents.END_EXTRACTION.register(context -> {
            var client = Minecraft.getInstance();
            var state = context.levelState();
            int skyMood = state.cameraRenderState.fogType == FogType.NONE ? SurvivalPerception.mood(client) : 0;
            SurvivalPerception.brightenSky(state.skyRenderState, skyMood);
            var apparition = MoodApparitions.extract(client, context.deltaTracker().getGameTimeDeltaPartialTick(false));
            if (apparition != null) state.entityRenderStates.add(apparition);
        });
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(io.github.safedecimal.decayingaftermath.medical.MedicalItems.CHEMICAL_WORKBENCH_MENU),
                (net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<io.github.safedecimal.decayingaftermath.medical.ChemicalWorkbenchMenu,ChemicalWorkbenchScreen>)ChemicalWorkbenchScreen::new);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ClientMedicalState.reset(); ClientMedicalVisuals.reset(); PulseState.reset();
            New3dSystem.reset();
            SelfHarmScreen.reset();
            SuicideClient.reset();
            io.github.safedecimal.decayingaftermath.compat.ClientMedicalRagdolls.reset();
            io.github.safedecimal.decayingaftermath.compat.RagdollImpactSounds.reset();
            io.github.safedecimal.decayingaftermath.compat.CruorVisualCompatibility.reset();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            MoodApparitions.tick(client);
            io.github.safedecimal.decayingaftermath.compat.ClientMedicalRagdolls.tick();
            SelfHarmScreen.ensureOpen(client);
            SuicideClient.tick(client);
            if (client.player == null || client.level == null) {
                PulseState.reset();
                ClientMedicalVisuals.reset();
            } else if (!client.isPaused()) {
                PulseState.tick(client.player);
                emitWoundBloodDrips(client);
            }
        });
    }

    private static final net.minecraft.core.particles.DustParticleOptions WOUND_DRIP =
            new net.minecraft.core.particles.DustParticleOptions(0xFFA80D16, 0.75f);

    private static void emitWoundBloodDrips(net.minecraft.client.Minecraft client) {
        if (client.level == null || io.github.safedecimal.decayingaftermath.compat.CruorVisualCompatibility.usesNativeBleeding(client.level)) return;
        for (var player : client.level.players()) {
            var visual = ClientMedicalVisuals.forLiving(player);
            if (visual == null || visual.bleeding() <= 0.002f) continue;
            // Emit drops directly from wounded/amputated/soaked-bandage parts so bleeding is spatially grounded.
            float chance = Math.min(0.85f, visual.bleeding() * 2.2f);
            if (client.level.getRandom().nextFloat() > chance) continue;
            var part = io.github.safedecimal.decayingaftermath.compat.MedicalBleedOrigins.select(
                    visual.partBleeding(), client.level.getRandom().nextDouble());
            if (part == null) continue;
            double[] offset = io.github.safedecimal.decayingaftermath.compat.MedicalBleedOrigins.restOffset(part);
            boolean amputated = (visual.flags(part.ordinal()) & io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload.FLAG_AMPUTATED) != 0;
            double oy = amputated ? (part == io.github.safedecimal.decayingaftermath.medical.BodyPart.LEFT_LEG
                    || part == io.github.safedecimal.decayingaftermath.medical.BodyPart.RIGHT_LEG ? 0.70 : 1.32) : offset[1];
            var from = io.github.safedecimal.decayingaftermath.compat.ClientMedicalRagdolls.origin(player, part);
            if (from == null) {
                from = player.position().add(new net.minecraft.world.phys.Vec3(offset[0], oy, offset[2])
                        .yRot((float) Math.toRadians(180f - player.yBodyRot)));
            }
            var r = client.level.getRandom();
            client.level.addParticle(WOUND_DRIP,
                    from.x + (r.nextDouble() - 0.5) * 0.08,
                    from.y - 0.03,
                    from.z + (r.nextDouble() - 0.5) * 0.08,
                    0, -0.06, 0);
        }
    }
}
