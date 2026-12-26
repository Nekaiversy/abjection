package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.resources.Identifier;

/** The nine inventory stones and their contents share one depth buffer. */
public final class Hotbar3dRenderer {
    private static final Identifier SLATE = Identifier.fromNamespaceAndPath("abjection", "textures/gui/field/slate.png");
    private static final ModelPart[] ROCKS = new ModelPart[8];
    static {
        for (int i = 0; i < ROCKS.length; i++) ROCKS[i] = rock(i);
    }
    private Hotbar3dRenderer() {}

    private static ModelPart rock(int variant) {
        int u = variant % 2 * 64, v = variant / 2 * 32;
        int chip = variant % 4;
        return InventoryScene.bake(CubeListBuilder.create()
                .texOffs(u, v).addBox(-6, -1, -4.5f, 12, 3, 9)
                .texOffs(u, v + 13).addBox(-5.5f + chip % 2, -2, -3.5f, 10, 1, 7)
                .texOffs(u, v + 23).addBox(-5, 2, -3, 10, 1, 6)
                .texOffs(u + 44, v + 12).addBox(-7, -.45f, -3 + chip * .4f, 1, 2, 5)
                .texOffs(u + 44, v + 12).addBox(6, -.75f, -2 - chip * .45f, 1, 2, 5)
                .texOffs(u + 44, v + 22).addBox(-5 + chip * 2.25f, -.4f, -5.5f, 3, 2, 1));
    }

    public static void draw(GuiGraphicsExtractor g, int cx, int y, int step, int hover, int hidden) {
        var client = Minecraft.getInstance();
        var inv = client.player.getInventory();
        var group = new InventoryScene.Group(InventoryScene.Surface.HOTBAR);
        int left = cx - step * 5;
        double time = (System.nanoTime() % 4_000_000_000L) * (2 * Math.PI / 4_000_000_000L);
        for (int i = 0; i < 9; i++) {
            int x = step * (1 + i);
            boolean highlight = hover == 36 + i;
            boolean lit = highlight || inv.getSelectedSlot() == i;
            int index = i % 4 + (lit ? 4 : 0);
            group.model(ROCKS[index], SLATE, x, step * 1.26f, 0, step * .97f,
                    24, (i * 7 % 15) - 7, (i * 11 % 7) - 3);
            if (i + 36 != hidden) {
                float yaw = highlight ? 36 + 25 * (float)Math.sin(time) : (i % 2 == 0 ? 28 : -27);
                float roll = highlight ? -3 : i * 13 % 23 - 11;
                group.item(inv.getItem(i), x, step * (highlight ? .60f : .82f),
                        step * (highlight ? .91f : .79f), highlight ? 16 : 23, yaw, roll);
            }
        }
        group.render(g, left, y - step * 1.18f, step * 10, step * 1.76f);
        g.nextStratum();
        for (int i = 0; i < 9; i++) {
            int x = left + step * (1 + i);
            if (inv.getSelectedSlot() == i) g.fill(x - 5, y + step / 3, x + 5, y + step / 3 + 1, 0xFFFFD084);
            if (i + 36 != hidden && !inv.getItem(i).isEmpty())
                g.itemDecorations(client.font, inv.getItem(i), x - 8, y - 10);
        }
    }
}
