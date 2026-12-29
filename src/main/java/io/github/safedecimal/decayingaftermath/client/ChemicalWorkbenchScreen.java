package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.ChemicalRecipeBook;
import io.github.safedecimal.decayingaftermath.medical.ChemicalWorkbenchMenu;
import io.github.safedecimal.decayingaftermath.medical.MedicalItems;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.sdl.SDLMouse;

import java.util.List;

/** Vanilla-styled Chemical Workbench screen with substance wells, beaker mixing, and toggleable recipe book. */
public final class ChemicalWorkbenchScreen extends AbstractContainerScreen<ChemicalWorkbenchMenu> {
    private static final int BOOK_W = 147;
    private static final int BOOK_GAP = 3;
    private static final int RECIPES_PER_PAGE = 5;

    private boolean bookOpen = true;
    private int bookPage = 0;

    public ChemicalWorkbenchScreen(ChemicalWorkbenchMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, 176, 166);
    }

    @Override
    protected void init() {
        super.init();
        updateLayout();
    }

    private void updateLayout() {
        int offset = bookOpen ? BOOK_W + BOOK_GAP : 0;
        leftPos = Math.min(width - imageWidth, (width - imageWidth + offset) / 2);
        // 26.4 caches absolute bounds in SlotGroup, separately from the background.
        updateScreenPositions();
    }

    private int bookLeft() {
        return leftPos - BOOK_W - BOOK_GAP;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX=g.mouseX(), mouseY=g.mouseY();
        extractTransparentBackground(g);
        int x = leftPos, y = topPos;

        // Vanilla-style 176x166 grey panel
        drawVanillaPanel(g, x, y, imageWidth, imageHeight);

        // Vanilla inventory & hotbar slots
        for (Slot slot : menu.slots) {
            drawVanillaSlot(g, x + slot.x - 1, y + slot.y - 1);
        }

        // Recipe book toggle button (vanilla style)
        int bx = x + 7, by = y + 24;
        boolean bookHover = inRect(mouseX, mouseY, bx, by, 18, 16);
        drawVanillaButton(g, bx, by, 18, 16, bookHover, bookOpen);
        g.item(Items.KNOWLEDGE_BOOK.getDefaultInstance(), bx + 1, by);

        // 8 substance wells (2 rows x 4 columns)
        var subs = ChemicalRecipeBook.Substance.values();
        var selected = menu.selectedRecipe();
        boolean selectedUnlocked = menu.isRecipeUnlocked(menu.selectedRecipeIndex());
        int[] current = menu.substanceCounts();
        for (int i = 0; i < subs.length; i++) {
            int col = i % 4, row = i / 4;
            int sx = x + 28 + col * 13, sy = y + 19 + row * 22;
            boolean hover = inRect(mouseX, mouseY, sx, sy, 12, 20);
            int targetNeed = selectedUnlocked ? selected.counts()[i] : 0;
            int have = current[i];
            boolean needMore = bookOpen && selectedUnlocked && targetNeed > have;

            g.fill(sx, sy, sx + 12, sy + 20, hover ? 0xFF5A5E62 : 0xFF424549);
            g.outline(sx, sy, 12, 20, needMore ? 0xFF63E686 : (hover ? 0xFFFFFFFF : 0xFF2B2D30));
            // Colored reagent liquid inside the vial
            g.fill(sx + 2, sy + 5, sx + 10, sy + 18, subs[i].color);
            g.fill(sx + 4, sy + 1, sx + 8, sy + 4, 0xFF9EA6AD);
            if (have > 0) {
                g.text(font, Integer.toString(have), sx + 6, sy + 11, 0xFFFFFFFF, true);
            }
        }

        // Central mixing beaker
        int rx = x + 84, ry = y + 20, rw = 30, rh = 36;
        g.fill(rx, ry, rx + rw, ry + rh, 0xFF282B2E);
        g.outline(rx, ry, rw, rh, 0xFF8E979E);
        int total = ChemicalRecipeBook.totalUnits(current);
        if (total > 0) {
            int fillH = Math.max(4, Math.round((rh - 4) * (total / (float) ChemicalRecipeBook.MAX_UNITS)));
            int liquidColor = ChemicalRecipeBook.mixedColor(current);
            g.fill(rx + 2, ry + rh - 2 - fillH, rx + rw - 2, ry + rh - 2, liquidColor);
        }
        g.text(font, total + "/" + ChemicalRecipeBook.MAX_UNITS, rx + 5, ry + 3, 0xFFD0D8DE, false);

        // Heat button below beaker
        var heat = menu.heatLevel();
        int hx = x + 82, hy = y + 59, hw = 34, hh = 13;
        boolean heatHover = inRect(mouseX, mouseY, hx, hy, hw, hh);
        drawVanillaButton(g, hx, hy, hw, hh, heatHover, false);
        int heatColor = switch (heat) {
            case COLD -> 0xFF3E8BD4;
            case WARM -> 0xFFD48D2A;
            case HOT -> 0xFFD43E3E;
        };
        g.fill(hx + 2, hy + 2, hx + 6, hy + hh - 2, heatColor);
        String heatShort = switch (heat) {
            case COLD -> "20°C";
            case WARM -> "45°C";
            case HOT -> "85°C";
        };
        g.text(font, heatShort, hx + 8, hy + 3, 0xFF222222, false);

        // Vessel ghost hint in empty vessel slot
        if (selectedUnlocked && menu.getSlot(ChemicalWorkbenchMenu.SLOT_VESSEL).getItem().isEmpty()) {
            Item ghost = vesselItem(selected.vessel());
            Slot vessel = menu.getSlot(ChemicalWorkbenchMenu.SLOT_VESSEL);
            int vx = x + vessel.x, vy = y + vessel.y;
            g.item(ghost.getDefaultInstance(), vx, vy);
            g.fill(vx, vy, vx + 16, vy + 16, 0x778B8B8B);
        }

        // Pour ("Лит"), Analyze sample ("Изуч"), & Clear ("Сбр") buttons
        int px = x + 146, py = y + 22, pw = 24, ph = 14;
        boolean pourHover = inRect(mouseX, mouseY, px, py, pw, ph);
        drawVanillaButton(g, px, py, pw, ph, pourHover, false);
        g.text(font, "Лит", px + 3, py + 3, total > 0 ? 0xFF1F3B1F : 0xFF666666, false);

        int ax = x + 146, ay = y + 38, aw = 24, ah = 13;
        boolean analyzeReady = ChemicalWorkbenchMenu.analyzableRecipeIndex(
                menu.getSlot(ChemicalWorkbenchMenu.SLOT_VESSEL).getItem()) >= 0;
        drawVanillaButton(g, ax, ay, aw, ah, inRect(mouseX, mouseY, ax, ay, aw, ah), analyzeReady);
        g.text(font, "Изу", ax + 3, ay + 2, analyzeReady ? 0xFF183A4E : 0xFF666666, false);

        int cx = x + 146, cy = y + 53, cw = 24, ch = 12;
        boolean clearHover = inRect(mouseX, mouseY, cx, cy, cw, ch);
        drawVanillaButton(g, cx, cy, cw, ch, clearHover, false);
        g.text(font, "Сбр", cx + 3, cy + 2, 0xFF402020, false);

        // Left Recipe Book panel
        if (bookOpen) {
            drawRecipeBook(g, mouseX, mouseY);
        }
    }

    private void drawRecipeBook(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int bx = bookLeft(), by = topPos;
        drawVanillaPanel(g, bx, by, BOOK_W, imageHeight);
        g.text(font, Component.translatable("abjection.chem.book_title"), bx + 8, by + 7, 0xFF404040, false);

        var recipes = ChemicalRecipeBook.RECIPES;
        int totalPages = (recipes.size() + RECIPES_PER_PAGE - 1) / RECIPES_PER_PAGE;
        int start = bookPage * RECIPES_PER_PAGE;
        int selectedIdx = menu.selectedRecipeIndex();

        for (int i = 0; i < RECIPES_PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= recipes.size()) break;
            var r = recipes.get(idx);
            boolean unlocked = menu.isRecipeUnlocked(idx);
            int rx = bx + 7, ry = by + 20 + i * 20, rw = BOOK_W - 14, rh = 18;
            boolean sel = idx == selectedIdx;
            boolean hover = inRect(mouseX, mouseY, rx, ry, rw, rh);
            drawVanillaButton(g, rx, ry, rw, rh, hover, sel);

            if (unlocked) {
                Item outItem = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("abjection", r.resultItemId()));
                g.item(outItem.getDefaultInstance(), rx + 2, ry + 1);
            } else {
                g.item(Items.PAPER.getDefaultInstance(), rx + 2, ry + 1);
            }
            String label = unlocked ? r.titleRu() : "??? (не изучено)";
            if (font.width(label) > rw - 24) {
                while (label.length() > 3 && font.width(label + "..") > rw - 24) {
                    label = label.substring(0, label.length() - 1);
                }
                label += "..";
            }
            int textCol = !unlocked ? 0xFF5A5A5A : (sel ? 0xFF144014 : 0xFF2B2B2B);
            g.text(font, label, rx + 20, ry + 5, textCol, false);
        }

        // Page buttons
        int prevX = bx + 8, navY = by + 122;
        int nextX = bx + BOOK_W - 22;
        drawVanillaButton(g, prevX, navY, 14, 12, inRect(mouseX, mouseY, prevX, navY, 14, 12), false);
        g.text(font, "<", prevX + 4, navY + 2, 0xFF333333, false);
        drawVanillaButton(g, nextX, navY, 14, 12, inRect(mouseX, mouseY, nextX, navY, 14, 12), false);
        g.text(font, ">", nextX + 4, navY + 2, 0xFF333333, false);
        String pageStr = (bookPage + 1) + "/" + totalPages;
        g.text(font, pageStr, bx + (BOOK_W - font.width(pageStr)) / 2, navY + 2, 0xFF404040, false);

        // Selected recipe detail box at bottom of recipe book
        var selRecipe = menu.selectedRecipe();
        boolean selUnlocked = menu.isRecipeUnlocked(selectedIdx);
        int dx = bx + 7, dy = by + 136, dw = BOOK_W - 14, dh = 24;
        g.fill(dx, dy, dx + dw, dy + dh, 0xFF373737);
        g.outline(dx, dy, dw, dh, 0xFF8B8B8B);
        String line1 = selUnlocked ? selRecipe.formulaText() : "Формула неизвестна";
        String line2 = selUnlocked
                ? selRecipe.heat().labelRu + " · " + selRecipe.vessel().labelRu
                : "Записи / анализ образца / подбор";
        g.pose().pushMatrix();
        g.pose().translate(dx + 3, dy + 3);
        float s1 = Math.min(1f, (dw - 6f) / Math.max(1, font.width(line1)));
        g.pose().scale(s1, s1);
        g.text(font, line1, 0, 0, selUnlocked ? 0xFF9DF0A8 : 0xFFA0A0A0, false);
        g.pose().popMatrix();

        g.pose().pushMatrix();
        g.pose().translate(dx + 3, dy + 13);
        float s2 = Math.min(1f, (dw - 6f) / Math.max(1, font.width(line2)));
        g.pose().scale(s2, s2);
        g.text(font, line2, 0, 0, selUnlocked ? 0xFFE6D48A : 0xFF8C8C8C, false);
        g.pose().popMatrix();
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g) {
        int mouseX=g.mouseX(), mouseY=g.mouseY();
        g.text(font, title, 8, 6, 0xFF404040, false);
        g.text(font, playerInventoryTitle, 8, imageHeight - 94, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX=g.mouseX(), mouseY=g.mouseY(); float partialTick=g.partialTicks();
        super.extractRenderState(g);
        extractChemicalTooltips(g, mouseX, mouseY);
    }

    private void extractChemicalTooltips(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        if (inRect(mouseX, mouseY, x + 7, y + 24, 18, 16)) {
            g.setTooltipForNextFrame(font, List.of(Component.translatable("abjection.chem.book_toggle").getVisualOrderText()), mouseX, mouseY);
            return;
        }
        var subs = ChemicalRecipeBook.Substance.values();
        for (int i = 0; i < subs.length; i++) {
            int sx = x + 28 + (i % 4) * 13, sy = y + 19 + (i / 4) * 22;
            if (inRect(mouseX, mouseY, sx, sy, 12, 20)) {
                g.setTooltipForNextFrame(font, List.of(
                        Component.literal(subs[i].nameRu + " (" + subs[i].symbol + ")").getVisualOrderText(),
                        Component.literal("§7ЛКМ: добавить 1 ед.").getVisualOrderText()), mouseX, mouseY);
                return;
            }
        }
        if (inRect(mouseX, mouseY, x + 82, y + 59, 34, 13)) {
            g.setTooltipForNextFrame(font, List.of(
                    Component.literal("Температура: " + menu.heatLevel().labelRu).getVisualOrderText(),
                    Component.literal("§7ЛКМ: переключить").getVisualOrderText()), mouseX, mouseY);
            return;
        }
        if (inRect(mouseX, mouseY, x + 146, y + 22, 24, 14)) {
            g.setTooltipForNextFrame(font, List.of(
                    Component.literal("Перелить в тару").getVisualOrderText(),
                    Component.literal("§7Синтезирует и наполняет шприц/бутылку/пакет").getVisualOrderText()), mouseX, mouseY);
            return;
        }
        if (inRect(mouseX, mouseY, x + 146, y + 38, 24, 13)) {
            g.setTooltipForNextFrame(font, List.of(
                    Component.literal("Изучить образец").getVisualOrderText(),
                    Component.literal("§7Положите найденный препарат в слот сверху и изучите формулу").getVisualOrderText()), mouseX, mouseY);
            return;
        }
        if (inRect(mouseX, mouseY, x + 146, y + 53, 24, 12)) {
            g.setTooltipForNextFrame(font, List.of(Component.literal("Слить реагенты из колбы").getVisualOrderText()), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == SDLMouse.SDL_BUTTON_LEFT) {
            double mx = event.x(), my = event.y();
            int x = leftPos, y = topPos;

            if (inRect(mx, my, x + 7, y + 24, 18, 16)) {
                bookOpen = !bookOpen;
                updateLayout();
                return true;
            }
            for (int i = 0; i < 8; i++) {
                int sx = x + 28 + (i % 4) * 13, sy = y + 19 + (i / 4) * 22;
                if (inRect(mx, my, sx, sy, 12, 20)) {
                    clickButton(i);
                    return true;
                }
            }
            if (inRect(mx, my, x + 82, y + 59, 34, 13)) {
                int nextHeat = (menu.heatLevel().ordinal() + 1) % ChemicalRecipeBook.HeatLevel.values().length;
                clickButton(10 + nextHeat);
                return true;
            }
            if (inRect(mx, my, x + 146, y + 22, 24, 14)) {
                clickButton(21);
                return true;
            }
            if (inRect(mx, my, x + 146, y + 38, 24, 13)) {
                clickButton(22);
                return true;
            }
            if (inRect(mx, my, x + 146, y + 53, 24, 12)) {
                clickButton(20);
                return true;
            }
            if (bookOpen) {
                int bx = bookLeft(), by = topPos;
                var recipes = ChemicalRecipeBook.RECIPES;
                int totalPages = (recipes.size() + RECIPES_PER_PAGE - 1) / RECIPES_PER_PAGE;
                int start = bookPage * RECIPES_PER_PAGE;
                for (int i = 0; i < RECIPES_PER_PAGE; i++) {
                    int idx = start + i;
                    if (idx >= recipes.size()) break;
                    int rx = bx + 7, ry = by + 20 + i * 20, rw = BOOK_W - 14, rh = 18;
                    if (inRect(mx, my, rx, ry, rw, rh)) {
                        clickButton(100 + idx);
                        return true;
                    }
                }
                int navY = by + 122;
                if (inRect(mx, my, bx + 8, navY, 14, 12)) {
                    bookPage = Math.floorMod(bookPage - 1, totalPages);
                    return true;
                }
                if (inRect(mx, my, bx + BOOK_W - 22, navY, 14, 12)) {
                    bookPage = (bookPage + 1) % totalPages;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void clickButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY) {
        int left=leftPos, top=topPos;
        boolean outsideMain = mouseX < left || mouseY < top || mouseX >= left + imageWidth || mouseY >= top + imageHeight;
        if (!bookOpen) return outsideMain;
        int bx = bookLeft();
        boolean outsideBook = mouseX < bx || mouseY < top || mouseX >= bx + BOOK_W || mouseY >= top + imageHeight;
        return outsideMain && outsideBook;
    }

    private static Item vesselItem(ChemicalRecipeBook.VesselType vessel) {
        return switch (vessel) {
            case SYRINGE -> MedicalItems.EMPTY_SYRINGE;
            case BOTTLE -> Items.GLASS_BOTTLE;
            case IV_BAG -> MedicalItems.EMPTY_IV_BAG;
        };
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void drawVanillaPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFFC6C6C6);
        g.fill(x, y, x + w - 1, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + h - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + h - 2, x + w, y + h, 0xFF555555);
        g.fill(x + w - 2, y + 1, x + w, y + h, 0xFF555555);
        g.outline(x, y, w, h, 0xFF000000);
    }

    private static void drawVanillaSlot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }

    private static void drawVanillaButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hover, boolean active) {
        int bg = active ? 0xFFA2C4A2 : (hover ? 0xFFB8C4D8 : 0xFFACACAC);
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + w - 1, y + 1, active ? 0xFF555555 : 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + h - 1, active ? 0xFF555555 : 0xFFFFFFFF);
        g.fill(x + 1, y + h - 1, x + w, y + h, active ? 0xFFFFFFFF : 0xFF555555);
        g.fill(x + w - 1, y + 1, x + w, y + h, active ? 0xFFFFFFFF : 0xFF555555);
    }
}
