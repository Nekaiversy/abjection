package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CareThoughtsTest {
    @Test void amputationAndLobotomyKeepSensationsWithThePatient() {
        for (var kind : new TreatmentKind[]{TreatmentKind.AMPUTATION, TreatmentKind.LOBOTOMY}) {
            var self = CareThoughts.treatment(kind, true);
            var coop = CareThoughts.treatment(kind, false);
            assertNotNull(self.actor());
            assertNull(self.patient());
            assertEquals(self.actor(), coop.patient());
            assertNotEquals(self.actor(), coop.actor());
            assertTrue(coop.actor().startsWith("abjection.coop.thought."));
        }
        assertEquals("abjection.thought.amputated", CareThoughts.treatment(TreatmentKind.AMPUTATION, true).actor());
        assertEquals("abjection.coop.thought.amputation", CareThoughts.treatment(TreatmentKind.AMPUTATION, false).actor());
    }

    @Test void everyCoopTreatmentHasItsOwnLocalizedObservation() throws IOException {
        for (String locale : new String[]{"ru_ru", "en_us"}) {
            var language = language(locale);
            for (var kind : TreatmentKind.values()) {
                var reactions = CareThoughts.treatment(kind, false);
                assertTranslated(language, reactions.actor());
                if (reactions.patient() != null) assertTranslated(language, reactions.patient());
                if (kind != TreatmentKind.AMPUTATION && kind != TreatmentKind.LOBOTOMY) {
                    assertNull(CareThoughts.treatment(kind, true).actor(), "Existing self care must not gain extra chatter: " + kind);
                    assertNull(reactions.patient());
                }
            }
            String amputation = language.get(CareThoughts.treatment(TreatmentKind.AMPUTATION, false).actor()).getAsString();
            if (locale.equals("ru_ru")) {
                assertTrue(amputation.contains("пациент"));
                assertFalse(amputation.contains("пока я"));
                assertTrue(language.get("abjection.thought.amputated").getAsString().contains("пока я"));
            }
            for (var result : DefibShockPolicy.Result.values()) {
                String key = CareThoughts.defibrillation(result, false);
                if (key != null) assertTranslated(language, key);
                assertNull(CareThoughts.defibrillation(result, true));
            }
            assertTranslated(language, CareThoughts.removed(TreatmentKind.TOURNIQUET, false));
            assertTranslated(language, CareThoughts.removed(TreatmentKind.SPLINT, false));
            assertTranslated(language, "abjection.coop.thought.cpr");
        }
    }

    @Test void progressivePacketsAnnounceOnlyTheFirstAcceptedTreatment() {
        var procedure = new CareThoughts.Procedure();
        assertEmpty(procedure.applied(TreatmentKind.ANTISEPTIC, false, false));
        assertEquals("abjection.coop.thought.antiseptic", procedure.applied(TreatmentKind.ANTISEPTIC, false, true).actor());
        for (int i = 0; i < 50; i++) assertEmpty(procedure.applied(TreatmentKind.ANTISEPTIC, false, true));
        assertNotNull(new CareThoughts.Procedure().applied(TreatmentKind.ANTISEPTIC, false, true).actor());
    }

    @Test void failedTreatmentsCannotConsumeTheLaterSuccessfulAnnouncement() {
        var procedure = new CareThoughts.Procedure();
        for (int i = 0; i < 12; i++) assertEmpty(procedure.applied(TreatmentKind.BANDAGE, false, false));
        assertNotNull(procedure.applied(TreatmentKind.BANDAGE, false, true).actor());
        assertEmpty(procedure.applied(TreatmentKind.BANDAGE, false, true));
    }

    @Test void botchedSymptomsBelongToThePatientAndAreNotRepeatedPerDose() {
        String symptom = "My chest hurts and I cannot breathe.";
        var self = CareThoughts.botched(symptom, true);
        assertEquals(symptom, self.actor()); assertNull(self.patient());
        var coop = new CareThoughts.Procedure();
        assertEmpty(coop.botched(null, false));
        assertEmpty(coop.botched(" ", false));
        var first = coop.botched(symptom, false);
        assertEquals("abjection.coop.thought.botched_injection", first.actor());
        assertEquals(symptom, first.patient());
        for (int i = 0; i < 10; i++) assertEmpty(coop.botched(symptom, false));
    }

    @Test void noFalseDeviceOrShockSuccessThoughts() {
        assertNull(CareThoughts.removed(TreatmentKind.TOURNIQUET, true));
        assertNull(CareThoughts.removed(TreatmentKind.BANDAGE, false));
        assertNull(CareThoughts.defibrillation(DefibShockPolicy.Result.REJECTED, false));
        assertEquals("abjection.coop.thought.defib_restored", CareThoughts.defibrillation(DefibShockPolicy.Result.CONVERTED, false));
        assertEquals("abjection.coop.thought.defib_harm", CareThoughts.defibrillation(DefibShockPolicy.Result.ARREST, false));
    }

    private static void assertEmpty(CareThoughts.Reactions reactions) {
        assertNull(reactions.actor()); assertNull(reactions.patient());
    }

    private JsonObject language(String locale) throws IOException {
        try (var stream = getClass().getClassLoader().getResourceAsStream("assets/abjection/lang/" + locale + ".json")) {
            assertNotNull(stream);
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void assertTranslated(JsonObject language, String key) {
        assertTrue(language.has(key), key);
        assertFalse(language.get(key).getAsString().isBlank(), key);
    }
}
