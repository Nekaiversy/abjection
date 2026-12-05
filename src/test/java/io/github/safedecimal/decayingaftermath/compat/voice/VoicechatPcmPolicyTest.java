package io.github.safedecimal.decayingaftermath.compat.voice;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class VoicechatPcmPolicyTest {
    @Test void healthySpeakerUsesExactPassThrough() {
        var pcm = new short[] { Short.MIN_VALUE, -1200, 0, 1200, Short.MAX_VALUE };
        assertSame(pcm, new VoicechatPcmPolicy().process(pcm, 0, false));
    }

    @Test void impairmentAttenuatesAndFiltersWithoutClipping() {
        var policy = new VoicechatPcmPolicy();
        var pcm = new short[960];
        Arrays.fill(pcm, (short) 10_000);

        short[] result = policy.process(pcm, .5f, false);

        assertSame(pcm, result);
        assertTrue(Arrays.stream(toInts(result)).allMatch(sample -> sample >= 0 && sample <= 5_000));
        assertTrue(result[result.length - 1] > 0);
        assertTrue(result[result.length - 1] < 5_000);
    }

    @Test void sleepingAndUnconsciousVoiceOnlyLetsThroughOneFaintFrameOutOfEight() {
        var policy = new VoicechatPcmPolicy();
        var pcm = new short[960];
        Arrays.fill(pcm, (short) 10_000);
        int audibleFrames = 0;
        for (int i = 0; i < 16; i++) {
            short[] result = policy.process(pcm.clone(), 0, true);
            boolean audible = Arrays.stream(toInts(result)).anyMatch(sample -> sample != 0);
            if (audible) {
                audibleFrames++;
                assertTrue(Arrays.stream(toInts(result)).allMatch(sample -> sample >= 0 && sample <= 2_000));
            }
        }
        assertEquals(2, audibleFrames);
    }

    @Test void onlyTheMostSevereAwakeSpeechGetsDeterministicDroppedFrames() {
        var pcm = new short[16];
        Arrays.fill(pcm, (short) 1000);
        var mild = new VoicechatPcmPolicy();
        for (int i = 0; i < 8; i++) assertTrue(Arrays.stream(toInts(mild.process(pcm.clone(), .6f, false))).anyMatch(v -> v != 0));

        var severe = new VoicechatPcmPolicy();
        for (int i = 0; i < 4; i++) {
            boolean audible = Arrays.stream(toInts(severe.process(pcm.clone(), .9f, false))).anyMatch(v -> v != 0);
            assertEquals(i == 0, audible);
        }
    }

    private static int[] toInts(short[] values) {
        int[] result = new int[values.length];
        for (int i = 0; i < values.length; i++) result[i] = values[i];
        return result;
    }
}
