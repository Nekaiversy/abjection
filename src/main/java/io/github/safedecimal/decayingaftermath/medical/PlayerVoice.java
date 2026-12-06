package io.github.safedecimal.decayingaftermath.medical;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** The order and salt are permanent: a reconnect or fresh body must keep the same voice. */
public final class PlayerVoice {
    public static final List<String> MALE = List.of("insarabmale1", "insarabmale2", "insmercmale1",
            "secamericanmale1", "secarabmale1");
    public static final String FEMALE = "secarabfemale1";

    private PlayerVoice() {}

    public static String forPlayer(UUID player, boolean female) {
        Objects.requireNonNull(player);
        if (female) return FEMALE;
        long value = player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 23)
                ^ 0x5374616d696e6156L;
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        value ^= value >>> 31;
        return MALE.get((int) Math.floorMod(value, (long) MALE.size()));
    }
}
