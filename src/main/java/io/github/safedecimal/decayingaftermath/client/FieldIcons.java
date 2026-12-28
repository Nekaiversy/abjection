package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Live depth-rendered previews. Use a different target for each icon visible in the same frame. */
final class FieldIcons {
    private FieldIcons() {}

    static void head(GuiGraphicsExtractor g, int x, int y, int size) {
        var player = Minecraft.getInstance().player;
        if (player != null) head(g, x, y, size, player.getSkin());
    }

    static void head(GuiGraphicsExtractor g, int x, int y, int size, PlayerSkin skin) {
        // A missing patient must never be represented by the helper's face.
        if (skin == null) return;
        var group = new InventoryScene.Group(InventoryScene.Surface.HEAD);
        var head = ProcedureModels.limb(BodyPart.HEAD, MedicalInventoryAppearance.slim(skin));
        group.model(head, skin.body().texturePath(), size * .5f, size * .5f, 0, size * 1.37f, 13, -24, 0);
        group.render(g, x, y, size, size);
    }

    static void sleep(GuiGraphicsExtractor g, int x, int y, int size) {
        item(g, InventoryScene.Surface.SLEEP, Items.STRAW_BED, x, y, size, .88f, 34, -55);
    }

    static void crafting(GuiGraphicsExtractor g, int x, int y, int size) {
        item(g, InventoryScene.Surface.CRAFT, Items.CRAFTING_TABLE, x, y, size, .82f, 27, -35);
    }

    static void load(GuiGraphicsExtractor g, int x, int y, int size) {
        item(g, InventoryScene.Surface.LOAD, SurvivalItems.BACKPACK, x, y, size, 1, 14, -27);
    }

    static void pack(GuiGraphicsExtractor g, int x, int y, int size) {
        item(g, InventoryScene.Surface.PACK, SurvivalItems.BACKPACK, x, y, size, 1, 14, -27);
    }

    static void briefcase(GuiGraphicsExtractor g, int mount, int x, int y) {
        var surface = switch(mount) {
            case io.github.safedecimal.decayingaftermath.server.ServerBriefcases.BACK -> InventoryScene.Surface.CASE_BACK;
            case io.github.safedecimal.decayingaftermath.server.ServerBriefcases.LEFT -> InventoryScene.Surface.CASE_LEFT;
            default -> InventoryScene.Surface.CASE_RIGHT;
        };
        item(g, surface, SurvivalItems.GMAN_BRIEFCASE, x, y, 17, .96f, 12, -18);
    }

    private static void item(GuiGraphicsExtractor g, InventoryScene.Surface surface, Item item, int x, int y,
                             int size, float fit, float pitch, float yaw) {
        var group = new InventoryScene.Group(surface);
        group.item(new ItemStack(item), size * .5f, size * .5f, size * fit, pitch, yaw, 0);
        group.render(g, x, y, size, size);
    }
}
