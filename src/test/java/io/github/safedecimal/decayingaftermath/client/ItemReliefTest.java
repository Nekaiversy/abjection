package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ItemReliefTest {
    @Test void reliefHasSolidSidesAndInteriorThickness() {
        boolean[][] mask = new boolean[16][16];
        for (var row : mask) java.util.Arrays.fill(row, true);
        var depth = ItemRelief.depth(mask);
        assertEquals(0, depth[0][0]);
        assertEquals(1, depth[1][1]);
        assertEquals(8, depth[8][8]);
        assertEquals(8, depth[9][9]);
        assertEquals(1, depth[16][16]);
        assertTrue(ItemRelief.halfDepth(depth[1][1], 1) > .5f);
        assertTrue(ItemRelief.halfDepth(depth[8][8], 1) > ItemRelief.halfDepth(depth[1][1], 1));
        assertTrue(ItemRelief.halfDepth(depth[8][8], 1) <= 4.5f);
    }

    @Test void cutoutsRemainOpenOnBothSidesAndAllEdges() {
        boolean[][] mask = new boolean[9][9];
        for (var row : mask) java.util.Arrays.fill(row, true);
        mask[4][4] = false;
        var depth = ItemRelief.depth(mask);
        assertEquals(0, ItemRelief.halfDepth(depth[5][5], 1));
        for (int side : new int[]{-1, 1}) {
            assertEquals(1, depth[5 + side][5]);
            assertEquals(1, depth[5][5 + side]);
            assertEquals(2, depth[5][5 + side * 2]);
        }
    }
}
