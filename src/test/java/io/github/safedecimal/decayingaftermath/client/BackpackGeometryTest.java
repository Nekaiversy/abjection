package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BackpackGeometryTest {
    private record Box(float[] min, float[] max) {
        boolean overlaps(Box other, int axis) {
            return min[axis] < other.max[axis] && other.min[axis] < max[axis];
        }

        boolean hasSharedFace(Box other) {
            for (int i = 0; i < 3; i++) {
                if (!overlaps(other, (i + 1) % 3) || !overlaps(other, (i + 2) % 3)) continue;
                if (min[i] == other.min[i] || min[i] == other.max[i]
                        || max[i] == other.min[i] || max[i] == other.max[i]) return true;
            }
            return false;
        }
    }

    private static List<Box> mesh(boolean armored) {
        var boxes = new ArrayList<Box>();
        Backpack3dRenderer.bake(armored).visit(new PoseStack(), (pose, path, id, cube) -> {
            float[] min = {100, 100, 100}, max = {-100, -100, -100};
            // Read the actual vertices, since the harness deforms around chest armor.
            for (var face : cube.polygons) for (var vertex : face.vertices()) {
                float[] point = {vertex.x(), vertex.y(), vertex.z()};
                for (int axis = 0; axis < 3; axis++) {
                    min[axis] = Math.min(min[axis], point[axis]);
                    max[axis] = Math.max(max[axis], point[axis]);
                }
                assertTrue(vertex.u() >= 0 && vertex.u() <= 1 && vertex.v() >= 0 && vertex.v() <= 1);
            }
            boxes.add(new Box(min, max));
        });
        return boxes;
    }

    @Test void eachModelUnitMapsToOneTexelIncludingStrapsOverArmor() throws IOException {
        try (var input = getClass().getResourceAsStream("/assets/abjection/textures/item/backpack.png")) {
            assertNotNull(input);
            var texture = ImageIO.read(input);
            for (boolean armored : new boolean[]{false, true}) {
                Backpack3dRenderer.bake(armored).visit(new PoseStack(), (pose, path, id, cube) -> {
                    // Use the nominal dimensions before the tiny seam offsets are applied.
                    float x = cube.maxX - cube.minX, y = cube.maxY - cube.minY, z = cube.maxZ - cube.minZ;
                    assertTrue(x >= 1 && y >= 1 && z >= 1);
                    for (var face : cube.polygons) {
                        var corners = face.vertices();
                        float width = Math.abs(corners[0].u() - corners[2].u()) * texture.getWidth();
                        float height = Math.abs(corners[0].v() - corners[2].v()) * texture.getHeight();
                        assertEquals(face.normal().x() == 0 ? x : z, width);
                        assertEquals(face.normal().y() == 0 ? y : z, height);
                    }
                });
            }
        }
    }

    @Test void noCoplanarSurfacesWithOtherPartsSkinOrArmor() {
        for (boolean armored : new boolean[]{false, true}) {
            var boxes = mesh(armored);
            for (int i = 0; i < boxes.size(); i++) {
                Box box = boxes.get(i);
                for (int j = 0; j < i; j++)
                    assertFalse(box.hasSharedFace(boxes.get(j)), "Shared plane on parts " + i + " and " + j);
                for (float d : armored ? new float[]{1} : new float[]{0, .25f}) {
                    var torso = new Box(new float[]{-4-d, -d, -2-d}, new float[]{4+d, 12+d, 2+d});
                    assertFalse(box.hasSharedFace(torso), "Part " + i + " overlaps torso surface");
                    if (!armored) {
                        // The split R15 jacket also has faces at 6 ± the outer skin thickness.
                        for (int y : new int[]{0, 6}) {
                            var section = new Box(new float[]{-4-d, y-d, -2-d}, new float[]{4+d, y+6+d, 2+d});
                            assertFalse(box.hasSharedFace(section), "Part " + i + " overlaps R15 jacket seam");
                        }
                    }
                    for (int side : new int[]{-1, 1}) {
                        int center = side * (armored ? 6 : 5);
                        var arm = new Box(new float[]{center-2-d, -d, -2-d}, new float[]{center+2+d, 12+d, 2+d});
                        assertFalse(box.hasSharedFace(arm), "Part " + i + " overlaps an arm or shoulder plate");
                    }
                }
                for (float d : new float[]{0, .5f, 1}) {
                    var head = new Box(new float[]{-4-d, -8-d, -4-d}, new float[]{4+d, d, 4+d});
                    assertFalse(box.hasSharedFace(head), "Part " + i + " overlaps head surface");
                }
            }
        }
    }

    private static float value(JsonArray array, int axis) {
        return array.get(axis).getAsFloat();
    }

    @Test void wearableAndLoosePackMapEachFaceToTheSameTextureRegion() throws IOException {
        try (var input = getClass().getResourceAsStream("/assets/abjection/models/item/backpack.json")) {
            assertNotNull(input);
            var model = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var elements = model.getAsJsonArray("elements");
            Backpack3dRenderer.bake(false).visit(new PoseStack(), (pose, path, id, cube) -> {
                var element = elements.get(id).getAsJsonObject();
                var faces = element.getAsJsonObject("faces");
                for (var face : cube.polygons) {
                    // The item's x and y axes are reversed relative to the player mesh.
                    var n = face.normal();
                    var side = n.x() < 0 ? "east" : n.x() > 0 ? "west"
                            : n.y() < 0 ? "up" : n.y() > 0 ? "down" : n.z() < 0 ? "north" : "south";
                    var uv = faces.getAsJsonObject(side).getAsJsonArray("uv");
                    var a = face.vertices()[0];
                    var b = face.vertices()[2];
                    String label = element.get("name").getAsString() + " " + side;
                    assertEquals(Math.min(value(uv,0),value(uv,2)), 16 * Math.min(a.u(),b.u()), label);
                    assertEquals(Math.max(value(uv,0),value(uv,2)), 16 * Math.max(a.u(),b.u()), label);
                    assertEquals(Math.min(value(uv,1),value(uv,3)), 16 * Math.min(a.v(),b.v()), label);
                    assertEquals(Math.max(value(uv,1),value(uv,3)), 16 * Math.max(a.v(),b.v()), label);
                }
            });
        }
    }

    @Test void looseItemUsesSameSolidPartsAsWornPack() throws IOException {
        var worn = mesh(false);
        try (var input = getClass().getResourceAsStream("/assets/abjection/models/item/backpack.json")) {
            assertNotNull(input);
            var model = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            var elements = model.getAsJsonArray("elements");
            assertEquals(worn.size(), elements.size());
            for (int i = 0; i < worn.size(); i++) {
                var element = elements.get(i).getAsJsonObject();
                assertEquals(6, element.getAsJsonObject("faces").size());
                var from = element.getAsJsonArray("from");
                var to = element.getAsJsonArray("to");
                // Move from item coordinates to the shoulder pivot of the player model.
                assertArrayEquals(worn.get(i).min, new float[]{8-value(to,0), 14-value(to,1), value(from,2)-5.5f});
                assertArrayEquals(worn.get(i).max, new float[]{8-value(from,0), 14-value(from,1), value(to,2)-5.5f});
            }
        }
    }
}
