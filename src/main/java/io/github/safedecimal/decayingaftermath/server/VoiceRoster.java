package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.PlayerVoice;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One stable recording/pitch pair per connected actor. Only touched on the server thread. */
final class VoiceRoster {
    record Profile(String voice, float pitch) {
        int duration(int ticks) { return (int) Math.ceil(ticks / (double) pitch); }
    }

    private final Map<UUID, Profile> active = new HashMap<>();

    Profile assign(UUID actor, boolean female) {
        Profile current = active.get(actor);
        if (current != null && current.voice().equals(PlayerVoice.FEMALE) == female) return current;
        var voices = female ? List.of(PlayerVoice.FEMALE) : PlayerVoice.MALE;
        int start = voices.indexOf(PlayerVoice.forPlayer(actor, female));
        var taken = new HashSet<>(active.values());
        // Exhaust distinct recordings before reusing one. Fill the largest pitch gaps first.
        for (int layer = 0; ; layer++) {
            float pitch = pitch(layer);
            for (int i = 0; i < voices.size(); i++) {
                var candidate = new Profile(voices.get((start + i) % voices.size()), pitch);
                if (taken.add(candidate)) {
                    active.put(actor, candidate);
                    return candidate;
                }
            }
        }
    }

    private static float pitch(int layer) {
        if (layer == 0) return 1f;
        int steps = Integer.highestOneBit(layer + 1);
        int index = layer + 1 - steps;
        return 1f + .16f * ((2 * index + 1f) / steps - 1f);
    }

    void disconnect(UUID actor) { active.remove(actor); }
    void clear() { active.clear(); }
}
