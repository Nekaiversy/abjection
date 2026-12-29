package io.github.safedecimal.decayingaftermath.medical;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.PartSnapshot;

/**
 * Deterministic server-side game anatomy: one invocation of tick represents one 20 Hz game tick.
 * This has no dependency on Minecraft HP, food, wall-clock time or rendering FPS.
 * All treatment amounts are fractions of one fictional game procedure, never real drug doses.
 */
public final class BodyModel {
    // CU TryLastStand restores reserves; 300 seconds is adrenaline, NOT a death timer.
    public static final int LAST_STANDING_TICKS = 20 * 12;
    public static final int LAST_STANDING_BOOST_TICKS = 20 * 300;
    public static final int DYING_TICKS = 20 * 60;
    public static final int WAKE_UP_TICKS = 20 * 6;
    static final int BONE_HEAL_TARGET = 9600;
    private static final int SPLINTED_BONE_HEAL_RATE = 4;
    private static final int UNSPLINTED_BONE_HEAL_RATE = 2;
    public static final int DISLOCATION_HEAL_TARGET = 9600;
    private static final int SPLINTED_DISLOCATION_HEAL_RATE = 6;
    private static final int UNSPLINTED_DISLOCATION_HEAL_RATE = 3;
    private static final float DISLOCATION_DAMAGE_THRESHOLD = 6f;
    public static final int FULL_SLEEP_TICKS = 20 * 60;
    public static final int MIN_CONSCIOUS_WAKE_TICKS = 20 * 8;
    private static final int PARTS = BodyPart.values().length;
    private final float[] integrity = new float[PARTS];
    private final BleedProfile[] bleeding = new BleedProfile[PARTS];
    private final float[] localPain = new float[PARTS];
    private final float[] infection = new float[PARTS];
    private final float[] skinHealAmount = new float[PARTS];
    private final float[] bandageSlowAmount = new float[PARTS];
    private final boolean[] fractured = new boolean[PARTS];
    private final boolean[] dislocated = new boolean[PARTS];
    private final boolean[] bandaged = new boolean[PARTS];
    private final boolean[] splinted = new boolean[PARTS];
    private final boolean[] tourniquet = new boolean[PARTS];
    private final int[] careTicks = new int[PARTS];
    private final int[] regenerationTicks = new int[PARTS];
    private final int[] tourniquetTicks = new int[PARTS];
    private final int[] disinfectionTicks = new int[PARTS];
    private final int[] anestheticTicks = new int[PARTS];
    private final int[] infectionAgeTicks = new int[PARTS];
    private final float[] burns = new float[PARTS], internalBleeding = new float[PARTS];
    private final BleedProfile[] suppressedBleeding = new BleedProfile[PARTS];
    private final boolean[] coldInjuries = new boolean[PARTS];
    private final boolean[] openWounds = new boolean[PARTS], foreignBodies = new boolean[PARTS];
    private final int[] boneHealing = new int[PARTS], dislocationHealing = new int[PARTS], coolingTicks = new int[PARTS];
    private final LimbState[] limbs = new LimbState[PARTS];
    private final boolean[] amputated = new boolean[PARTS];
    private final float[] bandageSoak = new float[PARTS];
    private float lungCollapse;
    private boolean chestDrain;
    private SurvivalModel survival = new SurvivalModel();
    private float blood = 1, oxygen = 1, energy = 1, drug, bpm = 72;
    private float brainHealth=1;
    private boolean lobotomized;
    private int cprSupportTicks;
    private Mode mode = Mode.CONSCIOUS;
    private int lastStandingTicks, wakeTicks, stableTicks, cardiacTicks;
    private int lastStandingBoostTicks, dyingTicks = -1;
    private boolean lastStandingSpent, faintRecovered, lastStandingRecovery;
    private boolean voluntarySleeping;
    private int voluntarySleepTicks;
    private int hiddenPoseParts;
    private CharacterProfile profile = CharacterProfile.DEFAULT;
    private int discoveredChemRecipes = ChemicalRecipeBook.STARTER_MASK;
    private boolean inLavaNow;
    private BodyEnvironment lastEnvironment = BodyEnvironment.temperate(false, false);
    private final List<String> pendingThoughts = new ArrayList<>();
    private int heatThoughtCooldown;
    private int acuteTraumaDepth;
    private boolean acuteTraumaStartedCritical, acuteTraumaApplied;

    public BodyModel() { reset(); }

    public void reset() {
        lobotomized = false;cprSupportTicks=0;
        Arrays.fill(integrity, 1); Arrays.fill(bleeding, BleedProfile.NONE); Arrays.fill(localPain, 0);
        Arrays.fill(fractured, false); Arrays.fill(dislocated,false); Arrays.fill(bandaged, false); Arrays.fill(splinted, false);
        Arrays.fill(tourniquet, false); Arrays.fill(careTicks, 0); Arrays.fill(regenerationTicks, 0);
        Arrays.fill(tourniquetTicks, 0);
        Arrays.fill(infection, 0); Arrays.fill(skinHealAmount, 0); Arrays.fill(bandageSlowAmount, 0);
        Arrays.fill(disinfectionTicks, 0); Arrays.fill(anestheticTicks, 0); Arrays.fill(infectionAgeTicks, 0);
        Arrays.fill(burns,0); Arrays.fill(internalBleeding,0); Arrays.fill(openWounds,false);
        Arrays.fill(foreignBodies,false); Arrays.fill(boneHealing,0); Arrays.fill(dislocationHealing,0); Arrays.fill(coolingTicks,0);
        Arrays.fill(suppressedBleeding,BleedProfile.NONE);
        Arrays.fill(coldInjuries,false);
        Arrays.fill(amputated,false); Arrays.fill(limbs,LimbState.HEALTHY);
        Arrays.fill(bandageSoak,0f);
        lungCollapse=0; chestDrain=false; survival=new SurvivalModel();
        blood = oxygen = energy = 1; drug = 0; bpm = 72; mode = Mode.CONSCIOUS;
        brainHealth=1;
        lastStandingTicks = wakeTicks = stableTicks = cardiacTicks = 0; lastStandingSpent = lastStandingRecovery = false;
        lastStandingBoostTicks = 0; dyingTicks = -1; faintRecovered = false;
        voluntarySleeping = false; voluntarySleepTicks = 0; hiddenPoseParts = 0;
        inLavaNow = false; lastEnvironment = BodyEnvironment.temperate(false, false);
        pendingThoughts.clear();
        heatThoughtCooldown = 0;
        acuteTraumaDepth = 0; acuteTraumaStartedCritical = acuteTraumaApplied = false;
    }

    public List<String> drainPendingThoughts() {
        if (pendingThoughts.isEmpty()) return List.of();
        List<String> copy = List.copyOf(pendingThoughts);
        pendingThoughts.clear();
        return copy;
    }

    private void recordComplication(String msg) {
        if (msg != null && !msg.isBlank() && pendingThoughts.size() < 4) pendingThoughts.add(msg);
    }

    public CharacterProfile profile() { return profile; }
    public void setProfile(CharacterProfile profile) {
        this.profile = Objects.requireNonNullElse(profile, CharacterProfile.DEFAULT);
    }
    public int discoveredChemRecipes() { return discoveredChemRecipes | ChemicalRecipeBook.STARTER_MASK; }
    public void setDiscoveredChemRecipes(int mask) { this.discoveredChemRecipes = mask | ChemicalRecipeBook.STARTER_MASK; }
    public boolean unlockChemRecipe(int index) {
        int next = ChemicalRecipeBook.unlock(discoveredChemRecipes, index);
        boolean changed = next != (discoveredChemRecipes | ChemicalRecipeBook.STARTER_MASK);
        discoveredChemRecipes = next;
        return changed;
    }
    public void unlockAllChemRecipes() { discoveredChemRecipes = ChemicalRecipeBook.ALL_MASK; }
    public void setLavaImmersion(boolean inLava) { this.inLavaNow = inLava; }
    public boolean recoveringAfterLastStand() {
        return mode == Mode.UNCONSCIOUS && lastStandingRecovery;
    }

    /** Input is already mitigated vanilla damage units, not normalized tissue damage. */
    public void damage(BodyPart part, float amount) {
        damage(part, amount, DamageKind.CUT); // Legacy callers lack a reliable mechanism.
    }

    public void damage(BodyPart part, float amount, DamageKind kind) {
        damage(part, amount, kind, TorsoRegion.UNKNOWN);
    }

    public void damage(BodyPart part, float amount, DamageKind kind, TorsoRegion region) {
        damage(part,amount,kind,region,LimbState.UNKNOWN);
    }

    public void damage(BodyPart part, float amount, DamageKind kind, TorsoRegion region, int site) {
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(region, "region");
        if (mode == Mode.DEAD || !Float.isFinite(amount) || amount <= 0) return;
        acuteTrauma(() -> damagePart(part, amount, kind, region, site));
    }

    /** All body-part consequences of one external hit count as one event, including explosions and falls. */
    public void acuteTrauma(Runnable action) {
        boolean outer = acuteTraumaDepth++ == 0;
        if (outer) {
            acuteTraumaStartedCritical = recoveringAfterLastStand()
                    || AcuteTraumaPolicy.alreadyCritical(mode, vitalIntegrity(), blood, oxygen, cardiacTicks);
            acuteTraumaApplied = false;
        }
        try { action.run(); }
        finally {
            acuteTraumaDepth--;
            if (outer && acuteTraumaApplied && acuteTraumaStartedCritical && mode != Mode.DEAD) kill();
        }
    }

