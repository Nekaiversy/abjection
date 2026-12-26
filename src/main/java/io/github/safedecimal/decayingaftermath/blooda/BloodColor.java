package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.medical.BleedProfile;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import net.minecraft.world.entity.LivingEntity;

/** Fresh RGB tint, calculated on the server. Drying and opacity are handled by the renderer. */
final class BloodColor {
    static final int DEFAULT = 0x791921;
    static final int SLIME = 0x65AC3B;
    private static final int ARTERIAL = 0x961D20, VENOUS = 0x591320;

    private BloodColor() {}

    static int player(BodySnapshot body, BleedProfile flow) {
        // Use the same flow contributions as BleedProfile.flow() for a mixed wound.
        double capillary = .55 * flow.capillary(), venous = flow.venous(), arterial = 1.6 * flow.arterial();
        double slow = capillary + venous;
        int base = slow > 0 ? mix(DEFAULT, VENOUS, venous / slow) : DEFAULT;
        if (arterial > 0) base = mix(base, ARTERIAL, arterial / (slow + arterial));
        var s = body.survival();
        return tint(base, body.oxygen(), s.hydration(), s.iron(), s.hemoglobin());
    }

    static int mob(LivingEntity mob, int stream) {
        int base = switch (stream) {
            case BloodDelta.ARTERY -> ARTERIAL;
            case BloodDelta.VEIN -> VENOUS;
            default -> DEFAULT;
        };
        // Mobs have an air reserve but no nutrition model. Keep the heat/water cue subtle.
        double air = Math.clamp((double) mob.getAirSupply() / Math.max(1, mob.getMaxAirSupply()), 0, 1);
        double hydration = mob.isInWater() ? 1 : mob.isOnFire() ? .55 : .9;
        return tint(base, air, hydration, 1, 1);
    }

    private static int tint(int base, double oxygen, double hydration, double iron, double hemoglobin) {
        // Less oxygen deepens the red. Less pigment softens saturation, dehydration darkens it.
        int red = mix(base, 0x370D19, .63 * (1 - oxygen));
        int diluted = mix(red, 0xAB5148, .28 * (1 - hemoglobin) + .08 * (1 - iron));
        return mix(diluted, 0x260A10, .24 * (1 - hydration));
    }

    static int aged(int rgb,long age) {
        return mix(rgb,0x260F0C,.83*Math.clamp(age/360.,0,1));
    }

    static int mix(int a, int b, double fractionOfB) {
        double t = Math.clamp(fractionOfB, 0, 1);
        return channel(a >> 16, b >> 16, t) << 16 | channel(a >> 8, b >> 8, t) << 8 | channel(a, b, t);
    }

    private static int channel(int a, int b, double t) {
        return (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
    }
}
