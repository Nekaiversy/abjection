package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.List;
import net.minecraft.resources.Identifier;

final class ConsciousnessVision {
    private static final Identifier DRIFT = Identifier.fromNamespaceAndPath("abjection", "consciousness_drift");
    private static final Identifier FAINT = Identifier.fromNamespaceAndPath("abjection", "unconscious_vision");
    private static final double CYCLE_SECONDS = 5.8;
    private double intensity, time;

    void advance(BodySnapshot body, boolean lastStandIntro, double seconds) {
        if (lastStandIntro || body.voluntarySleeping() || body.cardiacArrest()
                || body.mode() != BodySnapshot.Mode.CONSCIOUS) {
            reset();
            return;
        }
        double target = Math.clamp((.78 - body.consciousness()) / .56, 0, 1);
        double elapsed = Math.min(.10, seconds);
        intensity += (target - intensity) * -Math.expm1(-elapsed * 3);
        time = intensity < .02 ? 0 : (time + elapsed) % CYCLE_SECONDS;
    }

    void request(List<Identifier> effects, double blackoutRelief) {
        if (blackoutRelief > 0 || intensity >= .62) effects.add(FAINT);
        else if (intensity >= .12) effects.add(DRIFT);
    }

    double darkness(double seconds) { return pulse(intensity, time + seconds); }

    static double pulse(double intensity, double time) {
        if (intensity < .10) return 0;
        double duration = .55 + intensity * 2.35;
        double phase = time % CYCLE_SECONDS - 2.4;
        if (phase <= 0 || phase >= duration) return 0;
        double fade = Math.clamp(Math.min(phase, duration - phase) / .42, 0, 1);
        return intensity * .82 * fade * fade * (3 - 2 * fade);
    }

    void reset() { intensity = time = 0; }
}