    private void damagePart(BodyPart part, float amount, DamageKind kind, TorsoRegion region, int site) {
        if (mode == Mode.DEAD) return;
        var limb = limbs[part.ordinal()];
        if (part.isLimb() && limb.retained() > 0 && !limb.containsSite(site)) return;
        acuteTraumaApplied = true;
        if (AcuteTraumaPolicy.catastrophicHit(part, amount, kind)) { kill(); return; }
        amount = Math.min(amount, 1000);
        int i = part.ordinal();
        if (amputated[i]) {
            localPain[i] = unit(localPain[i] + amount * kind.pain * 0.6f);
            BleedProfile stump = BleedProfile.fromImpact(kind, amount * 0.5f);
            if (tourniquet[i]) suppressedBleeding[i] = suppressedBleeding[i].add(stump);
            else bleeding[i] = bleeding[i].add(stump);
            survival.mental().onTrauma(amount * 0.5f);
            evaluateAndAlign(false);
            return;
        }
        damageSurface(i, amount, kind);
        survival.organs().trauma(part,amount,kind,region);
        survival.organs().constrainMuscle(part,integrity[i]);
        // Scalp cuts are not brain injury; catastrophic/Last Standing entry keeps its mechanism.
        if(part==BodyPart.HEAD&&integrity[i]>.22f
                &&(kind==DamageKind.BLUNT||kind==DamageKind.FALL_IMPACT||kind==DamageKind.EXPLOSION||kind==DamageKind.PUNCTURE))
            brainHealth=unit(brainHealth-amount*.006f);
        if (kind==DamageKind.BURN || kind==DamageKind.CHEMICAL) {
            burns[i]=unit(burns[i]+amount*.025f);
            if (burns[i]>.3f) openWounds[i]=true;
        }
        if(kind==DamageKind.FROSTBITE){coldInjuries[i]=true;if(integrity[i]<.45f)openWounds[i]=true;}
        if ((kind==DamageKind.BLUNT || kind==DamageKind.EXPLOSION || kind==DamageKind.FALL_IMPACT) && amount>6)
            internalBleeding[i]=unit(internalBleeding[i]+(amount-6)*.006f);
        if (kind==DamageKind.PUNCTURE && amount>=4) {
            foreignBodies[i]=true;
            if (part==BodyPart.TORSO) internalBleeding[i]=unit(internalBleeding[i]+amount*.004f);
        }
        boolean breaksBone=kind.fractures&&part.isLimb()&&(amount>=8||amount>=4&&integrity[i]<=.45f);
        if (breaksBone) {
            var old=limbs[i];
            int hit=new LimbState(old.retained(),site).fractures();
            if(hit==0) hit=old.retained()==1 ? LimbState.UPPER : LimbState.LOWER;
            limbs[i]=new LimbState(old.retained(),old.fractures()|hit);
            fractured[i]=true;boneHealing[i]=0;
            dislocated[i]=false;dislocationHealing[i]=0;
        } else if(kind.dislocates&&part.isLimb()&&amount>=DISLOCATION_DAMAGE_THRESHOLD&&!fractured[i]) {
            dislocated[i]=true;dislocationHealing[i]=0;
            localPain[i]=unit(localPain[i]+.35f);
        }
        survival.mental().onTrauma(amount);
        if (amount >= 7f) {
            recordComplication(survival.mental().evaluateTraumaComplication(
                    lastEnvironment, profile, Math.min(1f, amount / 18f),
                    totalBleeding() > 0.015f, kind == DamageKind.BURN || kind == DamageKind.CHEMICAL,
                    kind == DamageKind.FALL_IMPACT, false));
        }
        evaluateAndAlign(false);
    }

    /** Apply a surface injury without modelling a deep impact, fracture or organ trauma. */
    public boolean surfaceInjury(BodyPart part, float amount, DamageKind kind) {
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(kind, "kind");
        if (mode == Mode.DEAD || !Float.isFinite(amount) || amount <= 0 || amputated[part.ordinal()]) return false;
        damageSurface(part.ordinal(), Math.min(amount, 100), kind);
        evaluateAndAlign(false);
        return true;
    }

    private void damageSurface(int i, float amount, DamageKind kind) {
        integrity[i] = unit(integrity[i] - amount * kind.tissue);
        localPain[i] = unit(localPain[i] + amount * kind.pain);
        if (kind.opensSkin) { openWounds[i]=true; infectionAgeTicks[i]=0; }
        // A new hit can disturb a dressing but does not silently remove an applied tourniquet.
        BleedProfile wound = BleedProfile.fromImpact(kind, amount);
        if (tourniquet[i]) suppressedBleeding[i] = suppressedBleeding[i].add(wound);
        else {
            bleeding[i] = bleeding[i].add(wound);
            if (bandaged[i]) bleeding[i] = bleeding[i].scale(.7f);
        }
        faintRecovered = false; // A new injury may cause a new faint, unlike an unchanged wound.
        voluntarySleeping = false; voluntarySleepTicks = 0;
    }

    /** Undead/spider bites contaminate unprotected open wounds. */
    public void contaminateWound(BodyPart part, float amount) {
        Objects.requireNonNull(part, "part");
        if (mode == Mode.DEAD || !Float.isFinite(amount) || amount <= 0) return;
        int i = part.ordinal();
        if (openWounds[i] && disinfectionTicks[i] <= 0) {
            infection[i] = unit(infection[i] + Math.min(0.35f, amount));
            infectionAgeTicks[i] = WoundInfection.INCUBATION_TICKS;
            evaluateAndAlign(false);
        }
    }

    /** Admin state setters for /abjection set commands. */
    public void adminSetVitals(float bloodFraction, float oxygenFraction, float energyFraction, float brainFraction) {
        if (Float.isFinite(bloodFraction)) {
            blood = unit(bloodFraction);
            survival.restoreLastStandingBlood(blood);
        }
        if (Float.isFinite(oxygenFraction)) oxygen = unit(oxygenFraction);
        if (Float.isFinite(energyFraction)) energy = unit(energyFraction);
        if (Float.isFinite(brainFraction)) brainHealth = unit(brainFraction);
        evaluateAndAlign(false);
    }

    public void adminSetPart(BodyPart part, String field, float value) {
        Objects.requireNonNull(part);
        int i = part.ordinal();
        switch (field) {
            case "integrity" -> integrity[i] = Math.min(unit(value),part.isLimb()?limbs[i].length()/12f:1f);
            case "pain" -> localPain[i] = unit(value);
            case "bleeding" -> {
                float v = unit(value);
                bleeding[i] = v <= 0 ? BleedProfile.NONE : BleedProfile.fromImpact(DamageKind.CUT, v * 10f);
                if (v > 0) openWounds[i] = true;
            }
            case "infection" -> infection[i] = unit(value);
            case "burn" -> burns[i] = unit(value);
            default -> { }
        }
        evaluateAndAlign(false);
    }

    public void adminSetFracture(BodyPart part, boolean value) {
        adminSetFracture(part,value,LimbState.JOINT);
    }

    public void adminSetFracture(BodyPart part, boolean value, int site) {
        int i=part.ordinal();
        if (!part.isLimb() || amputated[i]) return;
        LimbState updated=new LimbState(limbs[i].retained(),value ? limbs[i].fractures()|site : 0);
        if (value && updated.fractures()==0) return;
        limbs[i]=updated;
        fractured[i] = value;
        if (!value) boneHealing[i] = 0;
        if(value) {dislocated[i]=false;dislocationHealing[i]=0;}
        evaluateAndAlign(false);
    }

    /** Set a dislocation for commands/tests. Fractures take precedence over joint injuries. */
    public void adminSetDislocation(BodyPart part,boolean value) {
        if(!part.isLimb()||amputated[part.ordinal()])return;
        int i=part.ordinal();
        dislocated[i]=value&&!fractured[i];
        dislocationHealing[i]=0;
        evaluateAndAlign(false);
    }

    /** Complete a successful joint-reduction procedure and clear all dislocation recovery progress. */
    public boolean reduceDislocation(BodyPart part) {
        Objects.requireNonNull(part);
        int i=part.ordinal();
        if(!part.isLimb()||amputated[i]||!dislocated[i]||mode==Mode.DEAD)return false;
        dislocated[i]=false;dislocationHealing[i]=0;
        evaluateAndAlign(false);
        return true;
    }

    public void adminSetSplint(BodyPart part, boolean value) {
        if (!part.isLimb()) return;
        splinted[part.ordinal()] = value;
        evaluateAndAlign(false);
    }

    public void adminSetMode(Mode targetMode) {
        if (targetMode == null) return;
        if (targetMode == Mode.DEAD) { kill(); return; }
        this.mode = targetMode;
        lastStandingRecovery = false;
        if (targetMode == Mode.CONSCIOUS) {
            cprSupportTicks = 0;
            cardiacTicks = 0;
            dyingTicks = -1;
            wakeTicks = 0;
            lastStandingTicks = 0;
            bpm = 72;
            blood = Math.max(0.5f, blood);
            oxygen = Math.max(0.6f, oxygen);
            energy = Math.max(0.3f, energy);
            vitalFloorForConscious();
            reconcileBlood();
        } else if (targetMode == Mode.UNCONSCIOUS) {
            wakeTicks = 0;
        } else if (targetMode == Mode.LAST_STANDING) {
            lastStandingSpent = true;
            lastStandingTicks = LAST_STANDING_TICKS;
            lastStandingBoostTicks = LAST_STANDING_BOOST_TICKS;
            restoreLastStandingReserves();
        } else if (targetMode == Mode.DYING) {
            lastStandingSpent = true;
            dyingTicks = DYING_TICKS;
        }
    }

    private void vitalFloorForConscious() {
        integrity[BodyPart.HEAD.ordinal()] = Math.max(0.35f, integrity[BodyPart.HEAD.ordinal()]);
        integrity[BodyPart.TORSO.ordinal()] = Math.max(0.35f, integrity[BodyPart.TORSO.ordinal()]);
    }

    public void fall(float amount) {
        if (!Float.isFinite(amount) || amount <= 0 || mode == Mode.DEAD) return;
        boolean catastrophic = AcuteTraumaPolicy.catastrophicFall(amount);
        acuteTrauma(() -> {
            for(var hit:FallTrauma.hits(amount))if(hit.amount()>0)damage(hit.part(),hit.amount(),hit.kind());
        });
        if (catastrophic) kill();
    }

    /** Realistic hydrodynamic water-entry slamming trauma (shallow puddles and high dives). */
    public void applyWaterImpact(FluidImpactTrauma.WaterImpact impact) {
        if (impact == null || !impact.hasTrauma() || mode == Mode.DEAD) return;
        acuteTrauma(() -> waterImpactTrauma(impact));
    }

    private void waterImpactTrauma(FluidImpactTrauma.WaterImpact impact) {
        acuteTraumaApplied = true;
        if (impact.fallDamageEquivalent() > 0) {
            fall(impact.fallDamageEquivalent());
        }
        if (mode == Mode.DEAD) return;
        int torso = BodyPart.TORSO.ordinal();
        if (impact.torsoInternalBleed() > 0) {
            internalBleeding[torso] = unit(internalBleeding[torso] + impact.torsoInternalBleed());
        }
        if (impact.lungCollapse() > 0) {
            lungCollapse = unit(lungCollapse + impact.lungCollapse());
        }
        if (impact.oxygenDrop() > 0) {
            reduceOxygen(impact.oxygenDrop());
        } else {
            evaluateAndAlign(false);
        }
    }

    /** Realistic lava immersion: intense 4th-degree burns, steam/toxic-gas airway collapse, and hyperthermia. */
    public void applyLavaImmersion(float totalThermalLoad, boolean headSubmerged) {
        if (mode == Mode.DEAD || !Float.isFinite(totalThermalLoad) || totalThermalLoad <= 0) return;
        acuteTrauma(() -> lavaImmersionTrauma(totalThermalLoad, headSubmerged));
    }

