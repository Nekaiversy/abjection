package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoopActivityHudPolicyTest {
    @Test void feedCanRenderOverOrdinaryMenusButHonorsHudAndAftermathVisibility() {
        var body=new BodyModel().snapshot();
        assertTrue(CoopActivityHudPolicy.visible(2,body,false,false));
        assertTrue(CoopActivityHudPolicy.visible(2,null,false,false));
        assertFalse(CoopActivityHudPolicy.visible(0,body,false,false));
        assertFalse(CoopActivityHudPolicy.visible(2,body,true,false));
        assertFalse(CoopActivityHudPolicy.visible(2,body,false,true));
    }

    @Test void sleepCircleAndBlackoutStatesSuppressTheActivityFeed() {
        var awake=new BodyModel().snapshot();
        var sleeping=new BodySnapshot(awake.condition(),awake.blood(),awake.oxygen(),awake.pain(),awake.drug(),
                awake.bpm(),BodySnapshot.Mode.CONSCIOUS,1,awake.energy(),awake.consciousness(),awake.parts(),
                awake.survival(),awake.bloodGroup(),0,awake.brainHealth(),true,.4f);
        var unconscious=new BodySnapshot(awake.condition(),awake.blood(),awake.oxygen(),awake.pain(),awake.drug(),
                awake.bpm(),BodySnapshot.Mode.UNCONSCIOUS,0,awake.energy(),.2f,awake.parts(),awake.survival());
        var dying=new BodySnapshot(awake.condition(),awake.blood(),awake.oxygen(),awake.pain(),awake.drug(),
                awake.bpm(),BodySnapshot.Mode.DYING,.5f,awake.energy(),.2f,awake.parts(),awake.survival());
        assertFalse(CoopActivityHudPolicy.visible(1,sleeping,false,false));
        assertFalse(CoopActivityHudPolicy.visible(1,unconscious,false,false));
        assertFalse(CoopActivityHudPolicy.visible(1,dying,false,false));
        assertFalse(CoopActivityHudPolicy.visible(1,awake.withCardiacTicks(-100),false,false));
    }

    @Test void headerDropsSmoothlyFromAboveAndStopsAtItsRestPosition() {
        assertEquals(0,CoopActivityHudPolicy.dropProgress(0));
        assertTrue(CoopActivityHudPolicy.dropProgress(.21)>0.49);
        assertTrue(CoopActivityHudPolicy.dropProgress(.21)<0.51);
        assertEquals(1,CoopActivityHudPolicy.dropProgress(1));
    }
}
