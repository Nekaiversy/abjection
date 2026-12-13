package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Shared by the local inventory and both patient views. All measurements belong to the inspected body. */
final class CriticalInjury {
    static final float CRITICAL = .30f;
    private static final float HEAVY_BLEED = .20f, INTERNAL_BLEED = .08f, SEVERE_INFECTION = .75f, SEVERE_BURN = .70f;
    static final int RED = 0xFFFF3636, WHITE = 0xFFFFFFFF;
    private static final MedicalOrgan[] ORGANS = MedicalOrgan.values();
    private CriticalInjury() {}

    record Flash(int color, boolean marker) {
        static Flash at(long nanos) {
            long phase = Math.floorMod(nanos, 1_000_000_000L);
            return new Flash(phase < 500_000_000L ? RED : WHITE, phase % 500_000_000L < 320_000_000L);
        }
    }

    static boolean organ(BodySnapshot body, MedicalOrgan organ) {
        return organ.condition(body) <= CRITICAL || organ == MedicalOrgan.HEART
                && (body.cardiacArrest() || body.survival().organs().cardiacFunction() < .45f);
    }

    static boolean muscle(BodySnapshot body, BodyPart part) {
        return !body.part(part).amputated() && body.survival().organs().muscleCondition(part) <= CRITICAL;
    }

    private static boolean severeBleeding(BodySnapshot.PartSnapshot wound) {
        return wound.bleeding() > HEAVY_BLEED || wound.amputated() && wound.bleeding() > .08f;
    }

    static boolean part(BodySnapshot body, BodyPart part) {
        var wound = body.part(part);
        if (severeBleeding(wound) || wound.internalBleeding() > INTERNAL_BLEED || wound.infection() > SEVERE_INFECTION
                || wound.burn() >= SEVERE_BURN) return true;
        // A healed stump has no muscle left to monitor.
        if (wound.amputated()) return false;
        if (wound.integrity() <= CRITICAL || muscle(body, part)) return true;
        if (part == BodyPart.TORSO && body.survival().lungFunction() <= CRITICAL) return true;
        if (part.isVital()) for (var organ : ORGANS)
            if (organ.part() == part && organ(body, organ)) return true;
        return false;
    }

    static void warnings(List<Component> lines, BodySnapshot body, BodyPart part, int color) {
        if (!part(body, part)) return;
        var wound = body.part(part);
        int rgb = color & 0xFFFFFF;
        for (var organ : ORGANS) {
            if (organ.part() != part || !organ(body, organ)) continue;
            if (organ == MedicalOrgan.HEART && body.cardiacArrest())
                lines.add(Component.translatable("abjection.critical.arrest").withColor(rgb));
            else lines.add(Component.translatable("abjection.critical.organ",
                    Component.translatable(organ.titleKey()), Math.round(organ.condition(body) * 100)).withColor(rgb));
        }
        if (part == BodyPart.TORSO && body.survival().lungFunction() <= CRITICAL)
            lines.add(Component.translatable("abjection.critical.breathing").withColor(rgb));
        if (muscle(body, part)) lines.add(Component.translatable("abjection.critical.muscle",
                Math.round(body.survival().organs().muscleCondition(part) * 100)).withColor(rgb));
        if (!wound.amputated() && wound.integrity() <= CRITICAL)
            lines.add(Component.translatable("abjection.critical.tissue", Math.round(wound.integrity() * 100)).withColor(rgb));
        if (severeBleeding(wound)) lines.add(Component.translatable("abjection.critical.bleeding").withColor(rgb));
        if (wound.internalBleeding() > INTERNAL_BLEED) lines.add(Component.translatable("abjection.critical.internal").withColor(rgb));
        if (wound.infection() > SEVERE_INFECTION) lines.add(Component.translatable("abjection.critical.infection").withColor(rgb));
        if (wound.burn() >= SEVERE_BURN) lines.add(Component.translatable("abjection.critical.burn").withColor(rgb));
    }

    /** Pixel lettering fits the narrowest 12-pixel slim arm without depending on the player's font pack. */
    static void draw(GuiGraphicsExtractor graphics, MinecraftBodyLayout.Box box, Flash flash, boolean inspected) {
        int color = flash.color();
        if (!inspected) graphics.fill(box.x()+1, box.y()+1, box.x()+box.width()-1, box.y()+box.height()-1,
                0x48000000 | (color & 0xFFFFFF));
        MinecraftBodyRenderer.outline(graphics, box, color);
        if (!flash.marker()) return;
        int x = box.x() + box.width()/2, y = box.y() + box.height()/2;
        graphics.fill(x-6, y-5, x+6, y+5, inspected ? 0xA018080B : 0xEE18080B);
        for (int left = x-5; left <= x+3; left += 4) {
            graphics.fill(left, y-4, left+2, y+1, color);
            graphics.fill(left, y+2, left+2, y+4, color);
        }
    }
}
