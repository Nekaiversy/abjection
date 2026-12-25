package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BriefcaseCargo;
import io.github.safedecimal.decayingaftermath.medical.BriefcaseMenu;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** A window onto one server-owned page. The menu sends separate counts for the single-item samples. */
public final class BriefcaseScreen extends AbstractContainerScreen<BriefcaseMenu> {
    private static final int[] BUTTON_X = {16, 36, 140, 160};
    private static final int PREVIEW_CENTER = 244;
    private final ItemStack preview = new ItemStack(SurvivalItems.GMAN_BRIEFCASE);
    private float rotation = -16, turn = 0;
    private long turnStart;
    private int capturedButton;
    private boolean rotating;
    private double pressX;

    public BriefcaseScreen(BriefcaseMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 308, 218);
    }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        FieldArt.backdrop(g, width, height);
        g.pose().pushMatrix();
        g.pose().translate(leftPos, topPos);
        FieldArt.panel(g, 0, 0, 176, imageHeight);
        FieldArt.panel(g, 180, 0, 128, imageHeight);
        for (Slot slot : menu.slots) {
            boolean active = slot.isActive();
            int style = slot.index < BriefcaseCargo.SIZE ? 0 : 2;
            FieldArt.tile(g, slot.x - 1, slot.y - 1, 18, style);
            if (!active) {
                int x = slot.x + 8, y = slot.y + 8;
                g.fill(x - 8, y - 8, x + 8, y + 8, 0xAD090E0C);
                g.outline(x - 3, y - 5, 6, 7, 0xFF59645E);
                g.fill(x - 4, y - 1, x + 4, y + 5, 0xFF59645E);
                g.fill(x - 1, y, x + 1, y + 3, 0xFF101915);
            } else if (slot.getItem().is(SurvivalItems.GMAN_BRIEFCASE)) {
                g.outline(slot.x - 1, slot.y - 1, 18, 18, FieldArt.AMBER);
            }
        }
        FieldArt.shadow(g, PREVIEW_CENTER, 123);
        var scene = new InventoryScene.Group(InventoryScene.Surface.GRIP);
        scene.item(preview, 60, 54, 105, 10, yaw(), 0);
        scene.render(g, 184, 22, 120, 110);
        g.pose().popMatrix();
    }

    @Override protected void extractLabels(GuiGraphicsExtractor g) {
        double x = g.mouseX() - leftPos, y = g.mouseY() - topPos;
        int hover = pageButton(x, y);
        for (int i = 0; i < BUTTON_X.length; i++) {
            int cx = BUTTON_X[i];
            boolean hot = hover == i && enabled(i);
            FieldArt.tile(g, cx - 9, 4, 18, hot ? 1 : 0);
            int color = !enabled(i) ? 0xFF5B6861 : hot ? FieldArt.OK : FieldArt.TEXT;
            int dir = i < 2 ? -1 : 1;
            for (int j = -3; j <= 3; j++) {
                int tip = cx + dir * (2 - Math.abs(j));
                g.fill(tip - 1, 13 + j, tip + 1, 14 + j, color);
            }
            if (i == 0 || i == 3) {
                int bar = cx + dir * 5;
                g.fill(bar - 1, 10, bar + 1, 17, color);
            }
        }
        centered(g, Component.translatable("abjection.briefcase.page", menu.page() + 1, menu.pageCount()),
                88, 9, 82, FieldArt.TEXT);
        g.text(font, playerInventoryTitle, 8, 122, FieldArt.MUTED, false);
        centered(g, title, PREVIEW_CENTER, 10, 112, FieldArt.TEXT);
        boolean flip = overPreview(x, y);
        FieldArt.label(g, 188, 133, 112, 19);
        FieldArt.icon(g, FieldArt.ROTATE, 191, 134);
        centered(g, Component.translatable("abjection.briefcase.flip"), 252, 139, 84, flip ? FieldArt.OK : FieldArt.TEXT);
        centered(g, Component.translatable("abjection.briefcase.limit", BriefcaseCargo.LIMIT),
                PREVIEW_CENTER, 158, 112, FieldArt.AMBER);
        g.fill(190, 171, 298, 172, 0x604F6759);
        centered(g, Component.translatable("abjection.briefcase.stack"), PREVIEW_CENTER, 177, 112, FieldArt.MUTED);
        centered(g, Component.translatable("abjection.briefcase.one"), PREVIEW_CENTER, 189, 112, FieldArt.MUTED);
        centered(g, Component.translatable("abjection.briefcase.move"), PREVIEW_CENTER, 201, 112, FieldArt.MUTED);
    }

    private void centered(GuiGraphicsExtractor g, Component label, int x, int y, int width, int color) {
        float scale = Math.min(1, width / (float)Math.max(1, font.width(label)));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, label, -font.width(label) / 2, 0, color, false);
        g.pose().popMatrix();
    }

    @Override protected void extractSlots(GuiGraphicsExtractor g) {
        super.extractSlots(g);
        for (int i = 0; i < BriefcaseCargo.SIZE; i++) {
            Slot slot = menu.getSlot(i);
            int count = menu.count(i);
            if (count <= 1 || !slot.hasItem()) continue;
            String label = Integer.toString(count);
            int width = font.width(label);
            float scale = Math.min(1, 16f / width);
            g.pose().pushMatrix();
            g.pose().translate(leftPos + slot.x + 16, topPos + slot.y + 16);
            g.pose().scale(scale, scale);
            g.fill(-width, -9, 1, 1, 0xAE0B1410);
            g.text(font, label, -width, -8, count == BriefcaseCargo.LIMIT ? FieldArt.AMBER : FieldArt.TEXT, false);
            g.pose().popMatrix();
        }
    }

    private static int pageButton(double x, double y) {
        if (y >= 4 && y < 22) {
            for (int i = 0; i < BUTTON_X.length; i++)
                if (x >= BUTTON_X[i] - 9 && x < BUTTON_X[i] + 9) return i;
        }
        return -1;
    }

    private boolean enabled(int button) {
        return switch (button) {
            case 0, 1 -> menu.page() > 0;
            case 2 -> true; // Advancing past the last filled page opens a fresh one.
            case 3 -> menu.pageCount() > 1;
            default -> false;
        };
    }

    private static boolean overPreview(double x, double y) {
        return x >= 184 && x < 304 && y >= 22 && y < 152;
    }

    private float yaw() {
        float t = Math.clamp((Util.getMillis() - turnStart) / 300f, 0f, 1f);
        return rotation + turn * t * t * (3 - 2 * t);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!event.isLeftMouse() && !event.isRightMouse()) return super.mouseClicked(event, doubleClick);
        double x = event.x() - leftPos, y = event.y() - topPos;
        int button = pageButton(x, y);
        if (event.isLeftMouse() && button >= 0) {
            if (enabled(button)) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        } else if (event.isLeftMouse() && overPreview(x, y)) {
            rotating = true;
            pressX = event.x();
            rotation = yaw() % 360;
            turn = 180;
            turnStart = Util.getMillis();
        } else {
            // Send exactly one click for each virtual slot. A second, vanilla release
            // could put the server's newly picked stack straight back into the case.
            for (int i = 0; i < BriefcaseCargo.SIZE; i++) {
                Slot slot = menu.getSlot(i);
                if (!isHovering(slot.x, slot.y, 16, 16, event.x(), event.y())) continue;
                ContainerInput input = event.hasShiftDown() && menu.getCarried().isEmpty()
                        ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP;
                slotClicked(null, i, event.isRightMouse() ? 1 : 0, input);
                capturedButton = event.button();
                return true;
            }
            return super.mouseClicked(event, doubleClick);
        }
        capturedButton = event.button();
        return true;
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (capturedButton != event.button()) return super.mouseDragged(event, dx, dy);
        if (rotating && (turn == 0 || Math.abs(event.x() - pressX) >= 2)) {
            turn = 0;
            rotation += (float)(event.x() - pressX) * 2;
            pressX = event.x();
        }
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (capturedButton != event.button()) return super.mouseReleased(event);
        capturedButton = 0;
        rotating = false;
        return true;
    }
}
