package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UnconsciousVisionAssetTest {
    @Test void dynamicSurvivalChainHasABlendableLensAndBlitPass() throws Exception {
        var asset = getClass().getResourceAsStream("/assets/abjection/post_effect/survival_dynamic.json");
        assertNotNull(asset);
        try (var reader = new InputStreamReader(asset, StandardCharsets.UTF_8)) {
            var chain = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
            assertEquals(Set.of(PostChain.MAIN_TARGET_ID), PostChain.getReferencedExternalTargets(chain));
            assertEquals(2, chain.passes().size());
            var dynamic = chain.passes().getFirst();
            assertEquals(Identifier.parse("abjection:post/survival_dynamic"), dynamic.fragmentShaderId());
            assertEquals(Identifier.parse("swap"), dynamic.outputTarget());
            assertTrue(dynamic.uniforms().containsKey("VisionConfig"));
            assertEquals(2, dynamic.uniforms().get("VisionConfig").size());
            assertEquals(Identifier.parse("minecraft:post/blit"), chain.passes().getLast().fragmentShaderId());
        }
    }

    @Test void shaderRetainsLegacyLensPathsAndDynamicLensChannel() throws Exception {
        var shader = getClass().getResourceAsStream("/assets/abjection/shaders/post/survival_vision.fsh");
        assertNotNull(shader);
        try (var reader = new InputStreamReader(shader, StandardCharsets.UTF_8)) {
            StringWriter text = new StringWriter();
            reader.transferTo(text);
            String source = text.toString();
            assertTrue(source.contains("if (Lens.w < -0.5)"));
            assertTrue(source.contains("if (Lens.x > 0.0)"));
            assertTrue(source.contains("if (Lens.x < 0.0)"));
            assertTrue(source.contains("float cell = max(2.0, InSize.y * pixelScale / 720.0)"));
        }
    }

    @Test void dynamicAirShaderHasIndependentVignetteAndLeavesTheCentreVisible() throws Exception {
        var shader = getClass().getResourceAsStream("/assets/abjection/shaders/post/survival_dynamic.fsh");
        assertNotNull(shader);
        try (var reader = new InputStreamReader(shader, StandardCharsets.UTF_8)) {
            var text = new StringWriter();
            reader.transferTo(text);
            String source = text.toString();
            assertTrue(source.contains("vec4 Air;"));
            assertTrue(source.contains("smoothstep(0.30, 1.0, length((uv - 0.5) * 2.0))"));
            assertTrue(source.contains("color * (1.0 - clamp(Air.x, 0.0, 1.0) * airEdge)"));
        }
    }

    @Test void postPassUniformAccessorIsRegisteredAsClientMixin() throws Exception {
        var mixins = getClass().getResourceAsStream("/decaying-aftermath.client.mixins.json");
        assertNotNull(mixins);
        try (var reader = new InputStreamReader(mixins, StandardCharsets.UTF_8)) {
            var json = JsonParser.parseReader(reader).getAsJsonObject();
            assertTrue(json.getAsJsonArray("client").contains(com.google.gson.JsonParser.parseString("\"SurvivalVisionPostPassMixin\"")));
        }
    }

    @Test void minecraftDecodesTheTwoPassWorldBlur() throws Exception {
        assertChain("unconscious_vision", "minecraft:post/box_blur");
        assertChain("consciousness_drift", "minecraft:post/blit");
    }

    private void assertChain(String assetName, String finalShader) throws Exception {
        var asset = getClass().getResourceAsStream("/assets/abjection/post_effect/" + assetName + ".json");
        assertNotNull(asset);
        try (var reader = new InputStreamReader(asset, StandardCharsets.UTF_8)) {
            var chain = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
            assertEquals(Set.of(PostChain.MAIN_TARGET_ID), PostChain.getReferencedExternalTargets(chain));
            assertEquals(2, chain.passes().size());
            var horizontal = chain.passes().get(0);
            var vertical = chain.passes().get(1);
            assertTrue(chain.internalTargets().containsKey(horizontal.outputTarget()));
            assertEquals(PostChain.MAIN_TARGET_ID, vertical.outputTarget());
            assertPass(horizontal, PostChain.MAIN_TARGET_ID, "abjection:post/survival_vision");
            assertPass(vertical, horizontal.outputTarget(), finalShader);
        }
    }

    private static void assertPass(PostChainConfig.Pass pass, Identifier inputTarget, String shader) {
        assertEquals(Identifier.parse(shader), pass.fragmentShaderId());
        assertEquals(1, pass.inputs().size());
        var input = assertInstanceOf(PostChainConfig.TargetInput.class, pass.inputs().getFirst());
        assertEquals(inputTarget, input.targetId());
        assertTrue(input.bilinear());
        assertFalse(input.useDepthBuffer());
    }
}
