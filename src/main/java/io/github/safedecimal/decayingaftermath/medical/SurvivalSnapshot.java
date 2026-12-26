package io.github.safedecimal.decayingaftermath.medical;

import java.util.Objects;

/** Fictional game reserves/concentrations. No real medication doses or clinical measurements. */
public record SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
        float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
        float coagulant, float internalBleeding, float lungFunction, float encumbrance,float gutInfection,
        float bodyMassKg, float radiationGy, float bloodLostLiters,
        float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
        float therapyProgress, int moodFactors,
        float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback,
        int acquiredPhobiasMask, int acquiredDislikesMask,
        OrganSnapshot organs, float carriedMassKg, float carryingCapacityKg,
        int nightMonsterKills, boolean nyctophobiaOvercome, float combatMoraleBonus,
        float nightCombatConfidence, float recentCombatSuffering,
        float iron, float hemoglobin) {
    public static final float DEFAULT_BODY_MASS_KG=75;
    /** Legacy bodies have normal iron reserves and fully supplied red cells. */
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors, float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback,
            int acquiredPhobiasMask, int acquiredDislikesMask, OrganSnapshot organs,
            float carriedMassKg, float carryingCapacityKg,
            int nightMonsterKills, boolean nyctophobiaOvercome, float combatMoraleBonus,
            float nightCombatConfidence, float recentCombatSuffering) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,bodyMassKg,radiationGy,bloodLostLiters,
                moodReserve,depression,antidepressant,anxiolytic,therapyProgress,moodFactors,
                ptsdLoad,rememberedDeaths,ptsdFlashback,acquiredPhobiasMask,acquiredDislikesMask,
                organs,carriedMassKg,carryingCapacityKg,nightMonsterKills,nyctophobiaOvercome,combatMoraleBonus,
                nightCombatConfidence,recentCombatSuffering,1,redCells);
    }
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors, float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback,
            int acquiredPhobiasMask, int acquiredDislikesMask,
            OrganSnapshot organs, float carriedMassKg, float carryingCapacityKg,
            int nightMonsterKills, boolean nyctophobiaOvercome, float combatMoraleBonus) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,bodyMassKg,radiationGy,bloodLostLiters,
                moodReserve,depression,antidepressant,anxiolytic,therapyProgress,moodFactors,
                ptsdLoad,rememberedDeaths,ptsdFlashback,acquiredPhobiasMask,acquiredDislikesMask,
                organs,carriedMassKg,carryingCapacityKg,nightMonsterKills,nyctophobiaOvercome,combatMoraleBonus,
                nyctophobiaOvercome?1:0,0);
    }
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors, float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback,
            int acquiredPhobiasMask, int acquiredDislikesMask,
            OrganSnapshot organs, float carriedMassKg, float carryingCapacityKg) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,bodyMassKg,radiationGy,bloodLostLiters,
                moodReserve,depression,antidepressant,anxiolytic,therapyProgress,moodFactors,
                ptsdLoad,rememberedDeaths,ptsdFlashback,acquiredPhobiasMask,acquiredDislikesMask,
                organs,carriedMassKg,carryingCapacityKg,0,false,0);
    }
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors, float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback,
            int acquiredPhobiasMask, int acquiredDislikesMask) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,bodyMassKg,radiationGy,bloodLostLiters,
                moodReserve,depression,antidepressant,anxiolytic,therapyProgress,moodFactors,
                ptsdLoad,rememberedDeaths,ptsdFlashback,acquiredPhobiasMask,acquiredDislikesMask,
                OrganSnapshot.healthy(),0,120);
    }
    public SurvivalSnapshot withOrgans(OrganSnapshot state) {
        return new SurvivalSnapshot(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,bodyMassKg,radiationGy,bloodLostLiters,
                moodReserve,depression,antidepressant,anxiolytic,therapyProgress,moodFactors,
                ptsdLoad,rememberedDeaths,ptsdFlashback,acquiredPhobiasMask,acquiredDislikesMask,
                state,carriedMassKg,carryingCapacityKg,nightMonsterKills,nyctophobiaOvercome,combatMoraleBonus,
                nightCombatConfidence,recentCombatSuffering,iron,hemoglobin);
    }

    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors,
            float ptsdLoad, int rememberedDeaths, boolean ptsdFlashback) {
        this(hydration, nutrition, temperature, fatigue, toxin, plasma, redCells, antibiotic, stimulant,
                antagonist, coagulant, internalBleeding, lungFunction, encumbrance, gutInfection,
                bodyMassKg, radiationGy, bloodLostLiters,
                moodReserve, depression, antidepressant, anxiolytic, therapyProgress, moodFactors,
                ptsdLoad, rememberedDeaths, ptsdFlashback, 0, 0);
    }
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters,
            float moodReserve, DepressionType depression, float antidepressant, float anxiolytic,
            float therapyProgress, int moodFactors) {
        this(hydration, nutrition, temperature, fatigue, toxin, plasma, redCells, antibiotic, stimulant,
                antagonist, coagulant, internalBleeding, lungFunction, encumbrance, gutInfection,
                bodyMassKg, radiationGy, bloodLostLiters,
                moodReserve, depression, antidepressant, anxiolytic, therapyProgress, moodFactors,
                0f, 0, false);
    }
    public SurvivalSnapshot(float hydration, float nutrition, float temperature, float fatigue,
            float toxin, float plasma, float redCells, float antibiotic, float stimulant, float antagonist,
            float coagulant, float internalBleeding, float lungFunction, float encumbrance, float gutInfection,
            float bodyMassKg, float radiationGy, float bloodLostLiters) {
        this(hydration, nutrition, temperature, fatigue, toxin, plasma, redCells, antibiotic, stimulant,
                antagonist, coagulant, internalBleeding, lungFunction, encumbrance, gutInfection,
                bodyMassKg, radiationGy, bloodLostLiters,
                1f, DepressionType.NONE, 0f, 0f, 0f, 0, 0f, 0, false);
    }
    public SurvivalSnapshot(float hydration,float nutrition,float temperature,float fatigue,float toxin,
            float plasma,float redCells,float antibiotic,float stimulant,float antagonist,float coagulant,
            float internalBleeding,float lungFunction,float encumbrance,float gutInfection) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,gutInfection,DEFAULT_BODY_MASS_KG,0,0);
    }
    public SurvivalSnapshot(float hydration,float nutrition,float temperature,float fatigue,float toxin,
            float plasma,float redCells,float antibiotic,float stimulant,float antagonist,float coagulant,
            float internalBleeding,float lungFunction,float encumbrance) {
        this(hydration,nutrition,temperature,fatigue,toxin,plasma,redCells,antibiotic,stimulant,antagonist,
                coagulant,internalBleeding,lungFunction,encumbrance,0);
    }
    public SurvivalSnapshot {
        hydration=range(hydration,0,1); nutrition=range(nutrition,0,1);
        temperature=range(temperature,25,45); fatigue=range(fatigue,0,1);
        toxin=range(toxin,0,3); plasma=range(plasma,0,1); redCells=range(redCells,0,1);
        iron=range(iron,0,1); hemoglobin=range(hemoglobin,0,redCells);
        antibiotic=range(antibiotic,0,3); stimulant=range(stimulant,0,3);
        antagonist=range(antagonist,0,3); coagulant=range(coagulant,0,3);
        internalBleeding=range(internalBleeding,0,6); lungFunction=range(lungFunction,0,1);
        encumbrance=range(encumbrance,0,10);
        gutInfection=range(gutInfection,0,1);
        bodyMassKg=range(bodyMassKg,35,250); radiationGy=range(radiationGy,0,100);
        bloodLostLiters=range(bloodLostLiters,0,10000);
        moodReserve=range(moodReserve,-1,1);
        depression=Objects.requireNonNullElse(depression, DepressionType.NONE);
        antidepressant=range(antidepressant,0,3);
        anxiolytic=range(anxiolytic,0,3);
        therapyProgress=range(therapyProgress,0,1);
        ptsdLoad=range(ptsdLoad,0,1);
        rememberedDeaths=Math.clamp(rememberedDeaths,0,1_000_000);
        nightMonsterKills=Math.clamp(nightMonsterKills,0,1_000_000);
        combatMoraleBonus=range(combatMoraleBonus,0,.15f);
        nightCombatConfidence=range(nightCombatConfidence,0,1);
        recentCombatSuffering=range(recentCombatSuffering,0,1);
        organs=Objects.requireNonNullElseGet(organs,OrganSnapshot::healthy);
        carriedMassKg=range(carriedMassKg,0,10000); carryingCapacityKg=range(carryingCapacityKg,1,1000);
    }
    public boolean canIngest(boolean alwaysEdible) { return organs.stomachFullness()<.95f && (alwaysEdible || nutrition<.96f); }
    public boolean ptsd() { return ptsdLoad >= MentalHealthModel.PTSD_THRESHOLD; }
    public static SurvivalSnapshot legacy(float blood) {
        return new SurvivalSnapshot(1,1,37,0,0,blood,blood,0,0,0,0,0,1,0);
    }
    /** Digestive sickness, chemical poisoning and radiation sickness; never wound infection. */
    public float nausea() { return Math.clamp(Math.max(gutInfection,Math.max(toxin,radiationGy*.1f)),0,1); }
    public float bloodVolume() { return plasma*.55f+redCells*.45f; }
    /** Chest-wide impairment and side-specific damage are distinct, including in legacy saves. */
    public float ventilation() { return lungFunction * organs.lungFunction(); }
    /** Saline can improve perfusion, but cannot recreate lost hemoglobin. */
    public float oxygenDelivery() { return Math.min(1,bloodVolume()/.5f)*Math.min(1,hemoglobin/.5f)*ventilation()*organs.cardiacFunction(); }
    public float thermalStress() { return Math.clamp((Math.abs(temperature-37)-1)/4,0,1); }
    private static float range(float v,float min,float max) {
        if (!Float.isFinite(v)) throw new IllegalArgumentException("Non-finite survival state");
        return Math.clamp(v,min,max);
    }
}
