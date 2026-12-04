package io.github.safedecimal.decayingaftermath.client;

/** Deterministic, frame-rate-independent glyph choreography for interaction feedback. */
public final class CinematicThought {
    public static final double GLYPH_INTERVAL = .034;
    public static final double GLYPH_SETTLE = .24;
    public static final double HOLD_SECONDS = 3.1;
    public static final double FADE_SECONDS = .65;
    private String[] glyphs = new String[0];
    private double[] starts = new double[0];
    private double time;
    private double finish;

    public record Glyph(String text, double alpha, double xOffset, double yOffset,
                        double scale, double flash) {}

    public void begin(String message) {
        reset();
        if (message == null || message.isBlank()) return;
        glyphs = message.codePoints().limit(256).mapToObj(Character::toString).toArray(String[]::new);
        starts = new double[glyphs.length];
        double next = .02;
        for (int i = 0; i < glyphs.length; i++) {
            starts[i] = next;
            int cp = glyphs[i].codePointAt(0);
            next += GLYPH_INTERVAL + (i % 4) * .002;
            if (cp == ',' || cp == ';' || cp == ':') next += .07;
            if (cp == '.' || cp == '!' || cp == '?') next += .11;
        }
        finish = starts[glyphs.length - 1] + GLYPH_SETTLE + HOLD_SECONDS + FADE_SECONDS;
    }

    /** True once per advance when one or more newly arriving visible glyphs need the thought voice. */
    public boolean advance(double seconds) {
        if (!Double.isFinite(seconds) || seconds <= 0 || !active()) return false;
        double previous = time;
        time += seconds;
        boolean sound = false;
        for (int i = 0; i < starts.length; i++) {
            if (starts[i] > previous && starts[i] <= time && !glyphs[i].isBlank()) sound = true;
        }
        return sound;
    }

    public Glyph glyph(int index, double partialSeconds) {
        String text = glyphs[index];
        double at = time + (Double.isFinite(partialSeconds) ? Math.clamp(partialSeconds, 0, .05) : 0);
        double age = at - starts[index];
        if (age <= 0) return new Glyph(text, 0, 0, 0, 1, 0);
        double progress = Math.clamp(age / GLYPH_SETTLE, 0, 1);
        double remaining = 1 - progress;
        double ease = 1 - remaining * remaining * remaining;
        double alpha = Math.min(1, progress * 4.5) * Math.clamp((finish - at) / FADE_SECONDS, 0, 1);
        // Each glyph begins slightly displaced, flashes, then settles into a stable baseline.
        double side = (index & 1) == 0 ? -1 : 1;
        double x = side * remaining * remaining * (1.5 + index % 3);
        double y = -5.5 * remaining * remaining + Math.sin(progress * Math.PI * 2) * remaining * .7;
        return new Glyph(text, alpha, x, y, .92 + .08 * ease, Math.pow(remaining, 2));
    }

    public String text() { return String.join("", glyphs); }
    public String text(int index) { return glyphs[index]; }
    public int size() { return glyphs.length; }
    public boolean active() { return glyphs.length != 0 && time < finish; }
    public double elapsed() { return time; }
    public double duration() { return finish; }
    public void reset() { glyphs = new String[0]; starts = new double[0]; time = finish = 0; }
}
