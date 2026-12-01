package io.github.safedecimal.decayingaftermath.client;

import java.util.List;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class SurvivalVision {
    static final Identifier PIXELS = effectId("survival_pixels");
    static final Identifier STRONG_PIXELS = effectId("survival_pixels_strong");
    static final Identifier AIR_BLUR = effectId("survival_air_blur");
    static final Identifier DEPRESSION = effectId("survival_depression");
    static final Identifier DEEP_DEPRESSION = effectId("survival_depression_deep");

    private SurvivalVision() {}

    public static void request(Minecraft client, List<Identifier> effects) {
        var player = client.player;
        if (client.level == null || player == null || !player.isAlive() || player.isCreative() || player.isSpectator()
                || AftermathClient.active() || !ClientMedicalState.received()) return;
        append(effects, ClientMedicalState.snapshot(), player.getAirSupply(), player.getMaxAirSupply());
    }

    static void append(List<Identifier> effects, BodySnapshot body, int air, int maxAir) {
        if (body.mode() == BodySnapshot.Mode.DEAD || UnconsciousPresentationPolicy.hintsHidden(body)) return;
        float temperature = body.survival().temperature();
        float oxygen = body.oxygen();
        float remainingAir = maxAir > 0 ? (float) air / maxAir : 1f;
        boolean shortOfBreath = oxygen < .64f || remainingAir < .25f;
        boolean strong = temperature >= 40f || body.energy() <= .16f || oxygen < .48f || remainingAir <= .08f;
        boolean impaired = temperature >= 38.2f || body.energy() <= .45f || shortOfBreath;
        float mood = MedicalPhysiology.mood(body);
        if (mood <= -.65f) effects.add(DEEP_DEPRESSION);
        else if (mood <= -.25f || body.survival().depression().active()) effects.add(DEPRESSION);
        if (shortOfBreath) effects.add(AIR_BLUR);
        if (impaired) effects.add(strong ? STRONG_PIXELS : PIXELS);
    }

    private static Identifier effectId(String name) { return Identifier.fromNamespaceAndPath("abjection", name); }
}