    private void lavaImmersionTrauma(float totalThermalLoad, boolean headSubmerged) {
        inLavaNow = true;
        float clamped = Math.min(totalThermalLoad, 200f);
        float legShare = headSubmerged ? 0.18f : 0.24f;
        float torsoShare = 0.26f;
        float armShare = 0.10f;
        float headShare = headSubmerged ? 0.18f : 0.06f;
        damage(BodyPart.LEFT_LEG, clamped * legShare, DamageKind.BURN);
        damage(BodyPart.RIGHT_LEG, clamped * legShare, DamageKind.BURN);
        damage(BodyPart.TORSO, clamped * torsoShare, DamageKind.BURN);
        damage(BodyPart.LEFT_ARM, clamped * armShare, DamageKind.BURN);
        damage(BodyPart.RIGHT_ARM, clamped * armShare, DamageKind.BURN);
        damage(BodyPart.HEAD, clamped * headShare, DamageKind.BURN);
        if (mode == Mode.DEAD) return;
        lungCollapse = unit(lungCollapse + clamped * (headSubmerged ? 0.008f : 0.003f));
        survival.heatFromLava(clamped * (headSubmerged ? 0.07f : 0.035f));
        reduceOxygen(clamped * (headSubmerged ? 0.012f : 0.0045f));
    }
    public void projectile(BodyPart part,float amount,boolean embedded) {
        projectile(part, amount, embedded, TorsoRegion.UNKNOWN);
    }
    public void projectile(BodyPart part,float amount,boolean embedded,TorsoRegion region) {
        projectile(part,amount,embedded,region,LimbState.UNKNOWN);
    }
    public void projectile(BodyPart part,float amount,boolean embedded,TorsoRegion region,int site) {
        boolean existing=foreignBodies[Objects.requireNonNull(part).ordinal()];
        damage(part,amount,DamageKind.PUNCTURE,region,site);
        if(!embedded)foreignBodies[part.ordinal()]=existing;
    }

    /** Ordinary supplies may be wasted; surgical procedures can reject an invalid placement. */
    public boolean canTreat(BodyPart part,TreatmentKind treatment) {
        Objects.requireNonNull(part);Objects.requireNonNull(treatment);
        if (treatment == TreatmentKind.LOBOTOMY) return part == BodyPart.HEAD && mode == Mode.CONSCIOUS && !lobotomized;
        return mode != Mode.DEAD;
    }

    public boolean lobotomized() { return lobotomized; }

    /** Accepted does not imply useful: wrong placement consumes supplies without treatment benefit. */
    public boolean treat(BodyPart part, TreatmentKind treatment, float amount) {
        Objects.requireNonNull(part, "part"); Objects.requireNonNull(treatment, "treatment");
        if (mode == Mode.DEAD || !Float.isFinite(amount) || amount <= 0) return false;
        if (!canTreat(part,treatment)) return false;
        if(treatment.requiresLimb()&&!part.isLimb()||treatment.requiresTorso()&&part!=BodyPart.TORSO)return true;
        int i = part.ordinal();
        if (treatment == TreatmentKind.AMPUTATION) {
            amputate(part);
            return true;
        }
        if (amputated[i] && (treatment == TreatmentKind.SPLINT)) return true;
        boolean rescuing = mode == Mode.DYING;
        float previousBlood = blood, previousBleeding = totalBleeding(), previousVital = vitalIntegrity();
        amount = treatment == TreatmentKind.BANDAGE || treatment == TreatmentKind.PRESSURE_DRESSING
                ? Math.clamp(amount, 0, 12) : unit(amount);
        switch (treatment) {
            case POTION -> { return false; } // Non-medicinal status effects belong to the server adapter.
            case BANDAGE -> {
                // Item.bandage: per full turn +2.5 skin-care points, +3.75 bleed-care
                // points, -5 pain. Limb.Update spends that buffer at 1.25 points/s.
                // One turn never instantly blocks bleeding; winding must continue.
                skinHealAmount[i] = Math.min(10, skinHealAmount[i] + .025f * amount);
                bandageSlowAmount[i] = Math.min(10, bandageSlowAmount[i] + .0375f * amount);
                localPain[i] = Math.max(0, localPain[i] - .05f * amount);
                bandaged[i] = true;
                bandageSoak[i] = Math.max(0f, bandageSoak[i] * 0.35f);
                careTicks[i] = Math.min(12000, careTicks[i] + Math.round(amount * 100));
            }
            case PRESSURE_DRESSING -> {
                bleeding[i] = bleeding[i].reduce(.7f * amount);
                bandaged[i] = true;
                bandageSoak[i] = Math.max(0f, bandageSoak[i] * 0.25f);
                careTicks[i] = Math.min(2400, careTicks[i] + Math.round(amount * 2400));
            }
            case SPLINT -> {
                splinted[i] = true;
                localPain[i] = Math.max(0, localPain[i] - .25f * amount);
            }
            case TOURNIQUET -> {
                if (!tourniquet[i] && amount >= .5f) {
                    suppressedBleeding[i] = bleeding[i];
                    tourniquet[i] = true;
                    bleeding[i] = BleedProfile.NONE;
                } else if (!tourniquet[i]) bleeding[i] = bleeding[i].reduce(amount);
            }
            case FENTANYL -> drug = Math.clamp(drug + amount * 1.95f, 0, 3);
            case PAINKILLERS -> {
                drug = Math.clamp(drug + amount * .32f, 0, 3);
                if (drug > 1.1f) survival.poison((drug - 1.1f) * .12f);
            }
            case ANTIBIOTICS,NALOXONE,COAGULANT,COMBAT_STIMULANT,BLOOD_BAG,SALINE -> {
                survival.treat(treatment,amount); blood=survival.bloodVolume();
            }
            case ICE_PACK -> coolingTicks[i]=Math.min(2400,coolingTicks[i]+Math.round(amount*1200));
            case CHEST_DRAIN -> chestDrain=lungCollapse>0 || survival.organs().punctures().active();
            case REMOVE_FOREIGN_BODY -> foreignBodies[i]=false;
            case LOBOTOMY -> {
                if (amount < 1) return false;
                lobotomized = true;
                brainHealth = Math.min(brainHealth, .84f);
                survival.mental().adminSetDepression(DepressionType.NONE);
            }
            case ANESTHETIC -> {
                // CU localanesthetic: selected limb only, timed analgesia, no opiate
                // burden and no tissue/infection healing. Fractions are game supply.
                anestheticTicks[i] = Math.min(12000, anestheticTicks[i] + Math.round(amount * 1200));
            }
            case ANTISEPTIC -> {
                disinfectionTicks[i] = Math.max(disinfectionTicks[i], Math.round(amount * WoundInfection.SPRAY_TICKS));
                localPain[i] = unit(localPain[i] + .10f * amount);
            }
            case HEALING_POTION -> {
                // Outside Last Standing even potion care is gradual and reserve-dependent.
                skinHealAmount[i]=Math.min(10,skinHealAmount[i]+.16f*amount);
                careTicks[i]=Math.min(2400,careTicks[i]+Math.round(amount*1200));
                localPain[i]=Math.max(0,localPain[i]-.08f*amount);
            }
            case REGENERATION_POTION -> {
                regenerationTicks[i] = Math.min(1200, regenerationTicks[i] + Math.round(amount * 1200));
            }
        }
        if (rescuing && !inLavaNow) {
            float improvement = Math.max(0, blood - previousBlood) * 1.5f
                    + Math.max(0, previousBleeding - totalBleeding()) * 2f
                    + Math.max(0, vitalIntegrity() - previousVital) * 2f;
            dyingTicks = Math.min(DYING_TICKS, dyingTicks + Math.round(improvement * DYING_TICKS));
        }
        evaluateAndAlign(false);
        return true;
    }

    /** Every elapsed game tick is explicit; no care is advanced by requesting a snapshot. */
    public void tick(boolean sprinting, boolean moving) {
        tick(BodyEnvironment.temperate(sprinting,moving));
    }

    public boolean voluntarySleeping() { return voluntarySleeping && mode == Mode.CONSCIOUS; }
    public int voluntarySleepTicks() { return voluntarySleepTicks; }

    /** Cannot sleep when alert/energetic and 100% conscious. */
    public boolean canStartSleep() {
        if (mode != Mode.CONSCIOUS || cardiacTicks < 0 || voluntarySleeping) return false;
        return !(consciousness() >= 0.995f && energy >= 0.90f && survival.fatigue() <= 0.10f);
    }

    public boolean startVoluntarySleep() {
        if (!canStartSleep()) return false;
        voluntarySleeping = true;
        voluntarySleepTicks = 0;
        return true;
    }

    /** Adrenaline crash uses the normal blackout and sleep presentation/recovery, not death. */
    public void adrenalineCrash(boolean sleeping) {
        if(mode==Mode.DEAD)return;
        survival.exhaustAfterAdrenaline();
        energy=Math.min(energy,.35f);
        wakeTicks=stableTicks=0;
        if(sleeping){mode=Mode.CONSCIOUS;voluntarySleeping=true;voluntarySleepTicks=0;}
        else {mode=Mode.UNCONSCIOUS;voluntarySleeping=false;}
    }
    public void sustainBerserk(){
        energy=1;survival.sustainAdrenaline();survival.mental().setBerserkMood(true);
    }

    /** Only wakes if voluntarily sleeping; fainted/unconscious states cannot be bypassed with Awake. */
    public boolean wakeVoluntarily() {
        if (!voluntarySleeping || mode != Mode.CONSCIOUS) return false;
        if (voluntarySleepTicks >= 200) survival.wakeFromNight();
        voluntarySleeping = false;
        voluntarySleepTicks = 0;
        return true;
    }

