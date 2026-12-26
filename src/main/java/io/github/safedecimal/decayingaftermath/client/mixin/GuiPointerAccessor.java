package io.github.safedecimal.decayingaftermath.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Keep 26.4 widget hover coordinates in the same space as scaled medical canvases. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiPointerAccessor {
    @Accessor("guiRenderState") net.minecraft.client.renderer.state.gui.GuiRenderState abjection$scene();
    @Mutable @Accessor("mouseX") void abjection$mouseX(int x);
    @Mutable @Accessor("mouseY") void abjection$mouseY(int y);
}
