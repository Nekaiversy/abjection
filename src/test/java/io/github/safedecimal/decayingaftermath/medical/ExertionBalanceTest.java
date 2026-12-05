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
        assertEquals(.74f,ground.snapshot().energy(),.002f);
        assertEquals(.56f,jumper.snapshot().energy(),.002f);
        assertTrue(jumper.snapshot().energy()>.52f,
                "Repeated sprint jumping should deplete reserves more slowly than the previous balance");
        assertTrue(walking.snapshot().energy()>ground.snapshot().energy());
        assertTrue(jumper.snapshot().energy()>ground.snapshot().energy()-.30f);
    }

    @Test void recoveryTakesTimeAndStopsDuringMovement() {
        var resting=new BodyModel();var moving=new BodyModel();
        resting.adminSetVitals(Float.NaN,.8f,.3f,Float.NaN);
        moving.adminSetVitals(Float.NaN,.8f,.3f,Float.NaN);
        for(int tick=0;tick<200;tick++) {
            resting.tick(environment(false,false,false));moving.tick(environment(true,true,false));
        }
        assertTrue(resting.snapshot().oxygen()>.85f&&resting.snapshot().oxygen()<.89f);
        assertTrue(resting.snapshot().energy()>.3f&&resting.snapshot().energy()<.4f);
        assertTrue(moving.snapshot().energy()<.3f);
    }
}
