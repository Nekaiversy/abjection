package io.github.safedecimal.decayingaftermath.client;

import java.util.Set;
import net.minecraft.client.resources.sounds.SoundInstance;

/** Keep interface feedback and authored medical scores clear without exempting bodily or item sounds. */
public final class DepressionSoundPolicy {
    private static final Set<String> CLEAR_MEDICAL_CUES = Set.of(
            "thought_type", "text_ping", "heartbeat_monitor",
            "unconscious", "critical", "last_standing", "last_standing_drone",
            "brain_dying_music", "death_music", "pain_drone", "dying_drone",
            "exhausted_drone", "tired_drone", "afterlife_lobby_time", "afterlife_airport_lounge",
            "afterlife_bossa_antigua", "afterlife_leopard_print_elevator",
            "afterlife_george_street_shuffle", "afterlife_depression");

    private DepressionSoundPolicy() {}

    public static boolean affected(SoundInstance sound) {
        if (sound instanceof DistortedEcho echo) return affected(echo.original());
        if (sound == null || sound instanceof MedicalMusicSound) return false;
        var id = sound.getIdentifier();
        if (id == null) return false;
        String path = id.getPath();
        if (path.startsWith("ui.") || path.startsWith("ui/")) return false;
        return !id.getNamespace().equals("abjection") || !CLEAR_MEDICAL_CUES.contains(path);
    }

    /** The original timed voice must finish on the server's manifest clock; its echo may detune. */
    public static boolean detunesPitch(SoundInstance sound) {
        if (!affected(sound)) return false;
        if (sound instanceof DistortedEcho) return true;
        var id = sound.getIdentifier();
        if (!id.getNamespace().equals("abjection")) return true;
        String path = id.getPath();
        return !path.startsWith("injury.") && !path.startsWith("stamina.") && !path.equals("player_scream");
    }
}