    public void tick(BodyEnvironment environment) {
        Objects.requireNonNull(environment);
        boolean sprinting=environment.sprinting(),moving=environment.moving();
        if(cardiacTicks>=0)cprSupportTicks=0;
        if (mode == Mode.DEAD) { bpm = 0; voluntarySleeping = false; voluntarySleepTicks = 0; return; }
        if (voluntarySleeping && (mode != Mode.CONSCIOUS || cardiacTicks < 0)) {
            voluntarySleeping = false;
            voluntarySleepTicks = 0;
        }
        BodyEnvironment effectiveEnv = voluntarySleeping && !environment.sleeping()
                ? new BodyEnvironment(environment.ambientTemperature(), environment.insulation(),
                        environment.wet(), environment.breathable(), true, false, false,
                        environment.carriedMass(), environment.carryingCapacity(),
                        environment.metabolismEnabled(), environment.temperatureEnabled(),
                        environment.lightLevel(), environment.daylightSurface(), environment.nearCampfire(),
                        environment.undergroundCave(), environment.naturalGreenery(), environment.hostileMobsNearby(),
                        environment.jukeboxMood(), environment.sleepDeprivedTicks(), environment.mentalHealthEnabled(),
                        environment.nearLavaOrFire(), environment.highAltitude(), false, environment.protectedFromDarkness())
                : environment;
        sprinting = effectiveEnv.sprinting();
        moving = effectiveEnv.moving();
        lastEnvironment = effectiveEnv;
        if (lastStandingBoostTicks > 0) lastStandingBoostTicks--;
        float totalBleedFlow = 0;
        float clotting = survival.clottingFactor();
        boolean receivingCare = false;
        for (int i = 0; i < PARTS; i++) {
            if (anestheticTicks[i] > 0) anestheticTicks[i]--;
            float infectionBefore = infection[i];
            boolean protectedWound = disinfectionTicks[i] > 0;
            infection[i] = unit(infectionBefore + infectionDelta(i));
            if (protectedWound) disinfectionTicks[i]--;
            if (infection[i] == 0 && (protectedWound || infectionBefore > 0 || !canIncubate(i))) {
                infectionAgeTicks[i] = 0;
            } else if (infection[i] == 0 && infectionAgeTicks[i] < WoundInfection.INCUBATION_TICKS) {
                infectionAgeTicks[i]++;
            }
            if(coolingTicks[i]>0) {
                coolingTicks[i]--; localPain[i]=Math.max(0,localPain[i]-.00015f);
                survival.cool(.02f);
            }
            if (infection[i] > .75f) {
                integrity[i] = unit(integrity[i] - .00010f);
                localPain[i] = unit(localPain[i] + .00006f);
            }
            if (tourniquet[i]) {
                suppressedBleeding[i] = suppressedBleeding[i].clot(clotting);
                if (++tourniquetTicks[i] > 1200) {
                    integrity[i] = unit(integrity[i] - .00016f);
                    localPain[i] = unit(localPain[i] + .00018f);
                }
            }
            if (bandageSlowAmount[i] > 0) {
                float used = Math.min(bandageSlowAmount[i], .000625f);
                bleeding[i] = bleeding[i].reduce(used);
                bandageSlowAmount[i] = Math.max(0, bandageSlowAmount[i] - used);
                receivingCare = true;
            }
            bleeding[i] = bleeding[i].clot(clotting);
            float externalSeverity = bleeding[i].total();
            if (bandaged[i] && externalSeverity > 0.002f) {
                bandageSoak[i] = unit(bandageSoak[i] + bleeding[i].flow() * 0.008f);
            } else if (!bandaged[i]) {
                bandageSoak[i] = 0f;
            }
            internalBleeding[i]=Math.max(0,internalBleeding[i]-.000008f*clotting);
            totalBleedFlow += bleeding[i].flow() + internalBleeding[i];
            if (amputated[i]) {
                integrity[i] = 0f;
                fractured[i] = false;
                dislocated[i] = false;
                splinted[i] = false;
                boneHealing[i] = 0;
                dislocationHealing[i] = 0;
                localPain[i] = Math.max(unit(0.15f + externalSeverity * 0.35f), localPain[i] - 0.00010f);
                receivingCare |= bandaged[i] && externalSeverity <= .001f;
                continue;
            }
            boolean perfused=cardiacTicks>=0 && !tourniquet[i] && oxygen>.5f && blood>.3f && survival.nutrition()>.2f
                    && survival.oxygenDelivery(1-lungCollapse)>.6f && infection[i]<.6f;
            if(mode!=Mode.LAST_STANDING&&mode!=Mode.DYING)
                integrity[i]=unit(integrity[i]+RecoveryPhysiology.tissueRepair(integrity[i],BodyPart.values()[i].isVital(),
                        perfused,!openWounds[i]||bandaged[i]||disinfectionTicks[i]>0,externalSeverity,internalBleeding[i],
                        infection[i],foreignBodies[i],survival.nutrition()));
            boolean nativeSkinCare = skinHealAmount[i] > 0;
            if (nativeSkinCare) {
                float used = Math.min(skinHealAmount[i], .00025f);
                if (perfused) {
                    integrity[i] = unit(integrity[i] + used);
                    skinHealAmount[i] = Math.max(0, skinHealAmount[i] - used);
                }
                receivingCare = true;
            }
            if (careTicks[i] > 0) {
                receivingCare = true;
                careTicks[i]--;
                if (!nativeSkinCare && externalSeverity <= .001f && perfused)
                    integrity[i] = unit(integrity[i] + .00004f);
            }
            if (regenerationTicks[i] > 0) {
                regenerationTicks[i]--;
                // This is the selected potion treatment, never hunger/natural regeneration.
                if(perfused)integrity[i] = unit(integrity[i] + .00012f);
            }
            if (BodyPart.values()[i].isLimb())
                integrity[i] = Math.min(integrity[i], limbs[i].length() / 12f);
            if (fractured[i] && cardiacTicks >= 0 && !tourniquet[i] && oxygen > .45f && blood > .25f
                    && survival.nutrition() > .10f && survival.oxygenDelivery(1 - lungCollapse) > .35f
                    && infection[i] < .65f) {
                boneHealing[i] += splinted[i] ? SPLINTED_BONE_HEAL_RATE : UNSPLINTED_BONE_HEAL_RATE;
                if (boneHealing[i] >= BONE_HEAL_TARGET) {
                    fractured[i] = false;
                    limbs[i] = new LimbState(limbs[i].retained(),0);
                    boneHealing[i] = 0;
                }
            }
            if (dislocated[i] && cardiacTicks >= 0 && !tourniquet[i] && oxygen > .45f && blood > .25f
                    && survival.nutrition() > .10f && survival.oxygenDelivery(1 - lungCollapse) > .35f
                    && infection[i] < .65f) {
                dislocationHealing[i] += splinted[i] ? SPLINTED_DISLOCATION_HEAL_RATE : UNSPLINTED_DISLOCATION_HEAL_RATE;
                if (dislocationHealing[i] >= DISLOCATION_HEAL_TARGET) {
                    dislocated[i] = false;
                    dislocationHealing[i] = 0;
                }
            }
            if(burns[i]>0 && integrity[i]>.7f && perfused && infection[i]<.25f)
                burns[i]=Math.max(0,burns[i]-.000004f);
            if(coldInjuries[i]&&integrity[i]>.9f&&survival.temperature()>=36)coldInjuries[i]=false;
            if(integrity[i]>=.999f && externalSeverity<=0 && infection[i]<=.001f && !foreignBodies[i]) openWounds[i]=false;
            float floor = (1 - integrity[i]) * .2f + externalSeverity * .3f;
            if (fractured[i]) floor += splinted[i] ? .025f : .15f;
            if (dislocated[i]) floor += splinted[i] ? .015f : .10f;
            localPain[i] = Math.max(unit(floor), localPain[i] - .00012f);
            // A dry applied dressing remains actual care, not hunger/vanilla HP regen.
            receivingCare |= bandaged[i] && externalSeverity <= .001f;
        }
        for(BodyPart part:BodyPart.values()) {
            int i=part.ordinal();
            survival.organs().constrainMuscle(part,integrity[i]);
            survival.organs().ischemia(part,tourniquet[i]&&tourniquetTicks[i]>1200,amputated[i]);
        }
        survival.organs().advancePunctures(chestDrain);
        if (chestDrain) {
            lungCollapse=Math.max(0,lungCollapse-.0006f);
            chestDrain=lungCollapse>0 || survival.organs().punctures().active();
        }
        survival.setOxygenAvailability(oxygen);
        survival.tick(effectiveEnv,MedicalPhysiology.bloodLossPerTick(totalBleedFlow),sepsis(),
                cardiacTicks<0?0:Math.clamp(blood/.5f,0,1),mode==Mode.LAST_STANDING,
                effectivePain(),brainHealth,drug,profile,totalBleedFlow>.001f);
        for(BodyPart part:BodyPart.values()) {
            survival.organs().constrainMuscle(part,integrity[part.ordinal()]);
            if(amputated[part.ordinal()])survival.organs().setMuscle(part,0,1);
        }
        blood=survival.bloodVolume();
        drug = Math.max(0, drug - .0002f*survival.drugClearance());
        float activeDrug=survival.effectiveOpiate(drug);
        float depression = Math.clamp((activeDrug - .7f) / .6f, 0, 1.8f);
        float ventilation = (1-lungCollapse)*survival.lungFunction();
        float exchange = MedicalPhysiology.breathDelta(effectiveEnv, oxygen, ventilation, depression, cardiacTicks<0);
        oxygen = unit(oxygen + exchange - depression * .0012f
                - Math.max(0, .35f - blood) * .0015f - sepsis() * .00015f);
        if (moving && oxygen < .7f) oxygen = unit(oxygen - (sprinting ? .00018f : .00006f));
        boolean exertion = moving && mode != Mode.UNCONSCIOUS;
        float recovery = exertion || cardiacTicks < 0 ? 0 : .0015f * survival.oxygenatedFlow(Math.min(oxygen,ventilation))
                * Math.min(1,survival.hydration()*2)*Math.min(1,survival.nutrition()*2)*(1-survival.fatigue()*.7f);
        if (voluntarySleeping && cardiacTicks >= 0) recovery = Math.max(recovery, .00085f);
        float load=1+Math.max(0,effectiveEnv.encumbrance()-.5f)*.6f;
        // Continuous ground sprinting costs reserves too; a jump is one modest extra debit,
        // not a multiplier repeated throughout every airborne tick.
        float jumpCost = effectiveEnv.jumping() && mode == Mode.CONSCIOUS ? .0025f : 0;
        energy = unit(energy + recovery - ((exertion ? sprinting ? .000325f : .00005f : 0)+jumpCost)*load*(2-ventilation)
                - Math.max(0,activeDrug-.3f)*.00012f - sepsis()*.00018f - survival.systemicStress()*.00018f);
        if(survival.nutrition()<.08f) energy=unit(energy-.0001f);
        if(mode!=Mode.LAST_STANDING&&mode!=Mode.DYING) {
            float delivery=cardiacTicks<0?(cprSupportTicks>0?.30f*oxygen*Math.clamp(blood/.5f,0,1):0):survival.oxygenatedFlow(oxygen);
            brainHealth=BrainPhysiology.advance(brainHealth,delivery,survival.nutrition(),survival.hydration(),
                    survival.systemicStress(),!moving||effectiveEnv.sleeping());
        }
        if(survival.thermalStress()>.8f) integrity[BodyPart.TORSO.ordinal()]=unit(integrity[BodyPart.TORSO.ordinal()]-.000025f);
        if (heatThoughtCooldown > 0) heatThoughtCooldown--;
        if (survival.temperature() >= 41.0f) {
            float heatInjury = Math.clamp((survival.temperature() - 41.0f) / 4.0f, 0f, 1f);
            survival.thermalInjury(heatInjury);
            blood = survival.bloodVolume();
            int torsoIdx = BodyPart.TORSO.ordinal();
            int headIdx = BodyPart.HEAD.ordinal();
            integrity[torsoIdx] = unit(integrity[torsoIdx] - 0.00055f * heatInjury);
            integrity[headIdx] = unit(integrity[headIdx] - 0.00045f * heatInjury);
            localPain[torsoIdx] = unit(localPain[torsoIdx] + 0.00060f * heatInjury);
            localPain[headIdx] = unit(localPain[headIdx] + 0.00050f * heatInjury);
            brainHealth = unit(brainHealth - 0.00035f * heatInjury);
            oxygen = unit(oxygen - 0.00080f * heatInjury);
            if (survival.temperature() >= 42.0f && heatThoughtCooldown == 0) {
                heatThoughtCooldown = 20 * 35;
                recordComplication("Тело перегревается... от жара отказывают органы!");
            }
        }
        if(survival.nutrition()<.02f||survival.hydration()<.04f||survival.systemicStress()>.85f)
            integrity[BodyPart.TORSO.ordinal()]=unit(integrity[BodyPart.TORSO.ordinal()]-.000025f);
        if (cardiacTicks < 0) {
            if(cprSupportTicks>0)cprSupportTicks--;
            else cardiacTicks = CardiacRhythm.advance(cardiacTicks, false);
            if (cardiacTicks == 0) { kill(); return; }
            oxygen = unit(oxygen - (cprSupportTicks>0?.0006f:.0024f)); energy = unit(energy - .0012f); bpm = 0;
            return;
        }
        evaluateAndAlign(true);
        if (mode == Mode.DEAD) { bpm = 0; return; }
        if (mode != Mode.LAST_STANDING && mode != Mode.DYING) {
            boolean strain = survival.cardiacFunction()<.45f || survival.stimulantAction() > .92f
                    || blood < .55f && oxygen < .64f
                    || integrity[BodyPart.TORSO.ordinal()] < .48f && oxygen < .65f;
            cardiacTicks = CardiacRhythm.advance(cardiacTicks, strain);
            if (cardiacTicks < 0) {
                mode = Mode.UNCONSCIOUS; wakeTicks = stableTicks = 0; bpm = 0;
                survival.mental().onNearDeath(0.20f);
                return;
            }
        } else cardiacTicks = 0;
        float target = 72 + (moving ? sprinting ? 65 : 18 : 0) + effectivePain() * 38
                + (1 - blood) * 65 - Math.min(1, depression) * 65;
        if (lastStandingBoostTicks > 0) target += 20;
        target+=survival.stimulantAction()*25+survival.systemicStress()*18+(1-survival.cardiacFunction())*35;
        target = Math.clamp(target, 18, 200);
        if (CardiacRhythm.unstable(cardiacTicks)) {
            bpm = CardiacRhythm.racingBpm(cardiacTicks);
        } else bpm += (target - bpm) * (target > bpm ? .04f : .015f);
        if (voluntarySleeping) {
            if (mode != Mode.CONSCIOUS || cardiacTicks < 0) {
                voluntarySleeping = false;
                voluntarySleepTicks = 0;
            } else {
                voluntarySleepTicks++;
                boolean wellRested = voluntarySleepTicks >= FULL_SLEEP_TICKS;
                boolean fullConsciousness = voluntarySleepTicks >= MIN_CONSCIOUS_WAKE_TICKS
                        && consciousness() >= 0.999f && energy >= 0.99f && survival.fatigue() <= 0.02f;
                if (wellRested || fullConsciousness) {
                    voluntarySleeping = false;
                    voluntarySleepTicks = 0;
                    survival.wakeFromNight();
                }
            }
        }
    }

