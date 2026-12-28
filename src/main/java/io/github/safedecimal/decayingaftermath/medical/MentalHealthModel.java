package io.github.safedecimal.decayingaftermath.medical;

/**
 * Stateful server-side mood and depression tracker (20 Hz ticks).
 * Balances environmental stressors (darkness, eerie records 11/13, cave ambiance, hostile threats,
 * bad food, sleep deprivation) against positive anchors (daylight surface, pleasant music, good food,
 * sleep, warmth, therapy).
 */
public final class MentalHealthModel {
    public static final float PTSD_THRESHOLD = 0.35f;
    public static final float MAX_COMBAT_MORALE = .15f;

    private int nightMonsterKills;
    private boolean nyctophobiaOvercome;
    private float nightCombatConfidence;
    private float recentCombatSuffering;
    // Short-lived confidence is separate from the baseline used to classify and recover depression.
    private float combatMoraleBonus;

    private float moodReserve = 1.0f; // +1 healthy baseline, -1 deep distress (maps with physical wellbeing)
    private float antidepressant;     // 0..3; therapeutic plateau builds gradually
    private float anxiolytic;         // 0..3; fast acute stress/psychosis dampener
    private float drugClearance=1;    // supplied each tick by liver and kidney function
    private float therapyProgress;    // 0..1 accumulated therapeutic response
    private float lightDeficit;       // 0..1 seasonal/circadian deficit from darkness/caves
    private float situationalStress;  // 0..1 acute trauma/mob threat/bad food shock
    private float chronicBurden;      // 0..1 persistent low-mood accumulation (dysthymia)
    private float psychosisLoad;      // 0..1 eerie music/cave/intoxication/hypoxia psychosis driver
    private float positiveFoodGrace;  // decaying timer for recent good food indicator
    private float negativeFoodGrace;  // decaying timer for recent bad food indicator
    private int caveSoundTicks;       // ticks remaining from recent cave ambience sound
    private float previousOpiateOrStim;
    private float withdrawalLoad;     // 0..1 withdrawal discomfort after high drug burden drops
    private float ptsdLoad;           // 0..1 persistent post-traumatic stress from deaths and near-deaths
    private int rememberedDeaths;     // total remembered deaths carried across death/revive
    private int ptsdFlashbackTicks;   // active acute PTSD flashback/panic episode ticks
    private int ptsdFlashbackCooldown;// cooldown ticks before another spontaneous flashback triggers
    private int activeFactors;
    private DepressionType depression = DepressionType.NONE;
    private int acquiredPhobiasMask;
    private int acquiredDislikesMask;
    private int complicationCooldown;
    private int recentFoodPrefOrdinal = -1;
    private int recentFoodTicks;

    public MentalHealthModel() { }

    public MentalHealthModel(float moodReserve, float antidepressant, float anxiolytic,
            float therapyProgress, float lightDeficit, float situationalStress,
            float chronicBurden, float psychosisLoad, DepressionType depression, int activeFactors) {
        this(moodReserve, antidepressant, anxiolytic, therapyProgress, lightDeficit, situationalStress,
                chronicBurden, psychosisLoad, depression, activeFactors, 0f, 0, 0, 0, 0, 0);
    }

    public MentalHealthModel(float moodReserve, float antidepressant, float anxiolytic,
            float therapyProgress, float lightDeficit, float situationalStress,
            float chronicBurden, float psychosisLoad, DepressionType depression, int activeFactors,
            float ptsdLoad, int rememberedDeaths, int ptsdFlashbackTicks, int ptsdFlashbackCooldown) {
        this(moodReserve, antidepressant, anxiolytic, therapyProgress, lightDeficit, situationalStress,
                chronicBurden, psychosisLoad, depression, activeFactors,
                ptsdLoad, rememberedDeaths, ptsdFlashbackTicks, ptsdFlashbackCooldown, 0, 0);
    }

    public MentalHealthModel(float moodReserve, float antidepressant, float anxiolytic,
            float therapyProgress, float lightDeficit, float situationalStress,
            float chronicBurden, float psychosisLoad, DepressionType depression, int activeFactors,
            float ptsdLoad, int rememberedDeaths, int ptsdFlashbackTicks, int ptsdFlashbackCooldown,
            int acquiredPhobiasMask, int acquiredDislikesMask) {
        this.moodReserve = clampSigned(moodReserve);
        this.antidepressant = clamp(antidepressant, 0, 3);
        this.anxiolytic = clamp(anxiolytic, 0, 3);
        this.therapyProgress = clamp(therapyProgress, 0, 1);
        this.lightDeficit = clamp(lightDeficit, 0, 1);
        this.situationalStress = clamp(situationalStress, 0, 1);
        this.chronicBurden = clamp(chronicBurden, 0, 1);
        this.psychosisLoad = clamp(psychosisLoad, 0, 1);
        this.depression = depression == null ? DepressionType.NONE : depression;
        this.activeFactors = activeFactors;
        this.ptsdLoad = clamp(ptsdLoad, 0, 1);
        this.rememberedDeaths = Math.clamp(rememberedDeaths, 0, 1_000_000);
        this.ptsdFlashbackTicks = Math.clamp(ptsdFlashbackTicks, 0, 12000);
        this.ptsdFlashbackCooldown = Math.clamp(ptsdFlashbackCooldown, 0, 12000);
        this.acquiredPhobiasMask = acquiredPhobiasMask;
        this.acquiredDislikesMask = acquiredDislikesMask;
    }

