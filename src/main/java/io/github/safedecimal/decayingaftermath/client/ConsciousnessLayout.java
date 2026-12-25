package io.github.safedecimal.decayingaftermath.client;

/** level1/Consciousness + CanvasScaler: height-matched 1920x1080 canvas, no fixed 78px shrink. */
public record ConsciousnessLayout(int x, int y, int diameter, int ecgX, int ecgY,
        int ecgWidth, int ecgHeight, int textX, int textY) {
    public static final int REFERENCE_HEIGHT = 1080;
    public static final int SOURCE_DIAMETER = 447;
    public static final int ECG_WIDTH = 139;
    public static final int ECG_HEIGHT = 23;

    public static ConsciousnessLayout at(int width, int height) {
        int diameter = Math.max(1, Math.min(Math.max(1, width - 16),
                Math.round(Math.max(1, height) * SOURCE_DIAMETER / (float) REFERENCE_HEIGHT)));
        return centered(width / 2, height / 2, diameter);
    }

    /** Keep the crisis reason, trace and remaining rescue time clear of the rising button. */
    public static ConsciousnessLayout aboveButton(int width, int height, int buttonY) {
        var normal = at(width, height);
        int bottom = buttonY - 8;
        if (normal.y + normal.diameter <= bottom) return normal;
        int d = Math.max(1, Math.min(normal.diameter, bottom - 18));
        return centered(width / 2, bottom - d + d / 2, d);
    }

    private static ConsciousnessLayout centered(int cx, int cy, int diameter) {
        // Source RawImage is 417x69, exactly 3x its own 139x23 point-filtered texture.
        int ecgWidth = Math.max(1, Math.round(diameter * 417f / SOURCE_DIAMETER));
        int ecgHeight = Math.max(1, Math.round(diameter * 69f / SOURCE_DIAMETER));
        return new ConsciousnessLayout(cx - diameter / 2, cy - diameter / 2, diameter,
                cx - ecgWidth / 2, cy - ecgHeight / 2, ecgWidth, ecgHeight,
                cx, cy + ecgHeight / 2 + 4);
    }
}
