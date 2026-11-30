package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.FoodAppetite;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FourthWallThoughtsTest {
    @Test void asidesWaitForGameplayAndIdleQueueThenRotate() {
        var thoughts = new FourthWallThoughts();
        for (int tick = 0; tick < 500; tick++) assertNull(thoughts.tick(false, true));
        for (int tick = 0; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(true, false));
        assertEquals("abjection.thought.fourth_wall.0", thoughts.tick(true, true));
        for (int tick = 0; tick < 35 * 20 - 1; tick++) assertNull(thoughts.tick(true, true));
        assertEquals("abjection.thought.fourth_wall.1", thoughts.tick(true, true));
        thoughts.reset();
        assertNull(thoughts.tick(true, true));
    }

    @Test void localizedForRussianAndEnglish() throws Exception {
        for (String locale : new String[]{"en_us", "ru_ru"}) {
            try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/abjection/lang/" + locale + ".json"),
                    StandardCharsets.UTF_8)) {
                var translations = JsonParser.parseReader(reader).getAsJsonObject();
                assertTrue(translations.has(FoodAppetite.REFUSAL_THOUGHT));
                for (int variant = 0; variant < FourthWallThoughts.VARIANTS; variant++) {
                    assertTrue(translations.has("abjection.thought.fourth_wall." + variant));
                }
            }
        }
    }
}
