package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import io.github.safedecimal.decayingaftermath.network.DeathBlackoutPayload;
import java.io.IOException;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** One playback per confirmed death, independent of the old player's medical HUD. */
final class DeathBlackout implements AutoCloseable {
    private final DeathBlackoutPayload payload;
    private final MedicalMusicSound score;
    private final long started;
    private boolean acknowledged, pendingSurprise;
    private DeathSurprise clip;
    private MedicalMusicSound clipAudio;
    private long clipStarted;

    DeathBlackout(DeathBlackoutPayload payload) {
        this.payload=payload;
        pendingSurprise=payload.surprise();
        score=MedicalMusicSound.start("death_music",false);
        started=System.nanoTime();
    }

    void tick(Minecraft client) {
        long now=System.nanoTime();
        long elapsed=(now-started)/1_000_000;
        if(pendingSurprise && elapsed>=2_000) {
            pendingSurprise=false;
            try {
                clip=new DeathSurprise();
                clipAudio=MedicalMusicSound.start("death_surprise",false,1);
                clipStarted=System.nanoTime();
            } catch(IOException ex) {
                DecayingAftermath.LOGGER.warn("Could not open death animation",ex);
            }
        }
        if(clip!=null && now-clipStarted>=DeathSurprise.DURATION_NANOS) stopClip();
        boolean duck=clip!=null || pendingSurprise && elapsed>=650;
        score.fadeTo(duck?.12f:.8f,.05);
        // A muted/absent channel must still show the whole scene. Wait for true EOF
        // when the stream starts late. The server also has a bounded fallback.
        if(!acknowledged && elapsed>=AftermathPolicy.DEATH_MILLIS && !client.getSoundManager().isActive(score)) {
            acknowledged=true;
            if(ClientPlayNetworking.canSend(DeathBlackoutPayload.TYPE))
                ClientPlayNetworking.send(payload);
        }
    }

    void draw(GuiGraphicsExtractor graphics) {
        if(clip==null) return;
        try {
            clip.draw(graphics,System.nanoTime()-clipStarted);
        } catch(IOException ex) {
            DecayingAftermath.LOGGER.warn("Could not decode death animation",ex);
            stopClip();
        }
    }

    private void stopClip() {
        if(clipAudio!=null) clipAudio.close();
        if(clip!=null) clip.close();
        clipAudio=null;
        clip=null;
    }

    @Override public void close() {
        stopClip();
        score.close();
    }
}
