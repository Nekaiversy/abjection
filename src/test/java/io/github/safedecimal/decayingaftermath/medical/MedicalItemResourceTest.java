package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Resource checks do not bootstrap the game or instantiate its registries. */
class MedicalItemResourceTest {
    private static final List<String> ITEMS = List.of(
            "bandage", "pressure_dressing", "splint", "tourniquet", "fentanyl", "anesthetic", "antiseptic",
            "antibiotics","painkillers","naloxone","coagulant","combatpen","blood_bag","saline",
            "ice_pack","chest_drain","tweezers","water_bottle","dirty_water_bottle","coffee","pemmican","backpack");

    @Test
    void allTwentyTwoRegisteredItemNamesHaveModernModelsAndOriginalIconAssets() throws IOException {
        for (String name : ITEMS) {
            JsonObject item = json("assets/abjection/items/" + name + ".json");
            assertEquals("minecraft:model", item.getAsJsonObject("model").get("type").getAsString());
            assertEquals("abjection:item/" + name,
                    item.getAsJsonObject("model").get("model").getAsString());
            JsonObject model = json("assets/abjection/models/item/" + name + ".json");
            if (name.equals("backpack")) assertTrue(model.getAsJsonArray("elements").size() >= 10);
            else assertEquals("minecraft:item/generated", model.get("parent").getAsString());
            assertEquals("abjection:item/" + name,
                    model.getAsJsonObject("textures").get("layer0").getAsString());
            byte[] png = bytes("assets/abjection/textures/item/" + name + ".png");
            assertTrue(png.length > 8);
            assertArrayEquals(new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10},
                    java.util.Arrays.copyOf(png, 8));
        }
    }

    @Test
    void fourShapelessCraftsUseStringIngredientsAndFentanylHasNoCraft() throws IOException {
        int[] counts = {4, 1, 1, 1};
        int[] ingredients = {2, 3, 4, 3};
        for (int index = 0; index < 4; index++) {
            String name = ITEMS.get(index);
            JsonObject recipe = json("data/abjection/recipe/" + name + ".json");
            assertEquals("minecraft:crafting_shapeless", recipe.get("type").getAsString());
            assertEquals(ingredients[index], recipe.getAsJsonArray("ingredients").size());
            recipe.getAsJsonArray("ingredients").forEach(ingredient ->
                    assertTrue(ingredient.isJsonPrimitive() && ingredient.getAsJsonPrimitive().isString()));
            assertEquals("abjection:" + name, recipe.getAsJsonObject("result").get("id").getAsString());
            assertEquals(counts[index], recipe.getAsJsonObject("result").get("count").getAsInt());
        }
        assertNull(getClass().getClassLoader().getResource("data/abjection/recipe/fentanyl.json"));
        JsonObject bandage = json("data/abjection/recipe/bandage.json");
        assertEquals("#minecraft:wool", bandage.getAsJsonArray("ingredients").get(0).getAsString());
        assertEquals("#minecraft:wool", bandage.getAsJsonArray("ingredients").get(1).getAsString());
    }

    @Test
    void medicalTranslationsKeepEnglishLiteralAndLocalizeRussianThought() throws IOException {
        for (String locale : List.of("en_us", "ru_ru")) {
            JsonObject language = json("assets/abjection/lang/" + locale + ".json");
            for (String name : ITEMS) assertTrue(language.has("item.abjection." + name));
            assertEquals(locale.equals("en_us")?"It's seems didn't help..":"Кажется, это не помогло...",
                    language.get("abjection.thought.healing_potion_wasted").getAsString());
        }
    }

    private JsonObject json(String resource) throws IOException {
        return JsonParser.parseString(new String(bytes(resource), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private byte[] bytes(String resource) throws IOException {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, resource);
            return stream.readAllBytes();
        }
    }
}
