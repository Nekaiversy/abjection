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
        assertTrue(p1.phobias().size() <= 1);
        assertEquals(2, p1.likes().size());
        assertEquals(1, p1.dislikes().size());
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

    @Test
    void traumaticMusicOrDangerImprintsAcquiredDislikesAndPhobiasAcrossDeathAndPayload() {
        CharacterProfile base = new CharacterProfile(
                CharacterProfile.PersonalityTrait.PRAGMATIC,
                Set.of(),
                Set.of(CharacterProfile.Preference.GOOD_MUSIC),
                Set.of()
        );
        BodyModel body = new BodyModel();
        body.setProfile(base);

        // Music was playing during severe trauma -> permanently acquires dislike of music as complication.
        BodyEnvironment musicDanger = new BodyEnvironment(
                20f, 0.25f, false, true, false, false, false, 0f, 32f, true, true,
                12, true, false, false, false, 1, 1.0f, 0, true, false, false);
        body.tick(musicDanger);
        body.damage(BodyPart.TORSO, 10f, DamageKind.BLUNT);

        var msg = body.drainPendingThoughts();
        assertFalse(msg.isEmpty(), "Trauma during music should trigger complication thought");
        int dislikesMask = body.snapshot().survival().acquiredDislikesMask();
        assertNotEquals(0, dislikesMask);
        CharacterProfile merged = base.withAcquired(body.snapshot().survival().acquiredPhobiasMask(), dislikesMask);
        assertTrue(merged.dislikes(CharacterProfile.Preference.GOOD_MUSIC));
        assertFalse(merged.likes(CharacterProfile.Preference.GOOD_MUSIC));

        // Survives death/respawn and BodyPayload network round-trip.
        BodyModel respawned = body.respawnAfterDeath();
        assertEquals(dislikesMask, respawned.snapshot().survival().acquiredDislikesMask());

        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), net.minecraft.core.RegistryAccess.EMPTY);
        try {
            var snap = body.snapshot().withBloodGroup(BloodGroup.O_POSITIVE);
            io.github.safedecimal.decayingaftermath.network.BodyPayload.CODEC.encode(buf,
                    new io.github.safedecimal.decayingaftermath.network.BodyPayload(snap));
            var decoded = io.github.safedecimal.decayingaftermath.network.BodyPayload.CODEC.decode(buf).snapshot();
            assertEquals(dislikesMask, decoded.survival().acquiredDislikesMask());
            assertEquals(buf.writerIndex(), buf.readerIndex());
        } finally {
            buf.release();
        }
    }

    @Test
    void euphoriaTriggersAtFullMoodAndStomachGrowlAssetsExist() throws Exception {
        BodyModel healthy = new BodyModel();
        assertTrue(MedicalPhysiology.isEuphoric(healthy.snapshot()));
        healthy.damage(BodyPart.LEFT_ARM, 4f, DamageKind.BLUNT);
        assertFalse(MedicalPhysiology.isEuphoric(healthy.snapshot()));

        byte[] ogg = getClass().getClassLoader()
                .getResourceAsStream("assets/abjection/sounds/stomach_growl.ogg").readAllBytes();
        assertTrue(ogg.length > 4000);
        assertEquals("OggS", new String(ogg, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));

        String hudMixin = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/client/mixin/ConditionHeartsMixin.java"));
        assertTrue(hudMixin.contains("extractFood"));
        assertTrue(hudMixin.contains("extractAirBubbles"));
    }
}
