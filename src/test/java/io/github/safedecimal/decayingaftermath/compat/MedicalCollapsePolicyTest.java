package io.github.safedecimal.decayingaftermath.compat;
import static org.junit.jupiter.api.Assertions.*;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode;
import io.github.safedecimal.decayingaftermath.medical.DamageKind;
import io.github.safedecimal.decayingaftermath.medical.SurvivalSnapshot;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import org.junit.jupiter.api.Test;
class MedicalCollapsePolicyTest {
    @Test void onlyMedicalUnconsciousnessStartsLiveRagdoll() {
        for (Mode mode:Mode.values()) assertEquals(mode==Mode.UNCONSCIOUS||mode==Mode.LAST_STANDING,MedicalCollapsePolicy.collapsed(mode,true,false,false));
    }
    @Test void sleepingIsNeverACollapseEvenWhenMedicalModeIsUnconscious() {
        for (Mode mode:Mode.values()) assertFalse(MedicalCollapsePolicy.collapsed(mode,true,true,false));
    }
    @Test void deathAndExemptPlayersNeverStartLiveRagdolls() {
        assertFalse(MedicalCollapsePolicy.collapsed(Mode.UNCONSCIOUS,false,false,false));
        assertFalse(MedicalCollapsePolicy.collapsed(Mode.UNCONSCIOUS,true,false,true));
    }

