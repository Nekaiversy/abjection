package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.SeveredLimb;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import java.util.ArrayList;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.item.Items;

public final class AmputationClientGameTest implements FabricClientGameTest {
    private static final String CU_PACK = "file/abjection-cu-depression.zip";
    private static final int BLADE_SLOT = 36;

    @Override public void runTest(ClientGameTestContext context) {
        var reload = context.computeOnClient(client -> {
            var repository = client.getResourcePackRepository();
            repository.reload();
            if (!repository.getAvailableIds().contains(CU_PACK)) return null;
            var packs = new ArrayList<>(repository.getSelectedIds());
            packs.add(CU_PACK);
            repository.setSelected(packs);
            return client.reloadResourcePacks();
        });
        if (reload != null) {
            context.waitFor(client -> reload.isDone());
            reload.join();
            context.runOnClient(client -> {
                if (client.getResourceManager().getResource(MedicalClient.id("textures/effect/cu_depressionoverlay.png")).isEmpty())
                    throw new AssertionError("The original overlay was not loaded");
                for (var effect : Set.of(SurvivalVision.DEPRESSION, SurvivalVision.DEEP_DEPRESSION)) {
                    if (client.getShaderManager().getPostChain(effect, Set.of(PostChain.MAIN_TARGET_ID)) == null)
                        throw new AssertionError("Could not load CU post chain " + effect);
                }
                System.out.println("REAL_CU_RESOURCE_PACK: overlay=present;chains=loaded");
            });
        }
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(client -> client.player != null && client.gui.screen() == null && ClientMedicalState.received());
            world.getServer().runCommand("give @a minecraft:iron_sword");
            world.getServer().runCommand("execute at @a run fill ~-4 ~-1 ~-4 ~4 ~-1 ~4 minecraft:stone");
            context.waitFor(client -> client.player.inventoryMenu.getSlot(BLADE_SLOT).getItem().is(Items.IRON_SWORD));
            var procedure = context.computeOnClient(client -> {
                var screen = new MedicalProcedureScreen(new MedicalInventoryScreen(client.player), BLADE_SLOT,
                        BodyPart.RIGHT_ARM, TreatmentKind.AMPUTATION);
                client.gui.setScreen(screen);
                var start = pointer(screen, 86, 104);
                if (!screen.mouseClicked(start, false)) throw new AssertionError("Primary button cannot grab blade");
                return screen;
            });
            for (int stroke = 0; stroke < 40 && context.computeOnClient(client -> client.gui.screen() == procedure); stroke++) {
                int x = stroke % 2 == 0 ? 176 : 80;
                context.runOnClient(client -> {
                    var point = pointer(procedure, x, 104);
                    procedure.mouseDragged(point, 0, 0);
                });
                context.waitTicks(8);
            }
            context.waitFor(client -> ClientMedicalState.snapshot().part(BodyPart.RIGHT_ARM).amputated());
            context.runOnClient(client -> {
                assertMissingArm(client);
                client.gui.setScreen(null);
                client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
            world.getServer().runCommand("item replace entity @a armor.chest with minecraft:iron_chestplate");
            context.waitFor(client -> client.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE));
            context.waitTicks(3);
            context.takeScreenshot("amputation-third-person");
            context.runOnClient(client -> client.gui.setScreen(new MedicalInventoryScreen(client.player)));
            context.waitTicks(3);
            context.takeScreenshot("amputation-medical-inventory");
            context.runOnClient(client -> {
                client.gui.setScreen(null);
                client.options.setCameraType(CameraType.FIRST_PERSON);
            });
            context.waitFor(client -> !client.level.getEntitiesOfClass(SeveredLimb.class,
                    client.player.getBoundingBox().inflate(8)).isEmpty());
            context.waitTicks(30);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var limbs = player.level().getEntitiesOfClass(SeveredLimb.class, player.getBoundingBox().inflate(8));
                if (limbs.size() != 1) throw new AssertionError("Expected one severed limb, found " + limbs.size());
                var limb = limbs.getFirst();
                if (!limb.onGround() || limb.part() != BodyPart.RIGHT_ARM || !limb.owner().equals(player.getUUID()))
                    throw new AssertionError("Wrong limb or prop did not land");
                try {
                    var sink = SeveredLimb.class.getDeclaredField("sinkAt");
                    sink.setAccessible(true);
                    if (sink.getLong(limb) - player.level().getGameTime() < 2300)
                        throw new AssertionError("Prop did not start with a two-minute lifetime");
                    sink.setLong(limb, player.level().getGameTime() + 1);
                } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
            });
            context.waitTicks(12);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var limb = player.level().getEntitiesOfClass(SeveredLimb.class, player.getBoundingBox().inflate(8)).getFirst();
                if (limb.getY() >= player.getY() - .08) throw new AssertionError("The prop did not sink below the ground");
            });
            context.waitFor(client -> client.level.getEntitiesOfClass(SeveredLimb.class,
                    client.player.getBoundingBox().inflate(8)).isEmpty());
            System.out.println("REAL_AMPUTATION: horizontal_drag=true;arm_and_armor_hidden=true;one_prop=true;landed=true;sank_and_removed=true");
        }
    }

    private static void assertMissingArm(Minecraft client) {
        var dispatcher = client.getEntityRenderDispatcher();
        var renderer = dispatcher.getRenderer(client.player);
        var state = (AvatarRenderState) renderer.createRenderState(client.player, 1f);
        var playerModel = dispatcher.getRenderer(state).getModel();
        var armorLayers = state.skin.model() == PlayerModelType.SLIM ? ModelLayers.PLAYER_SLIM_ARMOR : ModelLayers.PLAYER_ARMOR;
        var armorModel = new HumanoidModel<AvatarRenderState>(client.getEntityModels().bakeLayer(armorLayers.chest()));
        state.showLeftSleeve = true;
        if (state.getDataOrDefault(AmputationRenderState.MISSING_LIMBS, 0) != AmputationRenderState.bit(BodyPart.RIGHT_ARM))
            throw new AssertionError("The extracted player state did not identify the amputated arm");

        for (float swimAmount : new float[]{0, 0.5f}) {
            state.swimAmount = swimAmount;
            playerModel.setupAnim(state);
            armorModel.setupAnim(state);
            if (playerModel.rightArm.visible || playerModel.rightSleeve.visible || armorModel.rightArm.visible)
                throw new AssertionError("Amputated arm, sleeve or armor still visible at swim amount " + swimAmount);
            if (!playerModel.leftArm.visible || !playerModel.leftSleeve.visible || !armorModel.leftArm.visible)
                throw new AssertionError("The healthy arm was hidden");
        }
        state.setData(AmputationRenderState.MISSING_LIMBS, 0);
        state.showRightSleeve = true;
        state.isSpectator = true;
        playerModel.setupAnim(state);
        if (playerModel.rightArm.visible || playerModel.leftArm.visible)
            throw new AssertionError("Reusing the model overrode spectator visibility");
        state.isSpectator = false;
        playerModel.setupAnim(state);
        armorModel.setupAnim(state);
        if (!playerModel.rightArm.visible || !playerModel.rightSleeve.visible || !armorModel.rightArm.visible)
            throw new AssertionError("Amputation leaked to the next player using the same model");
    }

    private static MouseButtonEvent pointer(MedicalProcedureScreen screen, int x, int y) {
        float scale = Math.max(.25f, Math.min(1, Math.min((screen.width - 32f) / 280, (screen.height - 64f) / 286)));
        int left = (int)((screen.width - 256 * scale) / 2);
        int top = (int)((screen.height - 256 * scale) / 2);
        return new MouseButtonEvent(left + x * scale, top + y * scale, new MouseButtonInfo(1, 0));
    }
}
