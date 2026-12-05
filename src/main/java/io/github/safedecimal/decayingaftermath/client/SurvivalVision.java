package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class SurvivalVision {
    static final Identifier DYNAMIC = effectId("survival_dynamic");
    static final Identifier DEPRESSION = effectId("survival_depression");
    static final Identifier DEEP_DEPRESSION = effectId("survival_depression_deep");

    private static final SurvivalVisionState STATE = new SurvivalVisionState();
    private static final BreathVisualState BREATH = new BreathVisualState();
    private static volatile float breathPhase = -1f;

    private SurvivalVision() {}

    /** Supplies the current normalized breath-cycle phase (0..1); no cycle is generated here. */
    public static void setBreathPhase(float normalizedPhase) {
        breathPhase = Float.isFinite(normalizedPhase) ? Math.clamp(normalizedPhase, 0f, 1f) : -1f;
    }

    /** Disables breath-synchronous modulation and returns its contribution to neutral. */
    public static void clearBreath() {
        BREATH.reset();
        breathPhase = -1f;
    }

    public static void voiceClip(int phase, int durationTicks) {
        BREATH.start(phase, durationTicks);
        breathPhase = BREATH.phase();
    }

    public static void reset() {
        STATE.reset();
        clearBreath();
    }

    public static void request(Minecraft client, List<Identifier> effects, float elapsedSeconds) {
        float safeElapsed = Float.isFinite(elapsedSeconds) ? Math.clamp(elapsedSeconds, 0f, .25f) : 0f;
        var player = client.player;
        if (client.level == null || player == null || !player.isAlive() || player.isCreative() || player.isSpectator()
                || AftermathClient.active() || !ClientMedicalState.received()) {
            reset();
            return;
        } else {
            var body = ClientMedicalState.snapshot();
            VisionTarget target = target(body, player.getAirSupply(), player.getMaxAirSupply());
            STATE.setTarget(target.pixelSize(), target.pixelAmount(), target.blurRadius());
            if (body.mode() != BodySnapshot.Mode.CONSCIOUS || body.voluntarySleeping()
                    || body.cardiacArrest() || player.isUnderWater() || player.isSleeping()) clearBreath();
            else {
                BREATH.advance(client.isPaused() ? 0f : safeElapsed);
                breathPhase = BREATH.phase();
            }
            if (body.mode() != BodySnapshot.Mode.DEAD && !UnconsciousPresentationPolicy.hintsHidden(body)) {
                appendMood(effects, body);
            }
        }
        STATE.advance(safeElapsed);
        if (STATE.active()) effects.add(DYNAMIC);
    }

    static VisionTarget target(BodySnapshot body, int air, int maxAir) {
        if (body.mode() == BodySnapshot.Mode.DEAD || UnconsciousPresentationPolicy.hintsHidden(body)) {
            return VisionTarget.NEUTRAL;
        }

        float temperature = body.survival().temperature();
        float energy = body.energy();
        float oxygen = clamp(body.oxygen(), 0f, 1f);
        float remainingAir = maxAir > 0 ? clamp((float) air / maxAir, 0f, 1f) : 1f;

        float heatImpairment = temperature >= 40f ? 1f : temperature >= 38.2f ? 1f : 0f;
        float energyImpairment = energy <= .45f ? 1f : 0f;
        float heatStrong = temperature >= 40f ? 1f : 0f;
        float energyStrong = energy <= .16f ? 1f : 0f;
        float impairment = Math.max(heatImpairment, energyImpairment);
        float strong = Math.max(heatStrong, energyStrong);
        float pixelSize = 2f + 2f * impairment + 5f * strong;
        float pixelAmount = Math.max(impairment, strong);
        float blurRadius = 0f;

        float oxygenSeverity = clamp((.64f - oxygen) / .64f, 0f, 1f);
        float airSeverity = 1f - remainingAir;
        float breathSeverity = Math.max(oxygenSeverity, airSeverity);
        if (breathSeverity > 0f) {
            float easedSeverity = smoothstep(breathSeverity);
            float airPixelSize = 2f + 2f * easedSeverity;
            pixelAmount = Math.max(pixelAmount, .82f * easedSeverity);
            blurRadius = 3.5f * easedSeverity;

            // Reserve the existing 9px maximum for the final ~2% of vanilla air or near-zero med oxygen.
            float airCritical = 1f - smoothstep(remainingAir / .02f);
            float oxygenCritical = 1f - smoothstep(oxygen / .05f);
            float critical = Math.max(airCritical, oxygenCritical);
            pixelSize = Math.max(pixelSize, airPixelSize + (9f - airPixelSize) * critical);
            pixelAmount = pixelAmount + (1f - pixelAmount) * critical;
            blurRadius = blurRadius + (7f - blurRadius) * critical;
        }
        return new VisionTarget(pixelSize, pixelAmount, blurRadius);
    }

    static void appendMood(List<Identifier> effects, BodySnapshot body) {
        float mood = MedicalPhysiology.mood(body);
        if (mood <= -.65f) effects.add(DEEP_DEPRESSION);
        else if (mood <= -.25f || body.survival().depression().active()) effects.add(DEPRESSION);
    }

    static SurvivalVisionState.Values currentValues() { return STATE.current(); }
    static float breathPhase() { return breathPhase; }

    public static void updateDynamicUniform(SurvivalVisionPostPassAccess pass) {
        var values = STATE.current();
        pass.abjection$updateVisionUniform(values.pixelSize(), values.pixelAmount(), values.blurRadius(), breathPhase);
    }

    private static float smoothstep(float value) {
        float t = clamp(value, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static float clamp(float value, float min, float max) {
        return Float.isFinite(value) ? Math.clamp(value, min, max) : min;
    }

    private static Identifier effectId(String name) { return Identifier.fromNamespaceAndPath("abjection", name); }

    record VisionTarget(float pixelSize, float pixelAmount, float blurRadius) {
        private static final VisionTarget NEUTRAL = new VisionTarget(2f, 0f, 0f);
    }
}
