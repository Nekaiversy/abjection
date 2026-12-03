package io.github.safedecimal.decayingaftermath.client;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.medical.*;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MedicalAnatomyUiTest {
    @Test void muscleTooltipUsesLocalDamageAndFatigueInsteadOfWholeBodyEnergy() {
        var organs=OrganSnapshot.healthy().withMuscle(BodyPart.LEFT_ARM,.42f,.6f);
        var base=new BodyModel().snapshot();
        var body=new BodySnapshot(1,1,1,0,0,72,BodySnapshot.Mode.CONSCIOUS,1,1,1,
                base.parts(),base.survival().withOrgans(organs));
        var left=MedicalInventoryScreen.muscleTooltip(BodyPart.LEFT_ARM,body);
        assertTrue(left.contains(Component.translatable("abjection.muscle.condition",42)));
        assertTrue(left.contains(Component.translatable("abjection.muscle.fatigue",60)));
        assertTrue(left.contains(Component.translatable("abjection.muscle.function",26)));
        var right=MedicalInventoryScreen.muscleTooltip(BodyPart.RIGHT_ARM,body);
        assertTrue(right.contains(Component.translatable("abjection.muscle.condition",100)));
        assertTrue(right.contains(Component.translatable("abjection.muscle.fatigue",0)));
    }

    @Test void loadReadoutDistinguishesComfortableCapacityFromMaximumLoad() {
        var body=new BodyModel().snapshot();
        var lines=MedicalInventoryScreen.loadTooltip(body);
        assertTrue(lines.contains(Component.translatable("abjection.load.comfortable","120.0")));
        assertTrue(lines.contains(Component.translatable("abjection.load.maximum","240.0")));
        assertTrue(lines.contains(Component.translatable("abjection.inventory.strength",100)));
    }

    @Test void muscleAndWeightTooltipsAreLocalizedInBothLanguages() throws Exception {
        for(String locale:new String[]{"en_us","ru_ru"})try(var stream=getClass().getResourceAsStream("/assets/abjection/lang/"+locale+".json")) {
            assertNotNull(stream);
            var json=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            for(String key:new String[]{"muscle.title","muscle.condition","muscle.fatigue","muscle.function",
                    "muscle.function.arm","muscle.function.leg","muscle.function.head","muscle.function.torso",
                    "muscle.absent","muscle.recovery","inventory.load","inventory.strength","load.title",
                    "load.current","load.comfortable","load.maximum","load.effect","tooltip.mass"}) {
                assertTrue(json.has("abjection."+key),locale+": "+key);
                assertFalse(json.get("abjection."+key).getAsString().isBlank());
            }
        }
    }
}
