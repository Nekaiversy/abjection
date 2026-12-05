package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeechImpairmentPolicyTest {
    private static BodySnapshot withVitals(BodySnapshot source, float condition, float blood, float oxygen,
            float consciousness, BodySnapshot.Mode mode, boolean sleeping) {
        return new BodySnapshot(condition, blood, oxygen, source.pain(), source.drug(), source.bpm(), mode,
                source.consciousnessProgress(), source.energy(), consciousness, source.parts(), source.survival(),
                source.bloodGroup(), source.cardiacTicks(), source.brainHealth(), sleeping, source.sleepProgress());
    }

    @Test void healthyAwakeSpeechIsUnchangedAndSeverityGrowsWithCriticalConsciousnessLoss() {
        var healthy = new BodyModel().snapshot();
        assertEquals(0f, SpeechImpairmentPolicy.severity(healthy));
        assertFalse(SpeechImpairmentPolicy.sleepingOrUnconscious(healthy));
        assertEquals("I can still understand this.",
                SpeechImpairmentPolicy.distort("I can still understand this.", healthy, 42));

        var critical = withVitals(healthy, .30f, .20f, .20f, .80f, BodySnapshot.Mode.CONSCIOUS, false);
        var lessConscious = withVitals(healthy, .30f, .20f, .20f, .40f, BodySnapshot.Mode.CONSCIOUS, false);
        var nearUnconscious = withVitals(healthy, .30f, .20f, .20f, .16f, BodySnapshot.Mode.CONSCIOUS, false);
        assertTrue(SpeechImpairmentPolicy.severity(critical) > 0);
        assertTrue(SpeechImpairmentPolicy.severity(lessConscious) > SpeechImpairmentPolicy.severity(critical));
        assertTrue(SpeechImpairmentPolicy.severity(nearUnconscious) > SpeechImpairmentPolicy.severity(lessConscious));
    }

    @Test void seededDistortionIsRepeatableAndIncreasesAsConsciousnessFalls() {
        var healthy = new BodyModel().snapshot();
        var mild = withVitals(healthy, .4f, .25f, .3f, .65f, BodySnapshot.Mode.CONSCIOUS, false);
        var severe = withVitals(healthy, .15f, .12f, .10f, .20f, BodySnapshot.Mode.CONSCIOUS, false);
        String message = "Please help me, I can hear you!";
        String mildOnce = SpeechImpairmentPolicy.distort(message, mild, 987654321);
        String severeOnce = SpeechImpairmentPolicy.distort(message, severe, 987654321);
        assertEquals(mildOnce, SpeechImpairmentPolicy.distort(message, mild, 987654321));
        assertEquals(severeOnce, SpeechImpairmentPolicy.distort(message, severe, 987654321));
        assertTrue(distortedLetterCount(message, severeOnce) > distortedLetterCount(message, mildOnce));
        assertFalse(mildOnce.contains("_"));
        assertFalse(severeOnce.contains("_"));
        assertEquals(message, SpeechImpairmentPolicy.distort(message, healthy, 987654321));
    }

    @Test void onlySleepUsesStrictCharacterMaskWhileUnconsciousSpeechUsesOtherGlyphs() {
        var healthy = new BodyModel().snapshot();
        var asleep = withVitals(healthy, 1, 1, 1, 1, BodySnapshot.Mode.CONSCIOUS, true);
        var unconscious = withVitals(healthy, 1, 1, 1, .1f, BodySnapshot.Mode.UNCONSCIOUS, false);
        assertTrue(SpeechImpairmentPolicy.sleepingOrUnconscious(asleep));
        assertTrue(SpeechImpairmentPolicy.sleepingOrUnconscious(unconscious));
        assertEquals("____+_-_:_!_", SpeechImpairmentPolicy.distort("abc + - : !x", asleep, 3));
        String unconsciousSpeech = SpeechImpairmentPolicy.distort("abc + - : !x", unconscious, 3);
        assertFalse(unconsciousSpeech.contains("_"));
        assertTrue(distortedLetterCount("abc + - : !x", unconsciousSpeech) >= 3);
        assertNonlettersPreserved("abc + - : !x", unconsciousSpeech);
        assertEquals("____+_-_:_!_", SpeechImpairmentPolicy.distort("abc + - : !x", healthy, 3, true));
    }

    @Test void commandsAndNonlettersAreNeverDamaged() {
        var asleep = withVitals(new BodyModel().snapshot(), 0, 0, 0, 0,
                BodySnapshot.Mode.UNCONSCIOUS, false);
        assertEquals("/say keep this command intact", SpeechImpairmentPolicy.distort("/say keep this command intact", asleep, 1));
        assertEquals("  /heal me", SpeechImpairmentPolicy.distort("  /heal me", asleep, 1));
        var critical = withVitals(new BodyModel().snapshot(), .1f, .1f, .1f, .2f,
                BodySnapshot.Mode.CONSCIOUS, false);
        String distorted = SpeechImpairmentPolicy.distort("abc + - : ! _ 123", critical, 0);
        assertNonlettersPreserved("abc + - : ! _ 123", distorted);
    }

    @Test void maskingALetterAlsoMasksItsDecomposedCombiningMarks() {
        var severe = withVitals(new BodyModel().snapshot(), .05f, .05f, .05f, .15f,
                BodySnapshot.Mode.DYING, false);
        String decomposed = "e\u0301";
        boolean sawDistortedLetter = false;
        for (long seed = 0; seed < 100; seed++) {
            String distorted = SpeechImpairmentPolicy.distort(decomposed, severe, seed);
            if (!distorted.equals(decomposed)) {
                sawDistortedLetter = true;
                assertEquals(2, distorted.codePointCount(0, distorted.length()));
                assertFalse(distorted.contains("_"));
                assertTrue(isDistortionGlyph(distorted.codePointAt(0)));
                assertTrue(isDistortionGlyph(distorted.codePointAt(Character.charCount(distorted.codePointAt(0)))));
            } else {
                assertEquals(decomposed, distorted);
            }
        }
        assertTrue(sawDistortedLetter);
    }

    private static int distortedLetterCount(String original, String result) {
        int[] source = original.codePoints().toArray();
        int[] changed = result.codePoints().toArray();
        assertEquals(source.length, changed.length);
        int count = 0;
        for (int i = 0; i < source.length; i++) {
            if (Character.isLetter(source[i]) && source[i] != changed[i]) count++;
        }
        return count;
    }

    private static boolean isDistortionGlyph(int codePoint) {
        return "!?*#%&+/:~".indexOf(codePoint) >= 0;
    }

    private static void assertNonlettersPreserved(String original, String distorted) {
        int[] source = original.codePoints().toArray();
        int[] changed = distorted.codePoints().toArray();
        assertEquals(source.length, changed.length);
        for (int i = 0; i < source.length; i++) {
            if (!Character.isLetter(source[i]) && !isCombiningMark(source[i])) {
                assertEquals(source[i], changed[i], "non-letter at code point " + i);
            }
        }
    }

    private static boolean isCombiningMark(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }
}
