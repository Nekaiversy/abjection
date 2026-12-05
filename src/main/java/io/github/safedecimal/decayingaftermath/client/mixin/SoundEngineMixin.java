package io.github.safedecimal.decayingaftermath.client.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import io.github.safedecimal.decayingaftermath.client.ClientMedicalState;
import io.github.safedecimal.decayingaftermath.client.ActorVoicePlayback;
import io.github.safedecimal.decayingaftermath.client.DepressionSoundPolicy;
import io.github.safedecimal.decayingaftermath.client.DistortedEcho;
import io.github.safedecimal.decayingaftermath.client.SurvivalPerception;
import io.github.safedecimal.decayingaftermath.client.UnconsciousPresentationPolicy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A fainted player must not hear chickens, mining, records or any other world sound.
 * Returning NOT_STARTED keeps the instance out of the channel map entirely, so no
 * half-muted playback survives the blackout.
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
    @Shadow @Final private Map<SoundInstance, ChannelAccess.ChannelHandle> instanceToChannel;
    @Shadow @Final private Map<SoundInstance, Integer> queuedSounds;
    @Shadow public abstract void playDelayed(SoundInstance sound, int delay);
    @Shadow private float calculatePitch(SoundInstance sound) { throw new AssertionError(); }
    @Unique private boolean abjection$wasDistorted;
    @Unique private final List<DistortedEcho> abjection$nextEchoes = new ArrayList<>();

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void decayingAftermath$refuseWorldWhileFainted(SoundInstance instance,
            CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (!ActorVoicePlayback.allowed(instance) || !UnconsciousPresentationPolicy.keepsPlaybackNow(instance)) {
            cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
            return;
        }
        if (instance != null && !(instance instanceof DistortedEcho)) {
            String path = instance.getIdentifier().getPath();
            if ("ambient.cave".equals(path)) {
                ClientMedicalState.reportCaveSound();
            }
        }
    }

    @Inject(method = "calculatePitch", at = @At("RETURN"), cancellable = true)
    private void abjection$detune(SoundInstance sound, CallbackInfoReturnable<Float> cir) {
        if (!DepressionSoundPolicy.detunesPitch(sound)) return;
        int mood = SurvivalPerception.mood(Minecraft.getInstance());
        if (SurvivalPerception.distorted(mood)) {
            cir.setReturnValue(SurvivalPerception.detune(cir.getReturnValueF(), mood,
                    (System.nanoTime() % 60_000_000_000L) / 1_000_000_000.0, sound instanceof DistortedEcho));
        }
    }

    @Inject(method = "play", at = @At("RETURN"))
    private void abjection$echoNewSound(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (cir.getReturnValue() == SoundEngine.PlayResult.NOT_STARTED || sound instanceof DistortedEcho
                || !DepressionSoundPolicy.affected(sound)) return;
        var client = Minecraft.getInstance();
        if (SurvivalPerception.distorted(SurvivalPerception.mood(client))) abjection$queueEcho(sound, client);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void abjection$updatePlayingSounds(boolean paused, CallbackInfo ci) {
        var client = Minecraft.getInstance();
        boolean distorted = SurvivalPerception.distorted(SurvivalPerception.mood(client));
        if (abjection$wasDistorted != distorted) {
            abjection$wasDistorted = distorted;
            for (var entry : instanceToChannel.entrySet()) {
                SoundInstance sound = entry.getKey();
                if (sound instanceof DistortedEcho || !DepressionSoundPolicy.affected(sound)) continue;
                if (distorted) abjection$queueEcho(sound, client);
                if (!(sound instanceof TickableSoundInstance)) {
                    float pitch = calculatePitch(sound);
                    entry.getValue().execute(channel -> channel.setPitch(pitch));
                }
            }
        }
        if (distorted) {
            for (DistortedEcho echo : abjection$nextEchoes) {
                if (!echo.isStopped()) playDelayed(echo, 4);
            }
        }
        abjection$nextEchoes.clear();
    }

    @Inject(method = "stopAll", at = @At("HEAD"))
    private void abjection$stopPendingEchoes(CallbackInfo ci) {
        abjection$nextEchoes.clear();
    }

    @Unique
    private void abjection$queueEcho(SoundInstance sound, Minecraft client) {
        if (!DepressionSoundPolicy.affected(sound) || sound.getSound() == null) return;
        int echoCount = abjection$nextEchoes.size();
        for (DistortedEcho echo : abjection$nextEchoes) if (echo.original() == sound) return;
        for (SoundInstance queued : queuedSounds.keySet()) {
            if (queued instanceof DistortedEcho echo) {
                if (echo.original() == sound) return;
                echoCount++;
            }
        }
        for (SoundInstance playing : instanceToChannel.keySet()) {
            if (playing instanceof DistortedEcho echo) {
                if (echo.original() == sound) return;
                echoCount++;
            }
        }
        if (echoCount < 24) abjection$nextEchoes.add(new DistortedEcho(sound, client.level));
    }
}
