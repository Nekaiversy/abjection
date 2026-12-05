package io.github.safedecimal.decayingaftermath.client;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.EntityBoundSoundAccessor;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalInjurySounds;
import io.github.safedecimal.decayingaftermath.medical.PlayerVoice;
import io.github.safedecimal.decayingaftermath.medical.StaminaBreathing;
import io.github.safedecimal.decayingaftermath.medical.StaminaSounds;
import io.github.safedecimal.decayingaftermath.network.PlayerVoicePayload;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.server.ServerPlayerVoice;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import org.lwjgl.openal.AL10;

/** Exercises the transformed post pass and real voice-timing packets in a disposable world. */
public final class SurvivalBreathClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        var controllingAir = new AtomicBoolean();
        var air = new AtomicInteger(300);
        var audioProbes = new ArrayList<SoundInstance>();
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
                if (buffer == null || buffer.isClosed() || buffer.size() < 32
                        || (buffer.usage() & GpuBuffer.USAGE_COPY_DST) == 0)
                    throw new AssertionError("Dynamic lens uniform is not writable");
                access.abjection$updateVisionUniform(3.25f, .6f, 2f, .25f, .4f);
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
                if (mild.vignette() != 0f) throw new AssertionError("Air vignette began above ten percent");
                air.set(30);
                client.player.setAirSupply(30);
            });
            context.waitTicks(8);
            context.runOnClient(client -> {
                if (SurvivalVision.currentValues().vignette() != 0f)
                    throw new AssertionError("Air vignette began before the ten-percent boundary");
            });
            context.takeScreenshot("survival-breath-air-10pct");
            context.runOnClient(client -> {
                air.set(15);
                client.player.setAirSupply(15);
                SurvivalVision.request(client, new ArrayList<>(), .01f);
                float enteringVignette = SurvivalVision.currentValues().vignette();
                if (enteringVignette <= 0f || enteringVignette >= .5f)
                    throw new AssertionError("Half-air vignette snapped instead of fading in: " + enteringVignette);
            });
            context.waitFor(client -> SurvivalVision.currentValues().vignette() > .48f, 100);
            context.takeScreenshot("survival-breath-air-5pct");
            context.runOnClient(client -> {
                var mild = SurvivalVision.currentValues();
                air.set(0);
                client.player.setAirSupply(0);
                SurvivalVision.request(client, new ArrayList<>(), .01f);
                var entering = SurvivalVision.currentValues();
                if (entering.pixelSize() <= mild.pixelSize() || entering.pixelSize() >= 9f)
                    throw new AssertionError("Critical air transition snapped: " + mild + " -> " + entering);
            });
            context.waitFor(client -> SurvivalVision.currentValues().pixelSize() > 8.5f
                    && SurvivalVision.currentValues().vignette() > .98f, 100);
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
                float lens = nativeFov(client) / client.options.fov().get();
                if (lens <= 1f || Math.abs(lens - SurvivalVision.breathFovScale(SurvivalVision.breathPhase())) > .0001f)
                    throw new AssertionError("Native FoV did not follow the selected inhale: " + lens);
                if (channels(client, event) != 0) throw new AssertionError("Timing packet played duplicate audio");
            });
            world.getServer().runOnServer(server -> ServerPlayNetworking.send(
                    server.getPlayerList().getPlayers().getFirst(), new PlayerVoicePayload(clip.id(), 40, 2)));
            context.waitFor(client -> SurvivalVision.breathPhase() >= .5f, 40);
            context.waitTicks(4);
            context.runOnClient(client -> {
                if (SurvivalVision.breathPhase() <= .5f || SurvivalVision.breathPhase() > 1f)
                    throw new AssertionError("Exhale packet did not advance the second half-cycle");
                float lens = nativeFov(client) / client.options.fov().get();
                if (lens <= 1f || lens >= 1.012f
                        || Math.abs(lens - SurvivalVision.breathFovScale(SurvivalVision.breathPhase())) > .0001f)
                    throw new AssertionError("Native FoV did not return with the selected exhale: " + lens);
            });
            world.getServer().runOnServer(server -> ServerPlayNetworking.send(
                    server.getPlayerList().getPlayers().getFirst(), new PlayerVoicePayload(clip.id(), 40, 0)));
            context.waitFor(client -> SurvivalVision.breathPhase() < 0f, 40);
            context.runOnClient(client -> {
                if (channels(client, event) != 0) throw new AssertionError("Timing packet created an audio channel");
                if (Math.abs(nativeFov(client) / client.options.fov().get() - 1f) > .0001f)
                    throw new AssertionError("Cancelling the voice left a breathing FoV offset");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).adminSetVitals(1, 1, .59f, 1);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> exhaustionLoop() != null && client.getSoundManager().isActive(exhaustionLoop()), 80);
            context.waitTicks(3);
            float gentleGain = context.computeOnClient(client -> {
                var loop = exhaustionLoop();
                if (!loop.isLooping() || loop.volume() <= 0f || loop.volume() >= .01f)
                    throw new AssertionError("Supplied exhaustion loop did not begin quietly below 60%: " + loop.volume());
                return loop.volume();
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).adminSetVitals(1, 1, .30f, 1);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> exhaustionLoop() != null && exhaustionLoop().volume() > gentleGain + .03f, 100);
            context.runOnClient(client -> {
                if (channels(client, Identifier.parse("abjection:exhaustion_loop")) != 1)
                    throw new AssertionError("Exhaustion ambience overlapped instead of changing gain");
            });
            world.getServer().runOnServer(server ->
                    ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            context.waitFor(client -> exhaustionLoop() == null, 100);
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
            context.runOnClient(client -> {
                for (String id : new String[]{"minecraft:ui.button.click", "abjection:text_ping",
                        "abjection:heartbeat_monitor", "abjection:critical", "abjection:heartbeat",
                        "abjection:procedure_syringe_loop"}) audioProbes.add(loopProbe(client, id));
            });
            context.waitFor(client -> audioProbes.stream().allMatch(client.getSoundManager()::isActive), 80);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).survival().mental().adminSetMood(-1);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> SurvivalPerception.mood(client) <= -95, 80);
            context.waitFor(client -> hasEcho(client, audioProbes.get(4)) && hasEcho(client, audioProbes.get(5)), 80);
            context.runOnClient(client -> {
                for (int index = 0; index < 4; index++) {
                    if (hasEcho(client, audioProbes.get(index)))
                        throw new AssertionError("Clear UI/monitor/score gained an echo: " + audioProbes.get(index).getIdentifier());
                }
                // Also cover sounds first played while the distortion is already active.
                audioProbes.add(loopProbe(client, "minecraft:ui.button.click"));
                audioProbes.add(loopProbe(client, "abjection:heartbeat_monitor"));
                audioProbes.add(loopProbe(client, "abjection:stamina.insarabmale1.heavy.inhale_01"));
                audioProbes.add(loopProbe(client, "abjection:injury.secarabmale1.incapacitated_pain_07"));
            });
            context.waitFor(client -> audioProbes.stream().allMatch(client.getSoundManager()::isActive), 80);
            context.waitFor(client -> hasEcho(client, audioProbes.get(8)) && hasEcho(client, audioProbes.get(9)), 80);
            context.waitTicks(6);
            List<CompletableFuture<Float>> distortedPitches = context.computeOnClient(client ->
                    audioProbes.stream().map(sound -> nativePitch(client, sound)).toList());
            context.waitFor(client -> distortedPitches.stream().allMatch(CompletableFuture::isDone), 80);
            for (int index = 0; index < audioProbes.size(); index++) {
                float pitch = distortedPitches.get(index).join();
                boolean physical = index == 4 || index == 5;
                if (physical ? pitch >= .93f : Math.abs(pitch - 1f) > .001f)
                    throw new AssertionError("Unexpected native pitch for " + audioProbes.get(index).getIdentifier() + ": " + pitch);
            }
            context.runOnClient(client -> {
                for (int index : new int[]{0, 1, 2, 3, 6, 7}) {
                    if (hasEcho(client, audioProbes.get(index)))
                        throw new AssertionError("Protected sound gained a delayed echo: " + audioProbes.get(index).getIdentifier());
                }
            });
            world.getServer().runOnServer(server ->
                    ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            context.waitFor(client -> !SurvivalPerception.distorted(SurvivalPerception.mood(client))
                    && audioProbes.stream().noneMatch(sound -> hasEcho(client, sound)), 100);
            // Healing intentionally stops every heartbeat/monitor event in clearPresentation().
            // Preserve the other live probes so their native pitch restoration is still exercised.
            context.waitFor(client -> !client.getSoundManager().isActive(audioProbes.get(2))
                    && !client.getSoundManager().isActive(audioProbes.get(4))
                    && !client.getSoundManager().isActive(audioProbes.get(7)), 80);
            context.waitTicks(3);
            context.runOnClient(client -> {
                for (int index : new int[]{2, 4, 7}) {
                    audioProbes.set(index, loopProbe(client, audioProbes.get(index).getIdentifier().toString()));
                }
            });
            context.waitFor(client -> audioProbes.stream().allMatch(client.getSoundManager()::isActive), 80);
            List<CompletableFuture<Float>> restoredPitches = context.computeOnClient(client ->
                    audioProbes.stream().map(sound -> nativePitch(client, sound)).toList());
            context.waitFor(client -> restoredPitches.stream().allMatch(CompletableFuture::isDone), 80);
            for (var pitch : restoredPitches) {
                if (Math.abs(pitch.join() - 1f) > .001f) throw new AssertionError("Healing did not restore native pitch");
            }
            // This must be a real entity-bound voice emitted by the server, not a UI probe:
            // otherwise the actor UUID cancellation path would never be exercised.
            var actualVoice = new AtomicReference<SoundInstance>();
            var delayedVoiceEcho = new AtomicReference<SoundInstance>();
            var scream = Identifier.parse("abjection:injury.secarabmale1.incapacitated_pain_07");
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).survival().mental().adminSetMood(-1);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> SurvivalPerception.distorted(SurvivalPerception.mood(client)), 80);
            world.getServer().runOnServer(server -> MedicalInjurySounds.play(
                    server.getPlayerList().getPlayers().getFirst(), SoundEvent.createVariableRangeEvent(scream), 1f, 1f));
            context.waitFor(client -> {
                var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
                var voice = ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                        .filter(sound -> sound.getIdentifier().equals(scream) && sound instanceof EntityBoundSoundAccessor bound
                                && bound.abjection$actor().getUUID().equals(client.player.getUUID()) && engine.isActive(sound))
                        .findFirst().orElse(null);
                if (voice == null) return false;
                actualVoice.set(voice);
                return hasEcho(client, voice);
            }, 100);
            context.runOnClient(client -> {
                var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
                var echo = new DistortedEcho(actualVoice.get(), client.level);
                delayedVoiceEcho.set(echo);
                engine.playDelayed(echo, 100);
                if (!((SoundEngineAccessor) engine).abjection$queuedSounds().containsKey(echo))
                    throw new AssertionError("Regression did not arm a genuine pending voice echo");
            });
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.get(player).adminSetMode(BodySnapshot.Mode.UNCONSCIOUS);
                ServerMedicalSystem.syncNow(player);
            });
            context.waitFor(client -> ClientMedicalState.snapshot().mode() == BodySnapshot.Mode.UNCONSCIOUS
                    && !ActorVoicePlayback.allowed(actualVoice.get()) && channels(client, scream) == 0, 80);
            context.runOnClient(client -> {
                var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
                if (((SoundEngineAccessor) engine).abjection$queuedSounds().containsKey(delayedVoiceEcho.get()))
                    throw new AssertionError("Unconscious actor retained its delayed voice echo");
            });
            world.getServer().runOnServer(server ->
                    ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst()));
            context.waitFor(client -> ClientMedicalState.snapshot().mode() == BodySnapshot.Mode.CONSCIOUS, 80);
            context.waitTicks(105);
            context.runOnClient(client -> {
                if (channels(client, scream) != 0 || ActorVoicePlayback.allowed(actualVoice.get()))
                    throw new AssertionError("A cancelled scream or delayed echo replayed after waking");
            });
            System.out.println("DEPRESSION_AUDIO_NATIVE_PASS: gui_and_monitor_and_score_pitch_1;no_protected_echo;heartbeat_and_procedure_detuned_and_echoed;timed_voice_pitch_1_with_echo;new_sounds_protected;healed_pitch_and_echo_restored");
            System.out.println("SURVIVAL_BREATH_GPU_PASS: writable_native_postpass;fine_air_pixels;smooth_critical_transition;rendered_9px;air_vignette_zero_at10pct_half_at5pct_black_edges_at0;vignette_fades_in_and_out;recovered;inhale_exhale_native_camera_sync;no_duplicate_audio;supplied_loop_fades_without_overlap;female_burn_voice;repeated_damage_and_heal_no_overlap;unconscious_actor_stops_active_scream_and_echo;delayed_echo_removed_and_no_replay_on_wake");
        } finally {
            controllingAir.set(false);
            context.runOnClient(client -> {
                for (var sound : audioProbes) client.getSoundManager().stop(sound);
                SurvivalVision.reset();
            });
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

    private static MedicalLoopSound exhaustionLoop() {
        try {
            var field = MedicalClient.class.getDeclaredField("exhaustionAmbience");
            field.setAccessible(true);
            return (MedicalLoopSound) field.get(null);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static float nativeFov(Minecraft client) {
        try {
            var method = net.minecraft.client.Camera.class.getDeclaredMethod("calculateFov", float.class);
            method.setAccessible(true);
            return (float) method.invoke(client.gameRenderer.mainCamera(), 1f);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static SoundInstance loopProbe(Minecraft client, String id) {
        var sound = new SimpleSoundInstance(Identifier.parse(id), SoundSource.MASTER, .15f, 1f,
                RandomSource.create(), true, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
        client.getSoundManager().play(sound);
        return sound;
    }

    private static boolean hasEcho(Minecraft client, SoundInstance original) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                .anyMatch(sound -> sound instanceof DistortedEcho echo && echo.original() == original && engine.isActive(echo));
    }

    private static CompletableFuture<Float> nativePitch(Minecraft client, SoundInstance original) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        var handle = ((SoundEngineAccessor) engine).decayingAftermath$channels().get(original);
        if (handle == null) throw new AssertionError("No native audio channel: " + original.getIdentifier());
        var result = new CompletableFuture<Float>();
        handle.execute(channel -> {
            try {
                var source = channel.getClass().getDeclaredField("source");
                source.setAccessible(true);
                result.complete(AL10.alGetSourcef(source.getInt(channel), AL10.AL_PITCH));
            } catch (ReflectiveOperationException exception) { result.completeExceptionally(exception); }
        });
        return result;
    }

    private static long injuryChannels(Minecraft client) {
        var engine = ((SoundManagerAccessor) client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor) engine).decayingAftermath$channels().keySet().stream()
                .filter(sound -> sound.getIdentifier().getNamespace().equals("abjection")
                        && sound.getIdentifier().getPath().startsWith("injury.secarabfemale1.burn_death_"))
                .count();
    }
}
