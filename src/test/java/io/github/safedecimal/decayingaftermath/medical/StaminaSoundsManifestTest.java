package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StaminaSoundsManifestTest {
    private static final String ASSETS = "assets/abjection/";
    private static final int EXPECTED_CLIPS = 279;

    private byte[] resource(String path) throws Exception {
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(ASSETS + path)) {
            assertNotNull(input, "Missing classpath resource: " + path);
            return input.readAllBytes();
        }
    }

    private JsonObject jsonObject(String path) throws Exception {
        return JsonParser.parseString(new String(resource(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private JsonArray manifest() throws Exception {
        return JsonParser.parseString(new String(resource("stamina_audio_manifest.json"), StandardCharsets.UTF_8))
                .getAsJsonArray();
    }

    @Test
    void runtimeManifestCoversAllSixVoicesAndAllThirtySixBreathGroups() throws Exception {
        var expectedVoices = new ArrayList<>(PlayerVoice.MALE);
        expectedVoices.add(PlayerVoice.FEMALE);
        var actualVoices = new HashSet<String>();
        var actualGroups = new HashSet<String>();
        var entries = manifest();

        assertEquals(EXPECTED_CLIPS, entries.size(), "Stamina clip inventory changed");
        for (var element : entries) {
            var clip = element.getAsJsonObject();
            String voice = clip.get("voice").getAsString();
            var intensity = StaminaBreathing.Intensity.valueOf(clip.get("intensity").getAsString().toUpperCase());
            var phase = StaminaBreathing.Phase.valueOf(clip.get("phase").getAsString().toUpperCase());
            actualVoices.add(voice);
            actualGroups.add(groupKey(voice, intensity, phase));
        }

        assertEquals(new HashSet<>(expectedVoices), actualVoices);
        var expectedGroups = new HashSet<String>();
        for (String voice : expectedVoices) {
            for (var intensity : StaminaBreathing.Intensity.values()) {
                for (var phase : StaminaBreathing.Phase.values()) {
                    expectedGroups.add(groupKey(voice, intensity, phase));
                    var breath = new StaminaBreathing.Breath(intensity, phase);
                    assertFalse(StaminaSounds.clips(voice, breath).isEmpty(), groupKey(voice, intensity, phase));
                }
            }
        }
        assertEquals(36, actualGroups.size());
        assertEquals(expectedGroups, actualGroups);
        assertTrue(StaminaSounds.clips("unknown", new StaminaBreathing.Breath(
                StaminaBreathing.Intensity.LIGHT, StaminaBreathing.Phase.INHALE)).isEmpty());
    }

    @Test
    void noTwoPlaybackGroupsShareAnOggRecording() throws Exception {
        var hashes = new HashSet<String>();
        var voices = new ArrayList<>(PlayerVoice.MALE);
        voices.add(PlayerVoice.FEMALE);
        var sounds = jsonObject("sounds.json");
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        for (String voice : voices) for (var intensity : StaminaBreathing.Intensity.values())
            for (var phase : StaminaBreathing.Phase.values()) {
                var clips = StaminaSounds.playbackClips(voice, new StaminaBreathing.Breath(intensity, phase));
                assertTrue(clips.size() >= 2, groupKey(voice, intensity, phase));
                for (var clip : clips) {
                    var sound = sounds.getAsJsonObject(clip.id()).getAsJsonArray("sounds").get(0).getAsJsonObject();
                    var path = Identifier.parse(sound.get("name").getAsString()).getPath();
                    var hash = java.util.HexFormat.of().formatHex(digest.digest(resource("sounds/" + path + ".ogg")));
                    assertTrue(hashes.add(hash), "Reused recording: " + clip.id());
                }
            }
        assertEquals(190, hashes.size());
    }

    @Test
    void everyManifestClipIsRegisteredHasItsRuntimeClipAndValidOggResource() throws Exception {
        var registeredSounds = jsonObject("sounds.json");
        var entries = manifest();
        var actualEvents = new HashSet<String>();

        assertEquals(EXPECTED_CLIPS, entries.size());
        for (var element : entries) {
            var entry = element.getAsJsonObject();
            String voice = entry.get("voice").getAsString();
            var intensity = StaminaBreathing.Intensity.valueOf(entry.get("intensity").getAsString().toUpperCase());
            var phase = StaminaBreathing.Phase.valueOf(entry.get("phase").getAsString().toUpperCase());
            String eventId = entry.get("event").getAsString();
            String resourceId = entry.get("resource").getAsString();
            int duration = entry.get("durationTicks").getAsInt();
            var expectedEvent = Identifier.fromNamespaceAndPath("abjection", eventId);
            var expectedResource = Identifier.parse(resourceId);
            String context = eventId;

            assertTrue(actualEvents.add(eventId), "Duplicate manifest event: " + eventId);
            assertEquals("abjection", expectedResource.getNamespace(), context);
            assertTrue(duration >= 1 && duration <= 200, context);
            assertFalse(containsMaskName(voice + " " + eventId + " " + resourceId),
                    "Unexpected mask-specific clip name: " + context);

            assertTrue(registeredSounds.has(eventId), "Event missing from sounds.json: " + context);
            JsonObject soundDefinition = registeredSounds.getAsJsonObject(eventId);
            JsonArray variants = soundDefinition.getAsJsonArray("sounds");
            assertEquals(1, variants.size(), "Unexpected variant count: " + context);
            JsonObject variant = variants.get(0).getAsJsonObject();
            assertEquals(resourceId, variant.get("name").getAsString(), context);
            assertFalse(variant.has("stream") && variant.get("stream").getAsBoolean(), context);

            String soundPath = "sounds/" + expectedResource.getPath() + ".ogg";
            byte[] ogg = resource(soundPath);
            assertTrue(ogg.length > 4, "Empty OGG resource: " + soundPath);
            assertEquals("OggS", new String(ogg, 0, 4, StandardCharsets.US_ASCII), soundPath);

            var runtimeClips = StaminaSounds.clips(voice, new StaminaBreathing.Breath(intensity, phase));
            var runtimeClip = runtimeClips.stream().filter(clip -> clip.id().equals(eventId)).findFirst()
                    .orElseThrow(() -> new AssertionError("Runtime clip missing: " + context));
            assertEquals(duration, runtimeClip.durationTicks(), context);
            assertEquals(expectedEvent, runtimeClip.event().location(), context);
        }

        var registeredStaminaEvents = registeredSounds.keySet().stream()
                .filter(key -> key.startsWith("stamina.")).collect(Collectors.toSet());
        assertEquals(EXPECTED_CLIPS, actualEvents.size());
        assertEquals(actualEvents, registeredStaminaEvents,
                "sounds.json stamina event inventory differs from the manifest");
    }

    @Test
    void runtimeClipInventoryMatchesManifestForEveryVoiceIntensityAndPhase() throws Exception {
        var entries = manifest();
        var voices = new ArrayList<>(PlayerVoice.MALE);
        voices.add(PlayerVoice.FEMALE);

        for (String voice : voices) {
            for (var intensity : StaminaBreathing.Intensity.values()) {
                for (var phase : StaminaBreathing.Phase.values()) {
                    var expected = new HashSet<String>();
                    for (var element : entries) {
                        var entry = element.getAsJsonObject();
                        if (voice.equals(entry.get("voice").getAsString())
                                && intensity.name().equalsIgnoreCase(entry.get("intensity").getAsString())
                                && phase.name().equalsIgnoreCase(entry.get("phase").getAsString())) {
                            expected.add(entry.get("event").getAsString());
                        }
                    }
                    var actual = StaminaSounds.clips(voice, new StaminaBreathing.Breath(intensity, phase)).stream()
                            .map(StaminaSounds.Clip::id).collect(Collectors.toSet());
                    assertFalse(expected.isEmpty(), groupKey(voice, intensity, phase));
                    assertEquals(expected, actual, groupKey(voice, intensity, phase));
                }
            }
        }
    }

    private static String groupKey(String voice, StaminaBreathing.Intensity intensity,
            StaminaBreathing.Phase phase) {
        return voice + "/" + intensity + "/" + phase;
    }

    private static boolean containsMaskName(String value) {
        String normalized = value.toLowerCase(java.util.Locale.ROOT);
        return normalized.contains("gasmask") || normalized.contains("gas_mask") || normalized.contains("gas-mask");
    }
}
