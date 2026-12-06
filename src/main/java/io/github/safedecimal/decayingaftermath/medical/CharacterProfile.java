package io.github.safedecimal.decayingaftermath.medical;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Permanent character temperament, phobias, likes, and dislikes deterministically derived from player UUID.
 * Never randomized per session or reset on death.
 */
public record CharacterProfile(
        PersonalityTrait trait,
        Set<Phobia> phobias,
        Set<Preference> likes,
        Set<Preference> dislikes
) {
    public static final CharacterProfile DEFAULT = new CharacterProfile(
            PersonalityTrait.PRAGMATIC,
            Set.of(),
            Set.of(Preference.HEARTY_MEAT, Preference.CAMPFIRE_WARMTH),
            Set.of(Preference.RAW_OR_SPOILED)
    );

    public enum PersonalityTrait {
        STOIC("stoic", "Стоик", 0.75f, 0.90f, 0.85f, 0.78f, 0.85f, 1.00f),
        OPTIMIST("optimist", "Оптимист", 0.85f, 1.25f, 0.85f, 0.95f, 0.90f, 1.15f),
        MELANCHOLIC("melancholic", "Меланхолик", 1.15f, 1.15f, 1.22f, 1.10f, 1.15f, 0.95f),
        ANXIOUS("anxious", "Тревожный", 1.32f, 0.95f, 1.20f, 1.25f, 1.25f, 0.90f),
        RECKLESS("reckless", "Сорвиголова", 0.82f, 1.00f, 0.90f, 0.75f, 0.90f, 1.00f),
        EMPATH("empath", "Чуткий", 1.10f, 1.30f, 1.15f, 1.20f, 1.05f, 1.05f),
        LONER("loner", "Одиночка", 0.90f, 1.00f, 0.90f, 0.95f, 0.65f, 1.05f),
        PRAGMATIC("pragmatic", "Прагматик", 0.95f, 1.05f, 0.95f, 0.95f, 0.95f, 1.05f);

        public final String id;
        public final String labelRu;
        public final float stressFactor;
        public final float positiveMoodFactor;
        public final float negativeMoodFactor;
        public final float traumaShockFactor;
        public final float cavePenaltyFactor;
        public final float sleepRecoveryFactor;

        PersonalityTrait(String id, String labelRu, float stressFactor, float positiveMoodFactor,
                float negativeMoodFactor, float traumaShockFactor, float cavePenaltyFactor, float sleepRecoveryFactor) {
            this.id = id;
            this.labelRu = labelRu;
            this.stressFactor = stressFactor;
            this.positiveMoodFactor = positiveMoodFactor;
            this.negativeMoodFactor = negativeMoodFactor;
            this.traumaShockFactor = traumaShockFactor;
            this.cavePenaltyFactor = cavePenaltyFactor;
            this.sleepRecoveryFactor = sleepRecoveryFactor;
        }
    }

    public enum Phobia {
        NYCTOPHOBIA("nyctophobia", "Никтофобия (боязнь темноты)"),
        CLAUSTROPHOBIA("claustrophobia", "Клаустрофобия (пещеры и теснота)"),
        ACROPHOBIA("acrophobia", "Акрофобия (боязнь высоты)"),
        HEMOPHOBIA("hemophobia", "Гемофобия (боязнь крови)"),
        PYROPHOBIA("pyrophobia", "Пирофобия (боязнь огня и лавы)"),
        AQUAPHOBIA("aquaphobia", "Аквафобия (боязнь воды)"),
        TERATOPHOBIA("teratophobia", "Монстрофобия (боязнь врагов)"),
        NOSOPHOBIA("nosophobia", "Нозофобия (боязнь болезней и яда)");

        public final String id;
        public final String labelRu;

        Phobia(String id, String labelRu) {
            this.id = id;
            this.labelRu = labelRu;
        }
    }

    public enum Preference {
        SWEET_FOOD("sweet_food", "сладкое и выпечку"),
        HEARTY_MEAT("hearty_meat", "жареное мясо"),
        SOUPS_AND_TEA("soups_and_tea", "супы и травяной чай"),
        FISH_SEAFOOD("fish_seafood", "рыбу"),
        GOOD_MUSIC("good_music", "хорошую музыку"),
        CAMPFIRE_WARMTH("campfire_warmth", "уют у костра"),
        SUNLIT_NATURE("sunlit_nature", "дневную природу"),
        RAIN_AND_WATER("rain_and_water", "дождь и воду"),
        DEEP_SLEEP("deep_sleep", "долгий сон"),
        RAW_OR_SPOILED("raw_or_spoiled", "сырую пищу");

        public final String id;
        public final String labelRu;

        Preference(String id, String labelRu) {
            this.id = id;
            this.labelRu = labelRu;
        }
    }

    public static CharacterProfile fromUuid(UUID uuid) {
        if (uuid == null) return DEFAULT;
        long state = mix64(uuid.getMostSignificantBits() ^ 0x9E3779B97F4A7C15L)
                ^ mix64(uuid.getLeastSignificantBits() ^ 0xBF58476D1CE4E5B9L);
        if (state == 0) state = 0x94D049BB133111EBL;

        PersonalityTrait[] traits = PersonalityTrait.values();
        state = mix64(state + 0x9E3779B97F4A7C15L);
        PersonalityTrait trait = traits[Math.floorMod(state, traits.length)];

        Phobia[] allPhobias = Phobia.values();
        state = mix64(state + 0x9E3779B97F4A7C15L);
        int phobiaCount = Math.floorMod(state, 100) < 55 ? 1 : 0;
        EnumSet<Phobia> phobias = EnumSet.noneOf(Phobia.class);
        List<Phobia> phobiaPool = new ArrayList<>(List.of(allPhobias));
        for (int i = 0; i < phobiaCount && !phobiaPool.isEmpty(); i++) {
            state = mix64(state + 0x9E3779B97F4A7C15L);
            int idx = Math.floorMod(state, phobiaPool.size());
            phobias.add(phobiaPool.remove(idx));
        }

        // Keep RAW_OR_SPOILED out of positive likes so characters do not randomly love rotten/raw junk.
        List<Preference> positiveCandidates = new ArrayList<>();
        for (Preference p : Preference.values()) {
            if (p != Preference.RAW_OR_SPOILED) positiveCandidates.add(p);
        }
        EnumSet<Preference> likes = EnumSet.noneOf(Preference.class);
        for (int i = 0; i < 2 && !positiveCandidates.isEmpty(); i++) {
            state = mix64(state + 0x9E3779B97F4A7C15L);
            int idx = Math.floorMod(state, positiveCandidates.size());
            likes.add(positiveCandidates.remove(idx));
        }

        List<Preference> dislikeCandidates = new ArrayList<>();
        for (Preference p : Preference.values()) {
            if (!likes.contains(p)) dislikeCandidates.add(p);
        }
        EnumSet<Preference> dislikes = EnumSet.noneOf(Preference.class);
        if (!dislikeCandidates.isEmpty()) {
            state = mix64(state + 0x9E3779B97F4A7C15L);
            int idx = Math.floorMod(state, dislikeCandidates.size());
            dislikes.add(dislikeCandidates.remove(idx));
        }

        return new CharacterProfile(trait, Set.copyOf(phobias), Set.copyOf(likes), Set.copyOf(dislikes));
    }

    public CharacterProfile withAcquired(int acquiredPhobiasMask, int acquiredDislikesMask) {
        if (acquiredPhobiasMask == 0 && acquiredDislikesMask == 0) return this;
        EnumSet<Phobia> mergedPhobias = phobias.isEmpty() ? EnumSet.noneOf(Phobia.class) : EnumSet.copyOf(phobias);
        for (Phobia p : Phobia.values()) {
            if ((acquiredPhobiasMask & (1 << p.ordinal())) != 0) mergedPhobias.add(p);
        }
        EnumSet<Preference> mergedDislikes = dislikes.isEmpty() ? EnumSet.noneOf(Preference.class) : EnumSet.copyOf(dislikes);
        EnumSet<Preference> mergedLikes = likes.isEmpty() ? EnumSet.noneOf(Preference.class) : EnumSet.copyOf(likes);
        for (Preference pref : Preference.values()) {
            if ((acquiredDislikesMask & (1 << pref.ordinal())) != 0) {
                mergedDislikes.add(pref);
                mergedLikes.remove(pref);
            }
        }
        return new CharacterProfile(trait, Set.copyOf(mergedPhobias), Set.copyOf(mergedLikes), Set.copyOf(mergedDislikes));
    }

    public CharacterProfile withAcquired(int acquiredPhobiasMask, int acquiredDislikesMask, boolean nyctophobiaOvercome) {
        CharacterProfile merged = withAcquired(acquiredPhobiasMask, acquiredDislikesMask);
        return nyctophobiaOvercome ? merged.withoutPhobia(Phobia.NYCTOPHOBIA) : merged;
    }

    public CharacterProfile withoutPhobia(Phobia phobia) {
        if (!phobias.contains(phobia)) return this;
        EnumSet<Phobia> remaining = EnumSet.copyOf(phobias);
        remaining.remove(phobia);
        return new CharacterProfile(trait, Set.copyOf(remaining), likes, dislikes);
    }

    public boolean hasPhobia(Phobia phobia) { return phobias.contains(phobia); }
    public boolean likes(Preference pref) { return likes.contains(pref); }
    public boolean dislikes(Preference pref) { return dislikes.contains(pref); }

    public String phobiasText() {
        if (phobias.isEmpty()) return "нет";
        return phobias.stream().map(p -> p.labelRu).sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    public String likesText() {
        if (likes.isEmpty()) return "нет";
        return likes.stream().map(p -> p.labelRu).sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    public String dislikesText() {
        if (dislikes.isEmpty()) return "нет";
        return dislikes.stream().map(p -> p.labelRu).sorted().collect(java.util.stream.Collectors.joining(", "));
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
