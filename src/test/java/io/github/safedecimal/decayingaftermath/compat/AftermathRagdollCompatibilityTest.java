package io.github.safedecimal.decayingaftermath.compat;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AftermathRagdollCompatibilityTest {
    @Test void nativeDeathLifetimeCoversSceneAndHasBoundedOverflowSafeMargin() {
        assertEquals(8400,AftermathRagdollCompatibility.lifetime(7200));
        assertEquals(1200,AftermathRagdollCompatibility.lifetime(-1));
        assertEquals(73200,AftermathRagdollCompatibility.lifetime(Integer.MAX_VALUE));
    }
    @Test void deathReplacesLiveBodyAndCapturesAppearanceBeforeBackpackDrop() throws Exception {
        var root=Path.of("src/main/java/io/github/safedecimal/decayingaftermath");
        String hook=Files.readString(root.resolve("mixin/AftermathDeathMixin.java"));
        assertTrue(hook.contains("RagWorld.death("));
        assertTrue(hook.indexOf("RagWorld.death(")<hook.indexOf("ServerBackpackSystem.dropOnDeath("));
        String code=Files.readString(root.resolve("ragdola/RagWorld.java"));
        assertTrue(code.contains("if(live!=null)w.retire(level,live)"));
        assertTrue(code.contains("w.spawn(e,true,live==null?null:live.segments())"));
        assertTrue(code.contains("RagBody.Appearance.capture(entity,dead)"));
        assertTrue(code.contains("Blooda.death(e,b)"));
    }
    @Test void nativeBodyReplacesFallbackWithoutDuplication() throws Exception {
        String code=Files.readString(Path.of("src/main/java/io/github/safedecimal/decayingaftermath/client/AftermathClient.java"));
        assertTrue(code.contains("ClientMedicalRagdolls.pinDeath(state.corpseId(),victim)"));
        assertTrue(code.replace("\r","").contains("if (nativeBody) {\n            removeCorpse(client); return;"));
    }
    @Test void internalNullToDeathScreenPathIsGatedNotOnlyExplicitScreenArguments() throws Exception {
        String code=Files.readString(Path.of("src/main/java/io/github/safedecimal/decayingaftermath/client/mixin/AftermathGuiMixin.java"));
        assertTrue(code.contains("LocalPlayer;isDeadOrDying()Z"));
        assertTrue(code.contains("deadOrDying && !AftermathClient.suppressDeathScreen()"));
        assertFalse(code.contains("shouldShowDeathScreen()Z"));
    }
}
