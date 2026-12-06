package io.github.safedecimal.decayingaftermath.coop;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Atomic world-local persistence. Invalid saves fail closed and are never silently overwritten. */
public final class CoopSocialStore {
    public static final long MAX_FILE_BYTES = 32L * 1024 * 1024;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private CoopSocialStore() { }
    public static CoopSocialData load(Path path) throws IOException {
        if (!Files.exists(path)) return new CoopSocialData();
        if (Files.size(path) > MAX_FILE_BYTES) throw new IOException("Coop save exceeds size limit");
        try {
            return CoopSocialData.fromJson(JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (RuntimeException exception) {
            throw new IOException("Invalid coop save: " + path, exception);
        }
    }
    public static void save(Path path, CoopSocialData data) throws IOException {
        String json = GSON.toJson(data.toJson()) + "\n";
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("Coop save exceeds size limit");
        Files.createDirectories(path.getParent());
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.write(temp, bytes);
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
