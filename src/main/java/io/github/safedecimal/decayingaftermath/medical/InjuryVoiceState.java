package io.github.safedecimal.decayingaftermath.medical;

/** Damage decisions and a single full-duration voice lane, independent of networking and sound engines. */
public final class InjuryVoiceState {
    public static final float ACUTE_PAIN_THRESHOLD = .60f;
    public static final float ACUTE_PAIN_RISE = .20f;
    public enum Cue {
        TRAUMA("incapacitated_pain", 1), BURN_PAIN("burn_pain", 2),
        INCAPACITATED_PAIN("incapacitated_pain", 3), BURN_DEATH("burn_death", 4);
        private final String category;
        private final int priority;
        Cue(String category, int priority) { this.category = category; this.priority = priority; }
        public String category() { return category; }
    }

    private long busyUntil;
    private int playingPriority;
    private Cue pending;
    private long pendingUntil;
    private long fireWindowStart = Long.MIN_VALUE;
    private float recentFireDamage;
    private boolean burning;
    private boolean repeatBurnDeath;

    public Cue damage(long tick, BodySnapshot before, BodySnapshot after, float amount,
            boolean fire, boolean lava, boolean directFire, boolean ordinaryTrauma, float roll) {
        if (before == null || !canVocalize(after) || before.mode() == BodySnapshot.Mode.DEAD
                || !Float.isFinite(amount) || amount <= 0) return null;
        // BodyModel exposes analgesic-adjusted pain: half the mean limb pain plus half its maximum.
        // Require a substantial jump in one actual hit, rather than crossing 60% by chronic drift.
        boolean suddenPain = suddenPain(before, after);
        if (fire) {
            if (directFire) {
                if (fireWindowStart == Long.MIN_VALUE || tick - fireWindowStart > 80 || tick < fireWindowStart) {
                    fireWindowStart = tick;
                    recentFireDamage = 0;
                }
                recentFireDamage += amount;
            }
            if (lava || amount >= 4 || directFire && recentFireDamage >= 6) return Cue.BURN_DEATH;
            if (suddenPain) return Cue.INCAPACITATED_PAIN;
            return roll < .15f ? Cue.BURN_PAIN : null;
        }
        if (suddenPain) return Cue.INCAPACITATED_PAIN;
        return ordinaryTrauma && amount >= 5 ? Cue.TRAUMA : null;
    }

    public static boolean canVocalize(BodySnapshot body) {
        return body != null && body.mode() == BodySnapshot.Mode.CONSCIOUS
                && !body.voluntarySleeping() && !body.cardiacArrest();
    }

    public static boolean suddenPain(BodySnapshot before, BodySnapshot after) {
        return before != null && canVocalize(after) && after.pain() >= ACUTE_PAIN_THRESHOLD
                && after.pain() - before.pain() + .000001f >= ACUTE_PAIN_RISE;
    }

    public void request(Cue cue, long tick) {
        if (cue == Cue.BURN_DEATH && burning) repeatBurnDeath = true;
        if (cue == null || tick < busyUntil && playingPriority >= cue.priority) return;
        if (pending == null || cue.priority >= pending.priority) {
            pending = cue;
            // Severe reactions must survive the full tail of the lower-priority clip they replace.
            pendingUntil = cue.priority >= Cue.INCAPACITATED_PAIN.priority
                    ? Math.max(tick, busyUntil) + 40 : tick + 40;
        }
    }

    public Cue ready(long tick) {
        expire(tick);
        if (tick < busyUntil) return null;
        if (burning && repeatBurnDeath) {
            // Keep the strong-fire loop on the same lane; every chosen clip still plays in full.
            if (pending == Cue.BURN_DEATH) pending = null;
            return Cue.BURN_DEATH;
        }
        if (pending == null) return null;
        Cue result = pending;
        pending = null;
        return result;
    }

    public boolean canBreathe(long tick) {
        expire(tick);
        return tick >= busyUntil && pending == null && !(burning && repeatBurnDeath);
    }

    /** A living entity's current burning state, sampled every server tick even without new damage. */
    public void burning(boolean active) {
        if (!active) {
            repeatBurnDeath = false;
            if (burning) {
                if (pending == Cue.BURN_DEATH) pending = null;
                fireWindowStart = Long.MIN_VALUE;
                recentFireDamage = 0;
            }
        }
        burning = active;
    }

    public void played(long tick, int durationTicks, Cue cue) {
        if (durationTicks < 1) throw new IllegalArgumentException("Empty voice clip");
        busyUntil = tick + (long) durationTicks + 2;
        playingPriority = cue == null ? 0 : cue.priority;
    }

    private void expire(long tick) { if (pending != null && tick > pendingUntil) pending = null; }

    public void reset() {
        // Healing and respawning cancel decisions, but cannot unsend a spatial sound packet.
        // Keep the active clip reserved until its real end so the next voice cannot overlap it.
        pending = null;
        fireWindowStart = Long.MIN_VALUE; recentFireDamage = 0;
        burning = repeatBurnDeath = false;
    }

    /** The client explicitly cancels this actor's sound, so its former reservation can end too. */
    public void silence() {
        reset();
        busyUntil = 0;
        playingPriority = 0;
    }
}