    public void setDrugClearance(float clearance) {
        if(Float.isFinite(clearance))drugClearance=Math.clamp(clearance,0,1);
    }
    public float moodReserve() { return clampSigned(moodReserve + combatMoraleBonus); }
    public float combatMoraleBonus() { return Math.min(combatMoraleBonus, 1 - moodReserve); }
    public int nightMonsterKills() { return nightMonsterKills; }
    public boolean nyctophobiaOvercome() { return nyctophobiaOvercome; }
    public float nightCombatConfidence() { return nightCombatConfidence; }
    public float recentCombatSuffering() { return recentCombatSuffering; }

    public void restoreCombatExperience(int kills, boolean overcome) {
        restoreCombatExperience(kills, overcome, 0);
    }

    public void restoreCombatExperience(int kills, boolean overcome, float confidence) {
        nightMonsterKills = Math.clamp(kills, 0, 1_000_000);
        nightCombatConfidence = overcome ? 1 : clamp(confidence, 0, 1);
        nyctophobiaOvercome = overcome || nightCombatConfidence >= 1;
        if (nyctophobiaOvercome) acquiredPhobiasMask &= ~(1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal());
    }

    public void restoreCombatSuffering(float suffering) {
        recentCombatSuffering = clamp(suffering, 0, 1);
    }

    public void observeCombatSuffering(float suffering) {
        if (Float.isFinite(suffering)) recentCombatSuffering = Math.max(recentCombatSuffering, clamp(suffering, 0, 1));
    }

    public void restoreCombatMorale(float bonus) {
        combatMoraleBonus = Float.isFinite(bonus) ? clamp(bonus, 0, MAX_COMBAT_MORALE) : 0;
    }

    /** Called once for an attributed hostile death. Returns true only when an existing fear disappears. */
    public boolean noteMonsterKill(boolean darkNight, CharacterProfile baseProfile) {
        return noteMonsterKill(darkNight, baseProfile, 0);
    }

