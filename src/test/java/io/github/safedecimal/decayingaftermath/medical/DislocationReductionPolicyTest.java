package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DislocationReductionPolicyTest {
    @Test void rejectsFinishesThatSkipOrOutliveTheProcedure() {
        long start=12_000;
        assertTrue(DislocationReductionPolicy.withinProcedureWindow(start,start));
        assertFalse(DislocationReductionPolicy.canFinish(start,start));
        assertFalse(DislocationReductionPolicy.canFinish(start,start+DislocationReductionPolicy.MINIMUM_TICKS-1));
        assertTrue(DislocationReductionPolicy.canFinish(start,start+DislocationReductionPolicy.MINIMUM_TICKS));
        assertTrue(DislocationReductionPolicy.canFinish(start,start+DislocationReductionPolicy.MAXIMUM_TICKS));
        assertFalse(DislocationReductionPolicy.withinProcedureWindow(start,start+DislocationReductionPolicy.MAXIMUM_TICKS+1));
        assertFalse(DislocationReductionPolicy.canFinish(start,start-1));
    }
}
