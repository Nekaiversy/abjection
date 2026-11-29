package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CharacterProfileTest {
    @Test
    void profileIsDeterministicForeverPerUuidAndDisjointLikesDislikes() {
        UUID alice = UUID.fromString("12345678-1234-4234-9234-123456789abc");
        UUID bob = UUID.fromString("87654321-4321-4321-8321-cba987654321");

        CharacterProfile p1 = CharacterProfile.fromUuid(alice);
        CharacterProfile p2 = CharacterProfile.fromUuid(alice);
        assertEquals(p1, p2);
        assertNotNull(p1.trait());
        assertFalse(p1.phobias().isEmpty());
        assertEquals(2, p1.likes().size());
        assertEquals(2, p1.dislikes().size());
        for (var like : p1.likes()) {
            assertFalse(p1.dislikes().contains(like), "Likes and dislikes must not overlap");
            assertNotEquals(CharacterProfile.Preference.RAW_OR_SPOILED, like);
        }

        // Different UUIDs produce diverse profiles.
        Set<CharacterProfile> seen = new HashSet<>();
        for (int i = 0; i < 12; i++) {
            seen.add(CharacterProfile.fromUuid(new UUID(i * 777L + 1, i * 999L + 2)));
        }
        assertTrue(seen.size() >= 8);
        assertNotEquals(p1, CharacterProfile.fromUuid(bob));
    }

    @Test
    void phobiaAndLikesDislikesAffectMentalHealthAndFoodImpact() {
        CharacterProfile nycto = new CharacterProfile(
                CharacterProfile.PersonalityTrait.PRAGMATIC,
                Set.of(CharacterProfile.Phobia.NYCTOPHOBIA),
                Set.of(CharacterProfile.Preference.HEARTY_MEAT),
                Set.of(CharacterProfile.Preference.SWEET_FOOD)
        );
        CharacterProfile calm = new CharacterProfile(
                CharacterProfile.PersonalityTrait.PRAGMATIC,
                Set.of(),
                Set.of(CharacterProfile.Preference.SWEET_FOOD),
                Set.of(CharacterProfile.Preference.HEARTY_MEAT)
        );

        BodyEnvironment darkEnv = new BodyEnvironment(
                20f, 0.25f, false, true, false, false, false, 0f, 32f, true, true,
                0, false, false, false, false, 0, 0f, 0, true, false, false);

        MentalHealthModel mPhobia = new MentalHealthModel();
        MentalHealthModel mCalm = new MentalHealthModel();
        for (int i = 0; i < 400; i++) {
            mPhobia.tick(darkEnv, 0f, 0f, 0f, 1f, 0f, 37f, 0f, true, nycto, false);
            mCalm.tick(darkEnv, 0f, 0f, 0f, 1f, 0f, 37f, 0f, true, calm, false);
        }
        assertTrue((mPhobia.activeFactors() & MoodFactors.PHOBIA) != 0);
        assertTrue(mPhobia.moodReserve() < mCalm.moodReserve(), "Nyctophobia must worsen dark mood drop");
        assertTrue(mPhobia.situationalStress() > mCalm.situationalStress());

        var steakBase = new FoodMoodPolicy.Impact(0.065f, 0f, 0f);
        var likedSteak = FoodMoodPolicy.adjustForProfile(nycto, "cooked_beef", steakBase);
        var dislikedSteak = FoodMoodPolicy.adjustForProfile(calm, "cooked_beef", steakBase);
        assertTrue(likedSteak.moodDelta() > steakBase.moodDelta());
        assertTrue(dislikedSteak.moodDelta() < 0f);
    }

    @Test
    void profileSurvivesDeathAndRespawnInBodyModel() {
        UUID id = UUID.fromString("00000000-0000-4000-8000-000000000042");
        CharacterProfile expected = CharacterProfile.fromUuid(id);
        BodyModel body = new BodyModel();
        body.setProfile(expected);
        body.kill();
        BodyModel respawned = body.respawnAfterDeath();
        assertEquals(expected, respawned.profile());
    }
}
