package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.network.LifeStatePayload;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LifeSoundTest {
    private static LifeStatePayload packet(int remaining, int event, long revision) {
        return new LifeStatePayload(true, true, false, remaining, 5, event, revision);
    }

    @Test void oneDistinctSoundPerEventAndNoReplayOnRejoinOrRespawn() {
        var old = packet(2, 0, 8);
        assertNull(LifeSound.cue(null, old));
        assertNull(LifeSound.cue(old, packet(1, 0, 10)));
        assertNull(LifeSound.cue(old, packet(2, 4, 10)));
        assertNull(LifeSound.cue(old, packet(1, 3, 8)));
        assertNull(LifeSound.cue(old, packet(1, 3, 7)));
        assertNull(LifeSound.cue(old, new LifeStatePayload(false, false, false, 1, 5, 3, 10)));
        assertEquals(LifeSound.LIVES_ENABLED, LifeSound.cue(null, packet(5, 2, 9)));
        assertEquals(LifeSound.LIFE_LOST, LifeSound.cue(old, packet(1, 3, 9)));
        assertEquals(LifeSound.LAST_LIFE_LOST, LifeSound.cue(old, packet(0, 3, 9)));
        assertEquals(LifeSound.LIFE_RESTORED, LifeSound.cue(old, packet(3, 4, 9)));
        assertEquals(LifeSound.BERSERK_START, LifeSound.cue(old, packet(2, 5, 9)));
        assertEquals(LifeSound.BERSERK_WARNING, LifeSound.cue(old, packet(2, 6, 9)));
        assertEquals(LifeSound.BERSERK_END, LifeSound.cue(old, packet(2, 7, 9)));
    }

    private byte[] resource(String path) throws IOException {
        try (var stream = getClass().getResourceAsStream("/assets/abjection/" + path)) {
            assertNotNull(stream, path);
            return stream.readAllBytes();
        }
    }

    private JsonObject json(String path) throws IOException {
        return JsonParser.parseString(new String(resource(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test void registeredLocalizedMonoVorbisRecordingsAreDistinctAndLongEnoughForTheirAnimations() throws Exception {
        var sounds = json("sounds.json");
        var en = json("lang/en_us.json");
        var ru = json("lang/ru_ru.json");
        var digests = new HashSet<String>();
        for (LifeSound sound : LifeSound.values()) {
            var entry = sounds.getAsJsonObject(sound.id());
            String subtitle = entry.get("subtitle").getAsString();
            assertFalse(en.get(subtitle).getAsString().isBlank());
            assertFalse(ru.get(subtitle).getAsString().isBlank());
            var files = entry.getAsJsonArray("sounds");
            assertEquals(1, files.size());
            assertEquals("abjection:lives/"+sound.id(), files.get(0).getAsString());
            var bytes = resource("sounds/lives/"+sound.id()+".ogg");
            assertTrue(digests.add(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))));
            var b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
            int header = 27 + Byte.toUnsignedInt(bytes[26]);
            assertEquals("vorbis", new String(bytes, header+1, 6, StandardCharsets.US_ASCII));
            assertEquals(1, bytes[header+11]);
            assertEquals(44100, b.getInt(header+12));
            long granule = 0;
            for (int pos=0; pos<bytes.length;) {
                assertEquals("OggS", new String(bytes, pos, 4, StandardCharsets.US_ASCII));
                granule = b.getLong(pos+6);
                int pages = Byte.toUnsignedInt(bytes[pos+26]);
                int next = pos + 27 + pages;
                for (int i=0; i<pages; i++) next += Byte.toUnsignedInt(bytes[pos+27+i]);
                assertTrue(next<=bytes.length);
                pos = next;
            }
            double minimum = switch (sound) {
                case LIFE_LOST -> 1.5;
                case LAST_LIFE_LOST -> 3.3;
                case BERSERK_START -> 2.7;
                default -> .1;
            };
            assertTrue(granule / 44100d >= minimum, sound.id());
        }
    }

    @Test void newPromptsAndDiagnosesAreTranslatedInBothLanguages() throws Exception {
        var en=json("lang/en_us.json");
        var ru=json("lang/ru_ru.json");
        for (String id : new String[]{"lives.refused","crisis.suicide","crisis.sure","crisis.confirm","crisis.sending",
                "callout.damage","callout.heart","callout.lung","callout.lungs","callout.brain","callout.arrest",
                "callout.no_pulse","callout.destroyed","callout.pancreas","callout.clearance","callout.enzymes",
                "callout.emptying","callout.absorption","callout.filtration"}) {
            String key="abjection."+id;
            assertFalse(en.get(key).getAsString().isBlank(),key);
            assertTrue(ru.get(key).getAsString().matches(".*[А-Яа-яЁё].*"),key);
            assertEquals(en.get(key).getAsString().chars().filter(c->c=='%').count(),
                    ru.get(key).getAsString().chars().filter(c->c=='%').count(),key);
        }
    }
}
