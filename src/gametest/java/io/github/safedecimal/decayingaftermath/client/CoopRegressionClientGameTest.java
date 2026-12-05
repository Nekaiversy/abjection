package io.github.safedecimal.decayingaftermath.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;

/** Focused co-op run also exercises the existing devices and real self-inventory controls. */
public final class CoopRegressionClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        MedicalTodoClientGameTest.defibrillators(context);
        new InventoryTodoClientGameTest().runTest(context);
    }
}
