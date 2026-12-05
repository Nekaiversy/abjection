package io.github.safedecimal.decayingaftermath.coop;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CoopLocalizationTest {
    private JsonObject language(String locale) throws IOException {
        try(var stream=getClass().getClassLoader().getResourceAsStream("assets/abjection/lang/"+locale+".json")) {
            assertNotNull(stream);
            return JsonParser.parseString(new String(stream.readAllBytes(),StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    @Test void inventoryDenialPreservesTheRequestedRussianSentence() throws IOException {
        assertEquals("У вас нет прав чтобы управлять инвентарем этого игрока.",
                language("ru_ru").get("abjection.coop.inventory_denied").getAsString());
    }
    @Test void everyPermissionAndServerResponseHasReadableNamesInBothLanguages() throws IOException {
        for(String locale:new String[]{"ru_ru","en_us"}) {
            var text=language(locale);
            for(var permission:CoopPermission.values()) assertTranslated(text,permission.key());
            for(var result:CoopSocialData.Result.values()) assertTranslated(text,result.key());
            for(String key:new String[]{"action_denied","cpr_not_needed","remove_tourniquet","remove_splint",
                    "feedback.storage_error","feedback.multiplayer_only","feedback.timeout"})
                assertTranslated(text,"abjection.coop."+key);
        }
    }
    @Test void friendButtonUsesTheProvidedFortyPixelArtwork() throws IOException {
        try(var stream=getClass().getClassLoader().getResourceAsStream("assets/abjection/textures/gui/medical/add_friend.png")) {
            assertNotNull(stream);
            BufferedImage image=ImageIO.read(stream);
            assertNotNull(image);
            assertEquals(40,image.getWidth());
            assertEquals(40,image.getHeight());
            assertEquals(0xFF000000,image.getRGB(0,0));
            assertEquals(0xFFFFFFFF,image.getRGB(20,20));
        }
    }
    private static void assertTranslated(JsonObject language,String key) {
        assertTrue(language.has(key),key);
        assertFalse(language.get(key).getAsString().isBlank(),key);
    }
}
