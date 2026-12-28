package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import io.github.safedecimal.decayingaftermath.medical.OrganType;
import java.util.List;
import net.minecraft.network.chat.Component;

/** Synced individual organs shown inside the front-view medical body. */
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

    public float condition(BodySnapshot body) {
        return this == BRAIN ? body.brainHealth() : body.survival().organs().health(OrganType.valueOf(name()));
    }

    float puncture(BodySnapshot body) {
        return switch (this) {
            case LEFT_LUNG -> body.survival().organs().punctures().left();
            case RIGHT_LUNG -> body.survival().organs().punctures().right();
            default -> 0;
        };
    }

    float function(BodySnapshot body) {
        return condition(body) * (1 - puncture(body));
    }

    void addComplications(List<Component> lines, BodySnapshot body) {
        var s = body.survival();
        if (puncture(body) > 0) {
            lines.add(Component.translatable("abjection.organ.puncture", Math.round(function(body)*100)).withColor(0xFF8580));
            lines.add(Component.translatable("abjection.organ.drain").withColor(0xF5D2A1));
        }
        if (this == LIVER || this == LEFT_KIDNEY || this == RIGHT_KIDNEY) {
            lines.add(Component.translatable("abjection.organ.clearance",Math.round(s.organs().clearance()*100),
                    Math.round(s.organs().kidneyFunction()*100)));
            if (s.organs().clearance() <= .7f)
                lines.add(Component.translatable("abjection.organ.infection_risk").withColor(0xFF8580));
        }
    }

    /** Tooltip content is deliberately built from current snapshot values. */
    public List<Component> tooltip(BodySnapshot body) {
        var lines = new java.util.ArrayList<Component>();
        float health=condition(body);
        lines.add(Component.translatable(titleKey()).withColor(CriticalInjury.organ(body,this)?0xFF7979:health<.65f?0xEEC27C:0x72E8BC));
        lines.add(Component.translatable(descriptionKey()).withColor(0xAAB8AE));
        lines.add(Component.translatable("abjection.organ.part",
                Component.translatable(part.translationKey())));
        lines.add(Component.translatable("abjection.organ.condition", Math.round(health*100)));
        addComplications(lines,body);
        var organs=body.survival().organs();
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
                    Math.round(body.survival().ventilation() * 100), Math.round(body.oxygen() * 100),
                    MedicalPhysiology.respiratoryRate(body)));
            case LIVER -> lines.add(Component.translatable("abjection.organ.measure.liver",
                    Math.round(body.survival().toxin() * 100), Math.round(body.drug()*100)));
            case STOMACH -> lines.add(Component.translatable("abjection.organ.measure.stomach",
                    Math.round(organs.stomachFullness()*100), Math.round(body.survival().nausea() * 100)));
            case PANCREAS -> lines.add(Component.translatable("abjection.organ.measure.pancreas",
                    Math.round(organs.bloodGlucose()*100), Math.round(organs.glycogen()*100)));
            case LEFT_KIDNEY, RIGHT_KIDNEY -> lines.add(Component.translatable("abjection.organ.measure.kidneys",
                    Math.round(body.survival().hydration() * 100), Math.round(body.survival().toxin() * 100)));
            case INTESTINES -> lines.add(Component.translatable("abjection.organ.measure.intestines",
                    Math.round(body.survival().gutInfection() * 100), Math.round(organs.intestinalFood()*100),
                    Math.round(organs.intestinalWater()*100)));
        }
        var parent = body.part(part);
        lines.add(Component.translatable("abjection.organ.parent_condition", Math.round(parent.integrity() * 100)));
        return List.copyOf(lines);
    }
}
