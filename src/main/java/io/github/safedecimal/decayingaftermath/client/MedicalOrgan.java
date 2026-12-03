package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Organs shown inside the front-view body in the medical inventory. The model
 * does not have a separate damage value for every organ, so each tooltip names
 * the whole-body measurement that currently describes that organ's function.
 */
public enum MedicalOrgan {
    BRAIN("brain", BodyPart.HEAD),
    HEART("heart", BodyPart.TORSO),
    LEFT_LUNG("left_lung", BodyPart.TORSO),
    RIGHT_LUNG("right_lung", BodyPart.TORSO),
    LIVER("liver", BodyPart.TORSO),
    STOMACH("stomach", BodyPart.TORSO),
    PANCREAS("pancreas", BodyPart.TORSO),
    LEFT_KIDNEY("left_kidney", BodyPart.TORSO),
    RIGHT_KIDNEY("right_kidney", BodyPart.TORSO),
    INTESTINES("intestines", BodyPart.TORSO);

    private final String id;
    private final BodyPart part;

    MedicalOrgan(String id, BodyPart part) {
        this.id = id;
        this.part = part;
    }

    public String id() { return id; }
    public BodyPart part() { return part; }

    public String titleKey() { return "abjection.organ." + id + ".title"; }
    public String descriptionKey() { return "abjection.organ." + id + ".description"; }

    /** Tooltip content is deliberately built from current snapshot values. */
    public List<Component> tooltip(BodySnapshot body) {
        var lines = new java.util.ArrayList<Component>();
        lines.add(Component.translatable(titleKey()).withColor(0x72E8BC));
        lines.add(Component.translatable(descriptionKey()).withColor(0xAAB8AE));
        lines.add(Component.translatable("abjection.organ.part",
                Component.translatable(part.translationKey())));
        switch (this) {
            case BRAIN -> {
                lines.add(Component.translatable("abjection.organ.measure.brain",
                        Math.round(body.brainHealth() * 100), Math.round(body.consciousness() * 100)));
            }
            case HEART -> {
                boolean noPulse = body.cardiacArrest() || body.mode() == BodySnapshot.Mode.DEAD || body.bpm() <= 0;
                String rhythm = noPulse
                        ? "abjection.organ.rhythm.arrest"
                        : body.racingHeart() ? "abjection.organ.rhythm.unstable" : "abjection.organ.rhythm.stable";
                lines.add(Component.translatable("abjection.organ.measure.heart", noPulse ? 0 : Math.round(body.bpm()),
                        Component.translatable(rhythm)));
            }
            case LEFT_LUNG, RIGHT_LUNG -> lines.add(Component.translatable("abjection.organ.measure.lungs",
                    Math.round(body.survival().lungFunction() * 100), Math.round(body.oxygen() * 100),
                    MedicalPhysiology.respiratoryRate(body)));
            case LIVER -> lines.add(Component.translatable("abjection.organ.measure.liver",
                    Math.round(body.survival().toxin() * 100)));
            case STOMACH -> lines.add(Component.translatable("abjection.organ.measure.stomach",
                    Math.round(body.survival().nutrition() * 100), Math.round(body.survival().nausea() * 100)));
            case PANCREAS -> lines.add(Component.translatable("abjection.organ.measure.pancreas",
                    Math.round(body.energy() * 100)));
            case LEFT_KIDNEY, RIGHT_KIDNEY -> lines.add(Component.translatable("abjection.organ.measure.kidneys",
                    Math.round(body.survival().hydration() * 100), Math.round(body.survival().toxin() * 100)));
            case INTESTINES -> lines.add(Component.translatable("abjection.organ.measure.intestines",
                    Math.round(body.survival().gutInfection() * 100), Math.round(body.survival().nutrition() * 100)));
        }
        var parent = body.part(part);
        lines.add(Component.translatable("abjection.organ.parent_condition", Math.round(parent.integrity() * 100)));
        return List.copyOf(lines);
    }
}
