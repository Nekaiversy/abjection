package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

public final class AmputationRenderState {
    public static final RenderStateDataKey<Integer> MISSING_LIMBS = RenderStateDataKey.create();

    private AmputationRenderState() {}

    public static int bit(BodyPart part) {
        return 1 << part.ordinal();
    }
}
