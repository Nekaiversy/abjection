package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.FoodAppetite;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FourthWallThoughtsTest {
    @Test void asidesWaitForGameplayAndAnIdleQueue() {
        var thoughts = new FourthWallThoughts();
        for (int tick = 0; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(false, true));
        for (int tick = 1; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(true, true));
        for (int tick = 0; tick < 20; tick++) assertNull(thoughts.tick(true, false));
        assertNotNull(thoughts.tick(true, true));
        assertNull(thoughts.tick(true, true));
    }

    @Test void resetRestartsFirstDelay() {
        var thoughts = new FourthWallThoughts();
        for (int tick = 1; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(true, true));
        assertNotNull(thoughts.tick(true, true));
        thoughts.reset();
        for (int tick = 1; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(true, true));
        assertNotNull(thoughts.tick(true, true));
    }

    @Test void asidesShuffleThroughAllVariantsWithinCooldownBounds() {
        var thoughts = new FourthWallThoughts(new Random(42));
        for (int tick = 1; tick < FourthWallThoughts.FIRST_DELAY; tick++) assertNull(thoughts.tick(true, true));
        String aside = thoughts.tick(true, true);
        String previous = null;
        for (int cycle = 0; cycle < 2; cycle++) {
            var seen = new HashSet<String>();
            for (int variant = 0; variant < FourthWallThoughts.VARIANTS; variant++) {
                assertNotNull(aside);
                assertNotEquals(previous, aside);
                assertTrue(seen.add(aside), "Repeated aside: " + aside);
                previous = aside;
                aside = nextAside(thoughts);
            }
        }
    }

    private static String nextAside(FourthWallThoughts thoughts) {
        for (int tick = 1; tick < FourthWallThoughts.MIN_DELAY; tick++) assertNull(thoughts.tick(true, true));
        for (int tick = FourthWallThoughts.MIN_DELAY; tick <= FourthWallThoughts.MAX_DELAY; tick++) {
            String aside = thoughts.tick(true, true);
            if (aside != null) return aside;
        }
        return fail("No aside by the end of the maximum cooldown");
    }

    @Test void localizedForRussianAndEnglish() throws Exception {
        for (String locale : new String[]{"en_us", "ru_ru"}) {
            try (var reader = new InputStreamReader(getClass().getResourceAsStream("/assets/abjection/lang/" + locale + ".json"),
                    StandardCharsets.UTF_8)) {
                var translations = JsonParser.parseReader(reader).getAsJsonObject();
                assertTrue(translations.has(FoodAppetite.REFUSAL_THOUGHT));
                var seen = new HashSet<String>();
                for (int variant = 0; variant < FourthWallThoughts.VARIANTS; variant++) {
                    String key = "abjection.thought.fourth_wall." + variant;
                    assertTrue(translations.has(key), locale + ": " + key);
                    String text = translations.get(key).getAsString();
                    assertFalse(text.isBlank(), locale + ": " + key);
                    assertTrue(seen.add(text), locale + ": " + key);
                }
            }
        }
    }
}
