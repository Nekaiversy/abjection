package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.network.CoopActivityNetwork;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CoopActivityHudTest {
    @Test void treatmentFeedNamesTheMedicalSupplyAndBodyPart() {
        var entry=new CoopActivityNetwork.Entry("Helper",CoopActivityNetwork.TREATMENT,
                BodyPart.LEFT_ARM.ordinal(),TreatmentKind.BANDAGE.ordinal());
        assertEquals(Component.translatable("abjection.coop.activity.treatment",Component.literal("Helper"),
                Component.translatable("item.abjection.bandage"),Component.translatable("abjection.body.left_arm")),
                CoopActivityHud.message(entry));
    }

    @Test void dislocationReductionUsesItsOwnLocalizedActionInsteadOfGenericTreatment() {
        var entry=new CoopActivityNetwork.Entry("Helper",CoopActivityNetwork.TREATMENT,
                BodyPart.RIGHT_ARM.ordinal(),TreatmentKind.DISLOCATION_REDUCTION.ordinal());
        assertEquals(Component.translatable("abjection.coop.activity.dislocation",Component.literal("Helper"),
                Component.translatable("abjection.body.right_arm")),CoopActivityHud.message(entry));
        assertEquals("abjection.coop.activity.dislocation_item",
                CoopActivityHud.treatmentKey(TreatmentKind.DISLOCATION_REDUCTION));
    }

    @Test void inventoryCheckAndCprHaveDistinctLocalizedDescriptions() {
        assertEquals(Component.translatable("abjection.coop.activity.inventory",Component.literal("Helper")),
                CoopActivityHud.message(new CoopActivityNetwork.Entry("Helper",CoopActivityNetwork.INVENTORY,-1,-1)));
        assertEquals(Component.translatable("abjection.coop.activity.cpr",Component.literal("Helper")),
                CoopActivityHud.message(new CoopActivityNetwork.Entry("Helper",CoopActivityNetwork.CPR,-1,-1)));
    }
}
