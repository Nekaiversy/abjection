package io.github.safedecimal.decayingaftermath.client;

import static org.junit.jupiter.api.Assertions.*;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.timeline.Timeline;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DarkNightsTest {
    private static final Path DATA = Path.of("src/main/resources/data");
    private static Timeline nights;

    private record Clock(long totalTicks) implements ClockInstance {
        public float partialTick() { return 0; }
        public float rate() { return 1; }
        public boolean isPaused() { return false; }
    }

    @BeforeAll static void loadTimeline() throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var lookup = new RegistrySetBuilder().add(Registries.WORLD_CLOCK, WorldClocks::bootstrap)
                .build(RegistryAccess.EMPTY);
        var ops = lookup.createSerializationContext(JsonOps.INSTANCE);
        var json = JsonParser.parseString(Files.readString(DATA.resolve("abjection/timeline/dark_nights.json")));
        var timeline = Timeline.DIRECT_CODEC.parse(ops, json).getOrThrow();
        var synced = Timeline.NETWORK_CODEC.encodeStart(ops, timeline).getOrThrow();
        nights = Timeline.NETWORK_CODEC.parse(ops, synced).getOrThrow();
    }

    @Test void addsOnlyVisualTracksToTheOverworld() throws IOException {
        var tag = JsonParser.parseString(Files.readString(DATA.resolve("minecraft/tags/timeline/in_overworld.json")))
                .getAsJsonObject();
        assertFalse(tag.get("replace").getAsBoolean());
        assertEquals("abjection:dark_nights", tag.getAsJsonArray("values").get(0).getAsString());
        assertTrue(nights.clock().is(WorldClocks.OVERWORLD));
        assertEquals(24000, nights.periodTicks().orElseThrow());
        assertEquals(Set.of(SKY_LIGHT_FACTOR, AMBIENT_LIGHT_COLOR, FOG_COLOR), nights.attributes());
    }

    private static float skylight(long ticks) {
        return nights.createTrackSampler(SKY_LIGHT_FACTOR, ignored -> new Clock(ticks)).applyTimeBased(.24f, 0);
    }

    @Test void daylightIsUnchangedAndBothTwilightsAreGradual() {
        assertEquals(.24f, skylight(6000), 1e-5);
        assertEquals(.24f, skylight(12000), 1e-5);
        assertEquals(.24f, skylight(24000), 1e-5);
        assertEquals(.0192f, skylight(18000), 1e-5);
        assertEquals(skylight(18000), skylight(42000), 1e-5);
        for (int t = 12000; t < 14000; t += 100) {
            assertTrue(skylight(t) > skylight(t + 100));
            assertEquals(skylight(t), skylight(36000 - t), 1e-5);
        }
        var ambient = nights.createTrackSampler(AMBIENT_LIGHT_COLOR, ignored -> new Clock(18000))
                .applyTimeBased(new Vector3f(.04f), 0);
        assertTrue(ambient.x() > 0 && ambient.x() < .012f && ambient.z() >= ambient.x());
    }
}
