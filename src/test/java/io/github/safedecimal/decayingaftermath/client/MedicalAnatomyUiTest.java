package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MedicalAnatomyUiTest {
    @Test void onlyLocalTissueDamageTriggersWarningsAndFatigueDoesNot() {
        var model = new BodyModel();
        for (var part : BodyPart.values()) model.survival().organs().setMuscle(part, 1, 1);
        for (var part : BodyPart.values()) assertFalse(CriticalInjury.part(model.snapshot(),part));
        model.survival().organs().setMuscle(BodyPart.RIGHT_ARM,.3f,0);
        model.survival().organs().setMuscle(BodyPart.LEFT_ARM,.31f,0);
        model.adminSetPart(BodyPart.LEFT_LEG,"integrity",.29f);
        var snapshot = model.snapshot();
        assertTrue(CriticalInjury.part(snapshot,BodyPart.RIGHT_ARM));
        assertFalse(CriticalInjury.part(snapshot,BodyPart.LEFT_ARM));
        assertTrue(CriticalInjury.part(snapshot,BodyPart.LEFT_LEG));
        assertFalse(CriticalInjury.part(snapshot,BodyPart.RIGHT_LEG));
        assertTrue(CriticalInjury.part(snapshot.withBrainHealth(.18f),BodyPart.HEAD));
        assertFalse(CriticalInjury.part(snapshot.withBrainHealth(.18f),BodyPart.TORSO));
        model.reset();
        for (var part : BodyPart.values()) assertFalse(CriticalInjury.part(model.snapshot(),part));
    }

    @Test void hoveringAnywhereOnTorsoIdentifiesEachCriticalStructureWithItsRealPercentage() {
        var model = new BodyModel();
        model.survival().organs().setHealth(OrganType.LEFT_LUNG,.25f);
        model.survival().organs().setHealth(OrganType.HEART,.18f);
        model.survival().organs().setMuscle(BodyPart.TORSO,.11f,1);
        var body = model.snapshot();
        for (var hovered : new MedicalOrgan[]{null, MedicalOrgan.LIVER, MedicalOrgan.HEART}) {
            var lines = MedicalInventoryScreen.inspectionTooltip(body, BodyPart.TORSO, hovered);
            int color = lines.getFirst().getStyle().getColor().getValue();
            assertTrue(color == (CriticalInjury.RED & 0xFFFFFF) || color == 0xFFFFFF);
            assertEquals(Component.translatable("abjection.critical.organ",
                    Component.translatable(MedicalOrgan.HEART.titleKey()),18).withColor(color),lines.get(0));
            assertEquals(Component.translatable("abjection.critical.organ",
                    Component.translatable(MedicalOrgan.LEFT_LUNG.titleKey()),25).withColor(color),lines.get(1));
            assertEquals(Component.translatable("abjection.critical.muscle",11).withColor(color),lines.get(2));
        }
        for (var part : BodyPart.values()) assertEquals(part==BodyPart.TORSO,CriticalInjury.part(body,part));
    }

    @Test void seriousWoundsRemainVisibleEvenIfTheirMuscleIsHealthy() {
        var model = new BodyModel();
        model.adminSetPart(BodyPart.LEFT_ARM,"infection",.82f);
        model.adminSetPart(BodyPart.RIGHT_LEG,"burn",.9f);
        var snap = model.snapshot();
        assertTrue(CriticalInjury.part(snap,BodyPart.LEFT_ARM));
        assertFalse(CriticalInjury.muscle(snap,BodyPart.LEFT_ARM));
        assertTrue(CriticalInjury.part(snap,BodyPart.RIGHT_LEG));
        assertFalse(CriticalInjury.muscle(snap,BodyPart.RIGHT_LEG));
        assertTrue(CriticalInjury.part(snap.withCardiacTicks(-20),BodyPart.TORSO));
    }

    @Test void anAmputationWarnsAboutActiveBleedingWithoutInventingAZeroHealthMuscle() {
        var model = new BodyModel();
        var arm = BodyPart.LEFT_ARM;
        assertTrue(model.amputate(arm));
        assertTrue(CriticalInjury.part(model.snapshot(),arm));
        assertFalse(CriticalInjury.muscle(model.snapshot(),arm));
        assertTrue(model.treat(arm,TreatmentKind.TOURNIQUET,1));
        assertFalse(CriticalInjury.part(model.snapshot(),arm));
    }

    @Test void muscleTooltipUsesLocalDamageAndFatigueInsteadOfWholeBodyEnergy() {
        var organs=OrganSnapshot.healthy().withMuscle(BodyPart.LEFT_ARM,.42f,.6f);
        var base=new BodyModel().snapshot();
        var body=new BodySnapshot(1,1,1,0,0,72,BodySnapshot.Mode.CONSCIOUS,1,1,1,
                base.parts(),base.survival().withOrgans(organs));
        var left=MedicalInventoryScreen.muscleTooltip(BodyPart.LEFT_ARM,body);
        assertTrue(left.contains(Component.translatable("abjection.muscle.condition",42)));
        assertTrue(left.contains(Component.translatable("abjection.muscle.fatigue",60)));
        assertTrue(left.contains(Component.translatable("abjection.muscle.function",26)));
        var right=MedicalInventoryScreen.muscleTooltip(BodyPart.RIGHT_ARM,body);
        assertTrue(right.contains(Component.translatable("abjection.muscle.condition",100)));
        assertTrue(right.contains(Component.translatable("abjection.muscle.fatigue",0)));
    }

    @Test void loadReadoutDistinguishesComfortableCapacityFromMaximumLoad() {
        var body=new BodyModel().snapshot();
        var lines=MedicalInventoryScreen.loadTooltip(body);
        assertTrue(lines.contains(Component.translatable("abjection.load.comfortable","120.0")));
        assertTrue(lines.contains(Component.translatable("abjection.load.maximum","240.0")));
        assertTrue(lines.contains(Component.translatable("abjection.inventory.strength",100)));
    }

    @Test void muscleAndWeightTooltipsAreLocalizedInBothLanguages() throws Exception {
        for(String locale:new String[]{"en_us","ru_ru"})try(var stream=getClass().getResourceAsStream("/assets/abjection/lang/"+locale+".json")) {
            assertNotNull(stream);
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            for(String key:new String[]{"muscle.title","muscle.condition","muscle.fatigue","muscle.function",
                    "muscle.function.arm","muscle.function.leg","muscle.function.head","muscle.function.torso",
                    "muscle.absent","muscle.recovery","inventory.load","inventory.strength","load.title",
                    "critical.organ","critical.muscle","critical.tissue","critical.bleeding","critical.internal",
                    "critical.infection","critical.burn","critical.arrest","critical.breathing",
                    "crisis.head","crisis.torso","crisis.oxygen","crisis.blood",
                    "load.current","load.comfortable","load.maximum","load.effect","tooltip.mass"}) {
                assertTrue(json.has("abjection."+key),locale+": "+key);
                assertFalse(json.get("abjection."+key).getAsString().isBlank());
            }
        }
    }
}
