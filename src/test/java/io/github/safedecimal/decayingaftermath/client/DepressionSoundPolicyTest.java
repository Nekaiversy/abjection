package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DepressionSoundPolicyTest {
    @Test void interfaceEventsStayClearAcrossNamespaces() {
        for (String id : new String[]{"minecraft:ui.button.click", "minecraft:ui.toast.in",
                "minecraft:ui.toast.challenge_complete", "another_mod:ui/click",
                "another_mod:ui.menu.open", "abjection:thought_type", "abjection:text_ping"}) {
            assertFalse(DepressionSoundPolicy.affected(sound(id)), id);
            assertFalse(DepressionSoundPolicy.detunesPitch(sound(id)), id);
        }
    }

    @Test void medicalSoundtracksAndMonitorStayClearRegardlessOfPlaybackClass() {
        for (String path : new String[]{"heartbeat_monitor", "critical", "unconscious", "last_standing",
                "last_standing_drone", "brain_dying_music", "death_music", "pain_drone", "dying_drone",
                "exhausted_drone", "tired_drone", "afterlife_lobby_time", "afterlife_airport_lounge",
                "afterlife_bossa_antigua", "afterlife_leopard_print_elevator",
                "afterlife_george_street_shuffle", "afterlife_depression"}) {
            var original = sound("abjection:" + path);
            assertFalse(DepressionSoundPolicy.affected(original), path);
            assertFalse(DepressionSoundPolicy.affected(new DistortedEcho(original, null)), path);
            assertFalse(DepressionSoundPolicy.detunesPitch(original), path);
            assertFalse(DepressionSoundPolicy.detunesPitch(new DistortedEcho(original, null)), path);
        }
    }

    @Test void physicalSoundsStillDistortEvenWhenTheProcedureUsesForUiPlayback() {
        for (String path : new String[]{"heartbeat", "heartbeat_heavy", "procedure_spray", "procedure_bandage",
                "procedure_syringe", "procedure_syringe_loop", "procedure_syringe_fail", "procedure_splint",
                "cu_aedstart", "cu_aedanalyze", "cu_aedfail", "cu_aedcharge", "cu_manualdefib",
                "stomach_growl", "player_scream", "amputation", "ragdoll_impact",
                "stamina.insarabmale1.heavy.inhale_01", "injury.insarabmale1.burn_pain_01"}) {
            var original = sound("abjection:" + path);
            assertTrue(original.isRelative(), path);
            assertTrue(DepressionSoundPolicy.affected(original), path);
            assertTrue(DepressionSoundPolicy.affected(new DistortedEcho(original, null)), path);
        }
    }

    @Test void worldAndItemAudioHaveNoBlanketNamespaceOrRelativeExemption() {
        for (String id : new String[]{"minecraft:ambient.cave", "minecraft:block.stone.break",
                "minecraft:item.bottle.fill", "minecraft:entity.player.hurt", "another_mod:heartbeat_monitor",
                "another_mod:death_music", "abjection:new_physical_sound"}) {
            assertTrue(DepressionSoundPolicy.affected(sound(id)), id);
            assertTrue(DepressionSoundPolicy.detunesPitch(sound(id)), id);
        }
        assertFalse(DepressionSoundPolicy.affected(null));
        assertFalse(DepressionSoundPolicy.detunesPitch(null));
    }

    @Test void timedVoiceOriginalsKeepManifestDurationWhileTheirEchoesStillDetune() {
        for (String path : new String[]{"player_scream", "stamina.insarabmale1.heavy.inhale_01",
                "stamina.secarabfemale1.light.exhale_01", "injury.insarabmale1.burn_pain_01",
                "injury.secarabfemale1.burn_death_01", "injury.secarabmale1.incapacitated_pain_07"}) {
            var original = sound("abjection:" + path);
            var echo = new DistortedEcho(original, null);
            assertTrue(DepressionSoundPolicy.affected(original), path);
            assertFalse(DepressionSoundPolicy.detunesPitch(original), path);
            assertTrue(DepressionSoundPolicy.affected(echo), path);
            assertTrue(DepressionSoundPolicy.detunesPitch(echo), path);
        }
        for (String path : new String[]{"heartbeat", "heartbeat_heavy", "procedure_syringe_loop",
                "procedure_bandage", "cu_manualdefib", "stomach_growl"}) {
            assertTrue(DepressionSoundPolicy.detunesPitch(sound("abjection:" + path)), path);
        }
        assertTrue(DepressionSoundPolicy.detunesPitch(sound("another_mod:player_scream")));
    }

    private static SoundInstance sound(String id) {
        return SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(Identifier.parse(id)), 1, 1);
    }
}
