package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExhaustionLoopStateTest {
    @Test void loopStartsBelowSixtyPercentAndGrowsContinuouslyWithExhaustion() {
        assertEquals(0f, ExhaustionLoopState.volume(body(.60f), false));
        assertEquals(0f, ExhaustionLoopState.volume(body(.75f), false));
        assertTrue(ExhaustionLoopState.volume(body(.59f), false) > 0f);
        float previous = 0;
        for (int percent = 599; percent >= 0; percent--) {
            float volume = ExhaustionLoopState.volume(body(percent / 1000f), false);
            assertTrue(volume >= previous);
            assertTrue(volume - previous < .002f);
            previous = volume;
        }
        assertEquals(.32f, previous, .00001f);
        assertEquals(0f, ExhaustionLoopState.volume(body(.1f), true));
        assertEquals(0f, ExhaustionLoopState.volume(null, false));
    }

    @Test void suppliedStereoVorbisBytesArePackagedAsTheirOwnStreamingEvent() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/abjection/sounds/exhaustion_loop.ogg")) {
            assertNotNull(stream);
            assertEquals("2b65e7950332f78db0a88e9e06ba4b776cd40d629dce16d539778055cb861129",
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())));
        }
        try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/abjection/sounds.json"), StandardCharsets.UTF_8)) {
            var sounds = JsonParser.parseReader(reader).getAsJsonObject();
            var sound = sounds.getAsJsonObject("exhaustion_loop").getAsJsonArray("sounds").get(0).getAsJsonObject();
            assertEquals("abjection:exhaustion_loop", sound.get("name").getAsString());
            assertTrue(sound.get("stream").getAsBoolean());
            assertTrue(sounds.has("exhausted_drone"));
        }
    }

    private static BodySnapshot body(float energy) {
        return new BodySnapshot(1, 1, 1, 0, 0, 72, BodySnapshot.Mode.CONSCIOUS, 1, energy, 1,
                new BodyModel().snapshot().parts());
    }
}