    /** For environmental suffocation/drowning: no invented anatomical cut is created. */
    public void reduceOxygen(float amount) {
        if (mode == Mode.DEAD || !Float.isFinite(amount) || amount <= 0) return;
        if (acuteTraumaDepth > 0) acuteTraumaApplied = true;
        oxygen = unit(oxygen - amount);
        evaluateAndAlign(false);
    }

    public void consume(float nutrition,float hydration) { if(mode!=Mode.DEAD) survival.feed(nutrition,hydration); }
    public void consumeMood(float moodDelta,float stressDelta,float psychosisDelta) {
        if(mode!=Mode.DEAD) survival.mental().onFoodConsumed(moodDelta,stressDelta,psychosisDelta);
    }
    public void onCaveSound() { if(mode!=Mode.DEAD) survival.mental().onCaveSound(); }
    public void onCompanionship() { if(mode!=Mode.DEAD) survival.mental().onCompanionshipOrPet(); }
    public void irradiate(float doseGy) { if(mode!=Mode.DEAD)survival.irradiate(doseGy); }
    public void poison(float amount) {
        if (mode != Mode.DEAD) {
            if (acuteTraumaDepth > 0 && amount > 0) acuteTraumaApplied = true;
            survival.poison(amount);
            if (amount >= 0.25f || survival.snapshot(0, 1).toxin() >= 0.45f) {
                recordComplication(survival.mental().evaluateTraumaComplication(
                        lastEnvironment, profile, Math.clamp(amount, 0.35f, 1f),
                        false, false, false, true));
            }
        }
    }
    public void drinkContaminated(float pathogens,float chemicals){if(mode!=Mode.DEAD)survival.drinkContaminated(pathogens,chemicals);}
    public void caffeinate(float amount){if(mode!=Mode.DEAD)survival.caffeinate(amount);}
    public void starve(float amount) {
        if(mode==Mode.DEAD||!Float.isFinite(amount)||amount<=0)return;
        if (acuteTraumaDepth > 0) acuteTraumaApplied = true;
        survival.starvation(amount); energy=unit(energy-amount*.025f); evaluateAndAlign(false);
    }
    public void finishNightSleep() { if(mode!=Mode.DEAD)survival.wakeFromNight(); }

    /** Amputates a limb (never head or torso): clears limb infection, leaves a bleeding stump. */
    public boolean amputate(BodyPart part) {
        return amputate(part,0);
    }

    public boolean canGrip(BodyPart arm) {
        return arm.isArm() && limbs[arm.ordinal()].canGrip();
    }

    public boolean amputate(BodyPart part,int keep) {
        int i=part.ordinal();
        if (mode == Mode.DEAD || !part.isLimb() || keep<0 || keep>=limbs[i].retained()) return false;
        limbs[i]=new LimbState(keep,limbs[i].fractures());
        amputated[i] = keep==0;
        integrity[i] = Math.min(integrity[i],limbs[i].length()/12f);
        fractured[i] = limbs[i].fractures()!=0;
        dislocated[i] = false;
        splinted[i] = false;
        tourniquet[i] = false;
        suppressedBleeding[i] = BleedProfile.NONE;
        tourniquetTicks[i] = 0;
        foreignBodies[i] = false;
        boneHealing[i] = 0;
        dislocationHealing[i] = 0;
        infection[i] = 0f;
        infectionAgeTicks[i] = 0;
        disinfectionTicks[i] = Math.max(disinfectionTicks[i], 2400);
        bandaged[i] = false;
        bandageSoak[i] = 0f;
        openWounds[i] = true;
        localPain[i] = 1.0f;
        bleeding[i] = new BleedProfile(0.03f, 0.06f, 0.07f);
        faintRecovered = false;
        voluntarySleeping = false;
        voluntarySleepTicks = 0;
        survival.mental().onTrauma(14f);
        survival.mental().onNearDeath(0.18f);
        recordComplication(survival.mental().evaluateTraumaComplication(
                lastEnvironment, profile, 0.9f, true, false, false, false));
        evaluateAndAlign(false);
        return true;
    }

    /** Only a newly detached length takes a share of the current circulating reserve. */
    public float transferLimbBlood(BodyPart part,int before,int keep) {
        if (!part.isLimb() || keep<0 || before>3 || before<=keep || limbs[part.ordinal()].retained()!=keep) return 0;
        float length=(LimbState.length(before)-LimbState.length(keep))/12f;
        float moved=survival.loseBlood(blood*length*(part.isLeg()?.065f:.035f));
        blood=survival.bloodVolume();
        evaluateAndAlign(false);
        return moved;
    }

    /** Explicit lethal sources such as void/kill; ordinary attacks use damage(). */
    public void kill() { mode = Mode.DEAD; bpm = 0; wakeTicks = lastStandingTicks = cardiacTicks = cprSupportTicks = 0; dyingTicks = 0; lastStandingRecovery = false; }

    /** Temporary pose changes do not alter saved wounds, movement or the medical snapshot. */
    public void hideInPose(BodyPart part) {
        hiddenPoseParts |= 1 << part.ordinal();
    }

    public LimbState posePart(BodyPart part) {
        int i = part.ordinal();
        return (hiddenPoseParts & (1 << i)) == 0 ? limbs[i] : LimbState.ABSENT;
    }

    public Mode mode() { return mode; }
    public SurvivalModel survival() { return survival; }

    public boolean canDefibrillate() { return mode != Mode.DEAD; }

    /** Fictional co-op compressions support perfusion while rescue equipment is prepared.
     * They never restore tissue, blood, brain health or convert the underlying rhythm. */
    public boolean cprCompression() {
        if(mode==Mode.DEAD||cardiacTicks>=0)return false;
        cprSupportTicks=12;
        if(lastEnvironment.breathable())oxygen=Math.max(oxygen,Math.min(.55f,oxygen+.008f*(1-lungCollapse)*survival.lungFunction()));
        return true;
    }

    /**
     * Legacy therapeutic adapter. Device gameplay uses the energy-aware overload below.
     * Never restores oxygen, blood or tissue. The arrest timer models a shockable rhythm.
     */
    public boolean defibrillate() {
        if (!canDefibrillate()) return false;
        if (CardiacRhythm.shockable(cardiacTicks)) {
            cprSupportTicks = 0;
            cardiacTicks = CardiacRhythm.RECOVERY;
            bpm = 78;
        }
        return true;
    }

