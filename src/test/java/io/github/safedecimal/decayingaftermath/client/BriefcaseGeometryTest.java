package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Objects;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BriefcaseGeometryTest {
    private static final String ROOT = "/assets/abjection/";

    private static JsonObject json(String path) throws IOException {
        try (var stream = Objects.requireNonNull(BriefcaseGeometryTest.class.getResourceAsStream(ROOT + path))) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test void oneSolidModelWithTheEmblemAndPortraitOnOppositeFaces() throws IOException {
        var item = json("items/gman_briefcase.json").getAsJsonObject("model");
        assertEquals("abjection:item/gman_briefcase", item.get("model").getAsString());
        var model = json("models/item/gman_briefcase.json");
        assertEquals("abjection:item/gman_briefcase", model.getAsJsonObject("textures").get("case").getAsString());
        for (String view : new String[]{"gui", "firstperson_lefthand", "firstperson_righthand",
                "thirdperson_lefthand", "thirdperson_righthand"}) {
            assertTrue(model.getAsJsonObject("display").has(view));
        }
        try (var stream = getClass().getResourceAsStream(ROOT + "textures/item/gman_briefcase.png")) {
            assertNotNull(stream);
            var texture = ImageIO.read(stream);
            assertNotNull(texture);
            int panels = 0;
            for (var element : model.getAsJsonArray("elements")) {
                var box = element.getAsJsonObject();
                // The recessed gasket runs the full width but has no visible broad face.
                if (size(box, 0) < 12 || size(box, 1) < 8 || size(box, 2) < 1) continue;
                panels++;
                boolean lid = coordinate(box, "from", 2) > 8;
                var face = box.getAsJsonObject("faces").getAsJsonObject(lid ? "south" : "north");
                var uv = face.getAsJsonArray("uv");
                int w = texture.getWidth(), h = texture.getHeight();
                int gold = 0, area = 0, dark = 0;
                for (int x = (int)(w * uv.get(0).getAsFloat() / 16); x < w * uv.get(2).getAsFloat() / 16; x++)
                    for (int y = (int)(h * uv.get(1).getAsFloat() / 16); y < h * uv.get(3).getAsFloat() / 16; y++) {
                        int rgb = texture.getRGB(x, y);
                        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
                        if (r > 155 && g > 110 && r - b > 80) gold++;
                        if (r < 36 && g < 36 && b < 36) dark++;
                        area++;
                    }
                assertTrue(area > 0);
                if (lid) assertTrue(gold > area / 12, "Missing gold emblem on the outer lid");
                else {
                    assertTrue(gold < area / 20, "Logo repeated over the portrait");
                    assertTrue(dark > area / 12, "Missing dark portrait panel");
                }
            }
            assertEquals(2, panels);
        }
    }

    private static float coordinate(JsonObject box, String end, int axis) {
        return box.getAsJsonArray(end).get(axis).getAsFloat();
    }

    private static float size(JsonObject box, int axis) {
        return coordinate(box, "to", axis) - coordinate(box, "from", axis);
    }

    @Test void noCoincidentOuterFacesOnShellAndHardware() throws IOException {
        var boxes = new ArrayList<JsonObject>();
        for (var element : json("models/item/gman_briefcase.json").getAsJsonArray("elements")) {
            var box = element.getAsJsonObject();
            for (int axis = 0; axis < 3; axis++) assertTrue(size(box, axis) > 0);
            if (box.has("rotation")) continue; // Bent grip ends do not have axis-aligned faces.
            for (var other : boxes) {
                for (int axis = 0; axis < 3; axis++) {
                    boolean shared = false, overlap = true;
                    for (String end : new String[]{"from", "to"}) {
                        shared |= coordinate(box, end, axis) == coordinate(other, end, axis);
                    }
                    for (int k = 0; k < 3; k++) if (k != axis) {
                        overlap &= coordinate(box, "from", k) < coordinate(other, "to", k)
                                && coordinate(other, "from", k) < coordinate(box, "to", k);
                    }
                    assertFalse(shared && overlap, box.get("name") + " and " + other.get("name") + " share a face");
                }
            }
            boxes.add(box);
        }
    }
}
