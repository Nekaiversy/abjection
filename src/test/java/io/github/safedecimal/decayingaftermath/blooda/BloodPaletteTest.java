package io.github.safedecimal.decayingaftermath.blooda;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BloodPaletteTest {
    @Test void missingPaletteIsIdentity() {
        assertEquals(0xFF8D1623, BloodPalette.map(0xFF8D1623));
        assertEquals(0x00123456, BloodPalette.map(0x00123456, BloodPalette.load(ResourceProvider.EMPTY)));
    }

    @Test void remapsSourcePigmentBeforeShadeAndPreservesBrightness() {
        var palette = Map.of(BloodPalette.Pigment.CREEPER, 0x3366CC);
        int mapped = BloodPalette.map(0xFF4DCE27, palette);
        assertEquals(0xFF3366CC, mapped);
        int darker = BloodPalette.map(0x80276714, palette);
        assertEquals(0x801A3366, darker);
        assertEquals(0xFF20562A, BloodPalette.map(0xFF20562A, palette));
    }

    @Test void reloadReadsJsonAndBadConfigReturnsIdentity() {
        ResourceProvider valid = resource("{\"creeper\":\"#3366CC\",\"red\":\"#123456\"}");
        var parsed = BloodPalette.load(valid);
        assertEquals(0x3366CC, parsed.get(BloodPalette.Pigment.CREEPER));
        assertEquals(0xFF3366CC, BloodPalette.map(0xFF4DCE27, parsed));
        assertTrue(BloodPalette.load(resource("{\"missing\":\"#123456\"}")).isEmpty());
        assertTrue(BloodPalette.load(resource("{\"creeper\":\"red\"}")).isEmpty());
        assertTrue(BloodPalette.load(resource("{")).isEmpty());
    }

    private static ResourceProvider resource(String json) {
        var id = Identifier.fromNamespaceAndPath("abjection", "blooda/palette.json");
        var resource = new Resource(null, () -> new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        return requested -> requested.equals(id) ? java.util.Optional.of(resource) : java.util.Optional.empty();
    }
}