    @Test void incapacitatedLegsCollapseIntoRagdollWhileWalkableSevereInjuryUsesInjuredPosture() {
        var healthy = new BodyModel();
        assertEquals(MedicalCollapsePolicy.Posture.NORMAL,
                MedicalCollapsePolicy.posture(healthy.snapshot(), true, false, false));

        // One fractured leg -> severely injured, can still limp (injured.json animations)
        var oneLeg = new BodyModel();
        oneLeg.damage(BodyPart.LEFT_LEG, 9f, DamageKind.BLUNT);
        assertEquals(MedicalCollapsePolicy.Posture.INJURED,
                MedicalCollapsePolicy.posture(oneLeg.snapshot(), true, false, false));
        assertFalse(MedicalCollapsePolicy.cannotWalk(oneLeg.snapshot()));

        // Both legs fractured without splints -> cannot walk -> COLLAPSED (ragdoll)
        var bothLegs = new BodyModel();
        bothLegs.damage(BodyPart.LEFT_LEG, 9f, DamageKind.BLUNT);
        bothLegs.damage(BodyPart.RIGHT_LEG, 9f, DamageKind.BLUNT);
        assertTrue(MedicalCollapsePolicy.cannotWalk(bothLegs.snapshot()));
        assertEquals(MedicalCollapsePolicy.Posture.COLLAPSED,
                MedicalCollapsePolicy.posture(bothLegs.snapshot(), true, false, false));

        // Splinting one leg allows limping again (INJURED posture instead of ragdoll)
        bothLegs.treat(BodyPart.LEFT_LEG, TreatmentKind.SPLINT, 1f);
        assertFalse(MedicalCollapsePolicy.cannotWalk(bothLegs.snapshot()));
        assertEquals(MedicalCollapsePolicy.Posture.INJURED,
                MedicalCollapsePolicy.posture(bothLegs.snapshot(), true, false, false));

        // A heavy inventory prevents movement without treating its owner as unconscious/injured.
        var base = new BodyModel().snapshot();
        var crushedSurvival = new SurvivalSnapshot(1, 1, 37, 0, 0, 1, 1, 0, 0, 0, 0, 0, 1, 2.6f, 0);
        var crushed = new BodySnapshot(1, 1, 1, 0, 0, 72, Mode.CONSCIOUS, 1, 1, 1, base.parts(), crushedSurvival);
        assertFalse(MedicalCollapsePolicy.cannotWalk(crushed));
        assertEquals(MedicalCollapsePolicy.Posture.NORMAL,
                MedicalCollapsePolicy.posture(crushed, true, false, false));
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(crushed,true,false,false));
    }

    @Test void hostilesIgnoreCollapsedRagdollButNotSleepingOrStanding() throws Exception {
        var healthy = new BodyModel();
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(healthy.snapshot(), true, false, false),
                "Standing player must remain targetable");

        var injured = new BodyModel();
        injured.damage(BodyPart.LEFT_LEG, 9f, DamageKind.BLUNT);
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(injured.snapshot(), true, false, false),
                "Limping standing player must remain targetable");

        // Bed sleep -> excluded (mobs still target)
        var collapsed = new BodyModel();
        collapsed.adminSetMode(Mode.UNCONSCIOUS);
        assertTrue(MedicalCollapsePolicy.ignorableByHostiles(collapsed.snapshot(), true, false, false),
                "Collapsed ragdoll player must be ignored by hostile mobs");
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(collapsed.snapshot(), true, true, false),
                "Sleeping in bed must remain targetable");

        // Voluntary sleep while capable of walking -> SLEEPING posture -> excluded (mobs still target)
        var sleepy = new BodyModel();
        sleepy.adminSetVitals(1f, 1f, 0.5f, 1f);
        assertTrue(sleepy.startVoluntarySleep());
        assertEquals(MedicalCollapsePolicy.Posture.SLEEPING,
                MedicalCollapsePolicy.posture(sleepy.snapshot(), true, false, false));
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(sleepy.snapshot(), true, false, false),
                "Voluntary sleep must remain targetable");

        String mixin = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/mixin/PlayerBodyMixin.java"));
        assertTrue(mixin.contains("canBeSeenAsEnemy"));
        assertTrue(mixin.contains("hiddenFromHostiles"));

        String server = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/server/ServerMedicalSystem.java"));
        assertTrue(server.contains("brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)"));
        assertTrue(server.contains("brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)"));
    }

    @Test void lastStandKeepsPlayerCollapsedDuringIntroAndRestoresLyingRecovery() {
        var player = new BodyModel();
        player.damage(BodyPart.HEAD, 34);
        for (int i = 0; i < BodyModel.LAST_STANDING_TICKS; i++) {
            if (i == 100) player = BodyModel.restoreState(player.saveState());
            var state = player.snapshot();
            assertEquals(Mode.LAST_STANDING, state.mode());
            assertTrue(MedicalCollapsePolicy.ignorableByHostiles(state, true, false, false));
            assertTrue(MedicalCollapsePolicy.collapsed(state, true, false, false));
            player.tick(false, false);
        }
        assertTrue(player.saveState().lastStandingBoostTicks() > 0);
        assertEquals(Mode.UNCONSCIOUS, player.mode());
        assertTrue(player.recoveringAfterLastStand());
        assertTrue(player.tryStandUp());
        assertFalse(MedicalCollapsePolicy.ignorableByHostiles(player.snapshot(), true, false, false));
    }

    @Test void dislocatedLegsImpairWalkingAndBothUnsplintedLegsCollapse() {
        var oneLeg=new BodyModel();oneLeg.damage(BodyPart.LEFT_LEG,6f,DamageKind.BLUNT);
        assertTrue(oneLeg.snapshot().part(BodyPart.LEFT_LEG).dislocated());
        assertFalse(MedicalCollapsePolicy.cannotWalk(oneLeg.snapshot()));
        assertEquals(MedicalCollapsePolicy.Posture.INJURED,
                MedicalCollapsePolicy.posture(oneLeg.snapshot(),true,false,false));

        var bothLegs=new BodyModel();bothLegs.damage(BodyPart.LEFT_LEG,6f,DamageKind.BLUNT);
        bothLegs.damage(BodyPart.RIGHT_LEG,6f,DamageKind.BLUNT);
        assertTrue(MedicalCollapsePolicy.cannotWalk(bothLegs.snapshot()));
        bothLegs.treat(BodyPart.LEFT_LEG,TreatmentKind.SPLINT,1f);
        assertFalse(MedicalCollapsePolicy.cannotWalk(bothLegs.snapshot()));
    }
}
