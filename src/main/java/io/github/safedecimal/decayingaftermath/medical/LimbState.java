package io.github.safedecimal.decayingaftermath.medical;

/** A chain retains its proximal prefix. Fracture bits share the existing limb healing clock. */
public record LimbState(int retained, int fractures) {
    public static final int UPPER = 1, JOINT = 2, LOWER = 4, END = 8;
    /** A hit with no reliable point on the limb, such as splash or explosion damage. */
    public static final int UNKNOWN = 0;
    public static final LimbState HEALTHY = new LimbState(3, 0);
    public static final LimbState ABSENT = new LimbState(0, 0);

    public LimbState {
        retained = Math.clamp(retained, 0, 3);
        fractures &= switch (retained) {
            case 0 -> 0;
            case 1 -> UPPER;
            case 2 -> UPPER | JOINT | LOWER;
            default -> 15;
        };
    }

    public static LimbState legacy(boolean amputated, boolean fractured) {
        return amputated ? ABSENT : fractured ? new LimbState(3, JOINT) : HEALTHY;
    }

    public boolean partial() { return retained == 1 || retained == 2; }
    public boolean canGrip() { return retained == 3 && fractures == 0; }
    public boolean containsSite(int site) { return site == UNKNOWN || (new LimbState(retained,site).fractures()!=0); }
    public int length() { return length(retained); }
    public static int length(int count) {
        return switch (count) { case 0 -> 0; case 1 -> 6; case 2 -> 10; default -> 12; };
    }

    /** Distances in skin pixels down the 12-pixel limb. A hit within one pixel of the hinge breaks the joint. */
    public static int site(BodyPart part, double height) {
        if (!Double.isFinite(height)) return JOINT;
        double y = part.isArm() ? (.80 - height) * 12 / .38 : (.42 - height) * 12 / .42;
        return y < 5 ? UPPER : y <= 7 ? JOINT : y < 10 ? LOWER : END;
    }

    public static BodyPart arm(boolean leftDominant, boolean offHand) {
        return leftDominant != offHand ? BodyPart.LEFT_ARM : BodyPart.RIGHT_ARM;
    }

    public static String locationKey(BodyPart part, int site) {
        String name = switch (site) {
            case UPPER -> part.isArm() ? "upper_arm" : "thigh";
            case JOINT -> part.isArm() ? "elbow" : "knee";
            case LOWER -> part.isArm() ? "forearm" : "shin";
            default -> part.isArm() ? "hand" : "foot";
        };
        return "abjection.segment." + name;
    }

    public int packed() { return retained | fractures << 2; }
    public static LimbState unpack(int bits) { return new LimbState(bits & 3, (bits >> 2) & 15); }
}
