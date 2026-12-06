package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InjuryAudioAssetTest {
    @Test
    void everyInjuryEventResolvesToUnchangedAudioWithItsFullDuration() throws Exception {
        JsonArray clips = JsonParser.parseString(text("injury_audio_manifest.json")).getAsJsonArray();
        JsonObject sounds = JsonParser.parseString(text("sounds.json")).getAsJsonObject();
        Map<String, Integer> counts = new HashMap<>();
        Set<String> events = new HashSet<>();
        int longest = 0;
        for (var entry : clips) {
            JsonObject clip = entry.getAsJsonObject();
            String event = clip.get("event").getAsString();
            String resource = clip.get("resource").getAsString();
            String category = clip.get("category").getAsString();
            assertTrue(events.add(event), "Duplicate injury event: " + event);
            counts.merge(category, 1, Integer::sum);
            JsonObject declared = sounds.getAsJsonObject(event);
            assertNotNull(declared, event);
            assertEquals("abjection.subtitle." + category, declared.get("subtitle").getAsString());
            JsonArray variants = declared.getAsJsonArray("sounds");
            assertEquals(1, variants.size(), event);
            assertEquals(resource, variants.get(0).getAsJsonObject().get("name").getAsString());
            assertFalse(variants.get(0).getAsJsonObject().get("stream").getAsBoolean());
            assertTrue(resource.startsWith("abjection:injury/"), resource);
            byte[] audio = bytes("sounds/" + resource.substring("abjection:".length()) + ".ogg");
            assertEquals(clip.get("sha256").getAsString(),
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(audio)), event);
            int duration = clip.get("durationTicks").getAsInt();
            assertEquals(durationTicks(audio), duration, event);
            longest = Math.max(longest, duration);
        }
        assertEquals(132, clips.size());
        assertEquals(Map.of("burn_death", 34, "burn_pain", 25, "incapacitated_pain", 73), counts);
        assertEquals(events.size(), sounds.keySet().stream().filter(key -> key.startsWith("injury.")).count());
        assertEquals(666, longest, "Long injury clips must retain durations beyond 200 ticks");
    }

    @Test
    void burnPainRetainsTheExactRequestedVoiceSelections() throws Exception {
        Map<String, Set<Integer>> actual = new HashMap<>();
        for (var entry : JsonParser.parseString(text("injury_audio_manifest.json")).getAsJsonArray()) {
            JsonObject clip = entry.getAsJsonObject();
            if (!clip.get("category").getAsString().equals("burn_pain")) continue;
            actual.computeIfAbsent(clip.get("voice").getAsString(), ignored -> new HashSet<>())
                    .add(clip.get("index").getAsInt());
        }
        assertEquals(Map.of(
                "insarabmale1", Set.of(1, 2, 3, 4, 5),
                "insarabmale2", Set.of(1, 3, 4),
                "insmercmale1", Set.of(1, 2, 3, 5),
                "secamericanmale1", Set.of(1, 2, 3, 4, 5),
                "secarabfemale1", Set.of(1, 3, 4, 5),
                "secarabmale1", Set.of(2, 3, 4, 5)), actual);
    }

    private static int durationTicks(byte[] audio) {
        ByteBuffer data = ByteBuffer.wrap(audio).order(ByteOrder.LITTLE_ENDIAN);
        int identification = 27 + Byte.toUnsignedInt(audio[26]);
        assertEquals(1, audio[identification]);
        assertEquals("vorbis", new String(audio, identification + 1, 6, StandardCharsets.US_ASCII));
        assertEquals(1, audio[identification + 11], "Voice clips must be mono");
        int sampleRate = data.getInt(identification + 12);
        long finalGranule = -1;
        boolean ended = false;
        for (int position = 0; position < audio.length;) {
            assertEquals("OggS", new String(audio, position, 4, StandardCharsets.US_ASCII));
            int segments = Byte.toUnsignedInt(audio[position + 26]);
            int pageLength = 27 + segments;
            for (int index = 0; index < segments; index++) {
                pageLength += Byte.toUnsignedInt(audio[position + 27 + index]);
            }
            ended = (audio[position + 5] & 4) != 0;
            finalGranule = data.getLong(position + 6);
            position += pageLength;
            assertTrue(position <= audio.length);
            if (ended) assertEquals(audio.length, position, "No bytes may follow the final Ogg page");
        }
        assertTrue(ended);
        assertTrue(finalGranule > 0 && sampleRate > 0);
        return Math.toIntExact((finalGranule * 20 + sampleRate - 1) / sampleRate);
    }

    private static String text(String path) throws IOException {
        return new String(bytes(path), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(String path) throws IOException {
        try (var stream = InjuryAudioAssetTest.class.getResourceAsStream("/assets/abjection/" + path)) {
            assertNotNull(stream, path);
            return stream.readAllBytes();
        }
    }
}