    public boolean noteMonsterKill(boolean darkNight, CharacterProfile baseProfile, float suffering) {
        observeCombatSuffering(suffering);
        CharacterProfile effective = (baseProfile == null ? CharacterProfile.DEFAULT : baseProfile)
                .withAcquired(acquiredPhobiasMask, acquiredDislikesMask, nyctophobiaOvercome);
        float safe = 1 - recentCombatSuffering;
        combatMoraleBonus = Math.min(MAX_COMBAT_MORALE,
                combatMoraleBonus + .025f * depression.positiveGainFactor() * (.05f + .95f * safe * safe * safe));
        if (!darkNight) return false;
        nightMonsterKills = Math.min(1_000_000, nightMonsterKills + 1);
        if (nyctophobiaOvercome) return false;
        nightCombatConfidence = Math.min(1, nightCombatConfidence
                + CombatConfidencePolicy.confidenceGain(nightCombatConfidence, recentCombatSuffering, baseProfile));
        if (nightCombatConfidence < 1) return false;
        boolean hadFear = effective.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA);
        nyctophobiaOvercome = true;
        acquiredPhobiasMask &= ~(1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal());
        return hadFear;
    }

    public void setBerserkMood(boolean active) {
        activeFactors&=~MoodFactors.BERSERK;
        if(active){adminSetMood(1);activeFactors=MoodFactors.BERSERK;}
    }
    public float antidepressant() { return antidepressant; }
    public float anxiolytic() { return anxiolytic; }
    public float therapyProgress() { return therapyProgress; }
    public float lightDeficit() { return lightDeficit; }
    public float situationalStress() { return situationalStress; }
    public float chronicBurden() { return chronicBurden; }
    public float psychosisLoad() { return psychosisLoad; }
    public DepressionType depression() { return depression; }
    public int activeFactors() { return activeFactors; }
    public float anxiolyticAction() { return Math.min(1, anxiolytic); }
    public float ptsdLoad() { return ptsdLoad; }
    public boolean ptsd() { return ptsdLoad >= PTSD_THRESHOLD; }
    public int rememberedDeaths() { return rememberedDeaths; }
    public int ptsdFlashbackTicks() { return ptsdFlashbackTicks; }
    public int ptsdFlashbackCooldown() { return ptsdFlashbackCooldown; }
    public boolean ptsdFlashback() { return ptsdFlashbackTicks > 0; }
    public int acquiredPhobiasMask() { return acquiredPhobiasMask; }
    public int acquiredDislikesMask() { return acquiredDislikesMask; }

    public void noteConsumedFoodCategory(CharacterProfile.Preference category) {
        if (category != null) {
            recentFoodPrefOrdinal = category.ordinal();
            recentFoodTicks = 600;
        }
    }

    /** Evaluates traumatic conditioning: severe danger/injury in a context can permanently imprint a phobia or aversion. */
    public String evaluateTraumaComplication(BodyEnvironment env, CharacterProfile baseProfile,
            float severity, boolean heavyBleed, boolean burnTrauma, boolean fallTrauma, boolean toxicSickness) {
        if (complicationCooldown > 0 || severity < 0.30f) return null;
        CharacterProfile effective = (baseProfile == null ? CharacterProfile.DEFAULT : baseProfile)
                .withAcquired(acquiredPhobiasMask, acquiredDislikesMask, nyctophobiaOvercome);
        if (env != null && Math.abs(env.jukeboxMood()) > 0.1f && !effective.dislikes(CharacterProfile.Preference.GOOD_MUSIC)) {
            acquiredDislikesMask |= 1 << CharacterProfile.Preference.GOOD_MUSIC.ordinal();
            complicationCooldown = 1200;
            return "Выключите это... Эта мелодия теперь до тошноты напоминает мне тот кошмар.";
        }
        if (env != null && env.nearCampfire() && !burnTrauma && !effective.dislikes(CharacterProfile.Preference.CAMPFIRE_WARMTH)) {
            acquiredDislikesMask |= 1 << CharacterProfile.Preference.CAMPFIRE_WARMTH.ordinal();
            complicationCooldown = 1200;
            return "Треск углей режет по нервам... Я больше не могу сидеть у огня.";
        }
        if ((burnTrauma || (env != null && env.nearLavaOrFire())) && !effective.hasPhobia(CharacterProfile.Phobia.PYROPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.PYROPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Всё горит... Я до сих пор чувствую, как плавится кожа. Уберите от меня огонь!";
        }
        if (env != null && env.wet() && !effective.hasPhobia(CharacterProfile.Phobia.AQUAPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.AQUAPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Вода тянет на дно... Горло сжимается, стоит только на неё посмотреть.";
        }
        if ((fallTrauma || (env != null && env.highAltitude())) && !effective.hasPhobia(CharacterProfile.Phobia.ACROPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.ACROPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Земля слишком далеко внизу... Ещё шаг к краю — и я снова сорвусь.";
        }
        if (heavyBleed && !effective.hasPhobia(CharacterProfile.Phobia.HEMOPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.HEMOPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Столько крови... К горлу подступает ком, я сейчас отключусь от одного её вида.";
        }
        if (env != null && env.hostileMobsNearby() > 0 && !effective.hasPhobia(CharacterProfile.Phobia.TERATOPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.TERATOPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Они повсюду... Я слышу их шаги, даже когда вокруг никого нет.";
        }
        if (env != null && env.undergroundCave() && !effective.hasPhobia(CharacterProfile.Phobia.CLAUSTROPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.CLAUSTROPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Потолок давит на грудь... Воздуха не хватает, мне срочно нужно наружу!";
        }
        if (!nyctophobiaOvercome && env != null && env.exposedToDarkness() && !effective.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.NYCTOPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "В этой темноте точно кто-то есть... Я не останусь без света ни на секунду.";
        }
        if (toxicSickness && recentFoodTicks > 0 && recentFoodPrefOrdinal >= 0
                && recentFoodPrefOrdinal < CharacterProfile.Preference.values().length) {
            CharacterProfile.Preference pref = CharacterProfile.Preference.values()[recentFoodPrefOrdinal];
            if (!effective.dislikes(pref)) {
                acquiredDislikesMask |= 1 << pref.ordinal();
                complicationCooldown = 1200;
                return "Меня выворачивает от одного запаха (" + pref.labelRu + ")... Больше в рот это не возьму.";
            }
        }
        if (toxicSickness && !effective.hasPhobia(CharacterProfile.Phobia.NOSOPHOBIA)) {
            acquiredPhobiasMask |= 1 << CharacterProfile.Phobia.NOSOPHOBIA.ordinal();
            complicationCooldown = 1200;
            return "Что-то внутри меня гниёт... Каждый укус и рана кажутся смертельными.";
        }
        return null;
    }

    public void tick(BodyEnvironment env, float pain, float toxin, float nausea, float brainHealth,
            float fatigue, float temperature, float opiateOrStimBurden, boolean mentalEnabled) {
        tick(env, pain, toxin, nausea, brainHealth, fatigue, temperature, opiateOrStimBurden, mentalEnabled,
                CharacterProfile.DEFAULT, false);
    }

    public void tick(BodyEnvironment env, float pain, float toxin, float nausea, float brainHealth,
            float fatigue, float temperature, float opiateOrStimBurden, boolean mentalEnabled,
            CharacterProfile profile, boolean activeBleeding) {
        CharacterProfile p = (profile == null ? CharacterProfile.DEFAULT : profile)
                .withAcquired(acquiredPhobiasMask, acquiredDislikesMask, nyctophobiaOvercome);
        CharacterProfile.PersonalityTrait trait = p.trait();
        combatMoraleBonus = Math.max(0, combatMoraleBonus - .00025f);
        recentCombatSuffering = Math.max(0, recentCombatSuffering - 1f / 1200);
        if (complicationCooldown > 0) complicationCooldown--;
        if (recentFoodTicks > 0) recentFoodTicks--;
        if (!mentalEnabled) {
            activeFactors = 0;
            depression = DepressionType.NONE;
            moodReserve = 1.0f;
            combatMoraleBonus = 0;
            ptsdFlashbackTicks = 0;
            return;
        }
        if (caveSoundTicks > 0) caveSoundTicks--;
        if (ptsdFlashbackTicks > 0) ptsdFlashbackTicks--;
        if (ptsdFlashbackCooldown > 0) ptsdFlashbackCooldown--;
        if (positiveFoodGrace > 0) positiveFoodGrace = Math.max(0, positiveFoodGrace - 0.0005f);
        if (negativeFoodGrace > 0) negativeFoodGrace = Math.max(0, negativeFoodGrace - 0.0005f);

        // Withdrawal builds when a heavy opiate/stimulant burden fades sharply.
        if (previousOpiateOrStim > 0.7f && opiateOrStimBurden < previousOpiateOrStim) {
            withdrawalLoad = clamp(withdrawalLoad + (previousOpiateOrStim - opiateOrStimBurden) * 0.4f, 0, 1);
        }
        previousOpiateOrStim = opiateOrStimBurden;
        if (opiateOrStimBurden > 0.6f) withdrawalLoad = Math.max(0, withdrawalLoad - 0.0003f);
        else withdrawalLoad = Math.max(0, withdrawalLoad - 0.00004f);

        int factors = 0;
        float delta = 0;
        boolean phobiaTriggered = false;

        // --- Negative environment & physiology drivers ---
        boolean dark = env.exposedToDarkness();
        if (dark) {
            factors |= MoodFactors.DARKNESS;
            float fear = p.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA) ? 1 - nightCombatConfidence : 0;
            float mult = trait.negativeMoodFactor * (1 + .85f * fear);
            if (p.hasPhobia(CharacterProfile.Phobia.NYCTOPHOBIA)) {
                phobiaTriggered = true;
                situationalStress = clamp(situationalStress + 0.00010f * fear, 0, 1);
            }
            delta -= 0.000080f * mult;
            lightDeficit = clamp(lightDeficit + 0.000090f * trait.negativeMoodFactor, 0, 1);
        }
        boolean cave = env.undergroundCave() || caveSoundTicks > 0;
        if (cave) {
            factors |= MoodFactors.CAVE;
            float caveMult = trait.cavePenaltyFactor * (p.hasPhobia(CharacterProfile.Phobia.CLAUSTROPHOBIA) ? 1.85f : 1.0f);
            if (p.hasPhobia(CharacterProfile.Phobia.CLAUSTROPHOBIA)) {
                phobiaTriggered = true;
                situationalStress = clamp(situationalStress + 0.00010f, 0, 1);
            }
            delta -= (caveSoundTicks > 0 ? 0.000100f : 0.000045f) * caveMult;
            lightDeficit = clamp(lightDeficit + 0.000050f * caveMult, 0, 1);
            if (caveSoundTicks > 0) psychosisLoad = clamp(psychosisLoad + 0.000080f * trait.stressFactor, 0, 1);
        }
        if (env.hostileMobsNearby() > 0) {
            factors |= MoodFactors.HOSTILES;
            float threat = Math.min(3, env.hostileMobsNearby());
            float threatMult = trait.stressFactor * (p.hasPhobia(CharacterProfile.Phobia.TERATOPHOBIA) ? 1.80f : 1.0f);
            if (p.hasPhobia(CharacterProfile.Phobia.TERATOPHOBIA)) phobiaTriggered = true;
            delta -= 0.000090f * threat * threatMult;
            situationalStress = clamp(situationalStress + 0.000110f * threat * threatMult, 0, 1);
        } else {
            situationalStress = Math.max(0, situationalStress - (env.daylightSurface() ? 0.00004f : 0.00002f));
        }

        if (env.jukeboxMood() < -0.1f) {
            factors |= MoodFactors.EERIE_MUSIC;
            float mult = trait.negativeMoodFactor * (p.dislikes(CharacterProfile.Preference.GOOD_MUSIC) ? 1.25f : 1.0f);
            delta -= 0.00014f * mult;
            psychosisLoad = clamp(psychosisLoad + 0.00018f * trait.stressFactor, 0, 1);
        } else if (env.jukeboxMood() > 0.1f) {
            if (!p.dislikes(CharacterProfile.Preference.GOOD_MUSIC)) {
                factors |= MoodFactors.GOOD_MUSIC;
                float musicMult = p.likes(CharacterProfile.Preference.GOOD_MUSIC) ? 1.70f : 1.0f;
                delta += 0.00012f * depression.positiveGainFactor() * trait.positiveMoodFactor * musicMult;
                psychosisLoad = Math.max(0, psychosisLoad - 0.00005f);
            } else {
                delta -= 0.00004f;
            }
        }

        if (env.sleepDeprivedTicks() > 24000) {
            factors |= MoodFactors.SLEEP_DEPRIVED;
            float sev = Math.min(2.5f, (env.sleepDeprivedTicks() - 24000) / 24000f);
            delta -= 0.000035f * sev * trait.negativeMoodFactor;
            chronicBurden = clamp(chronicBurden + 0.000020f * sev, 0, 1);
        }

        boolean coldOrRain = (env.wet() && !env.nearCampfire()) || temperature < 35.2f;
        if (coldOrRain) {
            if (env.wet() && p.likes(CharacterProfile.Preference.RAIN_AND_WATER) && temperature >= 35.2f) {
                delta += 0.000015f * depression.positiveGainFactor();
            } else {
                factors |= MoodFactors.COLD_OR_RAIN;
                float waterDislikeMult = (env.wet() && p.dislikes(CharacterProfile.Preference.RAIN_AND_WATER)) ? 1.55f : 1.0f;
                delta -= 0.000030f * trait.negativeMoodFactor * waterDislikeMult;
                lightDeficit = clamp(lightDeficit + 0.000015f, 0, 1);
            }
        }
        if (env.wet() && p.hasPhobia(CharacterProfile.Phobia.AQUAPHOBIA)) {
            phobiaTriggered = true;
            delta -= 0.000075f;
            situationalStress = clamp(situationalStress + 0.000095f, 0, 1);
        }
        if (env.nearLavaOrFire() && p.hasPhobia(CharacterProfile.Phobia.PYROPHOBIA)) {
            phobiaTriggered = true;
            delta -= 0.000110f;
            situationalStress = clamp(situationalStress + 0.000140f, 0, 1);
        }
        if (env.highAltitude() && p.hasPhobia(CharacterProfile.Phobia.ACROPHOBIA)) {
            phobiaTriggered = true;
            delta -= 0.000080f;
            situationalStress = clamp(situationalStress + 0.000100f, 0, 1);
        }
        if (activeBleeding && p.hasPhobia(CharacterProfile.Phobia.HEMOPHOBIA)) {
            phobiaTriggered = true;
            delta -= 0.000095f;
            situationalStress = clamp(situationalStress + 0.000120f, 0, 1);
        }

        if (pain > 0.35f || nausea > 0.3f || brainHealth < 0.7f) {
            factors |= MoodFactors.PAIN_OR_ILLNESS;
            float illnessMult = trait.traumaShockFactor
                    * ((nausea > 0.25f && p.hasPhobia(CharacterProfile.Phobia.NOSOPHOBIA)) ? 1.75f : 1.0f);
            if (nausea > 0.25f && p.hasPhobia(CharacterProfile.Phobia.NOSOPHOBIA)) phobiaTriggered = true;
            delta -= (pain * 0.00004f + nausea * 0.00004f + (1 - brainHealth) * 0.00006f) * illnessMult;
            if (pain > 0.5f) situationalStress = clamp(situationalStress + 0.00003f * illnessMult, 0, 1);
            if (toxin > 0.6f || brainHealth < 0.55f) psychosisLoad = clamp(psychosisLoad + 0.00004f, 0, 1);
        }
        if (phobiaTriggered) {
            factors |= MoodFactors.PHOBIA;
        }

        if (withdrawalLoad > 0.15f) {
            factors |= MoodFactors.WITHDRAWAL;
            delta -= 0.000055f * withdrawalLoad;
        }
        if (negativeFoodGrace > 0.05f) factors |= MoodFactors.BAD_FOOD;
        if (positiveFoodGrace > 0.05f) factors |= MoodFactors.GOOD_FOOD;

        // --- Death memory & PTSD ---
        if (rememberedDeaths > 0) {
            factors |= MoodFactors.DEATH_MEMORY;
            delta -= 0.000010f * Math.min(5, rememberedDeaths);
        }
        if (ptsd()) {
            factors |= MoodFactors.PTSD;
            delta -= 0.000035f * ptsdLoad;
            situationalStress = clamp(situationalStress + 0.000015f * ptsdLoad, 0, 1);
            boolean trigger = env.hostileMobsNearby() > 0 || caveSoundTicks > 0
                    || env.jukeboxMood() < -0.1f || pain > 0.45f || dark;
            if (trigger && ptsdFlashbackTicks == 0 && ptsdFlashbackCooldown == 0 && anxiolytic < 0.25f) {
                ptsdFlashbackTicks = 120;
                ptsdFlashbackCooldown = 600;
                situationalStress = clamp(situationalStress + 0.08f, 0, 1);
                delta -= 0.05f;
            }
            if (ptsdFlashbackTicks > 0) {
                delta -= 0.00018f;
                situationalStress = clamp(situationalStress + 0.00015f, 0, 1);
                psychosisLoad = clamp(psychosisLoad + 0.00008f, 0, 1);
            }
        }

        // --- Positive anchors & environment ---
        if (env.daylightSurface()) {
            factors |= MoodFactors.DAYLIGHT;
            delta += 0.000095f * depression.positiveGainFactor() * trait.positiveMoodFactor;
            lightDeficit = Math.max(0, lightDeficit - 0.00016f);
        } else if (env.lightLevel() >= 11) {
            lightDeficit = Math.max(0, lightDeficit - 0.00004f);
        }

        if (env.sleeping()) {
            factors |= MoodFactors.SLEEPING;
            float sleepMult = trait.sleepRecoveryFactor
                    * (p.likes(CharacterProfile.Preference.DEEP_SLEEP) ? 1.35f
                    : p.dislikes(CharacterProfile.Preference.DEEP_SLEEP) ? 0.75f : 1.0f);
            delta += 0.00030f * Math.max(0.5f, depression.positiveGainFactor()) * sleepMult;
            situationalStress = Math.max(0, situationalStress - 0.00015f);
            lightDeficit = Math.max(0, lightDeficit - 0.00005f);
        }

        if (env.nearCampfire() && !env.wet() && !p.hasPhobia(CharacterProfile.Phobia.PYROPHOBIA)) {
            if (!p.dislikes(CharacterProfile.Preference.CAMPFIRE_WARMTH)) {
                factors |= MoodFactors.COZY_WARMTH;
                float campMult = p.likes(CharacterProfile.Preference.CAMPFIRE_WARMTH) ? 1.65f : 1.0f;
                delta += 0.000045f * depression.positiveGainFactor() * trait.positiveMoodFactor * campMult;
                situationalStress = Math.max(0, situationalStress - 0.00004f * campMult);
            }
        }

        if (env.naturalGreenery() && env.lightLevel() >= 8) {
            if (!p.dislikes(CharacterProfile.Preference.SUNLIT_NATURE)) {
                factors |= MoodFactors.NATURE;
                float natMult = p.likes(CharacterProfile.Preference.SUNLIT_NATURE) ? 1.65f : 1.0f;
                delta += 0.000035f * depression.positiveGainFactor() * trait.positiveMoodFactor * natMult;
            } else {
                delta -= 0.000015f;
            }
        }

        // --- Pharmacology ---
        if (antidepressant > 0.05f) {
            factors |= MoodFactors.THERAPY;
            // SSRI-like delayed response: builds therapyProgress gradually while active
            therapyProgress = clamp(therapyProgress + 0.00018f * Math.min(1, antidepressant), 0, 1);
            delta += 0.00012f * therapyProgress;
            chronicBurden = Math.max(0, chronicBurden - 0.00012f * therapyProgress);
            psychosisLoad = Math.max(0, psychosisLoad - 0.00006f * therapyProgress);
            lightDeficit = Math.max(0, lightDeficit - 0.00004f * therapyProgress);
            ptsdLoad = Math.max(0, ptsdLoad - 0.00008f * therapyProgress);
        } else {
            therapyProgress = Math.max(0, therapyProgress - 0.000025f);
        }

        if (anxiolytic > 0.05f) {
            factors |= MoodFactors.SEDATIVE;
            float potency = Math.min(1, anxiolytic);
            situationalStress = Math.max(0, situationalStress - 0.00035f * potency);
            psychosisLoad = Math.max(0, psychosisLoad - 0.00040f * potency);
            ptsdLoad = Math.max(0, ptsdLoad - 0.00005f * potency);
            if (ptsdFlashbackTicks > 0) ptsdFlashbackTicks = Math.max(0, ptsdFlashbackTicks - 2);
            delta += 0.00010f * potency;
        } else if (env.jukeboxMood() >= 0 && caveSoundTicks == 0 && toxin < 0.4f && brainHealth > 0.65f) {
            psychosisLoad = Math.max(0, psychosisLoad - 0.00003f);
        }

        // Gentle homeostatic drift toward neutral-positive when healthy & rested
        if ((factors & MoodFactors.NEGATIVE_MASK) == 0 && pain < 0.1f && nausea < 0.1f && fatigue < 0.4f) {
            delta += (0.45f - moodReserve) * 0.00004f * depression.naturalRecoveryFactor();
        }
        // Very slow PTSD decay only in safe daylight without acute stressors
        if (ptsdLoad > 0 && env.daylightSurface() && env.hostileMobsNearby() == 0 && pain < 0.1f && !dark) {
            ptsdLoad = Math.max(0, ptsdLoad - 0.000004f);
        }

        antidepressant = Math.max(0, antidepressant - 0.000025f*drugClearance);
        anxiolytic = Math.max(0, anxiolytic - 0.00014f*drugClearance);

        moodReserve = clampSigned(moodReserve + delta);

        // Chronic dysthymic burden accumulates if mood stays moderately negative without treatment
        if (moodReserve < -0.18f && antidepressant < 0.1f) {
            chronicBurden = clamp(chronicBurden + 0.000012f, 0, 1);
        } else if (moodReserve > 0.05f || antidepressant > 0.1f) {
            chronicBurden = Math.max(0, chronicBurden - 0.000025f);
        }

        // Persistent dysthymia caps spontaneous cheerfulness until resolved
        if (depression == DepressionType.PERSISTENT && moodReserve > 0.15f && therapyProgress < 0.35f) {
            moodReserve = Math.min(moodReserve, 0.15f);
        }

        activeFactors = factors;
        depression = classify(brainHealth);
    }

    /** Low lives keep acute stress elevated without manufacturing new PTSD every second. */
    public void applyLifePressure(int lives) {
        if (lives >= 1 && lives <= 3) situationalStress = Math.max(situationalStress, (4-lives)*0.20f);
    }

    public void onFoodConsumed(float moodDelta, float stressDelta, float psychosisDelta) {
        if (!Float.isFinite(moodDelta)) return;
        if (moodDelta > 0) {
            moodReserve = clampSigned(moodReserve + moodDelta * depression.positiveGainFactor());
            positiveFoodGrace = 1.0f;
            situationalStress = Math.max(0, situationalStress - moodDelta * 0.35f);
        } else if (moodDelta < 0) {
            moodReserve = clampSigned(moodReserve + moodDelta);
            negativeFoodGrace = 1.0f;
        }
        if (Float.isFinite(stressDelta) && stressDelta > 0) situationalStress = clamp(situationalStress + stressDelta, 0, 1);
        if (Float.isFinite(psychosisDelta) && psychosisDelta > 0) psychosisLoad = clamp(psychosisLoad + psychosisDelta, 0, 1);
    }

    public void onTrauma(float amount) {
        if (!Float.isFinite(amount) || amount <= 0) return;
        float shock = Math.min(0.35f, amount * 0.025f);
        moodReserve = clampSigned(moodReserve - shock);
        situationalStress = clamp(situationalStress + shock * 1.4f, 0, 1);
        if (amount >= 6f) {
            ptsdLoad = clamp(ptsdLoad + Math.min(0.10f, (amount - 5f) * 0.008f), 0, 1);
        }
        if (ptsd() && amount >= 4f && anxiolytic < 0.25f) {
            ptsdFlashbackTicks = Math.max(ptsdFlashbackTicks, 100);
        }
    }

    public void onNearDeath(float severity) {
        if (!Float.isFinite(severity) || severity <= 0) return;
        observeCombatSuffering(1);
        float sev = clamp(severity, 0, 1);
        ptsdLoad = clamp(ptsdLoad + sev, 0, 1);
        situationalStress = clamp(situationalStress + sev * 0.9f, 0, 1);
        moodReserve = clampSigned(moodReserve - sev * 0.5f);
        if (ptsd()) {
            activeFactors |= MoodFactors.PTSD;
            ptsdFlashbackTicks = Math.max(ptsdFlashbackTicks, 140);
        }
        DepressionType previous = depression;
        DepressionType next = classify(1.0f);
        depression = (previous.active() && !next.active()) ? previous : next;
    }

    /** Remember the death across respawn/revive: depression, mood, and PTSD persist and deepen. */
    public void onDeath() {
        observeCombatSuffering(1);
        rememberedDeaths = Math.min(1_000_000, rememberedDeaths + 1);
        ptsdLoad = clamp(ptsdLoad + 0.42f, 0, 1);
        situationalStress = clamp(situationalStress + 0.35f, 0, 1);
        chronicBurden = clamp(chronicBurden + 0.14f, 0, 1);
        psychosisLoad = clamp(psychosisLoad + 0.12f, 0, 1);
        moodReserve = clampSigned(moodReserve - 0.30f);
        ptsdFlashbackTicks = Math.max(ptsdFlashbackTicks, 200);
        ptsdFlashbackCooldown = 200;
        activeFactors |= MoodFactors.DEATH_MEMORY;
        if (ptsd()) activeFactors |= MoodFactors.PTSD;
        DepressionType previous = depression;
        DepressionType next = classify(1.0f);
        depression = (previous.active() && !next.active()) ? previous : next;
    }

    /** Carry all mental disorders, PTSD, acquired complications, and death memories into a fresh respawned body. */
    public MentalHealthModel rememberOnDeath() {
        MentalHealthModel next = new MentalHealthModel(
                moodReserve, 0f, 0f, therapyProgress,
                lightDeficit, situationalStress, chronicBurden, psychosisLoad,
                depression, activeFactors,
                ptsdLoad, rememberedDeaths, ptsdFlashbackTicks, ptsdFlashbackCooldown,
                acquiredPhobiasMask, acquiredDislikesMask);
        next.restoreCombatExperience(nightMonsterKills, nyctophobiaOvercome, nightCombatConfidence);
        next.restoreCombatSuffering(recentCombatSuffering);
        next.onDeath();
        return next;
    }

    /** Exact memory snapshot copy (used when finishing afterlife without double-counting the death). */
    public MentalHealthModel copyMemory() {
        MentalHealthModel copy = new MentalHealthModel(
                moodReserve, antidepressant, anxiolytic, therapyProgress,
                lightDeficit, situationalStress, chronicBurden, psychosisLoad,
                depression, activeFactors,
                ptsdLoad, rememberedDeaths, ptsdFlashbackTicks, ptsdFlashbackCooldown,
                acquiredPhobiasMask, acquiredDislikesMask);
        copy.caveSoundTicks = caveSoundTicks;
        copy.positiveFoodGrace = positiveFoodGrace;
        copy.negativeFoodGrace = negativeFoodGrace;
        copy.previousOpiateOrStim = previousOpiateOrStim;
        copy.withdrawalLoad = withdrawalLoad;
        copy.complicationCooldown = complicationCooldown;
        copy.restoreCombatExperience(nightMonsterKills, nyctophobiaOvercome, nightCombatConfidence);
        copy.restoreCombatSuffering(recentCombatSuffering);
        copy.combatMoraleBonus = combatMoraleBonus;
        return copy;
    }

    public void onCaveSound() {
        caveSoundTicks = Math.max(caveSoundTicks, 200);
        moodReserve = clampSigned(moodReserve - 0.035f);
        psychosisLoad = clamp(psychosisLoad + 0.04f, 0, 1);
        if (ptsd()) {
            situationalStress = clamp(situationalStress + 0.08f, 0, 1);
            ptsdFlashbackTicks = Math.max(ptsdFlashbackTicks, 100);
        }
    }

    public void onNightSleep() {
        moodReserve = clampSigned(moodReserve + 0.22f * Math.max(0.5f, depression.positiveGainFactor()));
        lightDeficit = Math.max(0, lightDeficit - 0.25f);
        situationalStress = Math.max(0, situationalStress - 0.35f);
        chronicBurden = Math.max(0, chronicBurden - 0.12f);
        psychosisLoad = Math.max(0, psychosisLoad - 0.15f);
        ptsdLoad = Math.max(0, ptsdLoad - 0.06f);
        ptsdFlashbackTicks = 0;
    }

    public void onCompanionshipOrPet() {
        moodReserve = clampSigned(moodReserve + 0.06f * depression.positiveGainFactor());
        situationalStress = Math.max(0, situationalStress - 0.08f);
    }

    /** Apply independent changes to short-term symptoms without changing long-term memory. */
    public void adjustSymptoms(float moodDelta, float stressDelta, float psychosisDelta, boolean endFlashback) {
        if (!Float.isFinite(moodDelta) || !Float.isFinite(stressDelta) || !Float.isFinite(psychosisDelta)) return;
        moodReserve = clampSigned(moodReserve + moodDelta);
        situationalStress = clamp(situationalStress + stressDelta, 0, 1);
        psychosisLoad = clamp(psychosisLoad + psychosisDelta, 0, 1);
        if (endFlashback) ptsdFlashbackTicks = 0;
        depression = classify(1.0f);
    }

    public void treat(TreatmentKind kind, float amount) {
        if (kind == null || !Float.isFinite(amount) || amount <= 0) return;
        float dose = clamp(amount, 0, 1);
        switch (kind) {
            case ANTIDEPRESSANT -> antidepressant = clamp(antidepressant + dose * 0.9f, 0, 3);
            case ANXIOLYTIC -> anxiolytic = clamp(anxiolytic + dose * 0.9f, 0, 3);
            case HERBAL_TEA -> {
                moodReserve = clampSigned(moodReserve + dose * 0.14f * Math.max(0.6f, depression.positiveGainFactor()));
                situationalStress = Math.max(0, situationalStress - dose * 0.18f);
                lightDeficit = Math.max(0, lightDeficit - dose * 0.08f);
                ptsdFlashbackTicks = Math.max(0, ptsdFlashbackTicks - Math.round(dose * 60));
            }
            default -> { }
        }
    }

    /** Explicit admin setter for /abjection set commands. */
    public void adminSetMood(float reserve) {
        moodReserve = clampSigned(reserve);
        if (moodReserve >= 0f) {
            chronicBurden = 0f;
            situationalStress = 0f;
            lightDeficit = 0f;
            psychosisLoad = 0f;
            depression = DepressionType.NONE;
        } else if (moodReserve <= -0.70f) {
            chronicBurden = Math.max(chronicBurden, 0.85f);
            if (!depression.active()) depression = DepressionType.MELANCHOLIC;
        } else if (moodReserve <= -0.20f) {
            situationalStress = Math.max(situationalStress, 0.50f);
            if (!depression.active()) depression = DepressionType.SITUATIONAL;
        }
    }

    public void adminSetDepression(DepressionType type) {
        DepressionType target = type == null ? DepressionType.NONE : type;
        this.depression = target;
        switch (target) {
            case NONE -> {
                moodReserve = Math.max(0.25f, moodReserve);
                chronicBurden = 0f;
                situationalStress = 0f;
                lightDeficit = 0f;
                psychosisLoad = 0f;
            }
            case SITUATIONAL -> {
                moodReserve = Math.min(moodReserve, -0.35f);
                situationalStress = Math.max(situationalStress, 0.65f);
            }
            case SEASONAL -> {
                moodReserve = Math.min(moodReserve, -0.35f);
                lightDeficit = Math.max(lightDeficit, 0.65f);
            }
            case MELANCHOLIC -> {
                moodReserve = Math.min(moodReserve, -0.80f);
                chronicBurden = Math.max(chronicBurden, 0.75f);
            }
            case PSYCHOTIC -> {
                moodReserve = Math.min(moodReserve, -0.85f);
                psychosisLoad = Math.max(psychosisLoad, 0.75f);
            }
            case PERSISTENT -> {
                moodReserve = Math.min(moodReserve, -0.30f);
                chronicBurden = Math.max(chronicBurden, 0.65f);
            }
        }
    }

    public void adminSetPtsd(float load) {
        this.ptsdLoad = clamp(load, 0f, 1f);
        if (ptsd()) {
            activeFactors |= MoodFactors.PTSD;
            ptsdFlashbackTicks = 160;
        } else {
            activeFactors &= ~MoodFactors.PTSD;
            ptsdFlashbackTicks = 0;
        }
    }

    public void adminSetDeaths(int count) {
        this.rememberedDeaths = Math.clamp(count, 0, 1_000_000);
        if (rememberedDeaths > 0) activeFactors |= MoodFactors.DEATH_MEMORY;
        else activeFactors &= ~MoodFactors.DEATH_MEMORY;
    }

    private DepressionType classify(float brainHealth) {
        if (moodReserve > -0.15f && chronicBurden < 0.45f && lightDeficit < 0.55f
                && situationalStress < 0.55f && psychosisLoad < 0.55f) {
            return DepressionType.NONE;
        }
        if ((moodReserve <= -0.70f && psychosisLoad >= 0.40f) || (psychosisLoad >= 0.65f && moodReserve < -0.35f)) {
            return DepressionType.PSYCHOTIC;
        }
        if (lightDeficit >= 0.45f && lightDeficit >= situationalStress && lightDeficit >= chronicBurden && moodReserve <= -0.18f) {
            if (moodReserve <= -0.75f && chronicBurden >= 0.65f) return DepressionType.MELANCHOLIC;
            return DepressionType.SEASONAL;
        }
        if (situationalStress >= 0.40f && situationalStress >= chronicBurden && moodReserve <= -0.18f) {
            if (moodReserve <= -0.75f && chronicBurden >= 0.65f) return DepressionType.MELANCHOLIC;
            return DepressionType.SITUATIONAL;
        }
        if (moodReserve <= -0.50f && (chronicBurden >= 0.45f || brainHealth < 0.55f || (therapyProgress < 0.2f && moodReserve <= -0.60f))) {
            return DepressionType.MELANCHOLIC;
        }
        if (chronicBurden >= 0.40f || moodReserve <= -0.22f) {
            return DepressionType.PERSISTENT;
        }
        return DepressionType.NONE;
    }

    private static float clampSigned(float v) { return Float.isFinite(v) ? Math.clamp(v, -1, 1) : 0; }
    private static float clamp(float v, float min, float max) { return Float.isFinite(v) ? Math.clamp(v, min, max) : min; }
}