    /** Apply every delivered device shock on the server, including failed/harmful shocks.
     * Deterministic given the server RNG sample; no client-supplied success or rhythm.
     */
    public DefibShockPolicy.Result defibrillate(boolean automatic,float charge,float roll) {
        if(!canDefibrillate())return DefibShockPolicy.Result.REJECTED;
        float vulnerability=Math.clamp((1-oxygen)+(1-blood)+survival.systemicStress(),0,1);
        var effect=DefibShockPolicy.assess(cardiacTicks,automatic,charge,roll,vulnerability);
        var result=effect.result();
        if(result==DefibShockPolicy.Result.REJECTED||result==DefibShockPolicy.Result.BLOCKED)return result;
        int torso=BodyPart.TORSO.ordinal();
        // Local heat/electrical injury is not a cut, bleeding, fracture or global temperature jump.
        integrity[torso]=unit(integrity[torso]-effect.injury()*.35f);
        burns[torso]=unit(burns[torso]+effect.injury());
        if(!automatic)localPain[torso]=unit(localPain[torso]+.025f+effect.power()*.06f+effect.injury());
        if(result==DefibShockPolicy.Result.CONVERTED) {
            cprSupportTicks=0;
            cardiacTicks=CardiacRhythm.RECOVERY;bpm=78;wakeTicks=stableTicks=0;
            survival.mental().onNearDeath(0.08f);
        } else if(result==DefibShockPolicy.Result.ARREST) {
            cardiacTicks=-CardiacRhythm.RESCUE;
        } else if(result==DefibShockPolicy.Result.ARRHYTHMIA) {
            cardiacTicks=CardiacRhythm.WARNING+Math.round(effect.power()*120);
            bpm=CardiacRhythm.racingBpm(cardiacTicks);
        } else if(cardiacTicks>=0&&effect.injury()>0) {
            // Excessive failed shocks aggravate an already unstable rhythm; they do not heal it.
            int worsened=cardiacTicks+Math.round(effect.injury()*600);
            cardiacTicks=worsened>=CardiacRhythm.COLLAPSE?-CardiacRhythm.RESCUE:worsened;
            if(cardiacTicks>=0)bpm=CardiacRhythm.racingBpm(cardiacTicks);
        }
        if(cardiacTicks<0) {
            mode=Mode.UNCONSCIOUS;wakeTicks=stableTicks=0;bpm=0;
            // Failed shocks during VF never replenish the remaining rescue window.
        }
        if(result==DefibShockPolicy.Result.NO_CONVERSION&&effect.injury()>0)
            return cardiacTicks<0?DefibShockPolicy.Result.ARREST:DefibShockPolicy.Result.ARRHYTHMIA;
        return result;
    }

    public boolean removeTourniquet(BodyPart part) {
        int i = Objects.requireNonNull(part).ordinal();
        if (!tourniquet[i] || mode == Mode.DEAD) return false;
        tourniquet[i] = false; tourniquetTicks[i] = 0;
        bleeding[i] = suppressedBleeding[i];suppressedBleeding[i]=BleedProfile.NONE;
        evaluateAndAlign(false);
        return true;
    }

    public boolean removeSplint(BodyPart part) {
        int i=Objects.requireNonNull(part).ordinal();
        if(!splinted[i]||mode==Mode.DEAD)return false;
        splinted[i]=false;
        // Removal never heals a fracture or discards its existing recovery progress.
        evaluateAndAlign(false);return true;
    }

    private boolean canIncubate(int i) {
        return (openWounds[i] && integrity[i] < .8f) || foreignBodies[i];
    }

    private float infectionDelta(int i) {
        boolean treated = disinfectionTicks[i] > 0;
        if (infection[i] == 0 && (treated || !canIncubate(i)
                || infectionAgeTicks[i] < WoundInfection.INCUBATION_TICKS)) return 0;
        float change = WoundInfection.localDelta(treated, foreignBodies[i]);
        if (change > 0) change *= 1 + survival.infectionPressure();
        return change - .000075f * survival.antibioticAction();
    }

    public BodySnapshot snapshot() {
        PartSnapshot[] parts = new PartSnapshot[PARTS];
        float totalIntegrity = 0;
        for (int i = 0; i < PARTS; i++) {
            parts[i] = new PartSnapshot(integrity[i], bleeding[i], limbPain(i), fractured[i],
                    bandaged[i], splinted[i], tourniquet[i], infection[i], disinfectionTicks[i] > 0,
                    anestheticTicks[i] > 40, bandageSlowAmount[i],burns[i],internalBleeding[i],openWounds[i],
                    foreignBodies[i],fractured[i]?Math.clamp((float)boneHealing[i]/BONE_HEAL_TARGET,0,1):1,coldInjuries[i],
                    disinfectionTicks[i], infectionDelta(i), amputated[i], bandageSoak[i],dislocated[i],
                    dislocated[i]?1f-Math.clamp((float)dislocationHealing[i]/DISLOCATION_HEAL_TARGET,0,1):0f,limbs[i]);
            totalIntegrity += integrity[i];
        }
        float condition = Math.min(Math.min(vitalIntegrity() * 1.15f, blood * 1.15f),
                Math.min(oxygen * 1.15f, totalIntegrity / PARTS - effectivePain() * .08f));
        if (mode == Mode.UNCONSCIOUS) condition = Math.min(condition, .32f);
        if (mode == Mode.LAST_STANDING) condition = Math.min(condition, .15f);
        if (mode == Mode.DYING) condition = Math.min(condition, .12f);
        if (mode == Mode.DEAD) condition = 0;
        float progress = mode == Mode.UNCONSCIOUS ? (float) wakeTicks / WAKE_UP_TICKS
                : mode == Mode.LAST_STANDING ? (float) lastStandingTicks / LAST_STANDING_TICKS
                : mode == Mode.DYING ? (float) Math.max(0, dyingTicks) / DYING_TICKS : 1;
        float sleepProg = (voluntarySleeping && mode == Mode.CONSCIOUS)
                ? Math.clamp((float) voluntarySleepTicks / FULL_SLEEP_TICKS, 0f, 1f) : 0f;
        return new BodySnapshot(unit(condition), blood, oxygen, effectivePain(), drug, bpm, mode,
                progress, energy, consciousness(), parts,survival.snapshot(totalInternalBleeding(),1-lungCollapse),null,cardiacTicks,brainHealth,
                voluntarySleeping && mode == Mode.CONSCIOUS, sleepProg);
    }

    /** Snapshot-only restore is conservative; use SavedState to preserve all treatment timers. */
    public static BodyModel restore(BodySnapshot snapshot) {
        BodyModel model = fromSnapshot(snapshot);
        model.validateDyingState();
        return model;
    }

    private static BodyModel fromSnapshot(BodySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        BodyModel model = new BodyModel();
        model.loadSnapshot(snapshot);
        model.lastStandingSpent = snapshot.mode() != Mode.CONSCIOUS;
        model.lastStandingBoostTicks = model.lastStandingSpent ? LAST_STANDING_BOOST_TICKS : 0;
        if (snapshot.mode() == Mode.LAST_STANDING && model.vitalIntegrity() <= .11f)
            model.restoreLastStandingReserves(); // Migrate the old lethal-timer save conservatively.
        model.reconcileBlood();
        return model;
    }

    /** Keep the Totem's existing reserve reset without erasing vessel types, tourniquet residuals, or mental trauma. */
    public BodyModel reviveWithTotem() {
        BodySnapshot old = snapshot(); PartSnapshot[] parts = old.parts();
        for (BodyPart part : BodyPart.values()) {
            PartSnapshot p = old.part(part);
            BleedProfile reduced = p.externalBleeding().scale(.25f);
            parts[part.ordinal()] = new PartSnapshot(part.isVital() ? Math.max(.35f, p.integrity()) : p.integrity(),
                    reduced.total(), p.pain() * .5f, p.fractured(), p.bandaged(), p.splinted(), p.tourniquet(),
                    p.infection(), p.disinfected(), p.anesthetized()).withExternalBleeding(reduced).withLimb(p.limb());
            parts[part.ordinal()] = parts[part.ordinal()].withDislocation(p.dislocated(),p.dislocationRecovery());
        }
        BodyModel recovered = restore(new BodySnapshot(.25f, Math.max(.5f, old.blood()), Math.max(.6f, old.oxygen()),
                old.pain() * .5f, Math.min(.4f, old.drug()), 85, Mode.UNCONSCIOUS, 0,
                Math.max(.5f, old.energy()), .4f, parts).withBrainHealth(old.brainHealth()));
        recovered.setProfile(this.profile);
        recovered.lobotomized = lobotomized;
        recovered.setDiscoveredChemRecipes(this.discoveredChemRecipes);
        recovered.survival = SurvivalModel.restore(survival.save(totalInternalBleeding(), 1 - lungCollapse));
        recovered.chestDrain = chestDrain && recovered.survival.organs().punctures().active();
        recovered.survival.mental().onNearDeath(0.25f);
        recovered.blood = Math.max(.5f, old.blood());
        recovered.reconcileBlood();
        for(int i=0;i<PARTS;i++) recovered.suppressedBleeding[i]=suppressedBleeding[i].scale(.25f);
        return recovered;
    }

    /** Create a fresh physical body after death while remembering depression, PTSD, and death trauma. */
    public BodyModel respawnAfterDeath() {
        BodyModel fresh = new BodyModel();
        fresh.setProfile(this.profile);
        fresh.setDiscoveredChemRecipes(this.discoveredChemRecipes);
        fresh.survival.setMental(this.survival.mental().rememberOnDeath());
        return fresh;
    }

    /** Create a fresh physical body preserving current mental memory without counting another death. */
    public BodyModel withFreshBodyRememberingMental() {
        BodyModel fresh = new BodyModel();
        fresh.setProfile(this.profile);
        fresh.setDiscoveredChemRecipes(this.discoveredChemRecipes);
        fresh.survival.setMental(this.survival.mental().copyMemory());
        return fresh;
    }

    public SavedState saveState() {
        return new SavedState(snapshot(), careTicks, regenerationTicks, tourniquetTicks,
                lastStandingSpent, stableTicks, lastStandingTicks, lastStandingBoostTicks, dyingTicks,
                disinfectionTicks, anestheticTicks, infectionAgeTicks, skinHealAmount, bandageSlowAmount, localPain,
                new WoundState(burns,internalBleeding,openWounds,foreignBodies,boneHealing,coolingTicks,lungCollapse,chestDrain,
                        suppressedBleeding,coldInjuries,amputated,bandageSoak,dislocationHealing),
                survival.save(totalInternalBleeding(),1-lungCollapse), faintRecovered,
                voluntarySleeping && mode == Mode.CONSCIOUS, voluntarySleepTicks, discoveredChemRecipes(), lobotomized,
                recoveringAfterLastStand());
    }

