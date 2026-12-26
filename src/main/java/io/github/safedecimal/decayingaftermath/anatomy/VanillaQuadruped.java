package io.github.safedecimal.decayingaftermath.anatomy;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.cow.CowVariant;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.pig.PigVariant;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Creeper;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.TORSO;

/** Vanilla model pixels measured up from the feet and forward from the body origin.
 * Calves and lambs have their own meshes, with age already accounted for in their dimensions. */
final class VanillaQuadruped {
    private VanillaQuadruped() {}

    static boolean build(MobPose pose) {
        var type = pose.entity.getType();
        if (type == EntityTypes.PIG && pose.entity instanceof Pig pig) {
            pig(pose,pig);
        } else if (type == EntityTypes.COW || type == EntityTypes.MOOSHROOM) {
            cow(pose);
        } else if (type == EntityTypes.SHEEP && pose.entity instanceof Sheep sheep) {
            sheep(pose, sheep);
        } else if (type == EntityTypes.CREEPER && pose.entity instanceof Creeper creeper) {
            creeper(pose, creeper);
        } else return false;
        return true;
    }

    private static void pig(MobPose pose, Pig pig) {
        if (pig.isBaby()) {
            pose.pixelBox("body", TORSO, -1, 0, 5, -.5, 7, 6, 9);
            pose.pixelHead(5, 2, 2, 2.495, 7.05, 6.05, 7.04);
            pose.pixelLegs(2.5, 2, 3, -4, 2, 2, 2);
        } else {
            int coat = pig.getVariant().value().modelAndTexture().model() == PigVariant.ModelType.COLD ? 1 : 0;
            pose.pixelBox("body", TORSO, -1, 0, 10, 0, 10+coat, 8+coat, 16+coat);
            pose.pixelHead(12, 6, 0, 4.5, 8, 8, 9);
            pose.pixelLegs(3, 6, 5, -7, 4, 6, 4);
        }
    }

    private static void cow(MobPose pose) {
        if (pose.entity.isBaby()) {
            pose.pixelBox("body", TORSO, -1, 0, 9, 0, 8, 6, 12);
            pose.pixelHead(10.431, 5.1667, 2.069, 2.8333, 8, 7, 6);
            pose.pixelLegs(2.5, 6, 3.5, -3.5, 3, 6, 3);
            return;
        }
        var model = pose.entity instanceof Cow cow ? cow.getVariant().value().modelAndTexture().model()
                : CowVariant.ModelType.NORMAL;
        // Include the udder in the torso and the muzzle and horns in the rotating head.
        if (model == CowVariant.ModelType.COLD) {
            pose.pixelBox("body", TORSO, -1, 0, 16.75, -1, 13, 11.5, 19);
            pose.pixelHead(20, 8, 0, 4, 12, 8, 8);
        } else {
            pose.pixelBox("body", TORSO, -1, 0, 16.5, -1, 12, 11, 18);
            pose.pixelHead(20, 8, .5, 3.5, model == CowVariant.ModelType.WARM ? 16 : 10, 9, 7);
        }
        pose.pixelLegs(4, 12, 5, -7, 4, 12, 4);
    }

    private static void sheep(MobPose pose, Sheep sheep) {
        double drop = 9 * sheep.getHeadEatPositionScale(pose.partial) * sheep.getAgeScale();
        if (sheep.isBaby()) {
            pose.pixelBox("body", TORSO, -1, 0, 7, -.5, 6, 4, 9);
            pose.pixelHead(8.5 - drop, 2.5, 2, 1, 5, 5, 5);
            pose.pixelLegs(2, 5, 2, -3, 2, 5, 2);
        } else if (sheep.isSheared()) {
            pose.pixelBox("body", TORSO, -1, 0, 15, 0, 8, 6, 16);
            pose.pixelHead(18 - drop, 8, 1, 2, 6, 6, 8);
            pose.pixelLegs(3, 12, 5, -7, 4, 12, 4);
        } else {
            // Fleece expands the trunk by 1.75 px per face but leaves the muzzle exposed.
            pose.pixelBox("body", TORSO, -1, 0, 15, 0, 11.5, 9.5, 19.5);
            pose.pixelHead(18 - drop, 8, 1, 1.7, 7.2, 7.2, 8.6);
            pose.pixelLegs(3, 12, 5, -7, 5, 12, 5);
        }
    }

    private static void creeper(MobPose pose, Creeper creeper) {
        // Match the renderer's swelling and pulse. The charged aura is not a physical layer.
        float swell = creeper.getSwelling(pose.partial);
        if (!Float.isFinite(swell)) swell = 0;
        double pulse = 1 + Mth.sin(swell * 100) * swell * .01;
        double growth = Math.clamp(swell, 0f, 1f);
        growth *= growth;
        growth *= growth;
        double width = (1 + growth * .4) * pulse;
        double height = (1 + growth * .1) / pulse;
        pose.pixelBox("body", TORSO, -1, 0, 12 * height, 0, 8 * width, 12 * height, 4 * width);
        pose.pixelHead(18 * height, 0, 4 * height, 0, 8 * width, 8 * height, 8 * width);
        pose.pixelLegs(2 * width, 6 * height, 4 * width, -4 * width, 4 * width, 6 * height, 4 * width);
    }
}
