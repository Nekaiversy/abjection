package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.CardiacRhythm;
import io.github.safedecimal.decayingaftermath.medical.SurvivalSnapshot;
import io.github.safedecimal.decayingaftermath.medical.OrganSnapshot;
import io.github.safedecimal.decayingaftermath.medical.OrganType;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MedicalOrganTest {
    @Test void brainDamageAndConsciousnessRemainSeparateFromHeadAndTorsoDamage() {
        var model = new BodyModel();
        model.adminSetPart(BodyPart.HEAD, "integrity", .73f);
        model.adminSetPart(BodyPart.TORSO, "integrity", .26f);
        var base = model.snapshot();
        var body = new BodySnapshot(base.condition(), base.blood(), .9f, 0, 0, 72,
                BodySnapshot.Mode.CONSCIOUS, 1, .8f, .44f, base.parts()).withBrainHealth(.31f);
        assertTrue(MedicalOrgan.BRAIN.tooltip(body).contains(
                Component.translatable("abjection.organ.measure.brain", 31, 44)));
        assertEquals(Component.translatable("abjection.organ.parent_condition", 73),
                MedicalOrgan.BRAIN.tooltip(body).getLast());
        assertEquals(Component.translatable("abjection.organ.parent_condition", 26),
                MedicalOrgan.HEART.tooltip(body).getLast());
        assertEquals(BodyPart.HEAD, MedicalOrgan.BRAIN.part());
        for (var organ : MedicalOrgan.values()) if (organ != MedicalOrgan.BRAIN)
            assertEquals(BodyPart.TORSO, organ.part());
    }

    @Test void heartTooltipDistinguishesUnstableRhythmAndAbsentPulse() {
        var body = new BodyModel().snapshot();
        assertTrue(MedicalOrgan.HEART.tooltip(body.withCardiacTicks(CardiacRhythm.WARNING)).contains(
                Component.translatable("abjection.organ.measure.heart", Math.round(body.bpm()),
                        Component.translatable("abjection.organ.rhythm.unstable"))));
        assertTrue(MedicalOrgan.HEART.tooltip(body.withCardiacTicks(-10)).contains(
                Component.translatable("abjection.organ.measure.heart", 0,
                        Component.translatable("abjection.organ.rhythm.arrest"))));
        var dead = new BodySnapshot(0, 0, 0, 0, 0, 72, BodySnapshot.Mode.DEAD, 0, body.parts());
        assertTrue(MedicalOrgan.HEART.tooltip(dead).contains(
                Component.translatable("abjection.organ.measure.heart", 0,
                        Component.translatable("abjection.organ.rhythm.arrest"))));
    }

    @Test void individualDamageAndDigestionAreShownInsteadOfParentPartHealth() {
        var organs=OrganSnapshot.healthy().withHealth(OrganType.LEFT_LUNG,.22f).withHealth(OrganType.RIGHT_LUNG,.88f)
                .withHealth(OrganType.LEFT_KIDNEY,.64f).withHealth(OrganType.RIGHT_KIDNEY,.74f)
                .withDigestion(.2f,.3f,.4f,.5f,.35f,.7f);
        var s = new SurvivalSnapshot(.37f,.64f,37,0,.77f,1,1,0,0,0,0,0,.42f,0,.23f).withOrgans(organs);
        var body = new BodySnapshot(1,1,.61f,0,0,72,BodySnapshot.Mode.CONSCIOUS,
                1,.55f,1,new BodyModel().snapshot().parts(),s);
        assertTrue(MedicalOrgan.LEFT_LUNG.tooltip(body).contains(Component.translatable("abjection.organ.condition",22)));
        assertTrue(MedicalOrgan.RIGHT_LUNG.tooltip(body).contains(Component.translatable("abjection.organ.condition",88)));
        assertTrue(MedicalOrgan.LEFT_LUNG.tooltip(body).contains(Component.translatable("abjection.organ.measure.lungs",23,61,
                io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology.respiratoryRate(body))));
        assertTrue(MedicalOrgan.LEFT_KIDNEY.tooltip(body).contains(Component.translatable("abjection.organ.condition",64)));
        assertTrue(MedicalOrgan.RIGHT_KIDNEY.tooltip(body).contains(Component.translatable("abjection.organ.condition",74)));
        assertTrue(MedicalOrgan.LEFT_KIDNEY.tooltip(body).contains(
                Component.translatable("abjection.organ.measure.kidneys",37,77)));
        assertTrue(MedicalOrgan.INTESTINES.tooltip(body).contains(
                Component.translatable("abjection.organ.measure.intestines",23,40,50)));
        assertTrue(MedicalOrgan.STOMACH.tooltip(body).contains(Component.translatable("abjection.organ.measure.stomach",50,77)));
        assertTrue(MedicalOrgan.PANCREAS.tooltip(body).contains(Component.translatable("abjection.organ.measure.pancreas",35,70)));
    }

    @Test void everyOrganAndMeasurementIsLocalizedInRussianAndEnglish() throws Exception {
        for (String locale : new String[]{"ru_ru", "en_us"}) {
            try (var stream = getClass().getResourceAsStream("/assets/abjection/lang/" + locale + ".json")) {
                assertNotNull(stream);
                var json = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var organ : MedicalOrgan.values()) {
                    assertTrue(json.has(organ.titleKey()), organ.titleKey());
                    assertTrue(json.has(organ.descriptionKey()), organ.descriptionKey());
                    assertFalse(json.get(organ.titleKey()).getAsString().isBlank());
                    assertFalse(json.get(organ.descriptionKey()).getAsString().isBlank());
                }
                for (String key : new String[]{"part", "parent_condition", "condition", "measure.brain", "measure.heart",
                        "measure.lungs", "measure.liver", "measure.stomach", "measure.pancreas",
                        "measure.kidneys", "measure.intestines", "rhythm.arrest", "rhythm.unstable", "rhythm.stable"})
                    assertTrue(json.has("abjection.organ." + key), locale + ": " + key);
            }
        }
    }
}
