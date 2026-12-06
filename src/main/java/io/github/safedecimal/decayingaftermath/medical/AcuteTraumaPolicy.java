package io.github.safedecimal.decayingaftermath.medical;

/** Acute external impacts may end a life immediately; passive deterioration still allows rescue. */
public final class AcuteTraumaPolicy {
    public static final float CATASTROPHIC_FALL = 40f;
    public static final float CATASTROPHIC_VITAL_HIT = 60f;

    private AcuteTraumaPolicy() {}

    public static boolean catastrophicHit(BodyPart part, float amount, DamageKind kind) {
        return (part == BodyPart.HEAD || part == BodyPart.TORSO)
                && Float.isFinite(amount) && amount >= CATASTROPHIC_VITAL_HIT
                && (kind == DamageKind.BLUNT || kind == DamageKind.FALL_IMPACT
                    || kind == DamageKind.PUNCTURE || kind == DamageKind.CUT || kind == DamageKind.EXPLOSION);
    }

    public static boolean catastrophicFall(float amount) {
        return Float.isFinite(amount) && amount >= CATASTROPHIC_FALL;
    }

    public static boolean alreadyCritical(BodySnapshot.Mode mode, float vital, float blood, float oxygen,
            int cardiacTicks) {
        return mode == BodySnapshot.Mode.LAST_STANDING || mode == BodySnapshot.Mode.DYING
                || cardiacTicks < 0 || vital <= .08f || blood <= .04f || oxygen <= .15f;
    }
}
