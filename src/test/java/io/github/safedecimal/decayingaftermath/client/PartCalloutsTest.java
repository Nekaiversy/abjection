package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PartCalloutsTest {
    private static List<PartCallouts.Label> labels(BodySnapshot body) {
        return PartCallouts.layout(body,OrganCallouts.layout(body));
    }

    private static BodySnapshot wound(BodySnapshot base, BodyPart part, BodySnapshot.PartSnapshot wound) {
        var change=base.parts();
        change[part.ordinal()]=wound;
        return base.withParts(change);
    }

    private static void only(BodySnapshot body, BodyPart part, String reason, boolean severe) {
        var labels=labels(body);
        assertEquals(1,labels.size());
        var label=labels.getFirst();
        assertEquals(part,label.part());
        assertEquals(reason,label.issues().getFirst().reason());
        assertEquals(severe,label.critical());
        assertEquals(severe,CriticalInjury.part(body,part));
        assertEquals(label.issues().size()+1, PartCallouts.tooltip(body,label.x()+.5,label.y()+.5).size());
        assertTrue(PartCallouts.tooltip(body,label.x()+label.width(),label.y()).isEmpty());
    }

    @Test void everyFlashingPartGetsItsOwnExplanationEvenWithHealthyOrgans() {
        var model=new BodyModel();
        var base=model.snapshot();
        for (var part:BodyPart.values()) {
            model.reset();
            assertTrue(labels(model.snapshot()).isEmpty());
            model.adminSetPart(part,"integrity",.3f);
            only(model.snapshot(),part,"tissue",true);
            model.adminSetPart(part,"integrity",.89f);
            only(model.snapshot(),part,"tissue",false);
            model.reset();
            model.survival().organs().setMuscle(part,.3f,0);
            only(model.snapshot(),part,"muscle",true);
            model.survival().organs().setMuscle(part,.75f,0);
            only(model.snapshot(),part,"muscle",false);
            model.reset();
            model.adminSetPart(part,"burn",.7f);
            only(model.snapshot(),part,"burn",true);
            model.adminSetPart(part,"burn",.06f);
            only(model.snapshot(),part,"burn",false);
            model.reset();
            model.adminSetPart(part,"infection",.76f);
            only(model.snapshot(),part,"infection",true);
            model.adminSetPart(part,"infection",.75f);
            only(model.snapshot(),part,"infection",false);
            model.reset();
            model.adminSetPart(part,"pain",.3f);
            only(model.snapshot(),part,"pain",false);
            for (float level:new float[]{.01f,.08f,.20f,.21f}) {
                only(wound(base,part,base.part(part).withExternalBleeding(BleedProfile.legacy(level))),
                        part,"bleed",level>.20f);
                var hidden=new BodySnapshot.PartSnapshot(1,0,0,false,false,false,false,0,false,false,
                        0,0,level,false,false,1);
                only(wound(base,part,hidden),part,"internal",level>.08f);
            }
        }
        assertTrue(labels(base).isEmpty());
    }

    @Test void criticalCauseTakesPrecedenceAndEveryOtherIssueIsListedOnHover() {
        var model=new BodyModel();
        var part=BodyPart.RIGHT_ARM;
        model.survival().organs().setMuscle(part,.26f,.8f);
        var injury=new BodySnapshot.PartSnapshot(.8f,BleedProfile.legacy(.12f),.4f,true,true,true,false,
                .4f,false,false,.8f,.2f,.002f,true,true,.2f,true,0,.001f,false,.25f);
        var body=wound(model.snapshot(),part,injury);
        var label=labels(body).getFirst();
        assertTrue(label.critical());
        assertEquals("muscle",label.issues().getFirst().reason());
        assertEquals(74,label.issues().getFirst().percent());
        var reasons=label.issues().stream().map(PartCallouts.Issue::reason).toList();
        assertTrue(reasons.containsAll(List.of("tissue","bleed","internal","pain","fracture","infection","burn",
                "wound","foreign","cold","soaked","muscle")));
        var tooltip=PartCallouts.tooltip(body,label.x()+1,label.y()+1);
        assertEquals(reasons.size()+1,tooltip.size());
        for (int i=0;i<label.issues().size();i++)
            assertEquals(label.issues().get(i).description().getContents(),tooltip.get(i+1).getContents());
        assertTrue(PartCallouts.tooltip(new BodyModel().snapshot(),label.x()+1,label.y()+1).isEmpty());
    }

    @Test void noPhantomWoundsFromTreatmentAndNoMuscleOnAmputatedParts() {
        var model=new BodyModel();
        for (var part:BodyPart.values()) {
            if (!part.isLimb()) continue;
            model.reset();
            model.treat(part,TreatmentKind.ANTISEPTIC,1);
            // The spray causes brief local pain. Only its protective status remains after relief.
            only(model.snapshot(),part,"pain",false);
            model.adminSetPart(part,"pain",0);
            assertTrue(model.snapshot().part(part).disinfected());
            assertTrue(labels(model.snapshot()).isEmpty());
            model.adminSetFracture(part,true);
            only(model.snapshot(),part,"fracture",false);
            model.adminSetFracture(part,false);
            model.adminSetDislocation(part,true);
            only(model.snapshot(),part,"dislocation",false);
            assertTrue(model.reduceDislocation(part));
            assertTrue(labels(model.snapshot()).isEmpty());
            assertTrue(model.amputate(part));
            only(model.snapshot(),part,"bleed",true);
            assertTrue(model.treat(part,TreatmentKind.TOURNIQUET,1));
            only(model.snapshot(),part,"amputation",false);
            assertTrue(PartCallouts.issues(model.snapshot(),part).stream()
                    .noneMatch(issue -> issue.reason().equals("muscle") || issue.reason().equals("tissue")));
        }
    }

    @Test void lungAndRhythmWarningsSurviveAlongsideIndividualOrganDamage() {
        var model=new BodyModel();
        model.survival().organs().setHealth(OrganType.RIGHT_LUNG,.2f);
        var body=new BodySnapshot(1,1,1,0,0,168,BodySnapshot.Mode.CONSCIOUS,1,1,1,
                model.snapshot().parts(),model.survival().snapshot(0,.3f)).withCardiacTicks(CardiacRhythm.WARNING);
        only(body,BodyPart.TORSO,"lung",true);
        assertEquals(18,labels(body).getFirst().issues().getFirst().percent());
        var organs=OrganCallouts.layout(body);
        assertEquals(2,organs.size());
        assertTrue(organs.stream().anyMatch(label -> label.report().reason().equals("rhythm")));
        assertTrue(organs.stream().anyMatch(label -> label.pin().organ()==MedicalOrgan.RIGHT_LUNG));
        assertTrue(OrganCallouts.layout(body.withCardiacTicks(-50)).stream()
                .anyMatch(label -> label.report().reason().equals("arrest")));
    }

    @Test void nonCriticalOrganInjuriesAreVisibleAndClearIndependently() {
        var model=new BodyModel();
        for (var type : OrganType.values()) model.survival().organs().setHealth(type,.90f);
        var body=model.snapshot().withBrainHealth(.96f);
        var labels=OrganCallouts.layout(body);
        assertEquals(MedicalOrgan.values().length,labels.size());
        for(var label:labels) {
            assertFalse(CriticalInjury.organ(body,label.pin().organ()));
            assertEquals("damage",label.report().reason());
            assertEquals(label.pin().organ()==MedicalOrgan.BRAIN ? 4 : 10,label.report().percent());
            var details=PartCallouts.tooltip(body,label.x()+.5,label.y()+.5);
            assertEquals(switch (label.pin().organ()) {
                case LIVER,LEFT_KIDNEY,RIGHT_KIDNEY -> 4;
                default -> 3;
            },details.size());
            assertEquals(label.report().detail(),details.get(1).getString());
        }
        model.reset();
        model.survival().organs().setHealth(OrganType.LIVER,.9999f);
        assertEquals("<1",OrganCallouts.layout(model.snapshot()).getFirst().report().displayValue());
        model.reset();
        assertTrue(OrganCallouts.layout(model.snapshot()).isEmpty());
    }

    @Test void extremeMuscleOrTissueOutranksSevereInfectionAndIndependentPartsKeepTheirOwnSeverity() {
        for (var part:BodyPart.values()) {
            var model=new BodyModel();
            model.adminSetPart(part,"infection",.85f);
            model.adminSetPart(part,"burn",.8f);
            model.survival().organs().setMuscle(part,.1001f,0);
            assertFalse(labels(model.snapshot()).getFirst().extreme());
            model.survival().organs().setMuscle(part,.10f,0);
            var label=labels(model.snapshot()).getFirst();
            assertTrue(label.extreme());
            assertEquals("muscle",label.issues().getFirst().reason());
            assertEquals(3,label.issues().size());
            model.survival().organs().setMuscle(part,.20f,0);
            model.adminSetPart(part,"integrity",.10f);
            label=labels(model.snapshot()).getFirst();
            assertTrue(label.extreme());
            assertEquals("tissue",label.issues().getFirst().reason());
            model.adminSetPart(part,"integrity",.11f);
            assertFalse(labels(model.snapshot()).getFirst().extreme());
        }
        var model=new BodyModel();
        model.adminSetPart(BodyPart.LEFT_ARM,"infection",.97f);
        model.adminSetPart(BodyPart.RIGHT_ARM,"infection",.90f);
        for(var label:labels(model.snapshot()))assertEquals(label.part()==BodyPart.LEFT_ARM,label.extreme());
    }

    @Test void criticalOrganWarnsAtThirtyPercentAndOnlyFlashesItsLabelAtTenPercentOrFunctionalFailure() {
        for (var type:OrganType.values()) {
            var body=new BodyModel();
            var organ=MedicalOrgan.valueOf(type.name());
            body.survival().organs().setHealth(type,.30f);
            assertTrue(CriticalInjury.organ(body.snapshot(),organ));
            assertFalse(CriticalInjury.extremeOrgan(body.snapshot(),organ));
            body.survival().organs().setHealth(type,.10f);
            assertTrue(CriticalInjury.extremeOrgan(body.snapshot(),organ));
            assertEquals(1,OrganCallouts.layout(body.snapshot()).size());
            assertEquals(organ,OrganCallouts.layout(body.snapshot()).getFirst().pin().organ());
        }
        var body=new BodyModel().snapshot();
        assertTrue(CriticalInjury.extremeOrgan(body.withCardiacTicks(-1),MedicalOrgan.HEART));
        assertFalse(CriticalInjury.extremeOrgan(body.withCardiacTicks(CardiacRhythm.WARNING),MedicalOrgan.HEART));
        assertTrue(CriticalInjury.extremeOrgan(body.withBrainHealth(.1f),MedicalOrgan.BRAIN));
        assertFalse(CriticalInjury.extremeOrgan(body.withBrainHealth(.11f),MedicalOrgan.BRAIN));
    }

    @Test void punctureIsVisibleWithUndamagedTissueAndGoesAwayAfterDrainage() {
        var body=new BodyModel();
        body.damage(BodyPart.TORSO,4,DamageKind.PUNCTURE,TorsoRegion.RIGHT_CHEST);
        var first=body.snapshot();
        assertTrue(CriticalInjury.part(first,BodyPart.TORSO));
        assertEquals(1,MedicalOrgan.RIGHT_LUNG.condition(first));
        assertFalse(CriticalInjury.extremeOrgan(first,MedicalOrgan.RIGHT_LUNG));
        assertFalse(CriticalInjury.organ(first,MedicalOrgan.LEFT_LUNG));
        var label=OrganCallouts.layout(first).getFirst();
        assertEquals(MedicalOrgan.RIGHT_LUNG,label.pin().organ());
        assertEquals("puncture",label.report().reason());
        assertEquals(30,label.report().percent());
        assertTrue(PartCallouts.tooltip(first,label.x()+1,label.y()+1).size()>3);
        for (int i=0;i<220;i++)body.tick(false,false);
        assertTrue(CriticalInjury.extremeOrgan(body.snapshot(),MedicalOrgan.RIGHT_LUNG));
        assertEquals(0,OrganCallouts.layout(body.snapshot()).getFirst().report().percent());
        body.treat(BodyPart.TORSO,TreatmentKind.CHEST_DRAIN,1);
        for (int i=0;i<350;i++)body.tick(false,false);
        assertTrue(OrganCallouts.layout(body.snapshot()).isEmpty());
        assertFalse(CriticalInjury.part(body.snapshot(),BodyPart.TORSO));
    }

    @Test void filtrationAndOxygenLabelsTrackTheMeasuredDeficitAndResolveOnRecovery() {
        var model=new BodyModel();
        model.survival().organs().setHealth(OrganType.LEFT_KIDNEY,0);
        assertTrue(labels(model.snapshot()).isEmpty());
        model.survival().organs().setHealth(OrganType.RIGHT_KIDNEY,0);
        var issue=labels(model.snapshot()).getFirst().issues().getFirst();
        assertEquals("blood_clearance",issue.reason());
        assertEquals(70,issue.percent());
        model.survival().organs().setHealth(OrganType.LIVER,0);
        for(int i=0;i<4200;i++)model.tick(false,false);
        assertTrue(labels(model.snapshot()).getFirst().extreme());
        assertEquals(0,labels(model.snapshot()).getFirst().issues().getFirst().percent());
        assertTrue(OrganCallouts.layout(model.snapshot()).stream().anyMatch(label -> label.report().reason().equals("gut")));
        model.reset();
        model.adminSetVitals(1,.39f,1,1);
        only(model.snapshot(),BodyPart.TORSO,"saturation",true);
        model.adminSetVitals(1,1,1,1);
        assertTrue(labels(model.snapshot()).isEmpty());
    }

    @Test void newReasonsHaveMatchingEnglishAndRussianFormatArguments() throws Exception {
        for(var lang:List.of("en_us","ru_ru")) {
            try(var in=getClass().getResourceAsStream("/assets/abjection/lang/"+lang+".json")) {
                assertNotNull(in);
                var json=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
                for(var entry:java.util.Map.of("callout.puncture",1,"callout.puncture_short",0,"callout.gut",1,
                        "callout.saturation",1,"callout.blood_clearance",1,"critical.puncture",2,
                        "organ.puncture",1,"organ.drain",0,"organ.clearance",2,"organ.infection_risk",0).entrySet()) {
                    var key="abjection."+entry.getKey();
                    assertTrue(json.has(key),key);
                    String text=json.get(key).getAsString();
                    assertEquals(lang.equals("ru_ru"),text.matches(".*[А-Яа-яЁё].*"),key);
                    assertEquals(entry.getValue(),text.split("%s",-1).length-1,key);
                }
                for (var reason:List.of("tissue","muscle","burn","infection","pain","lung","rhythm",
                        "bleed","internal","foreign","fracture","dislocation","wound","cold","amputation","soaked","unstable")) {
                    var key="abjection.callout."+reason;
                    assertTrue(json.has(key),key);
                    String text=json.get(key).getAsString();
                    assertFalse(text.isBlank());
                    assertEquals(lang.equals("ru_ru"),text.matches(".*[А-Яа-яЁё].*"),key);
                    assertEquals(List.of("tissue","muscle","burn","infection","pain","lung","rhythm").contains(reason),
                            text.contains("%s"),key);
                }
            }
        }
    }
}
