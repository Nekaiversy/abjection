package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

/** Real transformed gaze rendering, inventory key, server denial, and thought voice channels. */
public final class CoopInteractionClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("fill -4 98 -4 4 98 8 minecraft:stone");
            world.getServer().runCommand("tp @a 0.5 99 0.5 0 0");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received()
                    && !c.player.isCreative() && Math.abs(c.player.getY() - 99) < .1);
            ServerPlayer patient = world.getServer().computeOnServer(s -> {
                var actor = s.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.healFully(actor);
                var profile = new GameProfile(UUID.randomUUID(), "GazePatient");
                var target = new ServerPlayer(s, actor.level(), profile, ClientInformation.createDefault());
                target.connection = new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), target,
                        CommonListenerCookie.createInitial(profile, false));
                target.setPos(.5, 99, 3);
                target.setNoGravity(true);
                actor.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(target)));
                actor.level().addNewPlayer(target);
                return target;
            });
            try {
                context.getInput().lookAt(0, 0);
                context.waitFor(c -> CoopInteractionClient.target(c) != null
                        && CoopInteractionClient.target(c).getId() == patient.getId());
                context.runOnClient(c -> {
                    var target = c.level.getEntity(patient.getId());
                    var state = c.getEntityRenderDispatcher().extractEntity(target, 0);
                    if ((state.outlineColor & 0xFFFFFF) != 0xFFFFFF || state.outlineColor == EntityRenderState.NO_OUTLINE)
                        throw new AssertionError("Gaze patient did not receive the real white outline render state");
                    if (target.isCurrentlyGlowing()) throw new AssertionError("Client feedback changed the server glowing flag");
                    var position = target.position();
                    target.setPos(position.x, position.y, position.z + 10);
                    if (CoopInteractionClient.highlight(target)) throw new AssertionError("Distant player retained outline");
                    target.setPos(position);
                    target.setInvisible(true);
                    if (CoopInteractionClient.highlight(target)) throw new AssertionError("Invisible player retained outline");
                    target.setInvisible(false);
                    var obstruction = new BlockPos(0, 100, 1);
                    var original = c.level.getBlockState(obstruction);
                    try {
                        c.level.setBlock(obstruction, Blocks.STONE.defaultBlockState(), 3);
                        if (CoopInteractionClient.highlight(target)) throw new AssertionError("Obstructed player retained outline through a wall");
                    } finally {
                        c.level.setBlock(obstruction, original, 3);
                    }
                });
                context.takeScreenshot("coop-gaze-white-outline");
                world.getServer().runOnServer(server -> {
                    ServerMedicalSystem.get(patient).adminSetMode(
                            io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode.UNCONSCIOUS);
                    ServerMedicalSystem.syncNow(patient);
                });
                verifyRagdollTarget(context, patient);
                world.getServer().runOnServer(server -> {
                    ServerMedicalSystem.healFully(patient);
                    ServerMedicalSystem.syncNow(patient);
                    patient.setPos(.5, 99, 3);
                });
                context.getInput().lookAt(0, 0);
                context.waitFor(c -> c.level.getEntity(patient.getId()) instanceof Player player
                        && RagWorld.live(player) == null && CoopInteractionClient.target(c) == player);
                context.getInput().holdKey(options -> options.keyInventory);
                try {
                    context.waitFor(c -> thought().active());
                    context.runOnClient(c -> {
                        if (c.gui.screen() != null) throw new AssertionError("Denied E opened the local inventory");
                        if (!thought().text().equals(Component.translatable("abjection.coop.inventory_denied").getString()))
                            throw new AssertionError("Server denial did not use localized exact inventory permission message");
                    });
                    context.waitFor(c -> soundActive(c, "thought_type"), 40);
                    context.takeScreenshot("coop-denied-cinematic-arrival");
                    context.waitTicks(10);
                    context.runOnClient(c -> {
                        if (thought().elapsed() < .4) throw new AssertionError("Held inventory key restarted cinematic message");
                        var first = thought().glyph(0, 0);
                        if (first.alpha() < .99 || Math.abs(first.yOffset()) > .001)
                            throw new AssertionError("First cinematic glyph did not settle while later glyphs arrive");
                    });
                    context.takeScreenshot("coop-denied-cinematic-typing");
                } finally {
                    context.getInput().releaseKey(options -> options.keyInventory);
                }
                context.waitTicks(40);
                context.takeScreenshot("coop-denied-cinematic-complete");
                context.getInput().lookAt(90, 0);
                context.waitFor(c -> CoopInteractionClient.target(c) == null);
                context.runOnClient(c -> {
                    var state = c.getEntityRenderDispatcher().extractEntity(c.level.getEntity(patient.getId()), 0);
                    if (state.outlineColor != EntityRenderState.NO_OUTLINE)
                        throw new AssertionError("Looking away left stale white outline in render state");
                });
                context.getInput().pressKey(options -> options.keyInventory);
                context.waitForScreen(MedicalInventoryScreen.class);
                context.runOnClient(c -> c.gui.setScreen(null));
                context.waitTicks(2);
                context.runOnClient(c -> {
                    CoopInteractionClient.showDenied();
                    if (!thought().active()) throw new AssertionError("Denied feedback failed to restart");
                    CoopInteractionClient.reset();
                    if (thought().active()) throw new AssertionError("Disconnect lifecycle left active glyphs");
                });
                System.out.println("REAL_COOP_INTERACTION_PASS: native_white_outline;range_invisibility_wall_filter;gaze_release;"
                        + "actual_inventory_key;server_denial;localized_message;thought_type_live_channel;"
                        + "cinematic_arrival_typing_complete_screenshots;held_key_debounce;normal_inventory_preserved;reset");
            } finally {
                context.getInput().releaseKey(options -> options.keyInventory);
                world.getServer().runOnServer(s -> patient.level().removePlayerImmediately(patient, Entity.RemovalReason.DISCARDED));
            }
        }
    }

    private static void verifyRagdollTarget(ClientGameTestContext context, ServerPlayer patient) {
        context.waitFor(c -> c.level.getEntity(patient.getId()) instanceof Player player
                && RagWorld.live(player) != null);
        context.waitTicks(35);
        context.runOnClient(c -> {
            var player = (Player)c.level.getEntity(patient.getId());
            var body = RagWorld.live(player);
            if (body == null || body.dead() || !body.owner().equals(patient.getUUID()))
                throw new AssertionError("Missing live medical ragdoll for patient");
            var chest = body.segments().stream().filter(s -> s.name().equals("upper_torso")).findFirst().orElseThrow();
            c.player.lookAt(Anchor.EYES, chest.center());
            c.hitResult = null;
            var eye = c.player.getEyePosition();
            if (Anatomy.clip(player, eye, eye.add(c.player.getViewVector(1).scale(4))) == null)
                throw new AssertionError("No hit on the patient's physical segments");
            if (CoopInteractionClient.target(c) != player)
                throw new AssertionError("RagDOLA body did not resolve to the original patient");
            CoopInteractionClient.clearFeedback();
        });
        context.takeScreenshot("coop-ragdoll-target-indicator");
        context.getInput().holdKey(options -> options.keyInventory);
        try {
            context.waitFor(c -> thought().active());
            context.runOnClient(c -> {
                if (c.gui.screen() != null) throw new AssertionError("Aimed-at ragdoll opened the helper's own inventory");
            });
        } finally {
            context.getInput().releaseKey(options -> options.keyInventory);
        }
        context.waitTicks(10);
        context.runOnClient(c -> {
            CoopInteractionClient.clearFeedback();
        });
        System.out.println("REAL_COOP_RAGDOLL_TARGET_PASS: native_part_hit;original_player_resolution;hidden_player_entity_fallback;inventory_key_cancelled");
    }

    private static CinematicThought thought() {
        try {
            var field = CoopInteractionClient.class.getDeclaredField("FEEDBACK");
            field.setAccessible(true);
            return (CinematicThought) field.get(null);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static boolean soundActive(Minecraft client, String name) {
        var engine = ((SoundManagerAccessor)client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor)engine).decayingAftermath$channels().keySet().stream()
                .anyMatch(sound -> sound.getIdentifier().equals(MedicalClient.id(name)) && engine.isActive(sound));
    }
}
