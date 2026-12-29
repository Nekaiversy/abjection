package io.github.safedecimal.decayingaftermath.medical;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Exact clip durations, rather than a random sound-event variant, keep inhale and exhale separate. */
public final class StaminaSounds {
    public record Clip(String id, SoundEvent event, int durationTicks) {}
    private record Bank(Map<String, List<Clip>> all, Map<String, List<Clip>> playback) {}
    private static final Bank BANK = load();

    private StaminaSounds() {}

    public static List<Clip> clips(String voice, StaminaBreathing.Breath breath) {
        return BANK.all().getOrDefault(key(voice, breath.intensity().name(), breath.phase().name()), List.of());
    }

    private static String key(String voice, String intensity, String phase) {
        return (voice + "/" + intensity + "/" + phase).toLowerCase(Locale.ROOT);
    }

    /** Some voice packs contain byte-identical breaths. Each recording has just one playback owner. */
    public static List<Clip> playbackClips(String voice, StaminaBreathing.Breath breath) {
        return BANK.playback().getOrDefault(key(voice, breath.intensity().name(), breath.phase().name()), List.of());
    }

    private static Bank load() {
        record Entry(String group, Clip clip) {}
        Map<String, List<Entry>> recordings = new LinkedHashMap<>();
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
                var sound = new Clip(id, SoundEvent.createVariableRangeEvent(
                        Identifier.fromNamespaceAndPath("abjection", id)), duration);
                groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(sound);
                recordings.computeIfAbsent(clip.get("sha256").getAsString(), ignored -> new ArrayList<>())
                        .add(new Entry(key, sound));
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read stamina audio manifest", exception);
        }
        Map<String, List<Clip>> playback = new HashMap<>();
        for (var copies : recordings.values()) {
            // Balance each phase and intensity independently, retaining the manifest order for ties.
            var owner = copies.stream().min(java.util.Comparator.comparingInt(
                    e -> playback.getOrDefault(e.group(), List.of()).size())).orElseThrow();
            playback.computeIfAbsent(owner.group(), ignored -> new ArrayList<>()).add(owner.clip());
        }
        List<String> voices = new ArrayList<>(PlayerVoice.MALE);
        voices.add(PlayerVoice.FEMALE);
        for (String voice : voices) for (var intensity : StaminaBreathing.Intensity.values())
            for (var phase : StaminaBreathing.Phase.values()) {
                String key = key(voice, intensity.name(), phase.name());
                if (!playback.containsKey(key)) throw new IllegalStateException("Missing stamina clips: " + key);
            }
        groups.replaceAll((key, value) -> List.copyOf(value));
        playback.replaceAll((key, value) -> List.copyOf(value));
        return new Bank(Map.copyOf(groups), Map.copyOf(playback));
    }
}