    public static BodyModel restoreState(SavedState state) {
        Objects.requireNonNull(state, "state");
        BodyModel model = fromSnapshot(state.snapshot());
        model.setDiscoveredChemRecipes(state.discoveredChemRecipes());
        model.lobotomized = state.lobotomized();
        copyTimers(state.careTicks(), model.careTicks);
        copyTimers(state.regenerationTicks(), model.regenerationTicks);
        copyTimers(state.tourniquetTicks(), model.tourniquetTicks);
        model.lastStandingSpent = state.lastStandingSpent();
        model.lastStandingRecovery = state.lastStandingRecovery() && model.mode == Mode.UNCONSCIOUS;
        model.faintRecovered = state.faintRecovered();
        model.voluntarySleeping = state.voluntarySleeping() && model.mode == Mode.CONSCIOUS;
        model.voluntarySleepTicks = model.voluntarySleeping ? Math.clamp(state.voluntarySleepTicks(), 0, FULL_SLEEP_TICKS) : 0;
        model.stableTicks = Math.clamp(state.stableTicks(), 0, 1200);
        model.lastStandingTicks = Math.clamp(state.lastStandingTicks(), 0, LAST_STANDING_TICKS);
        model.lastStandingBoostTicks = Math.clamp(state.lastStandingBoostTicks(), 0, LAST_STANDING_BOOST_TICKS);
        model.dyingTicks = Math.clamp(state.dyingTicks(), -1, DYING_TICKS);
        copyTimers(state.disinfectionTicks(), model.disinfectionTicks);
        copyTimers(state.anestheticTicks(), model.anestheticTicks);
        copyTimers(state.infectionAgeTicks(), model.infectionAgeTicks);
        System.arraycopy(state.skinHealAmount(), 0, model.skinHealAmount, 0, PARTS);
        System.arraycopy(state.bandageSlowAmount(), 0, model.bandageSlowAmount, 0, PARTS);
        System.arraycopy(state.rawLocalPain(), 0, model.localPain, 0, PARTS);
        WoundState wounds=state.wounds();
        System.arraycopy(wounds.burns(),0,model.burns,0,PARTS); System.arraycopy(wounds.internalBleeding(),0,model.internalBleeding,0,PARTS);
        System.arraycopy(wounds.openWounds(),0,model.openWounds,0,PARTS); System.arraycopy(wounds.foreignBodies(),0,model.foreignBodies,0,PARTS);
        copyTimers(wounds.boneHealing(),model.boneHealing);copyTimers(wounds.dislocationHealing(),model.dislocationHealing);
        copyTimers(wounds.coolingTicks(),model.coolingTicks);
        System.arraycopy(wounds.suppressedFlows(),0,model.suppressedBleeding,0,PARTS);
        System.arraycopy(wounds.coldInjuries(),0,model.coldInjuries,0,PARTS);
        System.arraycopy(wounds.amputated(),0,model.amputated,0,PARTS);
        System.arraycopy(wounds.bandageSoak(),0,model.bandageSoak,0,PARTS);
        for(int i=0;i<PARTS;i++)if(model.amputated[i]) {
            model.dislocated[i]=false;model.dislocationHealing[i]=0;
            model.fractured[i]=false;model.boneHealing[i]=0;model.limbs[i]=LimbState.ABSENT;
        }
        model.lungCollapse=wounds.lungCollapse();
        model.survival=SurvivalModel.restore(state.survivalState());
        model.chestDrain=wounds.chestDrain() && (model.lungCollapse>0 || model.survival.organs().punctures().active());
        model.blood=model.survival.bloodVolume();
        model.validateDyingState();
        return model;
    }

