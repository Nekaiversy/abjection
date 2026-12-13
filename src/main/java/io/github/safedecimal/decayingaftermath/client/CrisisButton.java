package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.CrisisConfirmation;

/** Motion and hit testing in scaled GUI coordinates. A held mouse button counts only once. */
final class CrisisButton {
    static final long RISE_NANOS = 12_000_000_000L;
    private final CrisisConfirmation sequence = new CrisisConfirmation();
    private final long opened;
    private long frozenAt;
    private boolean held;

    record Rect(int x, int y, int width, int height) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + width && my >= y && my < y + height;
        }
    }

    record Frame(Rect rect, int count, long time) {}

    CrisisButton(long now) { opened = now; }

    int count(long now) { return sequence.count(now); }

    String label(long now) {
        return switch (count(now)) {
            case 0 -> "abjection.crisis.suicide";
            case 1 -> "abjection.crisis.sure";
            case 2 -> "abjection.crisis.confirm";
            default -> "abjection.crisis.sending";
        };
    }

    Rect rect(int width, int height, long now) {
        double t = Math.clamp(((count(now) == 0 ? now : frozenAt) - opened) / (double) RISE_NANOS, 0, 1);
        double eased = t * t * (3 - 2 * t);
        int w = Math.min(Math.max(1, width - 16), Math.clamp(width / 2, 174, 270));
        int h = Math.min(Math.max(1, height - 8), Math.clamp(height / 9, 32, 46));
        int start = Math.max(0, height - h - Math.max(8, height / 18));
        int y = (int) Math.round(start + ((height - h) / 2 - start) * eased);
        return new Rect((width - w) / 2, y, w, h);
    }

    Frame frame(int width, int height, long now) {
        return new Frame(rect(width, height, now), count(now), now);
    }

    int press(Frame visible, double x, double y, long now) {
        if (held || visible == null || !visible.rect.contains(x, y)) return 0;
        held = true;
        // Multiple press/release events can arrive between frames. Each prompt needs its own click.
        if (visible.count != count(now) || visible.count >= CrisisConfirmation.REQUIRED) return 0;
        int step = visible.count + 1;
        if (!sequence.press(step, now)) return 0;
        if (step == 1) frozenAt = visible.time;
        return step;
    }

    void release() { held = false; }
}
