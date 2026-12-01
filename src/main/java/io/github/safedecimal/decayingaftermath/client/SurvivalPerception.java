package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.level.dimension.DimensionType;
import org.joml.Vector3f;

public final class SurvivalPerception {
    public static final RenderStateDataKey<Boolean> BRIGHT_SKY = RenderStateDataKey.create();

    private SurvivalPerception() {}

    public static int mood(Minecraft client) {
        if (client == null || client.level == null || client.player == null || !client.player.isAlive()
                || client.player.isCreative() || client.player.isSpectator() || AftermathClient.active()
                || !ClientMedicalState.received()) return 0;
        var body = ClientMedicalState.snapshot();
        if (body.mode() == BodySnapshot.Mode.DEAD) return 0;
        return Math.round(MedicalPhysiology.mood(body) * 100f);
    }

    public static boolean distorted(int mood) {
        return mood <= -80;
    }

    public static float detune(float pitch, int mood, double seconds, boolean echo) {
        if (!distorted(mood)) return pitch;
        float severity = Math.clamp((-80 - mood) / 20f, 0, 1);
        float flutter = (float) (Math.sin(seconds * 7.7) * .043 + Math.sin(seconds * 15.4) * .018);
        return Mth.clamp(pitch * ((echo ? 1.16f + severity * .06f : .86f - severity * .08f) + flutter), .5f, 2f);
    }

    static float skyGlow(int mood) {
        return mood > -95 ? 0f : .78f + .22f * Math.clamp((-95 - mood) / 5f, 0, 1);
    }

    static void brightenSky(SkyRenderState sky, int mood) {
        float glow = skyGlow(mood);
        boolean bright = glow > 0 && sky.skybox == DimensionType.Skybox.OVERWORLD && sky.skyColor != null;
        sky.setData(BRIGHT_SKY, bright);
        if (!bright) return;
        sky.skyColor = new Vector3f(sky.skyColor).lerp(new Vector3f(1f, .98f, .88f), glow);
        sky.starBrightness *= 1f - glow;
        sky.shouldRenderDarkDisc = false;
    }
}
