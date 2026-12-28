package io.github.safedecimal.decayingaftermath.medical;

import java.util.Arrays;
import java.util.Objects;

/** Normalized physiological reserves. Glucose 1 is baseline, 2 is high; these are not clinical concentrations. */
public record OrganSnapshot(float[] health, float[] muscleCondition, float[] muscleFatigue,
        float stomachFood, float stomachWater, float intestinalFood, float intestinalWater,
        float bloodGlucose, float glycogen, LungInjury punctures) {
    public OrganSnapshot(float[] health, float[] muscleCondition, float[] muscleFatigue,
            float stomachFood, float stomachWater, float intestinalFood, float intestinalWater,
            float bloodGlucose, float glycogen) {
        this(health, muscleCondition, muscleFatigue, stomachFood, stomachWater, intestinalFood,
                intestinalWater, bloodGlucose, glycogen, LungInjury.NONE);
    }

    public OrganSnapshot {
        Objects.requireNonNull(punctures);
        health = checked(health, OrganType.values().length);
        muscleCondition = checked(muscleCondition, BodyPart.values().length);
        muscleFatigue = checked(muscleFatigue, BodyPart.values().length);
        stomachFood = range(stomachFood, 0, 10000); stomachWater = range(stomachWater, 0, 10000);
        intestinalFood = range(intestinalFood, 0, 1); intestinalWater = range(intestinalWater, 0, 1);
        bloodGlucose = range(bloodGlucose, 0, 2); glycogen = range(glycogen, 0, 1);
    }
    public static OrganSnapshot healthy() {
        float[] organs = new float[OrganType.values().length], muscles = new float[BodyPart.values().length];
        Arrays.fill(organs, 1); Arrays.fill(muscles, 1);
        return new OrganSnapshot(organs, muscles, new float[muscles.length], 0, 0, 0, 0, 1, 1);
    }
    @Override public float[] health() { return health.clone(); }
    @Override public float[] muscleCondition() { return muscleCondition.clone(); }
    @Override public float[] muscleFatigue() { return muscleFatigue.clone(); }
    public float health(OrganType organ) { return health[Objects.requireNonNull(organ).ordinal()]; }
    public float muscleCondition(BodyPart part) { return muscleCondition[Objects.requireNonNull(part).ordinal()]; }
    public float muscleFatigue(BodyPart part) { return muscleFatigue[Objects.requireNonNull(part).ordinal()]; }
    public float muscleFunction(BodyPart part) {
        return muscleCondition(part) * (1 - muscleFatigue(part) * .65f) * (.35f + .65f * glucoseAvailability());
    }
    public float glucoseAvailability() { return Math.min(1,bloodGlucose) * (.3f+.7f*health(OrganType.PANCREAS)); }
    public float strength() {
        return (muscleFunction(BodyPart.TORSO) * 2 + muscleFunction(BodyPart.LEFT_ARM)
                + muscleFunction(BodyPart.RIGHT_ARM) + muscleFunction(BodyPart.LEFT_LEG)
                + muscleFunction(BodyPart.RIGHT_LEG)) / 6;
    }
    public float stomachFullness() { return Math.min(1, stomachFood + stomachWater); }
    public float cardiacFunction() { return Math.clamp(health(OrganType.HEART) / .75f, 0, 1); }
    public float lungFunction() { return punctures.ventilation(health(OrganType.LEFT_LUNG), health(OrganType.RIGHT_LUNG)); }
    public float kidneyFunction() { return Math.min(1, health(OrganType.LEFT_KIDNEY) + health(OrganType.RIGHT_KIDNEY)); }
    public float clearance() { return MedicalPhysiology.clearance(health(OrganType.LIVER), kidneyFunction()); }
    public OrganSnapshot withHealth(OrganType organ, float value) {
        float[] h = health(); h[organ.ordinal()] = value;
        return new OrganSnapshot(h, muscleCondition, muscleFatigue, stomachFood, stomachWater,
                intestinalFood, intestinalWater, bloodGlucose, glycogen, punctures);
    }
    public OrganSnapshot withMuscle(BodyPart part, float condition, float fatigue) {
        float[] c = muscleCondition(), f = muscleFatigue(); c[part.ordinal()] = condition; f[part.ordinal()] = fatigue;
        return new OrganSnapshot(health, c, f, stomachFood, stomachWater, intestinalFood, intestinalWater, bloodGlucose, glycogen, punctures);
    }
    public OrganSnapshot withDigestion(float food, float water, float intestinalFood, float intestinalWater,
            float glucose, float glycogen) {
        return new OrganSnapshot(health, muscleCondition, muscleFatigue, food, water, intestinalFood, intestinalWater, glucose, glycogen, punctures);
    }
    @Override public boolean equals(Object other) {
        return other instanceof OrganSnapshot o && Arrays.equals(health, o.health)
                && Arrays.equals(muscleCondition, o.muscleCondition) && Arrays.equals(muscleFatigue, o.muscleFatigue)
                && stomachFood == o.stomachFood && stomachWater == o.stomachWater
                && intestinalFood == o.intestinalFood && intestinalWater == o.intestinalWater
                && bloodGlucose == o.bloodGlucose && glycogen == o.glycogen && punctures.equals(o.punctures);
    }
    @Override public int hashCode() {
        return Objects.hash(Arrays.hashCode(health), Arrays.hashCode(muscleCondition), Arrays.hashCode(muscleFatigue),
                stomachFood, stomachWater, intestinalFood, intestinalWater, bloodGlucose, glycogen, punctures);
    }
    private static float[] checked(float[] values, int count) {
        if (Objects.requireNonNull(values).length != count) throw new IllegalArgumentException("Wrong anatomy size");
        float[] copy = values.clone();
        for (int i = 0; i < copy.length; i++) copy[i] = range(copy[i], 0, 1);
        return copy;
    }
    private static float range(float value, float min, float max) {
        if (!Float.isFinite(value)) throw new IllegalArgumentException("Non-finite organ state");
        return Math.clamp(value, min, max);
    }
}
