package io.github.safedecimal.decayingaftermath.medical;

import java.util.Objects;

/** Server authoritative organs and muscles. One tick is 1/20 second of compressed game physiology. */
public final class OrganModel {
    private final float[] health, muscles, fatigue;
    private LungInjury punctures;
    private float stomachFood, stomachWater, intestinalFood, intestinalWater, glucose, glycogen;
    public OrganModel() { this(OrganSnapshot.healthy()); }
    public OrganModel(OrganSnapshot state) {
        punctures = state.punctures();
        health = state.health(); muscles = state.muscleCondition(); fatigue = state.muscleFatigue();
        stomachFood = state.stomachFood(); stomachWater = state.stomachWater();
        intestinalFood = state.intestinalFood(); intestinalWater = state.intestinalWater();
        glucose = state.bloodGlucose(); glycogen = state.glycogen();
    }
    public OrganSnapshot snapshot() {
        return new OrganSnapshot(health, muscles, fatigue, stomachFood, stomachWater,
                intestinalFood, intestinalWater, glucose, glycogen, punctures);
    }
    public float health(OrganType type) { return health[type.ordinal()]; }
    public void setHealth(OrganType type, float value) {
        if (Float.isFinite(value)) health[Objects.requireNonNull(type).ordinal()] = unit(value);
    }
    public void setMuscle(BodyPart part, float condition, float tiredness) {
        if (Float.isFinite(condition)) muscles[part.ordinal()] = unit(condition);
        if (Float.isFinite(tiredness)) fatigue[part.ordinal()] = unit(tiredness);
    }
    public void feed(float food, float water) {
        if (!Float.isFinite(food) || !Float.isFinite(water) || food < 0 || water < 0) return;
        // Satiety is enforced before consumption; retain the final bite even when it exceeds fullness.
        // The generous validation ceiling handles corrupt external input, never ordinary food.
        stomachFood = Math.min(10000,stomachFood + food); stomachWater = Math.min(10000,stomachWater + water);
    }
    public float cardiacFunction() { return Math.clamp(health(OrganType.HEART) / .75f, 0, 1); }
    public float lungFunction() { return punctures.ventilation(health(OrganType.LEFT_LUNG), health(OrganType.RIGHT_LUNG)); }
    public LungInjury punctures() { return punctures; }
    void advancePunctures(boolean draining) { punctures = punctures.advance(draining); }
    public float kidneyFunction() { return Math.min(1, health(OrganType.LEFT_KIDNEY) + health(OrganType.RIGHT_KIDNEY)); }
    public float drugClearance() { return MedicalPhysiology.clearance(health(OrganType.LIVER), kidneyFunction()); }
    public float strength() { return snapshot().strength(); }

    /** Food traverses stomach and small intestine before entering systemic reserves. */
    public Absorption digest(float perfusion, float infection, float foodRoom, float waterRoom) {
        float circulation = unit(perfusion);
        float emptying = health(OrganType.STOMACH) * circulation;
        float foodOut = Math.min(stomachFood, Math.min(1 - intestinalFood, .00055f * emptying));
        float waterOut = Math.min(stomachWater, Math.min(1 - intestinalWater, .0015f * emptying));
        stomachFood -= foodOut; stomachWater -= waterOut;
        // Absorb the intestine's previous contents: swallowing is never immediate systemic feeding.
        float intestinalFunction = health(OrganType.INTESTINES) * circulation * (1 - unit(infection) * .8f);
        float digestiveEnzymes = health(OrganType.PANCREAS);
        float food = Math.min(Math.max(0, foodRoom), Math.min(intestinalFood, .0004f * intestinalFunction * digestiveEnzymes));
        float water = Math.min(Math.max(0, waterRoom), Math.min(intestinalWater, .001f * intestinalFunction));
        intestinalFood += foodOut - food; intestinalWater += waterOut - water;
        return new Absorption(food, water);
    }
    public record Absorption(float food, float water) { }

