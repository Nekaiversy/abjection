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
    @Test void corpseRegistrationUsesDeadPacketNotLiveRagdollAndKeepsItsOriginalAppearance() throws Exception {
        var root=Path.of("src/main/java/io/github/safedecimal/decayingaftermath");
        String death=Files.readString(root.resolve("mixin/AftermathDeathMixin.java"));
        int capture=death.indexOf("RagWorld.death(");
        assertTrue(capture>=0 && capture<death.indexOf("ServerBackpackSystem.dropOnDeath("));
        String world=Files.readString(root.resolve("ragdola/RagWorld.java"));
        assertTrue(world.contains("w.spawn(e,true,live==null?null:live.segments(),velocity)"));
        assertTrue(world.contains("if(live!=null)w.retire(level,live)"));
        assertTrue(world.contains("RagBody.Appearance.capture(entity,dead)"));
        assertTrue(world.contains("Blooda.death(e,b)"));
        assertTrue(world.contains("if(!dead)live.put(b.owner(),b)"));
        assertTrue(world.contains("if(!b.dead())w.live.put(b.owner(),b)"));
        String body=Files.readString(root.resolve("ragdola/RagBody.java"));
        assertTrue(body.contains("item.copyWithCount(1)"));
        assertTrue(body.contains("Map.copyOf(worn)"));
    }
    @Test void nativeCorpseReplacesTemporaryFallbackForTheSameDeath() throws Exception {
        var root=Path.of("src/main/java/io/github/safedecimal/decayingaftermath");
        String lookup=Files.readString(root.resolve("compat/ClientMedicalRagdolls.java"));
        assertTrue(lookup.contains("b.dead()&&b.appearance().entity()==id&&b.owner().equals(uuid)"));
        String code=Files.readString(root.resolve("client/AftermathClient.java"));
        int find=code.indexOf("boolean nativeBody=ClientMedicalRagdolls.pinDeath(state.corpseId(),victim)");
        int nativeBody=code.indexOf("if (nativeBody)",find);
        int remove=code.indexOf("removeCorpse(client); return;",nativeBody);
        assertTrue(find>=0 && nativeBody>find && remove>nativeBody && remove<code.indexOf("corpse=new AftermathCorpse("));
    }
    @Test void internalNullToDeathScreenPathIsGatedNotOnlyExplicitScreenArguments() throws Exception {
        String code=Files.readString(Path.of("src/main/java/io/github/safedecimal/decayingaftermath/client/mixin/AftermathGuiMixin.java"));
        assertTrue(code.contains("LocalPlayer;isDeadOrDying()Z"));
        assertTrue(code.contains("deadOrDying && !AftermathClient.suppressDeathScreen()"));
        assertFalse(code.contains("shouldShowDeathScreen()Z"));
    }
}
