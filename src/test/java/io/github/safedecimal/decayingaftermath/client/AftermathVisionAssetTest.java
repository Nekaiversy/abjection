package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostChainConfig;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AftermathVisionAssetTest {
    @Test void severeDepressionPreservesCentralDetailAndSoftensThePeriphery() throws Exception {
        var resource = getClass().getResourceAsStream("/assets/abjection/post_effect/afterlife_monochrome.json");
        assertNotNull(resource);
        PostChainConfig chain;
        try (var reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            chain = PostChainConfig.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }

        assertEquals(Set.of(PostChain.MAIN_TARGET_ID), PostChain.getReferencedExternalTargets(chain));
        assertEquals(3, chain.passes().size());
        var horizontal = chain.passes().get(0);
        var vertical = chain.passes().get(1);
        var silver = chain.passes().get(2);
        assertPass(horizontal, PostChain.MAIN_TARGET_ID, "minecraft:post/box_blur");
        assertPass(vertical, horizontal.outputTarget(), "minecraft:post/box_blur");
        assertPass(silver, vertical.outputTarget(), "abjection:post/afterlife_monochrome");
        assertEquals(PostChain.MAIN_TARGET_ID, silver.outputTarget());
        assertTrue(chain.internalTargets().containsKey(horizontal.outputTarget()));
        assertTrue(chain.internalTargets().containsKey(vertical.outputTarget()));

        String shader = Files.readString(Path.of("src/main/resources/assets/abjection/shaders/post/afterlife_monochrome.fsh"));
        assertTrue(shader.contains("mix(face, ghost, 0.50 * edge)"));
        assertTrue(shader.contains("vec3 silver"));
        assertFalse(shader.contains("pixelCenter"));
        String client = Files.readString(Path.of("src/main/java/io/github/safedecimal/decayingaftermath/client/AftermathClient.java"));
        assertFalse(client.contains("figure_smear.png"), "Avoid drawing opaque screen-space tiles over figures");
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
