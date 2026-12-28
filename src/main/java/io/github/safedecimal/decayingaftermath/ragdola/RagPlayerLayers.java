package io.github.safedecimal.decayingaftermath.ragdola;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Skin and armor cubes share a center. Only the outermost visible layer touches the ground. */
public record RagPlayerLayers(int start, PlayerModelPart layer, EquipmentSlot armor, boolean leggings) {
    public static final float ARMOR = 1f, LEGGINGS = .5f;

    public static RagPlayerLayers of(String name, BodyPart part) {
        int start = name.endsWith("hand") || name.endsWith("foot") ? 10 :
                name.endsWith("lower_arm") || name.endsWith("shin") || name.equals("lower_torso") ? 6 : 0;
        var layer = switch (part) {
            case HEAD -> PlayerModelPart.HAT;
            case TORSO -> PlayerModelPart.JACKET;
            case LEFT_ARM -> PlayerModelPart.LEFT_SLEEVE;
            case RIGHT_ARM -> PlayerModelPart.RIGHT_SLEEVE;
            case LEFT_LEG -> PlayerModelPart.LEFT_PANTS_LEG;
            case RIGHT_LEG -> PlayerModelPart.RIGHT_PANTS_LEG;
        };
        EquipmentSlot armor = switch (part) {
            case HEAD -> EquipmentSlot.HEAD;
            case TORSO -> EquipmentSlot.CHEST;
            case LEFT_ARM, RIGHT_ARM -> start == 0 ? EquipmentSlot.CHEST : null;
            case LEFT_LEG, RIGHT_LEG -> start > 0 ? EquipmentSlot.FEET : null;
        };
        return new RagPlayerLayers(start, layer, armor, part.isLeg() || name.equals("lower_torso"));
    }

    public float overlay() { return layer == PlayerModelPart.HAT ? .5f : .25f; }
    public boolean visible(int mounts) { return (mounts & (16 << layer.ordinal())) != 0; }

    private static boolean equipped(RagBody.Appearance look, EquipmentSlot slot) {
        if (slot == null) return false;
        var item = look.equipment().get(slot);
        var gear = item == null ? null : item.get(DataComponents.EQUIPPABLE);
        return gear != null && gear.assetId().isPresent();
    }

    double padding(Segment segment, RagBody.Appearance look) {
        double pixels = visible(look.mounts()) ? overlay() : 0;
        // Match the projecting rods, wraps and windlass drawn by RagPlayerMesh on injured limbs.
        if (segment.part().isLimb() && start < 10) {
            int care = look.care().get(segment.part().ordinal());
            if ((care & MedicalVisualPayload.FLAG_SPLINTED) != 0) pixels = Math.max(pixels, .65);
            if (start == 0 && (care & (MedicalVisualPayload.FLAG_BANDAGED | MedicalVisualPayload.FLAG_TOURNIQUET)) != 0)
                pixels = Math.max(pixels, .75);
        }
        if (leggings && equipped(look, EquipmentSlot.LEGS)) pixels = Math.max(pixels, LEGGINGS);
        if (equipped(look, armor)) pixels = Math.max(pixels, ARMOR);
        // The head is eight skin pixels deep. All other player segments are four.
        return pixels * segment.half().z / (segment.part() == BodyPart.HEAD ? 4 : 2);
    }
}
