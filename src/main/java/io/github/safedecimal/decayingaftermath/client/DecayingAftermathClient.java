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
        BackpackClient.register();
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
        io.github.safedecimal.decayingaftermath.anatomy.PartRay.setClientFrame(entity ->
                Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(!entity.level().tickRateManager().isEntityFrozen(entity)));
        io.github.safedecimal.decayingaftermath.ragdola.RagClient.register();
        io.github.safedecimal.decayingaftermath.blooda.BloodaClient.register();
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
            AftermathCorpse.extract(client,state.entityRenderStates,context.deltaTracker().getGameTimeDeltaPartialTick(false));
            int skyMood = state.cameraRenderState.fogType == FogType.NONE ? SurvivalPerception.mood(client) : 0;
            SurvivalPerception.brightenSky(state.skyRenderState, skyMood);
            var apparition = MoodApparitions.extract(client, context.deltaTracker().getGameTimeDeltaPartialTick(false));
            if (apparition != null) state.entityRenderStates.add(apparition);
        });
        net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(io.github.safedecimal.decayingaftermath.medical.MedicalItems.CHEMICAL_WORKBENCH_MENU),
                (net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<io.github.safedecimal.decayingaftermath.medical.ChemicalWorkbenchMenu,ChemicalWorkbenchScreen>)ChemicalWorkbenchScreen::new);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            AftermathCorpse.clear();
            ClientMedicalState.reset(); ClientMedicalVisuals.reset(); PulseState.reset();
            New3dSystem.reset();
            SelfHarmScreen.reset();
            SuicideClient.reset();
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            MoodApparitions.tick(client);
            SelfHarmScreen.ensureOpen(client);
            SuicideClient.tick(client);
            if (client.player == null || client.level == null) {
                PulseState.reset();
                ClientMedicalVisuals.reset();
            } else if (!client.isPaused()) {
                PulseState.tick(client.player);
            }
        });
    }
}
