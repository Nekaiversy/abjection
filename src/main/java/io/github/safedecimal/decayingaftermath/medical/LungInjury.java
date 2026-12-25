package io.github.safedecimal.decayingaftermath.medical;

/** Reversible loss of ventilation on each side, separate from tissue damage and general chest trauma. */
public record LungInjury(float left, float right) {
    public static final LungInjury NONE = new LungInjury(0, 0);

    public LungInjury {
        if (!Float.isFinite(left) || !Float.isFinite(right)) throw new IllegalArgumentException("Non-finite lung injury");
        left = Math.clamp(left, 0, 1);
        right = Math.clamp(right, 0, 1);
    }

    public boolean active() { return left > 0 || right > 0; }

    public float loss(OrganType organ) {
        return switch (organ) {
            case LEFT_LUNG -> left;
            case RIGHT_LUNG -> right;
            default -> 0;
        };
    }

    public float ventilation(float leftHealth, float rightHealth) {
        return (leftHealth * (1 - left) + rightHealth * (1 - right)) * .5f;
    }

    LungInjury puncture(OrganType organ, float amount) {
        float loss = .70f + (amount - 4) * .05f;
        return switch (organ) {
            case LEFT_LUNG -> new LungInjury(left + loss, right);
            case RIGHT_LUNG -> new LungInjury(left, right + loss);
            default -> throw new IllegalArgumentException("Expected a lung");
        };
    }

    LungInjury advance(boolean draining) {
        if (!active() || !draining && (left == 0 || left == 1) && (right == 0 || right == 1)) return this;
        float delta = draining ? -.003f : .0015f;
        return new LungInjury(left > 0 ? left + delta : 0, right > 0 ? right + delta : 0);
    }
}
