package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Use the manifest's exact events, gaps and full durations rather than synthesizing variant IDs. */
public final class InjurySounds {
    public record Clip(String id, SoundEvent event, int durationTicks) {}
    private static final Map<String, List<Clip>> CLIPS = load();

    private InjurySounds() {}

    public static List<Clip> clips(String voice, InjuryVoiceState.Cue cue) {
        return CLIPS.getOrDefault(voice + "/" + cue.category(), List.of());
    }

    private static Map<String, List<Clip>> load() {
        var stream = InjurySounds.class.getResourceAsStream("/assets/abjection/injury_audio_manifest.json");
        if (stream == null) throw new IllegalStateException("Missing injury audio manifest");
        Map<String, List<Clip>> result = new HashMap<>();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            for (var entry : JsonParser.parseReader(reader).getAsJsonArray()) {
                var json = entry.getAsJsonObject();
                String id = json.get("event").getAsString();
                int duration = json.get("durationTicks").getAsInt();
                if (duration < 1) throw new IllegalStateException("Invalid injury duration: " + id);
                String key = json.get("voice").getAsString() + "/" + json.get("category").getAsString();
                result.computeIfAbsent(key, ignored -> new ArrayList<>()).add(new Clip(id,
                        SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("abjection", id)), duration));
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read injury audio manifest", exception);
        }
        result.replaceAll((key, value) -> List.copyOf(value));
        return Map.copyOf(result);
    }
}
