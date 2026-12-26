package io.github.safedecimal.decayingaftermath.client.mixin;

import java.util.Map;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Keep each material's own texture when switching a solid corpse layer to alpha blending. */
@Mixin(RenderType.class)
public interface RagMaterialAccessor {
    @Accessor("state") RenderSetup abjection$setup();

    @Mixin(RenderSetup.class)
    interface Setup {
        @Accessor("textures") Map<String, ?> abjection$textures();
    }

    @Mixin(targets = "net.minecraft.client.renderer.rendertype.RenderSetup$TextureBinding")
    interface Texture {
        @Accessor("location") Identifier abjection$location();
    }
}
