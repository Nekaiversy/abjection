package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Exact clip durations, rather than a random sound-event variant, keep inhale and exhale separate. */
public final class StaminaSounds {
    public record Clip(String id, SoundEvent event, int durationTicks) {}
    private static final Map<String, List<Clip>> CLIPS = load();

    private StaminaSounds() {}

    public static List<Clip> clips(String voice, StaminaBreathing.Breath breath) {
        return CLIPS.getOrDefault(key(voice, breath.intensity().name(), breath.phase().name()), List.of());
    }

    private static String key(String voice, String intensity, String phase) {
        return (voice + "/" + intensity + "/" + phase).toLowerCase(Locale.ROOT);
    }

    private static Map<String, List<Clip>> load() {
        var stream = StaminaSounds.class.getResourceAsStream("/assets/abjection/stamina_audio_manifest.json");
        if (stream == null) throw new IllegalStateException("Missing stamina audio manifest");
        Map<String, List<Clip>> groups = new HashMap<>();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var clip = entry.getAsJsonObject();
                String id = clip.get("event").getAsString();
                int duration = clip.get("durationTicks").getAsInt();
                if (duration < 1 || duration > 200) throw new IllegalStateException("Invalid stamina duration: " + id);
                String key = key(clip.get("voice").getAsString(), clip.get("intensity").getAsString(),
                        clip.get("phase").getAsString());
                groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new Clip(id,
                        SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("abjection", id)), duration));
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read stamina audio manifest", exception);
        }
        List<String> voices = new ArrayList<>(PlayerVoice.MALE);
        voices.add(PlayerVoice.FEMALE);
        for (String voice : voices) for (var intensity : StaminaBreathing.Intensity.values())
            for (var phase : StaminaBreathing.Phase.values()) {
                String key = key(voice, intensity.name(), phase.name());
                if (!groups.containsKey(key)) throw new IllegalStateException("Missing stamina clips: " + key);
            }
        groups.replaceAll((key, value) -> List.copyOf(value));
        return Map.copyOf(groups);
    }
}
