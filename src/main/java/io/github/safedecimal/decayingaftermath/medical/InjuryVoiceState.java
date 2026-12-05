package io.github.safedecimal.decayingaftermath.medical;

/** Damage decisions and a single full-duration voice lane, independent of networking and sound engines. */
public final class InjuryVoiceState {
    public enum Cue {
        TRAUMA("", 1), BURN_PAIN("burn_pain", 2),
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

    public Cue damage(long tick, BodySnapshot before, BodySnapshot after, float amount,
            boolean fire, boolean lava, boolean directFire, boolean ordinaryTrauma, float roll) {
        if (before == null || after == null || before.mode() == BodySnapshot.Mode.DEAD
                || !Float.isFinite(amount) || amount <= 0) return null;
        boolean newlyCritical = !critical(before) && critical(after);
        if (fire) {
            if (directFire) {
                if (fireWindowStart == Long.MIN_VALUE || tick - fireWindowStart > 80 || tick < fireWindowStart) {
                    fireWindowStart = tick;
                    recentFireDamage = 0;
                }
                recentFireDamage += amount;
            }
            if (lava || amount >= 4 || directFire && recentFireDamage >= 6 || newlyCritical
                    || after.mode() == BodySnapshot.Mode.DEAD) return Cue.BURN_DEATH;
            return roll < .15f ? Cue.BURN_PAIN : null;
        }
        if (newlyCritical) return Cue.INCAPACITATED_PAIN;
        return ordinaryTrauma && amount >= 5 ? Cue.TRAUMA : null;
    }

    public static boolean critical(BodySnapshot body) {
        return body.cardiacArrest() || body.condition() <= .20f || body.brainHealth() <= .15f || switch (body.mode()) {
            case UNCONSCIOUS, LAST_STANDING, DYING -> true;
            default -> false;
        };
    }

    public void request(Cue cue, long tick) {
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
        if (tick < busyUntil || pending == null) return null;
        Cue result = pending;
        pending = null;
        return result;
    }

    public boolean canBreathe(long tick) {
        expire(tick);
        return tick >= busyUntil && pending == null;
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
    }
}
