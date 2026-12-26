package io.github.safedecimal.decayingaftermath.client;

/** Distance from each opaque texel to the silhouette, including holes in the middle. */
final class ItemRelief {
    private ItemRelief() {}

    static int[][] depth(boolean[][] solid) {
        int h = solid.length, w = solid[0].length;
        // Transparent border makes edge texels behave exactly like interior outlines.
        int[][] d = new int[h + 2][w + 2];
        for (int y = 1; y <= h; y++)
            for (int x = 1; x <= w; x++)
                if (solid[y - 1][x - 1]) d[y][x] = 1 + Math.min(d[y - 1][x], d[y][x - 1]);
        for (int y = h; y >= 1; y--)
            for (int x = w; x >= 1; x--)
                d[y][x] = Math.min(d[y][x], 1 + Math.min(d[y + 1][x], d[y][x + 1]));
        return d;
    }

    static float halfDepth(int depth, float texel) {
        if (depth == 0) return 0;
        // Thin features keep some substance while broad faces round out towards the centre.
        return Math.min(4.5f, .45f + .80f * depth * texel);
    }
}
