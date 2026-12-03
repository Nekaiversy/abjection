package io.github.safedecimal.decayingaftermath.client;

import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.sounds.SoundSource;

/** Real audio playback across two 22.29 second EOFs and an externally lost channel. */
public final class ExhaustionAudioClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        var owned = new AtomicReference<MedicalMusicSound>();
        context.runOnClient(c -> ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var sound = owned.get();
            if (sound != null && sound.finished(.05)) throw new AssertionError("Owned exhaustion loop ended");
        }));
        double music = context.computeOnClient(c -> c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).get());
        double master = context.computeOnClient(c -> c.options.getSoundSourceOptionInstance(SoundSource.MASTER).get());
        try (var world = context.worldBuilder().create()) {
            context.waitFor(c -> c.player != null && ClientMedicalState.received());
            var sound = context.computeOnClient(c -> {
                c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(1d);
                c.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1d);
                var loop = MedicalMusicSound.start("exhausted_drone", true, .12f);
                owned.set(loop);
                return loop;
            });
            context.waitFor(c -> c.getSoundManager().isActive(sound));
            long started = System.nanoTime();
            int eofChecks = 0;
            while ((System.nanoTime() - started) / 1_000_000_000d < 47) {
                context.waitTicks(10);
                double elapsed = (System.nanoTime() - started) / 1_000_000_000d;
                if ((eofChecks == 0 && elapsed > 24) || (eofChecks == 1 && elapsed > 46)) {
                    context.runOnClient(c -> {
                        if (!sound.isLooping() || !c.getSoundManager().isActive(sound))
                            throw new AssertionError("Exhaustion lost playback after EOF");
                    });
                    eofChecks++;
                }
            }
            if (eofChecks != 2) throw new AssertionError("Did not cross two real EOFs");
            context.runOnClient(c -> c.getSoundManager().stop(sound));
            context.waitFor(c -> !c.getSoundManager().isActive(sound));
            context.waitFor(c -> c.getSoundManager().isActive(sound));
            context.runOnClient(c -> { owned.set(null); sound.close(); });
            context.waitTicks(40);
            context.runOnClient(c -> {
                if (c.getSoundManager().isActive(sound)) throw new AssertionError("Closed loop restarted");
            });
            System.out.println("REAL_EXHAUSTION_AUDIO_PASS: two_real_EOFs; channel_recovery; explicit_stop");
        } finally {
            context.runOnClient(c -> {
                var sound = owned.getAndSet(null);
                if (sound != null) sound.close();
                c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(music);
                c.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(master);
            });
        }
    }
}
