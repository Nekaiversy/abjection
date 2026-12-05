package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExertionBalanceTest {
    private static BodyEnvironment environment(boolean sprint,boolean moving,boolean jump) {
        return new BodyEnvironment(20,.25f,false,true,false,sprint,moving,0,120,
                false,false,15,true,false,false,false,0,0,0,false,false,false,jump);
    }

    @Test void groundSprintingAlwaysCostsReservesAndJumpingAddsAModerateCostOncePerJump() {
        var ground=new BodyModel();var jumper=new BodyModel();var walking=new BodyModel();
        for(int tick=0;tick<400;tick++) {
            ground.tick(environment(true,true,false));
            jumper.tick(environment(true,true,tick%10==0));
            walking.tick(environment(false,true,false));
        }
        assertEquals(.87f,ground.snapshot().energy(),.002f);
        assertEquals(.77f,jumper.snapshot().energy(),.002f);
        assertTrue(jumper.snapshot().energy()>.56f,
                "Repeated sprint jumping should deplete reserves more slowly than the previous balance");
        assertEquals(.98f,walking.snapshot().energy(),.002f);
        assertTrue(walking.snapshot().energy()>ground.snapshot().energy());
        assertTrue(jumper.snapshot().energy()>ground.snapshot().energy()-.30f);
    }

    @Test void staminaRecoversQuicklyAtRestWhileOxygenStillRecoversSlowly() {
        var resting=new BodyModel();var moving=new BodyModel();
        resting.adminSetVitals(Float.NaN,.8f,.3f,Float.NaN);
        moving.adminSetVitals(Float.NaN,.8f,.3f,Float.NaN);
        for(int tick=0;tick<200;tick++) {
            resting.tick(environment(false,false,false));moving.tick(environment(true,true,false));
        }
        assertTrue(resting.snapshot().oxygen()>.85f&&resting.snapshot().oxygen()<.89f);
        assertTrue(resting.snapshot().energy()>.54f&&resting.snapshot().energy()<.56f);
        assertTrue(moving.snapshot().energy()<.3f);
    }

    @Test void healthyExhaustionRecoversInUnderThirtySixSecondsWithoutFalseFainting() {
        var body=new BodyModel();
        body.adminSetVitals(Float.NaN,Float.NaN,0,Float.NaN);
        for(int tick=0;tick<720;tick++) {
            body.tick(BodyEnvironment.temperate(false,false));
            assertEquals(BodySnapshot.Mode.CONSCIOUS,body.mode());
        }
        assertEquals(1f,body.snapshot().energy(),.0001f,
                "An otherwise healthy player should refill stamina after a short rest");
    }

    @Test void fasterRecoveryStillRespectsOxygenNutritionHydrationAndFatigue() {
        var healthy=new BodyModel();var hypoxic=new BodyModel();var depleted=new BodyModel();
        healthy.adminSetVitals(Float.NaN,Float.NaN,.2f,Float.NaN);
        hypoxic.adminSetVitals(Float.NaN,.5f,.2f,Float.NaN);
        depleted.adminSetVitals(Float.NaN,Float.NaN,.2f,Float.NaN);
        depleted.survival().adminSetSurvival(.25f,.25f,Float.NaN,.8f,Float.NaN,Float.NaN);
        for(int tick=0;tick<200;tick++) {
            healthy.tick(environment(false,false,false));
            hypoxic.tick(environment(false,false,false));
            depleted.tick(environment(false,false,false));
        }
        assertTrue(healthy.snapshot().energy()>.49f);
        assertTrue(hypoxic.snapshot().energy()<healthy.snapshot().energy()-.08f);
        assertTrue(depleted.snapshot().energy()>.2f&&depleted.snapshot().energy()<.25f);
    }

    @Test void cardiacArrestNeverRegeneratesStamina() {
        var body=new BodyModel();body.adminSetVitals(Float.NaN,Float.NaN,.2f,Float.NaN);
        body=BodyModel.restore(body.snapshot().withCardiacTicks(-600));
        for(int tick=0;tick<100;tick++)body.tick(environment(false,false,false));
        assertTrue(body.snapshot().cardiacArrest());
        assertTrue(body.snapshot().energy()<=.2f);
    }
}
