package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Optional client contribution to Abjection's final medical HUD pass. */
public interface MedicalOverlay {
    default void update(Minecraft client, boolean intro) {}
    default void reset() {}
    default boolean blocksInventory() { return false; }
    default boolean hasForegroundMessage() { return false; }
    default ConsciousnessLayout layout(GuiGraphicsExtractor graphics, ConsciousnessLayout current) {
        return current;
    }
    void extract(GuiGraphicsExtractor graphics);
}
