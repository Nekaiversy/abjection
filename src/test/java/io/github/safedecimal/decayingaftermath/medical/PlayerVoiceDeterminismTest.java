package io.github.safedecimal.decayingaftermath.medical;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerVoiceDeterminismTest {
    @Test
    void maleRosterOrderIsStableAndFemaleVoiceIsShared() {
        assertEquals(List.of("insarabmale1", "insarabmale2", "insmercmale1",
                "secamericanmale1", "secarabmale1"), PlayerVoice.MALE);
        assertThrows(UnsupportedOperationException.class, () -> PlayerVoice.MALE.add("unexpected"));

        var uuids = List.of(new UUID(0, 0), new UUID(0, 1), new UUID(0, 2),
                new UUID(0, 10), new UUID(0, 14), UUID.fromString("95c03283-568b-48bb-b407-675a46cdd57e"));
        var expectedMaleVoices = List.of("secarabmale1", "insarabmale2", "insarabmale1",
                "insmercmale1", "secamericanmale1", "secamericanmale1");

        for (int index = 0; index < uuids.size(); index++) {
            UUID player = uuids.get(index);
            String expected = expectedMaleVoices.get(index);
            assertEquals(expected, PlayerVoice.forPlayer(player, false));
            for (int repeat = 0; repeat < 20; repeat++) {
                assertEquals(expected, PlayerVoice.forPlayer(UUID.fromString(player.toString()), false));
                assertEquals(PlayerVoice.FEMALE, PlayerVoice.forPlayer(player, true));
            }
        }
    }

    @Test
    void everyMaleChoiceIsReachableAcrossStablePlayerIds() {
        var seen = new HashSet<String>();
        for (long id = 0; id < 1_000; id++) {
            String voice = PlayerVoice.forPlayer(new UUID(0, id), false);
            assertTrue(PlayerVoice.MALE.contains(voice), "Unexpected male voice: " + voice);
            seen.add(voice);
        }
        assertEquals(new HashSet<>(PlayerVoice.MALE), seen);
    }

    @Test
    void femaleChoiceDoesNotDependOnUuidAndNullUuidIsRejected() {
        for (UUID player : List.of(new UUID(0, 0), new UUID(0, 1), UUID.randomUUID())) {
            assertEquals(PlayerVoice.FEMALE, PlayerVoice.forPlayer(player, true));
        }
        assertThrows(NullPointerException.class, () -> PlayerVoice.forPlayer(null, false));
        assertThrows(NullPointerException.class, () -> PlayerVoice.forPlayer(null, true));
    }
}
