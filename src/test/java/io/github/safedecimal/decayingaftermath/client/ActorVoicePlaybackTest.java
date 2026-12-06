package io.github.safedecimal.decayingaftermath.client;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActorVoicePlaybackTest {
    @Test void activeAndDelayedVoicesAreCancelledByActorRatherThanSharedEventName() {
        UUID collapsed = new UUID(1, 2), other = new UUID(3, 4);
        SoundInstance activeCollapsed = voice(), activeOther = voice(), delayedCollapsed = voice(), delayedOther = voice();
        var echoCollapsed = new DistortedEcho(activeCollapsed, null);
        var echoOther = new DistortedEcho(activeOther, null);
        var unrelated = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(
                Identifier.parse("abjection:heartbeat_monitor")), 1, 1);
        var actors = new IdentityHashMap<SoundInstance, UUID>();
        actors.put(activeCollapsed, collapsed); actors.put(delayedCollapsed, collapsed); actors.put(echoCollapsed, collapsed);
        actors.put(activeOther, other); actors.put(delayedOther, other); actors.put(echoOther, other);
        var cancelled = ActorVoicePlayback.cancelled(collapsed,
                List.of(activeCollapsed, activeOther, echoCollapsed, echoOther, unrelated),
                List.of(delayedCollapsed, delayedOther, echoCollapsed), actors::get);
        assertEquals(Set.of(activeCollapsed, delayedCollapsed, echoCollapsed), cancelled);
        assertEquals(activeCollapsed.getIdentifier(), activeOther.getIdentifier());
        assertFalse(cancelled.contains(activeOther));
        assertFalse(cancelled.contains(delayedOther));
        assertFalse(cancelled.contains(unrelated));
    }

    @Test void onlyActorVoicesAreSubjectToCancellationNotMedicalMonitorOrPhysicalProcedureSounds() {
        for (String path : new String[]{"player_scream", "stamina.insarabmale1.heavy.inhale_01",
                "injury.secarabfemale1.burn_death_01", "injury.secarabmale1.incapacitated_pain_07"})
            assertTrue(ActorVoicePlayback.isVoice(Identifier.parse("abjection:" + path)), path);
        for (String id : new String[]{"minecraft:entity.player.hurt", "another_mod:player_scream",
                "abjection:heartbeat", "abjection:heartbeat_monitor", "abjection:procedure_bandage"})
            assertFalse(ActorVoicePlayback.isVoice(Identifier.parse(id)), id);
        assertFalse(ActorVoicePlayback.isVoice(null));
    }

    private static SoundInstance voice() {
        return SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(
                Identifier.parse("abjection:injury.secarabmale1.incapacitated_pain_07")), 1, 1);
    }
}
