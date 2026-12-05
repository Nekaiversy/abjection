package io.github.safedecimal.decayingaftermath.coop;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CoopSocialStoreTest {
    @TempDir Path directory;
    @Test void worldSavesAreIndependentAndMissingSaveStartsEmpty() throws Exception {
        Path first = directory.resolve("one/data/abjection-coop.json"), second = directory.resolve("two/data/abjection-coop.json");
        CoopSocialData data = new CoopSocialData(); UUID id = UUID.randomUUID(); data.joined(id, "KnownPlayer");
        CoopSocialStore.save(first, data);
        assertTrue(CoopSocialStore.load(first).knows(id)); assertFalse(CoopSocialStore.load(second).knows(id));
        assertFalse(Files.exists(first.resolveSibling("abjection-coop.json.tmp")));
    }
    @Test void pendingOfflineRequestSurvivesActualDiskReloadAndRevocationReplacesOldSave() throws Exception {
        Path path = directory.resolve("abjection-coop.json"); UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        CoopSocialData data = new CoopSocialData(); data.joined(a, "Alice"); data.joined(b, "Bob"); data.request(a, "Bob");
        CoopSocialStore.save(path, data); data = CoopSocialStore.load(path);
        assertFalse(data.friends(a, b)); assertEquals(CoopSocialData.Result.ACCEPTED, data.accept(b, a));
        data.setPermissions(a, b, CoopPermission.ALL_MASK); CoopSocialStore.save(path, data);
        data = CoopSocialStore.load(path); assertEquals(CoopPermission.ALL_MASK, data.permissions(a, b));
        data.setPermissions(a, b, 0); CoopSocialStore.save(path, data);
        assertEquals(0, CoopSocialStore.load(path).permissions(a, b));
    }
    @Test void invalidDiskSaveIsReportedAndRemainsUntouched() throws Exception {
        Path path = directory.resolve("abjection-coop.json"); String broken = "{\"version\":1,\"players\":[broken";
        Files.writeString(path, broken); assertThrows(IOException.class, () -> CoopSocialStore.load(path));
        assertEquals(broken, Files.readString(path));
    }
}
