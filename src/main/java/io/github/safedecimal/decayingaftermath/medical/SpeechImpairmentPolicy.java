package io.github.safedecimal.decayingaftermath.medical;

import java.util.Objects;

/** Pure speech impairment policy shared by chat and voice integrations. */
public final class SpeechImpairmentPolicy {
    private static final float CRITICAL_CONDITION = .65f;
    private static final float CRITICAL_BLOOD = .35f;
    private static final float CRITICAL_OXYGEN = .40f;
    private static final float MIN_CRITICAL_VITAL = .05f;
    private static final float CONSCIOUSNESS_THRESHOLD = .90f;
    private static final float MIN_CONSCIOUSNESS = .15f;
    private static final float MAX_DISTORTION_CHANCE = 1f;
    private static final String DISTORTION_GLYPHS = "!?*#%&+/:~";

    private SpeechImpairmentPolicy() {}

    /** Returns a stable 0..1 impairment level; sleeping uses the separate full-mask rule. */
    public static float severity(BodySnapshot body) {
        Objects.requireNonNull(body, "body");

        float criticality = Math.max(
                below(body.condition(), CRITICAL_CONDITION, MIN_CRITICAL_VITAL),
                Math.max(below(body.blood(), CRITICAL_BLOOD, MIN_CRITICAL_VITAL),
                        below(body.oxygen(), CRITICAL_OXYGEN, MIN_CRITICAL_VITAL)));
        if (body.mode() == BodySnapshot.Mode.LAST_STANDING) criticality = Math.max(criticality, .65f);
        if (body.mode() == BodySnapshot.Mode.DYING) criticality = Math.max(criticality, .85f);
        if (body.mode() == BodySnapshot.Mode.UNCONSCIOUS) criticality = 1f;
        if (body.cardiacArrest()) criticality = 1f;

        float impairedConsciousness = below(body.consciousness(), CONSCIOUSNESS_THRESHOLD, MIN_CONSCIOUSNESS);
        return Math.clamp(Math.max(criticality * (.25f + .75f * impairedConsciousness),
                impairedConsciousness * .18f), 0f, 1f);
    }

    /** Medical sleep and unconsciousness remain severely impaired for the voice adapter. */
    public static boolean sleepingOrUnconscious(BodySnapshot body) {
        Objects.requireNonNull(body, "body");
        return body.voluntarySleeping() || body.mode() == BodySnapshot.Mode.UNCONSCIOUS;
    }

    private static boolean sleeping(BodySnapshot body) {
        return body.voluntarySleeping();
    }

    /** Deterministic display-only distortion; the message's signed source text is never modified. */
    public static String distort(String message, BodySnapshot body, long seed) {
        return distort(message, body, seed, false);
    }

    /** Adapter overload for external sleep states, such as vanilla bed sleeping. */
    public static String distort(String message, BodySnapshot body, long seed, boolean externallySleeping) {
        Objects.requireNonNull(message, "message");
        Objects.requireNonNull(body, "body");
        if (isCommand(message)) return message;
        if (externallySleeping || sleeping(body)) return sleepingMask(message);

        float level = severity(body);
        if (level <= 0f) return message;
        float distortionChance = level * MAX_DISTORTION_CHANCE;
        StringBuilder result = new StringBuilder(message.length());
        long state = seed ^ ((long) message.hashCode() * 0x9E3779B97F4A7C15L);
        for (int offset = 0; offset < message.length();) {
            int codePoint = message.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (!Character.isLetter(codePoint)) {
                result.appendCodePoint(codePoint);
                continue;
            }
            state += 0x9E3779B97F4A7C15L;
            long mixed = mix64(state);
            float sample = (mixed >>> 40) * 0x1.0p-24f;
            boolean distorted = sample < distortionChance;
            if (distorted) {
                int glyph = (int) (mixed & 0x7fffffffL) % DISTORTION_GLYPHS.length();
                result.append(DISTORTION_GLYPHS.charAt(glyph));
            }
            else result.appendCodePoint(codePoint);
            if (distorted) {
                // Do not leave decomposed accents visibly floating over a replacement glyph.
                while (offset < message.length()) {
                    int mark = message.codePointAt(offset);
                    if (!isCombiningMark(mark)) break;
                    int glyph = (int) (mix64(state ^ mark) & 0x7fffffffL) % DISTORTION_GLYPHS.length();
                    result.append(DISTORTION_GLYPHS.charAt(glyph));
                    offset += Character.charCount(mark);
                }
            }
        }
        return result.toString();
    }

    private static boolean isCombiningMark(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static String sleepingMask(String message) {
        StringBuilder result = new StringBuilder(message.length());
        message.codePoints().forEach(codePoint -> result.appendCodePoint(
                allowedWhileSleeping(codePoint) ? codePoint : '_'));
        return result.toString();
    }

    private static boolean allowedWhileSleeping(int codePoint) {
        return codePoint == '+' || codePoint == '-' || codePoint == ':' || codePoint == '!'
                || codePoint == '_';
    }

    private static boolean isCommand(String message) {
        for (int i = 0; i < message.length(); i++) {
            if (!Character.isWhitespace(message.charAt(i))) return message.charAt(i) == '/';
        }
        return false;
    }

    private static float below(float value, float threshold, float severe) {
        return Math.clamp((threshold - value) / (threshold - severe), 0f, 1f);
    }

    private static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
