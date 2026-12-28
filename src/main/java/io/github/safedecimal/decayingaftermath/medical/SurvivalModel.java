package io.github.safedecimal.decayingaftermath.medical;

import java.util.Objects;

/** Deterministic 20 Hz adaptation of CU metabolism, fluid balance, liquid pharmacology, and mental health. */
public final class SurvivalModel {
    private float hydration=1,nutrition=1,temperature=37,fatigue,toxin,plasma=1,redCells=1;
    // Available iron reserve and circulating hemoglobin, each relative to its healthy baseline.
    private float iron=1, hemoglobin=1;
    private float antibiotic,stimulant,antagonist,coagulant,encumbrance;
    private float carriedMassKg,carryingCapacityKg=120,oxygenAvailability=1;
    private OrganModel organs=new OrganModel();
    private float gutInfection,pendingGerms;
    private double bodyMassKg=SurvivalSnapshot.DEFAULT_BODY_MASS_KG, radiationGy, bloodLostLiters;
    private int incubationTicks;
    private MentalHealthModel mental=new MentalHealthModel();

    public SurvivalModel() { }
    public SurvivalModel(SurvivalSnapshot s) {
        Objects.requireNonNull(s);
        hydration=s.hydration(); nutrition=s.nutrition(); temperature=s.temperature(); fatigue=s.fatigue();
        toxin=s.toxin(); plasma=s.plasma(); redCells=s.redCells(); antibiotic=s.antibiotic();
        iron=s.iron(); hemoglobin=s.hemoglobin();
        stimulant=s.stimulant(); antagonist=s.antagonist(); coagulant=s.coagulant(); encumbrance=s.encumbrance();
        gutInfection=s.gutInfection();
        organs=new OrganModel(s.organs());carriedMassKg=s.carriedMassKg();carryingCapacityKg=s.carryingCapacityKg();
        bodyMassKg=s.bodyMassKg(); radiationGy=s.radiationGy(); bloodLostLiters=s.bloodLostLiters();
        mental=new MentalHealthModel(s.moodReserve()-s.combatMoraleBonus(),s.antidepressant(),s.anxiolytic(),
                s.therapyProgress(),0,0,0,0,s.depression(),s.moodFactors(),
                s.ptsdLoad(),s.rememberedDeaths(),s.ptsdFlashback()?120:0,0,
                s.acquiredPhobiasMask(),s.acquiredDislikesMask());
        mental.restoreCombatExperience(s.nightMonsterKills(),s.nyctophobiaOvercome(),s.nightCombatConfidence());
        mental.restoreCombatMorale(s.combatMoraleBonus());
        mental.restoreCombatSuffering(s.recentCombatSuffering());
    }
    public SurvivalSnapshot snapshot(float internalBleeding,float lungFunction) {
        return new SurvivalSnapshot(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,
                antibiotic,stimulant,antagonist,coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,
                (float)bodyMassKg,(float)radiationGy,(float)bloodLostLiters,
                mental.moodReserve(),mental.depression(),mental.antidepressant(),mental.anxiolytic(),
                mental.therapyProgress(),mental.activeFactors(),
                mental.ptsdLoad(),mental.rememberedDeaths(),mental.ptsdFlashback(),
                mental.acquiredPhobiasMask(),mental.acquiredDislikesMask(),organs.snapshot(),carriedMassKg,carryingCapacityKg,
                mental.nightMonsterKills(),mental.nyctophobiaOvercome(),mental.combatMoraleBonus(),
                mental.nightCombatConfidence(),mental.recentCombatSuffering(),
                iron,hemoglobin);
    }
    public float bloodVolume() { return plasma*.55f+redCells*.45f; }
    /** Transfer out of circulation once, sharing the normal fluid and iron accounting. */
    float loseBlood(float lostBlood) {
        float volume=bloodVolume();
        if (volume<=0 || !Float.isFinite(lostBlood) || lostBlood<=0) return 0;
        float fraction=Math.min(1,lostBlood/volume);
        bloodLostLiters=Math.min(10000,bloodLostLiters+volume*fraction*bodyMassKg*.07);
        iron=unit(iron-.25f*hemoglobin*fraction);
        hemoglobin=unit(hemoglobin*(1-fraction));
        plasma=unit(plasma*(1-fraction));
        redCells=unit(redCells*(1-fraction));
        return volume-bloodVolume();
    }
    public float effectiveOpiate(float burden) { return burden/(1+antagonist*4); }
    public float clottingFactor() { return Math.clamp((.25f+.75f*organs.health(OrganType.LIVER))+coagulant*.65f-toxin*.3f, .1f,2); }
    public float antibioticAction() { return Math.clamp(antibiotic,0,1); }
    public float stimulantAction() { return Math.min(1,stimulant); }
    public OrganModel organs() { return organs; }
    public void setOxygenAvailability(float oxygen) { if(Float.isFinite(oxygen))oxygenAvailability=unit(oxygen); }
    public float strength() { return organs.strength(); }
    public float cardiacFunction() { return organs.cardiacFunction(); }
    public float lungFunction() { return organs.lungFunction(); }
    public float drugClearance() { return organs.drugClearance(); }
    public float gutInfection() { return gutInfection; }
    float infectionPressure() {
        return (1 - organs.drugClearance()) * (.5f + .5f * unit(toxin));
    }
    public float hydration() { return hydration; }
    public float iron() { return iron; }
    public float hemoglobin() { return hemoglobin; }
    public float nutrition() { return nutrition; }
    public float fatigue() { return fatigue; }
    public void exhaustAfterAdrenaline(){fatigue=Math.max(fatigue,.95f);}
    public void sustainAdrenaline(){fatigue=Math.min(fatigue,.1f);}
    public float temperature(){return temperature;}
    public MentalHealthModel mental() { return mental; }
    public void setMental(MentalHealthModel mental) { this.mental = Objects.requireNonNull(mental); }
    public float thermalStress() { return Math.clamp((Math.abs(temperature-37)-1)/4,0,1); }
    public float systemicStress() {
        return Math.max(Math.min(1,(float)radiationGy*.1f),Math.max(gutInfection*.6f,Math.max(thermalStress(),Math.max(Math.clamp((.2f-hydration)*5,0,1),Math.min(1,toxin*.45f)))));
    }
    private float redCellCapacity() { return Math.min(1,hemoglobin/.5f); }
    public float oxygenDelivery(float lungFunction) {
        return oxygenatedFlow(lungFunction * organs.lungFunction());
    }
    /** Saturation already reflects ventilation. Include circulation and red cells only once. */
    float oxygenatedFlow(float saturation) {
        return Math.min(1,bloodVolume()/.5f)*redCellCapacity()*saturation*organs.cardiacFunction();
    }
    public void tick(BodyEnvironment e,float lostBlood,float sepsis) {
        tick(e,lostBlood,sepsis,1);
    }
    public void tick(BodyEnvironment e,float lostBlood,float sepsis,float perfusion) {
        tick(e,lostBlood,sepsis,perfusion,false);
    }
    public void tick(BodyEnvironment e,float lostBlood,float sepsis,float perfusion,boolean preserveLastStanding) {
        tick(e,lostBlood,sepsis,perfusion,preserveLastStanding,0,1,0);
    }
    public void tick(BodyEnvironment e,float lostBlood,float sepsis,float perfusion,boolean preserveLastStanding,
            float pain,float brainHealth,float opiateBurden) {
        tick(e,lostBlood,sepsis,perfusion,preserveLastStanding,pain,brainHealth,opiateBurden,CharacterProfile.DEFAULT,false);
    }
    public void tick(BodyEnvironment e,float lostBlood,float sepsis,float perfusion,boolean preserveLastStanding,
            float pain,float brainHealth,float opiateBurden,CharacterProfile profile,boolean activeBleeding) {
        Objects.requireNonNull(e);
        if(!Float.isFinite(lostBlood)||lostBlood<0||!Float.isFinite(sepsis)||!Float.isFinite(perfusion))return;
        float oldHydration=hydration;
        loseBlood(lostBlood);
        encumbrance=e.encumbrance();carriedMassKg=e.carriedMass();carryingCapacityKg=e.carryingCapacity();
        float effectivePerfusion=unit(perfusion)*organs.cardiacFunction();
        var absorption=organs.digest(effectivePerfusion,gutInfection,1,1-hydration);
        iron=unit(iron+.35f*absorption.food());
        // Absorbed dietary surplus becomes tissue energy storage rather than disappearing at a full reserve.
        float surplusFood=Math.max(0,nutrition+absorption.food()-1);
        bodyMassKg+=surplusFood*.5;
        nutrition=unit(nutrition+absorption.food());hydration=unit(hydration+absorption.water());
        if (e.metabolismEnabled()) {
            float exertion=e.moving() ? e.sprinting()?2.5f:1 : 0;
            hydration=unit(hydration-.000004f*(1+exertion+Math.max(0,temperature-37)*.8f+sepsis+gutInfection*2));
            nutrition=unit(nutrition-.000003f*(1+exertion*.6f+thermalStress()));
            float depressionFatigue=mental.depression()==DepressionType.SEASONAL?.000012f:mental.depression()==DepressionType.PERSISTENT?.000008f:0;
            float anxiolyticFatigue=mental.anxiolyticAction()*.000025f;
            fatigue=unit(fatigue+(e.sleeping()?-.0012f:e.moving()?.000020f:.000010f)+depressionFatigue+anxiolyticFatigue);
            if(nutrition<.2f)bodyMassKg-=(.2-nutrition)*.00005*(1+exertion*.6);
        }
        if(incubationTicks>0) incubationTicks--;
        else if(pendingGerms>0) {
            float germ=Math.min(pendingGerms,.0002f); gutInfection=unit(gutInfection+germ); pendingGerms-=germ;
        }
        // Sustained combined failure overwhelms the gut reserve only after waste has accumulated.
        float clearance=organs.drugClearance();
        float failure=unit((.4f-clearance)/.4f)*unit((toxin-.05f)/.15f);
        float gutGrowth=failure*.000055f+gutInfection*infectionPressure()*.000015f;
        gutInfection=unit(gutInfection+gutGrowth*(1-antibioticAction())-.000003f-.000035f*antibioticAction());
        // Dehydration reduces plasma, not red-cell mass (hemoconcentration).
        if(hydration<.15f) plasma=unit(plasma-(.15f-hydration)*.00006f);
        if (e.temperatureEnabled()) {
            // Heat transfer depends on the gradient, exposure and wetness, not an instant biome reset.
            float transfer=(e.ambientTemperature()-temperature)*.000020f*(1-e.insulation()*.8f)*(e.wet()?2:1);
            float thermoregulation=(37-temperature)*.00055f*Math.min(1,nutrition*2)*Math.min(1,hydration*2);
            float fever=sepsis*.00018f;
            temperature=Math.clamp(temperature+transfer+thermoregulation+fever+(e.sprinting()?.00004f:0),25,45);
        }
        if(preserveLastStanding) {
            // Preserve the old per-tick reserves throughout the unchanged Last Standing intro.
            if(lostBlood<=.000001f&&hydration>.3f&&nutrition>.25f&&sepsis<.25f) {
                float newPlasma=Math.min(1-plasma,.000008f*hydration);
                plasma+=newPlasma;hydration=unit(hydration-newPlasma*.15f);
                float cells=.0000015f*nutrition;
                redCells=unit(redCells+cells);
                replenishHemoglobin(cells);
            }
        } else {
            var production=RecoveryPhysiology.production(plasma,redCells,hydration,nutrition,sepsis,effectivePerfusion);
            // Iron deficiency can delay hemoglobin recovery even after red cell mass has recovered.
            float synthesis=hemoglobin<redCells
                    ? RecoveryPhysiology.cellProduction(hemoglobin,hydration,nutrition,sepsis,effectivePerfusion)
                    : production.cells();
            plasma=unit(plasma+production.plasma());redCells=unit(redCells+production.cells());
            replenishHemoglobin(synthesis);
            hydration=unit(hydration-production.plasma()*.15f);
            nutrition=unit(nutrition-production.cells()*.02f);
        }
        float excess=Math.max(0,stimulant-1)+Math.max(0,antibiotic-1.5f)+Math.max(0,coagulant-1)
                +Math.max(0,mental.antidepressant()-1.5f)+Math.max(0,mental.anxiolytic()-1.4f);
        float renalFailure=1-organs.kidneyFunction();
        float hepaticFailure=unit((.6f-organs.health(OrganType.LIVER))/.6f);
        toxin=Math.clamp(toxin+excess*.00025f+renalFailure*.000026f
                +hepaticFailure*.000024f+renalFailure*hepaticFailure*.000050f
                -.00001f*Math.min(1,hydration*2)*clearance,0,3);
        // Failed kidneys cannot conserve water or maintain circulating fluid.
        hydration=unit(hydration-renalFailure*.000008f-Math.max(0,organs.snapshot().bloodGlucose()-1)*.000008f);
        if(renalFailure>.5f)plasma=unit(plasma-(renalFailure-.5f)*.000006f);
        antibiotic=Math.max(0,antibiotic-.00006f*clearance); stimulant=Math.max(0,stimulant-.00012f*clearance);
        antagonist=Math.max(0,antagonist-.00020f*clearance); coagulant=Math.max(0,coagulant-.00008f*clearance);
        bodyMassKg=Math.clamp(bodyMassKg+(hydration-oldHydration)*2,35,250);
        organs.tick(e,effectivePerfusion,oxygenAvailability*redCellCapacity(),nutrition,hydration,toxin,sepsis,(float)radiationGy,temperature);
        mental.setDrugClearance(clearance);
        mental.tick(e,pain,toxin,Math.clamp(Math.max(gutInfection,Math.max(toxin,(float)radiationGy*.1f)),0,1),
                brainHealth,fatigue,temperature,Math.max(opiateBurden,stimulant),e.mentalHealthEnabled(),
                profile,activeBleeding);
    }
    private void replenishHemoglobin(float rate) {
        if(hemoglobin>=redCells || iron<=0 || rate<=0)return;
        float made=Math.min(redCells-hemoglobin, rate*Math.min(1,iron/.4f));
        hemoglobin=Math.min(redCells,hemoglobin+made);
        iron=unit(iron-.5f*made);
    }
    public void feed(float food,float water) {
        if (!Float.isFinite(food)||!Float.isFinite(water)||food<0||water<0) return;
        organs.feed(food,water);
    }
    public void irradiate(float doseGy) {
        if(Float.isFinite(doseGy)&&doseGy>0)radiationGy=Math.min(100,radiationGy+doseGy);
    }
    public void poison(float amount) { if (Float.isFinite(amount)&&amount>0) toxin=Math.clamp(toxin+amount,0,3); }
    public void drinkContaminated(float pathogens,float chemicals) {
        if(Float.isFinite(pathogens)&&pathogens>0) {
            if(pendingGerms<=0)incubationTicks=1200; // Later sips cannot postpone the first exposure forever.
            pendingGerms=Math.min(1,pendingGerms+pathogens);
        }
        poison(chemicals);
    }
    public void caffeinate(float amount) {
        if(Float.isFinite(amount)&&amount>0) {
            stimulant=Math.clamp(stimulant+amount*.25f,0,3);
            mental.onFoodConsumed(amount*.04f,0,0);
        }
    }
    public void starvation(float amount) { if (Float.isFinite(amount)&&amount>0) nutrition=unit(nutrition-amount*.02f); }
    public void wakeFromNight() { fatigue=Math.max(0,fatigue-.65f); mental.onNightSleep(); }
    public void cool(float amount) { if(temperature>37.2f)temperature=Math.max(37.2f,temperature-.04f*Math.clamp(amount,0,1)); }
    public void heatFromLava(float deltaC) { if(Float.isFinite(deltaC)&&deltaC>0)temperature=Math.clamp(temperature+deltaC,25f,45f); }
    /** Hyperthermia injures proteins and increases dehydration; blood does not boil at 41 C. */
    public void thermalInjury(float severity) {
        if (!Float.isFinite(severity) || severity <= 0f) return;
        float s = Math.clamp(severity, 0f, 1f);
        hydration = unit(hydration - .00045f * s);
        plasma = unit(plasma - .00018f * s);
    }
    public void adminSetSurvival(float hyd, float nut, float temp, float fat, float tox, float rad) {
        if (Float.isFinite(hyd)) hydration = unit(hyd);
        if (Float.isFinite(nut)) nutrition = unit(nut);
        if (Float.isFinite(temp)) temperature = Math.clamp(temp, 25f, 45f);
        if (Float.isFinite(fat)) fatigue = unit(fat);
        if (Float.isFinite(tox)) toxin = Math.clamp(tox, 0f, 3f);
        if (Float.isFinite(rad)) radiationGy = Math.clamp(rad, 0f, 100f);
    }
    /** Sole explicit exception: existing supernatural Last Standing reserves remain unchanged. */
    public void restoreLastStandingBlood(float blood) { plasma=redCells=hemoglobin=unit(blood); }
    public boolean canTreat(TreatmentKind kind) { Objects.requireNonNull(kind);return true; }
    public void treat(TreatmentKind kind,float amount) {
        Objects.requireNonNull(kind);
        if(!Float.isFinite(amount)||amount<=0)return;
        amount=unit(amount);
        switch(kind) {
            case ANTIBIOTICS -> antibiotic=Math.clamp(antibiotic+amount*.9f,0,3);
            case COMBAT_STIMULANT -> stimulant=Math.clamp(stimulant+amount*1.35f,0,3);
            case NALOXONE -> antagonist=Math.clamp(antagonist+amount,0,3);
            case COAGULANT -> coagulant=Math.clamp(coagulant+amount*.8f,0,3);
            case BLOOD_BAG -> {
                float cells=Math.min(1-redCells,amount*.3f);
                plasma=unit(plasma+amount*.3f);
                redCells=unit(redCells+cells);
                hemoglobin=Math.min(redCells,hemoglobin+cells);
            }
            case SALINE -> plasma=unit(plasma+amount*.5f);
            case ANTIDEPRESSANT, ANXIOLYTIC -> mental.treat(kind,amount);
            case HERBAL_TEA -> { organs.feed(0,amount*.35f); mental.treat(kind,amount); }
            default -> { }
        }
    }
    public record SavedState(SurvivalSnapshot snapshot,float pendingFood,float pendingWater,float pendingGerms,int incubationTicks,
            float lightDeficit,float situationalStress,float chronicBurden,float psychosisLoad,
            int ptsdFlashbackTicks,int ptsdFlashbackCooldown) {
        public SavedState(SurvivalSnapshot snapshot,float pendingFood,float pendingWater,float pendingGerms,int incubationTicks,
                float lightDeficit,float situationalStress,float chronicBurden,float psychosisLoad) {
            this(snapshot,pendingFood,pendingWater,pendingGerms,incubationTicks,
                    lightDeficit,situationalStress,chronicBurden,psychosisLoad,
                    snapshot.ptsdFlashback()?120:0,0);
        }
        public SavedState(SurvivalSnapshot snapshot,float pendingFood,float pendingWater,float pendingGerms,int incubationTicks) {
            this(snapshot,pendingFood,pendingWater,pendingGerms,incubationTicks,0,0,0,0);
        }
        public SavedState(SurvivalSnapshot snapshot,float pendingFood,float pendingWater){this(snapshot,pendingFood,pendingWater,0,0);}
        public SavedState {
            Objects.requireNonNull(snapshot);
            if (!Float.isFinite(pendingFood)||!Float.isFinite(pendingWater)) throw new IllegalArgumentException("Invalid absorption");
            pendingFood=unit(pendingFood); pendingWater=unit(pendingWater);
            if(!Float.isFinite(pendingGerms))throw new IllegalArgumentException("Invalid pathogen reserve");
            pendingGerms=unit(pendingGerms); incubationTicks=Math.clamp(incubationTicks,0,12000);
            lightDeficit=unit(lightDeficit); situationalStress=unit(situationalStress);
            chronicBurden=unit(chronicBurden); psychosisLoad=unit(psychosisLoad);
            ptsdFlashbackTicks=Math.clamp(ptsdFlashbackTicks,0,12000);
            ptsdFlashbackCooldown=Math.clamp(ptsdFlashbackCooldown,0,12000);
        }
    }
    public SavedState save(float internalBleeding,float lungFunction) {
        return new SavedState(snapshot(internalBleeding,lungFunction),organs.snapshot().stomachFood(),organs.snapshot().stomachWater(),pendingGerms,incubationTicks,
                mental.lightDeficit(),mental.situationalStress(),mental.chronicBurden(),mental.psychosisLoad(),
                mental.ptsdFlashbackTicks(),mental.ptsdFlashbackCooldown());
    }
    public static SurvivalModel restore(SavedState state) {
        SurvivalModel s=new SurvivalModel(state.snapshot());
        // Versions before organ compartments saved these two values as delayed absorption reserves.
        var digestion=state.snapshot().organs();
        if(digestion.stomachFood()==0&&digestion.stomachWater()==0&&digestion.intestinalFood()==0&&digestion.intestinalWater()==0)
            s.organs.feed(state.pendingFood(),state.pendingWater());
        s.pendingGerms=state.pendingGerms();s.incubationTicks=state.incubationTicks();
        var snap=state.snapshot();
        s.mental=new MentalHealthModel(snap.moodReserve()-snap.combatMoraleBonus(),snap.antidepressant(),snap.anxiolytic(),
                snap.therapyProgress(),state.lightDeficit(),state.situationalStress(),state.chronicBurden(),
                state.psychosisLoad(),snap.depression(),snap.moodFactors(),
                snap.ptsdLoad(),snap.rememberedDeaths(),state.ptsdFlashbackTicks(),state.ptsdFlashbackCooldown(),
                snap.acquiredPhobiasMask(),snap.acquiredDislikesMask());
        s.mental.restoreCombatExperience(snap.nightMonsterKills(),snap.nyctophobiaOvercome(),snap.nightCombatConfidence());
        s.mental.restoreCombatMorale(snap.combatMoraleBonus());
        s.mental.restoreCombatSuffering(snap.recentCombatSuffering());
        return s;
    }
    private static float unit(float value) { return Math.clamp(value,0,1); }
}