    public void trauma(BodyPart part, float amount, DamageKind kind) {
        trauma(part, amount, kind, TorsoRegion.UNKNOWN);
    }
    void trauma(BodyPart part, float amount, DamageKind kind, TorsoRegion region) {
        if (!Float.isFinite(amount) || amount <= 0) return;
        int i = part.ordinal();
        float deep = kind == DamageKind.CUT ? .0018f : kind == DamageKind.BURN || kind == DamageKind.FROSTBITE ? .001f : .004f;
        muscles[i] = unit(muscles[i] - amount * deep);
        fatigue[i] = unit(fatigue[i] + amount * .004f);
        if (part != BodyPart.TORSO) return;
        if (kind == DamageKind.PUNCTURE) {
            if (amount >= 4) penetrate(region,amount);
            return;
        }
        if (amount < 6 || kind == DamageKind.CUT || kind == DamageKind.FROSTBITE
                || kind == DamageKind.BURN || kind == DamageKind.CHEMICAL) return;
        float injury = (amount - 5) * .004f;
        injure(OrganType.LEFT_LUNG, injury); injure(OrganType.RIGHT_LUNG, injury * .75f);
        injure(OrganType.HEART, injury * .4f); injure(OrganType.LIVER, injury * .7f);
        injure(OrganType.STOMACH, injury * .25f); injure(OrganType.INTESTINES, injury * .3f);
        injure(OrganType.LEFT_KIDNEY, injury * .3f); injure(OrganType.RIGHT_KIDNEY, injury * .3f);
        injure(OrganType.PANCREAS, injury * .2f);
    }
    private void penetrate(TorsoRegion region,float amount) {
        float injury = amount - 3;
        switch (region) {
            case LEFT_ABDOMEN, RIGHT_ABDOMEN -> {
                boolean left = region == TorsoRegion.LEFT_ABDOMEN;
                injure(left ? OrganType.LEFT_KIDNEY : OrganType.RIGHT_KIDNEY, injury * .045f);
                injure(left ? OrganType.STOMACH : OrganType.LIVER, injury * .040f);
                injure(OrganType.INTESTINES, injury * .012f);
            }
            case LEFT_CHEST, RIGHT_CHEST, UNKNOWN -> {
                // Without a lateral coordinate, successive events can still affect both lungs.
                boolean left = region == TorsoRegion.LEFT_CHEST
                        || region == TorsoRegion.UNKNOWN && punctures.left() <= punctures.right();
                OrganType lung = left ? OrganType.LEFT_LUNG : OrganType.RIGHT_LUNG;
                punctures = punctures.puncture(lung, amount);
                injure(lung, Math.max(0, amount - 5) * .008f);
            }
        }
    }

    public void tick(BodyEnvironment environment, float perfusion, float oxygenDelivery, float nutrition,
            float hydration, float toxin, float sepsis, float radiationGy, float temperature) {
        float delivery = unit(oxygenDelivery * perfusion);
        float hypoxia = Math.max(0, .30f - delivery);
        float heat = Math.max(0, temperature - 40) / 5;
        float damage = hypoxia * .000025f + Math.max(0, sepsis - .6f) * .000012f
                + Math.max(0, radiationGy - 1) * .000001f + heat * .000025f;
        for (OrganType type : OrganType.values()) {
            float poison = type == OrganType.LIVER || type == OrganType.LEFT_KIDNEY || type == OrganType.RIGHT_KIDNEY
                    ? Math.max(0, toxin - .8f) * .000015f : 0;
            float repair = delivery > .65f && nutrition > .25f && hydration > .25f && sepsis < .3f && toxin < .6f && heat == 0
                    ? .000004f * health[type.ordinal()] : 0;
            health[type.ordinal()] = unit(health[type.ordinal()] + repair - damage - poison);
        }
        float exertion = environment.moving() ? environment.sprinting() ? 2.5f : 1 : 0;
        if (environment.metabolismEnabled()) {
            // The nutrition reserve is the conserved energy store. Glycogen/glucose track its availability,
            // rather than adding duplicate food energy to it.
            float targetGlycogen = Math.min(1, nutrition * 2);
            glycogen += Math.clamp(targetGlycogen - glycogen, -.00002f * (1 + exertion), .00004f * health(OrganType.LIVER)*health(OrganType.PANCREAS));
            float targetGlucose = Math.min(1, nutrition * 5 + glycogen * .25f * health(OrganType.LIVER));
            // Insulin deficiency raises circulating glucose while impairing cellular uptake.
            targetGlucose *= 1 + (1-health(OrganType.PANCREAS))*.9f;
            glucose = Math.clamp(glucose + Math.clamp(targetGlucose - glucose, -.0003f * (1 + exertion), .0004f * health(OrganType.LIVER)),0,2);
        }
        for (BodyPart part : BodyPart.values()) {
            int i = part.ordinal();
            float use = part.isLeg() || part == BodyPart.TORSO ? exertion : exertion * .25f;
            float load = 1 + Math.max(0, environment.encumbrance() - .5f);
            fatigue[i] = unit(fatigue[i] + (use > 0 ? use * load * .00008f
                    : -.00035f * delivery * Math.min(1,glucose)*(.3f+.7f*health(OrganType.PANCREAS)) * (environment.sleeping() ? 2 : 1)));
            float repair = use == 0 && delivery > .6f && nutrition > .25f && hydration > .2f ? .00001f : 0;
            muscles[i] = unit(muscles[i] + repair - hypoxia * .000025f - Math.max(0, .1f - nutrition) * .00001f);
        }
    }
    public void constrainMuscle(BodyPart part,float tissueIntegrity) {
        muscles[part.ordinal()]=Math.min(muscles[part.ordinal()],unit(tissueIntegrity));
    }
    public void ischemia(BodyPart part, boolean ischemic, boolean amputated) {
        int i = part.ordinal();
        if (amputated) { muscles[i] = 0; fatigue[i] = 1; }
        else if (ischemic) { muscles[i] = unit(muscles[i] - .00004f); fatigue[i] = unit(fatigue[i] + .0002f); }
    }
    private void injure(OrganType type, float amount) { health[type.ordinal()] = unit(health[type.ordinal()] - amount); }
    private static float unit(float value) { return Math.clamp(value, 0, 1); }
}
