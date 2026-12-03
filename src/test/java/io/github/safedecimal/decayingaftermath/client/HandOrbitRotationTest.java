package io.github.safedecimal.decayingaftermath.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HandOrbitRotationTest {
    @Test void circularMouseMotionTurnsTheWristByTheOrbitAngle() {
        var rotation = new HandOrbitRotation();
        double radius = 80;
        int steps = 256;
        double previousX = radius;
        double previousY = 0;

        // Seed the previous tangent, then feed every segment of a closed orbit.
        rotation.advance(0, 1, true);

        for (int step = 1; step <= steps; step++) {
            double angle = Math.PI * 2 * step / steps;
            double x = radius * Math.cos(angle);
            double y = radius * Math.sin(angle);
            rotation.advance(x - previousX, y - previousY, true);
            previousX = x;
            previousY = y;
        }

        assertEquals(0, rotation.angle(), 0.02, "a dense full mouse orbit must return close to its starting angle");
    }

    @Test void straightMouseMotionDoesNotRotateAndDisablingRotationRearmsTracking() {
        var rotation = new HandOrbitRotation();
        rotation.advance(0, 4, true);
        rotation.advance(0, 4, true);
        assertEquals(0, rotation.angle(), 1e-6);

        rotation.advance(0, 0, false);
        rotation.advance(-4, 0, true);
        assertEquals(0, rotation.angle(), 1e-6, "first movement after releasing Shift only establishes a new direction");
        rotation.advance(0, 4, true);
        assertEquals(Math.PI / 2, Math.abs(rotation.angle()), 1e-6);
    }
}
