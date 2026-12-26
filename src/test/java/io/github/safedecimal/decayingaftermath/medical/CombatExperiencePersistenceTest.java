package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.network.BodyPayload;
import io.github.safedecimal.decayingaftermath.server.SurvivalPersistence;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatExperiencePersistenceTest {
    private static BodyModel experienced(int kills) {
        var body = new BodyModel();
        body.survival().setMental(new MentalHealthModel(-.7f, 0, 0, 0, .1f, .2f, .8f, .1f,
                DepressionType.MELANCHOLIC, 0));
        var mental = body.survival().mental();
        mental.restoreCombatExperience(kills, kills >= 400, kills >= 400 ? 1 : .375f);
        mental.restoreCombatMorale(.08f);
        mental.restoreCombatSuffering(.625f);
        return body;
    }

    @Test void savedBodyAndSnapshotRestoreKeepPartialProgressAndSeparateMoraleFromDepression() {
        var body = experienced(17);
        var expected = body.snapshot().survival();
        assertTrue(expected.combatMoraleBonus() > 0);
        for (var restored : new BodyModel[] {BodyModel.restoreState(body.saveState()), BodyModel.restore(body.snapshot())}) {
            var actual = restored.snapshot().survival();
            assertEquals(17, actual.nightMonsterKills());
            assertFalse(actual.nyctophobiaOvercome());
            assertEquals(.375f, actual.nightCombatConfidence());
            assertEquals(.625f, actual.recentCombatSuffering());
            assertEquals(expected.combatMoraleBonus(), actual.combatMoraleBonus(), .00001f);
            assertEquals(expected.moodReserve(), actual.moodReserve(), .00001f);
            assertEquals(DepressionType.MELANCHOLIC, actual.depression());
            restored.survival().mental().restoreCombatMorale(0);
            assertEquals(expected.moodReserve() - expected.combatMoraleBonus(),
                    restored.survival().mental().moodReserve(), .00001f);
        }
    }

    @Test void nativePersistencePreservesEarnedRecoveryAndLegacySavesDefaultToNoExperience() {
        var body = experienced(400);
        var expected = body.snapshot().survival();
        var data = new HashMap<String, Object>();
        data.put("version", 7);
        SurvivalPersistence.save(output(data), body.saveState());
        var loaded = BodyModel.restoreState(SurvivalPersistence.load(input(data), new BodyModel().saveState()));
        assertEquals(expected, loaded.snapshot().survival());

        var legacy = SurvivalPersistence.load(input(Map.of("version", 7)), new BodyModel().saveState())
                .survivalState().snapshot();
        assertEquals(0, legacy.nightMonsterKills());
        assertFalse(legacy.nyctophobiaOvercome());
        assertEquals(0, legacy.combatMoraleBonus());
        assertEquals(0, legacy.nightCombatConfidence());
        assertEquals(0, legacy.recentCombatSuffering());
    }

    @Test void bloodReservesAndCombatExperienceSurviveSaveAndLegacyMigration() {
        var body = experienced(17);
        body.adminSetPart(BodyPart.RIGHT_LEG, "bleeding", .7f);
        body.tick(false, false);
        var expected = body.snapshot().survival();
        assertTrue(expected.hemoglobin() < expected.iron() && expected.iron() < 1);
        var data = new HashMap<String, Object>();
        data.put("version", 11);
        SurvivalPersistence.save(output(data), body.saveState());
        var loaded = SurvivalPersistence.load(input(data), new BodyModel().saveState()).survivalState().snapshot();
        assertEquals(expected.iron(), loaded.iron());
        assertEquals(expected.hemoglobin(), loaded.hemoglobin());
        assertEquals(17, loaded.nightMonsterKills());
        assertEquals(expected, loaded);
        assertEquals(expected, loaded.withOrgans(expected.organs()));
        var legacyData = Map.<String, Object>of("version", 10,
                "survival", Map.of("red_cells", .65f, "night_monster_kills", 17));
        var legacy = SurvivalPersistence.load(input(legacyData), new BodyModel().saveState())
                .survivalState().snapshot();
        assertEquals(17, legacy.nightMonsterKills());
        assertEquals(.65f, legacy.redCells());
        assertEquals(1, legacy.iron());
        assertEquals(legacy.redCells(), legacy.hemoglobin());
    }

    @Test void networkRoundTripCarriesCombatProgressAndRewardWithoutLosingOtherState() {
        var snapshot = experienced(200).snapshot().withBloodGroup(BloodGroup.O_POSITIVE);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            BodyPayload.CODEC.encode(buffer, new BodyPayload(snapshot));
            var actual = BodyPayload.CODEC.decode(buffer).snapshot();
            assertEquals(snapshot.survival(), actual.survival());
            assertEquals(snapshot.bloodGroup(), actual.bloodGroup());
            assertEquals(buffer.writerIndex(), buffer.readerIndex());
        } finally {
            buffer.release();
        }
    }

    @Test void deathAndAftermathKeepProgressAndOvercomeStateWhileDeathClearsShortLivedReward() {
        for (int kills : new int[] {17, 400}) {
            var body = experienced(kills);
            var respawned = body.respawnAfterDeath();
            for (var fresh : new BodyModel[] {respawned, respawned.withFreshBodyRememberingMental()}) {
                var state = fresh.snapshot().survival();
                assertEquals(kills, state.nightMonsterKills());
                assertEquals(kills == 400, state.nyctophobiaOvercome());
                assertEquals(kills == 400 ? 1f : .375f, state.nightCombatConfidence());
                assertEquals(0, state.combatMoraleBonus());
                assertEquals(1f, state.recentCombatSuffering(), "Death remains a recent near-death experience");
            }
            var unchanged = body.withFreshBodyRememberingMental().snapshot().survival();
            assertEquals(body.snapshot().survival().combatMoraleBonus(), unchanged.combatMoraleBonus());
            assertEquals(.625f, unchanged.recentCombatSuffering(), "A copy must retain actual recent suffering");
        }
    }

    @Test void saturatedMoodRestoresItsBaselineAndAnatomyUpdatesRetainExperience() {
        var body = new BodyModel();
        body.survival().setMental(new MentalHealthModel(.98f, 0, 0, 0, 0, 0, 0, 0, DepressionType.NONE, 0));
        body.survival().mental().restoreCombatExperience(150, false, .375f);
        body.survival().mental().restoreCombatMorale(.025f);
        body.survival().mental().restoreCombatSuffering(.625f);
        var saved = body.snapshot().survival();
        assertEquals(1, saved.moodReserve());
        assertEquals(.02f, saved.combatMoraleBonus(), .00001f);
        var restored = new SurvivalModel(saved);
        restored.mental().restoreCombatMorale(0);
        assertEquals(.98f, restored.mental().moodReserve(), .00001f);
        var updated = saved.withOrgans(saved.organs().withDigestion(.4f, 0, 0, 0, 1, 1));
        assertEquals(saved.nightMonsterKills(), updated.nightMonsterKills());
        assertEquals(saved.nyctophobiaOvercome(), updated.nyctophobiaOvercome());
        assertEquals(saved.combatMoraleBonus(), updated.combatMoraleBonus());
        assertEquals(saved.nightCombatConfidence(), updated.nightCombatConfidence());
        assertEquals(saved.recentCombatSuffering(), updated.recentCombatSuffering());
    }

    @Test void legacySnapshotConstructorStartsWithoutCombatExperience() {
        var legacy = SurvivalSnapshot.legacy(1);
        assertEquals(0, legacy.nightMonsterKills());
        assertFalse(legacy.nyctophobiaOvercome());
        assertEquals(0, legacy.combatMoraleBonus());
        assertEquals(0, legacy.nightCombatConfidence());
        assertEquals(0, legacy.recentCombatSuffering());
    }

    @Test void oldKillCountWithoutEarnedFlagCannotAutomaticallyCureFear() {
        var legacyData = new HashMap<String, Object>();
        legacyData.put("version", 7);
        legacyData.put("survival", Map.of("night_monster_kills", 30));
        var loaded = BodyModel.restoreState(SurvivalPersistence.load(input(legacyData), new BodyModel().saveState()));
        var state = loaded.snapshot().survival();
        assertEquals(30, state.nightMonsterKills());
        assertEquals(0, state.nightCombatConfidence());
        assertFalse(state.nyctophobiaOvercome());
    }

    @SuppressWarnings("unchecked")
    private static ValueInput input(Map<String, Object> data) {
        return (ValueInput) Proxy.newProxyInstance(ValueInput.class.getClassLoader(), new Class<?>[] {ValueInput.class}, (p, method, args) -> {
            String key = args != null && args.length > 0 ? (String) args[0] : "";
            if (method.getName().equals("childOrEmpty")) return input((Map<String, Object>) data.getOrDefault(key, new HashMap<>()));
            if (method.getName().equals("getFloatOr") || method.getName().equals("getIntOr") || method.getName().equals("getBooleanOr"))
                return data.getOrDefault(key, args[1]);
            throw new UnsupportedOperationException(method.getName());
        });
    }

    private static ValueOutput output(Map<String, Object> data) {
        return (ValueOutput) Proxy.newProxyInstance(ValueOutput.class.getClassLoader(), new Class<?>[] {ValueOutput.class}, (p, method, args) -> {
            if (method.getName().equals("child")) {
                var child = new HashMap<String, Object>();
                data.put((String) args[0], child);
                return output(child);
            }
            if (method.getName().startsWith("put")) {
                data.put((String) args[0], args[1]);
                return null;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
