package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.resources.Identifier;

/** Inventory and procedure models share one small cloth, metal and enamel atlas. */
final class FieldSupplies {
    static final Identifier ATLAS = Identifier.fromNamespaceAndPath("abjection", "textures/gui/field/supplies.png");
    private static final ModelPart GAUZE = roll(false), DRESSING = roll(true);
    private static final ModelPart SPRAYER = InventoryScene.bake(CubeListBuilder.create()
            .texOffs(32, 0).addBox(-3, 6, -2, 6, 1, 4)
            .texOffs(0, 0).addBox(-3.5f, -2, -2.5f, 7, 8, 5)
            .texOffs(32, 0).addBox(-2.5f, -3, -2, 5, 1, 4)
            .texOffs(32, 32).addBox(-2, -4.5f, -1.5f, 4, 1.5f, 3)
            .texOffs(64, 32).addBox(-1, -6, -1, 2, 1.5f, 2)
            .texOffs(0, 32).addBox(-2.5f, -7, -1.5f, 5, 1, 3)
            .texOffs(32, 32).addBox(-1, -8, -1, 2, 1, 2)
            .texOffs(0, 32).addBox(-3.6f, -.8f, -2.7f, 7.2f, 5.5f, 5.4f)
            .texOffs(32, 32).addBox(-3.65f, 3.7f, -2.75f, 7.3f, .6f, 5.5f)
            .texOffs(0, 0).addBox(-.55f, -.1f, -2.97f, 1.1f, 3.3f, .3f)
            .texOffs(0, 0).addBox(-1.65f, 1, -3, 3.3f, 1.1f, .35f));
    private static final ModelPart SPLINT = InventoryScene.bake(CubeListBuilder.create()
            .texOffs(0, 64).addBox(-3.6f, -7, -1.25f, 3, 14, 2.5f)
            .texOffs(0, 64).addBox(.6f, -7, -1.25f, 3, 14, 2.5f)
            .texOffs(32, 0).addBox(-4, -5, -1.6f, 8, 2.2f, 3.2f)
            .texOffs(0, 0).addBox(-4, 2.8f, -1.6f, 8, 2.2f, 3.2f));
    private static final ModelPart TOURNIQUET = InventoryScene.bake(CubeListBuilder.create()
            .texOffs(96, 0).addBox(-4.5f, -5, -2, 9, 10, 4)
            .texOffs(64, 0).addBox(-3.5f, -6, -1.6f, 7, 12, 3.2f)
            .texOffs(64, 0).addBox(-5, -2, -2.5f, 10, 4, 5)
            .texOffs(96, 32).addBox(-5.5f, -4, -2.3f, 3, 3, 4.6f)
            .texOffs(64, 32).addBox(-7, -.6f, -3.6f, 14, 1.2f, 1.2f)
            .texOffs(96, 0).addBox(-1, -1.5f, -4, 2, 3, 2));

    private FieldSupplies() {}

    static ModelPart model(Identifier id) {
        if (id == null || !id.getNamespace().equals("abjection")) return null;
        return switch (id.getPath()) {
            case "bandage" -> GAUZE;
            case "pressure_dressing" -> DRESSING;
            case "antiseptic" -> SPRAYER;
            case "splint" -> SPLINT;
            case "tourniquet" -> TOURNIQUET;
            default -> null;
        };
    }

    private static ModelPart roll(boolean pressure) {
        var boxes = CubeListBuilder.create();
        int light = pressure ? 64 : 0, shade = light + 32;
        // Stepped cylinder along Z. The central bore is open all the way through.
        for (int side : new int[]{-1, 1}) {
            boxes.texOffs(shade, 0).addBox(-3, side < 0 ? -6 : 5, -4, 6, 1, 8);
            boxes.texOffs(light, 0).addBox(-4.5f, side < 0 ? -5 : 4, -4, 9, 1, 8);
            boxes.texOffs(light, 0).addBox(-5.5f, side < 0 ? -4 : 2, -4, 11, 2, 8);
            boxes.texOffs(light, 0).addBox(side < 0 ? -6 : 2, -2, -4, 4, 4, 8);
            boxes.texOffs(0, 64).addBox(-2, side < 0 ? -2 : 1.5f, -3.8f, 4, .5f, 7.6f);
            boxes.texOffs(0, 64).addBox(side < 0 ? -2 : 1.5f, -1.5f, -3.8f, .5f, 3, 7.6f);
        }
        boxes.texOffs(shade, 0).addBox(5.6f, 1, -3.85f, .8f, 5, 7.7f)
                .texOffs(light, 0).addBox(4.2f, 5.7f, -3.9f, 2.3f, 1, 7.8f);
        if (pressure) boxes.texOffs(96, 32).addBox(5, 2, -1, 1.7f, 3, 2);
        return InventoryScene.bake(boxes);
    }
}
