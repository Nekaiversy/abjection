package io.github.safedecimal.decayingaftermath.client;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.medical.PlayerVoice;
import io.github.safedecimal.decayingaftermath.medical.StaminaBreathing;
import io.github.safedecimal.decayingaftermath.medical.StaminaSounds;
import io.github.safedecimal.decayingaftermath.network.PlayerVoicePayload;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.server.ServerPlayerVoice;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;

/** Exercises the transformed post pass and real voice-timing packets in a disposable world. */
public final class SurvivalBreathClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        var controllingAir = new AtomicBoolean();
        var air = new AtomicInteger(300);
        context.runOnClient(client -> ClientTickEvents.END_CLIENT_TICK.register(current -> {
            if (controllingAir.get() && current.player != null) current.player.setAirSupply(air.get());
        }));
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(client -> client.player != null && !client.player.isCreative()
                    && ClientMedicalState.received() && client.gui.screen() == null);
            world.getServer().runOnServer(server ->
                    ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            context.runOnClient(client -> {
                SurvivalVision.reset();
                PostChain chain = client.getShaderManager().getPostChain(SurvivalVision.DYNAMIC, LevelTargetBundle.MAIN_TARGETS);
                if (chain == null) throw new AssertionError("Dynamic survival shader did not compile");
                var firstPass = passes(chain).getFirst();
                if (!(firstPass instanceof SurvivalVisionPostPassAccess access))
                    throw new AssertionError("Native post pass was not transformed");
                var buffer = uniforms(firstPass).get("VisionConfig");
                if (buffer == null || buffer.isClosed() || buffer.size() < 16
                        || (buffer.usage() & GpuBuffer.USAGE_COPY_DST) == 0)
                    throw new AssertionError("Dynamic lens uniform is not writable");
                access.abjection$updateVisionUniform(3.25f, .6f, 2f, .25f);
                controllingAir.set(true);
                air.set(120);
                client.player.setAirSupply(120);
            });
            context.waitFor(client -> client.gameRenderer.getRequestedPostEffects().contains(SurvivalVision.DYNAMIC)
                    && SurvivalVision.currentValues().pixelSize() > 3f, 100);
            context.runOnClient(client -> {
                var mild = SurvivalVision.currentValues();
                if (mild.pixelSize() >= 4.1f || mild.pixelAmount() <= 0f || mild.blurRadius() <= 0f)
                    throw new AssertionError("Ordinary breath loss did not retain fine pixels: " + mild);
                air.set(0);
                client.player.setAirSupply(0);
                SurvivalVision.request(client, new ArrayList<>(), .01f);
                var entering = SurvivalVision.currentValues();
                if (entering.pixelSize() <= mild.pixelSize() || entering.pixelSize() >= 9f)
                    throw new AssertionError("Critical air transition snapped: " + mild + " -> " + entering);
            });
            context.waitFor(client -> SurvivalVision.currentValues().pixelSize() > 8.5f, 100);
            context.takeScreenshot("survival-breath-critical");
            context.runOnClient(client -> air.set(300));
            context.waitFor(client -> !client.gameRenderer.getRequestedPostEffects().contains(SurvivalVision.DYNAMIC), 200);

            var clip = StaminaSounds.clips(PlayerVoice.MALE.getFirst(), new StaminaBreathing.Breath(
                    StaminaBreathing.Intensity.LIGHT, StaminaBreathing.Phase.INHALE)).getFirst();
            var event = clip.event().location();
            context.runOnClient(client -> {
                if (channels(client, event) != 0) throw new AssertionError("Unexpected preexisting test voice");
                SurvivalVision.clearBreath();
            });
            world.getServer().runOnServer(server -> ServerPlayNetworking.send(
                    server.getPlayerList().getPlayers().getFirst(), new PlayerVoicePayload(clip.id(), 40, 1)));
            context.waitFor(client -> SurvivalVision.breathPhase() >= 0f && SurvivalVision.breathPhase() < .5f, 40);
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (SurvivalVision.breathPhase() <= 0f || SurvivalVision.breathPhase() > .5f)
                    throw new AssertionError("Inhale packet did not advance the first half-cycle");
                if (channels(client, event) != 0) throw new AssertionError("Timing packet played duplicate audio");
            });
            world.getServer().runOnServer(server -> ServerPlayNetworking.send(
                    server.getPlayerList().getPlayers().getFirst(), new PlayerVoicePayload(clip.id(), 40, 2)));
            context.waitFor(client -> SurvivalVision.breathPhase() >= .5f, 40);
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (SurvivalVision.breathPhase() <= .5f || SurvivalVision.breathPhase() > 1f)
                    throw new AssertionError("Exhale packet did not advance the second half-cycle");
            });
            world.getServer().runOnServer(server -> ServerPlayNetworking.send(
                    server.getPlayerList().getPlayers().getFirst(), new PlayerVoicePayload(clip.id(), 40, 0)));
            context.waitFor(client -> SurvivalVision.breathPhase() < 0f, 40);
            context.runOnClient(client -> {
                if (channels(client, event) != 0) throw new AssertionError("Timing packet created an audio channel");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerPlayerVoice.preference(player, true);
                ServerMedicalSystem.applyDamage(player, player.damageSources().lava(), .1f);
            });
            context.waitFor(client -> injuryChannels(client) == 1, 40);
            context.runOnClient(client -> {
                if (SurvivalVision.breathPhase() >= 0f)
                    throw new AssertionError("Burn reaction retained breath modulation");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.applyDamage(player, player.damageSources().lava(), .1f);
                ServerMedicalSystem.healFully(player);
                if (ServerPlayerVoice.canBreathe(player)
                        || ServerPlayerVoice.breath(player, clip.id(), clip.event(), clip.durationTicks(), 1, .2f))
                    throw new AssertionError("Healing allowed a breath to overlap the active burn clip");
            });
            context.waitTicks(2);
            context.runOnClient(client -> {
                if (injuryChannels(client) != 1 || channels(client, event) != 0)
                    throw new AssertionError("Repeated lava damage or healing overlapped the selected female voice");
            });
            System.out.println("SURVIVAL_BREATH_GPU_PASS: writable_native_postpass;fine_air_pixels;smooth_critical_transition;rendered_9px;recovered;inhale_exhale_packets;no_duplicate_audio;female_burn_voice;repeated_damage_and_heal_no_overlap");
        } finally {
            controllingAir.set(false);
            context.runOnClient(client -> SurvivalVision.reset());
        }
    }

    @SuppressWarnings("unchecked")
    private static List<PostPass> passes(PostChain chain) {
        try {
            var field = PostChain.class.getDeclaredField("passes");
            field.setAccessible(true);
            return (List<PostPass>) field.get(chain);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, GpuBuffer> uniforms(PostPass pass) {
        try {
            var field = PostPass.class.getDeclaredField("customUniforms");
            field.setAccessible(true);
            return (Map<String, GpuBuffer>) field.get(pass);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static long channels(Minecraft client, Identifier event) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                .filter(sound -> sound.getIdentifier().equals(event)).count();
    }

    private static long injuryChannels(Minecraft client) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                .filter(sound -> sound.getIdentifier().getNamespace().equals("abjection")
                        && sound.getIdentifier().getPath().startsWith("injury.secarabfemale1.burn_death_"))
                .count();
    }
}
