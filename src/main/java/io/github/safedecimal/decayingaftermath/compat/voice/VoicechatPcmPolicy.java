package io.github.safedecimal.decayingaftermath.compat.voice;

/** Applies an intentionally small, deterministic microphone effect to impaired speakers. */
public final class VoicechatPcmPolicy {
    private static final double SAMPLE_RATE = 48_000.0;
    private static final int MAX_IMPAIRED_PACKET_SAMPLES = 5760;
    private long packetIndex;
    private double lowPassState;

    /**
     * Transforms one 48 kHz mono PCM frame. Severity is clamped to [0, 1]. Sleeping or
     * unconscious speakers remain faintly audible as one filtered frame out of eight.
     * The same instance must process successive frames from one speaker to retain filter
     * continuity. Processing mutates and returns the decoded buffer, avoiding a PCM array
     * allocation per packet; the healthy path returns it unchanged.
     */
    public short[] process(short[] pcm, float severity, boolean sleepingOrUnconscious) {
        if (pcm == null) throw new NullPointerException("pcm");
        if (pcm.length > MAX_IMPAIRED_PACKET_SAMPLES) throw new IllegalArgumentException("Unexpected PCM frame size");
        float level = Float.isFinite(severity) ? Math.clamp(severity, 0f, 1f) : 0f;
        if (level <= 0f && !sleepingOrUnconscious) {
            lowPassState = 0;
            packetIndex = 0;
            return pcm;
        }

        long index = packetIndex++;
        if (sleepingOrUnconscious && index % 8 != 0) {
            java.util.Arrays.fill(pcm, (short) 0);
            lowPassState = 0;
            return pcm;
        }
        if (!sleepingOrUnconscious && level >= .85f && index % 4 != 0) {
            java.util.Arrays.fill(pcm, (short) 0);
            lowPassState = 0;
            return pcm;
        }

        double effectiveSeverity = sleepingOrUnconscious ? 1.0 : level;
        double gain = .82 - .67 * effectiveSeverity;
        double cutoffHz = 8_000.0 - 7_200.0 * effectiveSeverity;
        double alpha = 1.0 - Math.exp(-2.0 * Math.PI * cutoffHz / SAMPLE_RATE);
        for (int i = 0; i < pcm.length; i++) {
            lowPassState += alpha * (pcm[i] - lowPassState);
            pcm[i] = (short) Math.round(Math.clamp(lowPassState * gain, Short.MIN_VALUE, Short.MAX_VALUE));
        }
        return pcm;
    }

    public void reset() {
        packetIndex = 0;
        lowPassState = 0;
    }
}