    /** Serializable fields, independent of a particular NBT/JSON codec. */
    public record SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
            int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
            int lastStandingBoostTicks, int dyingTicks, int[] disinfectionTicks, int[] anestheticTicks,
            int[] infectionAgeTicks, float[] skinHealAmount, float[] bandageSlowAmount, float[] rawLocalPain,
            WoundState wounds,SurvivalModel.SavedState survivalState, boolean faintRecovered,
            boolean voluntarySleeping, int voluntarySleepTicks, int discoveredChemRecipes, boolean lobotomized,
            boolean lastStandingRecovery) {
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
                int lastStandingBoostTicks, int dyingTicks, int[] disinfectionTicks, int[] anestheticTicks,
                int[] infectionAgeTicks, float[] skinHealAmount, float[] bandageSlowAmount, float[] rawLocalPain,
                WoundState wounds, SurvivalModel.SavedState survivalState, boolean faintRecovered,
                boolean voluntarySleeping, int voluntarySleepTicks, int discoveredChemRecipes, boolean lobotomized) {
            this(snapshot, careTicks, regenerationTicks, tourniquetTicks, lastStandingSpent, stableTicks,
                    lastStandingTicks, lastStandingBoostTicks, dyingTicks, disinfectionTicks, anestheticTicks,
                    infectionAgeTicks, skinHealAmount, bandageSlowAmount, rawLocalPain, wounds, survivalState,
                    faintRecovered, voluntarySleeping, voluntarySleepTicks, discoveredChemRecipes, lobotomized, false);
        }
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
                int lastStandingBoostTicks, int dyingTicks, int[] disinfectionTicks, int[] anestheticTicks,
                int[] infectionAgeTicks, float[] skinHealAmount, float[] bandageSlowAmount, float[] rawLocalPain,
                WoundState wounds, SurvivalModel.SavedState survivalState, boolean faintRecovered,
                boolean voluntarySleeping, int voluntarySleepTicks) {
            this(snapshot, careTicks, regenerationTicks, tourniquetTicks, lastStandingSpent, stableTicks,
                    lastStandingTicks, lastStandingBoostTicks, dyingTicks, disinfectionTicks, anestheticTicks,
                    infectionAgeTicks, skinHealAmount, bandageSlowAmount, rawLocalPain, wounds, survivalState,
                    faintRecovered, voluntarySleeping, voluntarySleepTicks, ChemicalRecipeBook.STARTER_MASK, false);
        }
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
                int lastStandingBoostTicks, int dyingTicks, int[] disinfectionTicks, int[] anestheticTicks,
                int[] infectionAgeTicks, float[] skinHealAmount, float[] bandageSlowAmount, float[] rawLocalPain,
                WoundState wounds, SurvivalModel.SavedState survivalState, boolean faintRecovered) {
            this(snapshot, careTicks, regenerationTicks, tourniquetTicks, lastStandingSpent, stableTicks,
                    lastStandingTicks, lastStandingBoostTicks, dyingTicks, disinfectionTicks, anestheticTicks,
                    infectionAgeTicks, skinHealAmount, bandageSlowAmount, rawLocalPain, wounds, survivalState, faintRecovered,
                    snapshot.voluntarySleeping(), Math.round(snapshot.sleepProgress() * FULL_SLEEP_TICKS),
                    ChemicalRecipeBook.STARTER_MASK, false);
        }
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
                int lastStandingBoostTicks, int dyingTicks, int[] disinfectionTicks, int[] anestheticTicks,
                int[] infectionAgeTicks, float[] skinHealAmount, float[] bandageSlowAmount, float[] rawLocalPain,
                WoundState wounds, SurvivalModel.SavedState survivalState) {
            this(snapshot, careTicks, regenerationTicks, tourniquetTicks, lastStandingSpent, stableTicks,
                    lastStandingTicks, lastStandingBoostTicks, dyingTicks, disinfectionTicks, anestheticTicks,
                    infectionAgeTicks, skinHealAmount, bandageSlowAmount, rawLocalPain, wounds, survivalState, false);
        }
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks, int lastStandingTicks,
                int lastStandingBoostTicks,int dyingTicks,int[] disinfectionTicks,int[] anestheticTicks,
                int[] infectionAgeTicks,float[] skinHealAmount,float[] bandageSlowAmount,float[] rawLocalPain) {
            this(snapshot,careTicks,regenerationTicks,tourniquetTicks,lastStandingSpent,stableTicks,lastStandingTicks,
                    lastStandingBoostTicks,dyingTicks,disinfectionTicks,anestheticTicks,infectionAgeTicks,skinHealAmount,
                    bandageSlowAmount,rawLocalPain,WoundState.legacy(snapshot),new SurvivalModel.SavedState(snapshot.survival(),0,0));
        }
        public SavedState(BodySnapshot snapshot, int[] careTicks, int[] regenerationTicks,
                int[] tourniquetTicks, boolean lastStandingSpent, int stableTicks) {
            this(snapshot, careTicks, regenerationTicks, tourniquetTicks, lastStandingSpent, stableTicks,
                    snapshot.mode() == Mode.LAST_STANDING ? Math.round(snapshot.consciousnessProgress() * LAST_STANDING_TICKS) : 0,
                    lastStandingSpent ? LAST_STANDING_BOOST_TICKS : 0,
                    snapshot.mode() == Mode.DYING ? Math.round(snapshot.consciousnessProgress() * DYING_TICKS) : -1,
                    new int[PARTS], new int[PARTS], new int[PARTS], new float[PARTS], new float[PARTS], snapshotPain(snapshot));
        }
        public SavedState {
            Objects.requireNonNull(snapshot, "snapshot");
            Objects.requireNonNull(wounds, "wounds"); Objects.requireNonNull(survivalState, "survivalState");
            careTicks = checkedTimers(careTicks); regenerationTicks = checkedTimers(regenerationTicks);
            tourniquetTicks = checkedTimers(tourniquetTicks);
            disinfectionTicks = checkedTimers(disinfectionTicks); anestheticTicks = checkedTimers(anestheticTicks);
            infectionAgeTicks = checkedTimers(infectionAgeTicks);
            skinHealAmount = checkedCare(skinHealAmount); bandageSlowAmount = checkedCare(bandageSlowAmount);
            rawLocalPain = checkedCare(rawLocalPain);
            for (float value : rawLocalPain) if (value > 1) throw new IllegalArgumentException("Invalid raw pain");
        }
        @Override public int[] careTicks() { return careTicks.clone(); }
        @Override public int[] regenerationTicks() { return regenerationTicks.clone(); }
        @Override public int[] tourniquetTicks() { return tourniquetTicks.clone(); }
        @Override public int[] disinfectionTicks() { return disinfectionTicks.clone(); }
        @Override public int[] anestheticTicks() { return anestheticTicks.clone(); }
        @Override public int[] infectionAgeTicks() { return infectionAgeTicks.clone(); }
        @Override public float[] skinHealAmount() { return skinHealAmount.clone(); }
        @Override public float[] bandageSlowAmount() { return bandageSlowAmount.clone(); }
        @Override public float[] rawLocalPain() { return rawLocalPain.clone(); }
    }

    private void loadSnapshot(BodySnapshot state) {
        blood = state.blood(); oxygen = state.oxygen(); energy = state.energy(); drug = state.drug(); bpm = state.bpm(); mode = state.mode();
        brainHealth=state.brainHealth();
        cardiacTicks = state.cardiacTicks();
        if (cardiacTicks < 0) mode = Mode.UNCONSCIOUS;
        survival=new SurvivalModel(state.survival()); lungCollapse=1-state.survival().lungFunction();
        wakeTicks = mode == Mode.UNCONSCIOUS ? Math.round(state.consciousnessProgress() * WAKE_UP_TICKS) : 0;
        lastStandingTicks = mode == Mode.LAST_STANDING ? Math.round(state.consciousnessProgress() * LAST_STANDING_TICKS) : 0;
        dyingTicks = mode == Mode.DYING ? Math.round(state.consciousnessProgress() * DYING_TICKS) : -1;
        for (BodyPart part : BodyPart.values()) {
            int i = part.ordinal(); PartSnapshot value = state.part(part);
            integrity[i] = part.isLimb()?Math.min(value.integrity(),value.limb().length()/12f):value.integrity();
            bleeding[i] = value.tourniquet() ? BleedProfile.NONE : value.externalBleeding(); localPain[i] = value.pain();
            fractured[i] = value.fractured(); bandaged[i] = value.bandaged(); splinted[i] = value.splinted();
            dislocated[i] = value.dislocated()&&!value.fractured()&&!value.amputated();
            tourniquet[i] = value.tourniquet();
            infection[i] = value.infection();
            burns[i]=value.burn(); internalBleeding[i]=value.internalBleeding(); openWounds[i]=value.openWound();
            foreignBodies[i]=value.foreignBody();
            boneHealing[i] = value.fractured() ? Math.round(value.boneRecovery() * BONE_HEAL_TARGET) : 0;
            dislocationHealing[i] = dislocated[i]
                    ? Math.round((1f-value.dislocationRecovery()) * DISLOCATION_HEAL_TARGET) : 0;
            coldInjuries[i]=value.coldInjury();
            amputated[i]=value.amputated(); limbs[i]=value.limb();
            bandageSoak[i]=value.bandageSoak();
            bandageSlowAmount[i] = value.bandageCare();
            disinfectionTicks[i] = value.disinfectionTicks();
            anestheticTicks[i] = value.anesthetized() ? 1200 : 0;
        }
        if (mode == Mode.DEAD) bpm = 0;
    }

    /** Finish a mild recovery early without changing oxygen, blood or injury. */
    public boolean tryStandUp() {
        if (cardiacTicks < 0 || mode != Mode.UNCONSCIOUS || wakeTicks < WakeRecovery.EARLY_STAND_TICKS
                || !WakeRecovery.canStandEarly(snapshot())) return false;
        energy = unit(energy - WakeRecovery.STAND_ENERGY_COST);
        finishFaintRecovery();
        return true;
    }

    private void finishFaintRecovery() {
        mode = Mode.CONSCIOUS;
        wakeTicks = 0;
        faintRecovered = true;
        lastStandingRecovery = false;
    }

    private boolean inCrisis() {
        return MedicalDeathPolicy.crisis(integrity[BodyPart.HEAD.ordinal()], integrity[BodyPart.TORSO.ordinal()],
                blood, oxygen, blood <= .16f ? totalBleeding() : 0) != MedicalDeathPolicy.Crisis.NONE;
    }

    /** A saved partial timer belongs only to the same, still active crisis. Check after restoring all wounds. */
    private void validateDyingState() {
        if (mode == Mode.DYING) {
            if (!inCrisis()) evaluate(false);
            else if (dyingTicks < 0) dyingTicks = DYING_TICKS;
        } else if (mode != Mode.DEAD) dyingTicks = -1;
    }

    private void evaluate(boolean elapsedTick) {
        if (mode == Mode.DEAD || cardiacTicks < 0) return;
        boolean extreme = inCrisis();
        if (mode == Mode.LAST_STANDING) {
            if (inLavaNow) {
                // Molten rock negates any adrenaline reprieve while still immersed.
                lastStandingTicks = 0;
            } else {
                if (elapsedTick && lastStandingTicks > 0) lastStandingTicks--;
                if (lastStandingTicks > 0) return;
            }
            // The intro/heartbeat transition happens while still lying down. Recovery or an
            // explicit stand attempt, rather than the intro ending, puts the player back on their feet.
            mode = Mode.UNCONSCIOUS;
            wakeTicks = WakeRecovery.EARLY_STAND_TICKS;
            lastStandingRecovery = true;
        }
        if (mode == Mode.DYING) {
            if (!extreme) {
                // Re-evaluate normal fainting with real brain function. A healthy rescue needs no second blackout.
                dyingTicks = -1;
                mode = Mode.CONSCIOUS;
                wakeTicks = 0;
                faintRecovered = false;
            } else {
                if (inLavaNow) {
                    if (elapsedTick) dyingTicks -= 15;
                    if (vitalIntegrity() <= .04f || oxygen <= .08f) dyingTicks = 0;
                } else if (elapsedTick && dyingTicks > 0) {
                    dyingTicks--;
                }
                if (dyingTicks <= 0) kill();
                return;
            }
        }
        if (extreme) {
            if (inLavaNow) {
                lastStandingSpent = true;
                dyingTicks = 40;
                mode = Mode.DYING; wakeTicks = stableTicks = 0;
                if (vitalIntegrity() <= .04f || oxygen <= .08f) kill();
                return;
            }
            if (lastStandingSpent) {
                if (acuteTraumaDepth > 0 && acuteTraumaApplied) { kill(); return; }
                if (dyingTicks < 0) dyingTicks = DYING_TICKS;
                mode = Mode.DYING; wakeTicks = stableTicks = 0;
                return;
            }
            lastStandingSpent = true; lastStandingTicks = LAST_STANDING_TICKS;
            lastStandingRecovery = false;
            lastStandingBoostTicks = LAST_STANDING_BOOST_TICKS;
            restoreLastStandingReserves();
            survival.mental().onNearDeath(0.16f);
            recordComplication(survival.mental().evaluateTraumaComplication(
                    lastEnvironment, profile, 0.75f,
                    totalBleeding() > 0.01f, inLavaNow, false, false));
            mode = Mode.LAST_STANDING; wakeTicks = stableTicks = 0;
            return;
        }
        boolean faint = vitalIntegrity() <= .22f || blood <= .45f || oxygen <= .45f
                || effectivePain() >= .85f || consciousness() <= .15f;
        boolean blocked = WakeRecovery.blocker(vitalIntegrity(), blood, oxygen, consciousness()) != WakeRecovery.Blocker.NONE;
        if (!faint) faintRecovered = false; // Rearm only after the original trigger clears (hysteresis).
        if (mode == Mode.UNCONSCIOUS) {
            // Persistent pain/tissue damage no longer erase progress every tick. Unsafe physiology
            // pauses the countdown instead; critical Last Standing / dying handling above is unchanged.
            if (!blocked && elapsedTick && ++wakeTicks >= WAKE_UP_TICKS) finishFaintRecovery();
        } else if (faint && (!faintRecovered || blocked)) {
            mode = Mode.UNCONSCIOUS; wakeTicks = stableTicks = 0;
        }
        if (elapsedTick && mode == Mode.CONSCIOUS && blood >= .7f && oxygen >= .7f && vitalIntegrity() >= .6f) {
            stableTicks = Math.min(1200, stableTicks + 1);
            if (stableTicks >= 1200 && lastStandingBoostTicks == 0) {
                // Recovery cannot replenish the once-per-life Last Stand charge.
                dyingTicks = -1;
            }
        } else if (mode != Mode.CONSCIOUS) stableTicks = 0;
    }

    private float vitalIntegrity() { return Math.min(integrity[BodyPart.HEAD.ordinal()], integrity[BodyPart.TORSO.ordinal()]); }
    private void restoreLastStandingReserves() {
        integrity[BodyPart.HEAD.ordinal()] = Math.max(.75f, integrity[BodyPart.HEAD.ordinal()]);
        integrity[BodyPart.TORSO.ordinal()] = Math.max(.5f, integrity[BodyPart.TORSO.ordinal()]);
        blood = Math.max(.5f, blood); oxygen = energy = 1;
        for (int i = 0; i < PARTS; i++) { bleeding[i] = bleeding[i].scale(.05f); infection[i] *= .05f; }
        bpm = Math.max(100, bpm);
    }
    private float totalBleeding() { float sum = 0; for (var profile : bleeding) sum += profile.flow();return sum+totalInternalBleeding(); }
    private float totalInternalBleeding(){float sum=0;for(float value:internalBleeding)sum+=value;return sum;}
    private float sepsis() {
        float sum=survival.gutInfection(),maximum=sum;
        for(float value:infection){sum+=value;maximum=Math.max(maximum,value);}
        return MedicalPhysiology.sepsis(sum,maximum);
    }
    private float limbPain(int i) { return anestheticTicks[i] > 0 ? 0 : localPain[i]; }
    private float consciousness() {
        if (mode == Mode.DEAD || cardiacTicks < 0) return 0;
        float reserves = Math.min(Math.min(unit(oxygen / .8f), unit(blood / .6f)), unit(vitalIntegrity() / .35f));
        float neural=mode==Mode.LAST_STANDING||mode==Mode.DYING?1:Math.min(brainHealth,lobotomized?.84f:1);
        // Breathing changes the oxygen reserve over time. An abrupt puncture must not erase it.
        return unit(neural * reserves * (1 - effectivePain() * .35f)
                * (1 - Math.min(1, survival.effectiveOpiate(drug)) * .45f) * (1 - sepsis() * .4f)
                * Math.max(.1f,survival.oxygenatedFlow(1))*(1-survival.systemicStress()*.45f));
    }
    private float effectivePain() {
        float sum = 0, maximum = 0;
        for (int i = 0; i < PARTS; i++) { float value = limbPain(i); sum += value; maximum = Math.max(maximum, value); }
        float raw = .5f * (sum / PARTS) + .5f * maximum;
        return unit(raw * (1 - Math.min(.8f, survival.effectiveOpiate(drug) * .9f)));
    }
    private void evaluateAndAlign(boolean elapsedTick) { evaluate(elapsedTick); reconcileBlood(); }
    private void reconcileBlood() {
        // Last Standing selection and reserve restoration are unchanged.
        // Only their supernatural volume jump may restore both blood components instantly.
        if(Math.abs(blood-survival.bloodVolume())>.00001f) survival.restoreLastStandingBlood(blood);
    }
    private static float unit(float value) { return Math.clamp(value, 0, 1); }
    private static float[] snapshotPain(BodySnapshot snapshot) {
        float[] values = new float[PARTS];
        for (int i = 0; i < PARTS; i++) values[i] = snapshot.parts()[i].pain();
        return values;
    }
    private static float[] checkedCare(float[] values) {
        Objects.requireNonNull(values, "care");
        if (values.length != PARTS) throw new IllegalArgumentException("Six care buffers required");
        float[] copy = values.clone();
        for (float value : copy) if (!Float.isFinite(value) || value < 0 || value > 10)
            throw new IllegalArgumentException("Invalid care buffer");
        return copy;
    }
    private static int[] checkedTimers(int[] values) {
        Objects.requireNonNull(values, "timers");
        if (values.length != PARTS) throw new IllegalArgumentException("Six timers required");
        int[] copy = values.clone();
        for (int value : copy) if (value < 0) throw new IllegalArgumentException("Negative treatment timer");
        return copy;
    }
    private static void copyTimers(int[] source, int[] target) { System.arraycopy(source, 0, target, 0, PARTS); }
}
