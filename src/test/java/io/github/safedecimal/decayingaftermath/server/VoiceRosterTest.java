package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.*;
import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VoiceRosterTest {
    @Test void distinctProfilesAndActorSpecificClips() {
        var roster = new VoiceRoster();
        var used = new HashSet<VoiceRoster.Profile>();
        var voices = new HashSet<String>();
        for (boolean female : new boolean[]{false, true}) {
            for (int i = 0; i < 128; i++) {
                var id = new UUID(female ? 1 : 0, i);
                var profile = roster.assign(id, female);
                assertTrue(used.add(profile));
                assertEquals(female, PlayerVoice.FEMALE.equals(profile.voice()));
                assertTrue(profile.pitch() >= .84 && profile.pitch() <= 1.16);
                assertEquals((int)Math.ceil(32d/profile.pitch()), profile.duration(32));
                if (!voices.add(profile.voice())) continue;
                for (var cue : InjuryVoiceState.Cue.values()) {
                    var clips = InjurySounds.clips(profile.voice(), cue);
                    assertFalse(clips.isEmpty());
                    for (var clip : clips) assertTrue(clip.id().startsWith("injury." + profile.voice() + "."));
                }
                for (var level : StaminaBreathing.Intensity.values()) for (var phase : StaminaBreathing.Phase.values()) {
                    var clips = StaminaSounds.playbackClips(profile.voice(), new StaminaBreathing.Breath(level, phase));
                    assertFalse(clips.isEmpty());
                    for (var clip : clips) assertTrue(clip.id().startsWith("stamina." + profile.voice() + "."));
                }
            }
        }
        assertEquals(6, voices.size());
    }

    @Test void collidingPreferencesUseFreeRecordingsAndNeverMoveAnotherActor() {
        var roster = new VoiceRoster();
        var voices = new HashSet<String>();
        var a = new UUID(0,14);
        var b = UUID.fromString("95c03283-568b-48bb-b407-675a46cdd57e");
        assertEquals(PlayerVoice.forPlayer(a,false), PlayerVoice.forPlayer(b,false));
        var first = roster.assign(a,false);
        var second = roster.assign(b,false);
        for (var id : new UUID[]{a,b,new UUID(0,1),new UUID(0,2),new UUID(0,3)})
            assertTrue(voices.add(roster.assign(id,false).voice()));
        assertEquals(PlayerVoice.FEMALE, roster.assign(a,true).voice());
        assertSame(second, roster.assign(b,false));
        roster.disconnect(a);
        assertEquals(first, roster.assign(a,false));
        assertSame(second, roster.assign(b,false));
    }
}
