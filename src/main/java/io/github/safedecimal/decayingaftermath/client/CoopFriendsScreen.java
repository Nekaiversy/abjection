package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.network.CoopSocialPayload;
import io.github.safedecimal.decayingaftermath.network.CoopSocialStatePayload;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Friends and queued requests; a separate editor changes only the rights this player grants. */
public final class CoopFriendsScreen extends Screen {
    private final Screen parent;
    private EditBox nickname;
    private int tab, page;
    private UUID editing;
    private long revision = -1;
    private int x, y, panelWidth, panelHeight, listY, pageSize;
    private List<CoopSocialStatePayload.Entry> visibleEntries = List.of();

    public CoopFriendsScreen(Screen parent) {
        super(Component.translatable("abjection.coop.friends"));
        this.parent = parent;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override protected void init() {
        panelWidth = Math.min(510, width - 12);
        panelHeight = Math.min(380, height - 12);
        x = (width - panelWidth) / 2; y = (height - panelHeight) / 2;
        rebuild();
    }

    private Button button(String key, int bx, int by, int bw, Runnable action) {
        var button = addRenderableWidget(Button.builder(Component.translatable(key), b -> action.run()).bounds(bx, by, bw, 20).build());
        if (List.of("abjection.coop.add", "abjection.coop.remove", "abjection.coop.accept", "abjection.coop.decline",
                "abjection.coop.cancel", "abjection.coop.grant_all", "abjection.coop.revoke_all").contains(key)) button.active = !CoopFriendsClient.busy();
        return button;
    }
    private void rebuild() {
        String typed = nickname == null ? "" : nickname.getValue();
        clearWidgets();
        revision = CoopFriendsClient.revision();
        if (editing != null) { buildPermissions(); return; }
        nickname = new EditBox(font, x + 10, y + 32, panelWidth - 112, 20, Component.translatable("abjection.coop.nickname"));
        nickname.setMaxLength(16);
        nickname.setHint(Component.translatable("abjection.coop.nickname"));
        nickname.setValue(typed);
        addRenderableWidget(nickname);
        button("abjection.coop.add", x + panelWidth - 96, y + 32, 86, () -> {
            String name = nickname.getValue().trim();
            if (!name.isEmpty()) { CoopFriendsClient.send(CoopSocialPayload.SEND, null, name, 0); nickname.setValue(""); }
        });
        String[] tabs = {"abjection.coop.tab.friends", "abjection.coop.tab.incoming", "abjection.coop.tab.outgoing"};
        for (int i = 0; i < tabs.length; i++) {
            int index = i, bw = (panelWidth - 24) / 3;
            var b = button(tabs[i], x + 10 + i * (bw + 2), y + 59, bw, () -> { tab = index; page = 0; rebuild(); });
            b.active = i != tab;
        }
        int relation = tab == 0 ? CoopSocialStatePayload.FRIEND : tab == 1 ? CoopSocialStatePayload.INCOMING : CoopSocialStatePayload.OUTGOING;
        visibleEntries = CoopFriendsClient.entries().stream().filter(e -> e.relation() == relation).toList();
        listY = y + 94;
        pageSize = Math.max(1, (panelHeight - 154) / 29);
        page = Math.max(0, Math.min(page, Math.max(0, (visibleEntries.size() - 1) / pageSize)));
        for (int i = page * pageSize; i < Math.min(visibleEntries.size(), (page + 1) * pageSize); i++) {
            var entry = visibleEntries.get(i);
            int rowY = listY + (i - page * pageSize) * 29;
            if (tab == 0) {
                Button edit = button("abjection.coop.edit_icon", x + panelWidth - 109, rowY, 23, () -> { editing = entry.id(); page = 0; rebuild(); });
                edit.setTooltip(Tooltip.create(Component.translatable("abjection.coop.edit_permissions")));
                button("abjection.coop.remove", x + panelWidth - 82, rowY, 72, () -> CoopFriendsClient.send(CoopSocialPayload.REMOVE, entry.id(), "", 0));
            } else if (tab == 1) {
                button("abjection.coop.accept", x + panelWidth - 163, rowY, 75, () -> CoopFriendsClient.send(CoopSocialPayload.ACCEPT, entry.id(), "", 0));
                button("abjection.coop.decline", x + panelWidth - 84, rowY, 74, () -> CoopFriendsClient.send(CoopSocialPayload.DECLINE, entry.id(), "", 0));
            } else {
                button("abjection.coop.cancel", x + panelWidth - 92, rowY, 82, () -> CoopFriendsClient.send(CoopSocialPayload.CANCEL, entry.id(), "", 0));
            }
        }
        footer(visibleEntries.size(), () -> onClose());
    }

    private CoopSocialStatePayload.Entry editedEntry() {
        return CoopFriendsClient.entries().stream().filter(e -> e.id().equals(editing) && e.relation() == CoopSocialStatePayload.FRIEND).findFirst().orElse(null);
    }
    private void buildPermissions() {
        var entry = editedEntry();
        if (entry == null) { editing = null; page = 0; rebuild(); return; }
        button("abjection.coop.grant_all", x + 10, y + 43, (panelWidth - 24) / 2,
                () -> CoopFriendsClient.send(CoopSocialPayload.SET_PERMISSIONS, entry.id(), "", CoopPermission.ALL_MASK));
        button("abjection.coop.revoke_all", x + 14 + (panelWidth - 24) / 2, y + 43, (panelWidth - 24) / 2,
                () -> CoopFriendsClient.send(CoopSocialPayload.SET_PERMISSIONS, entry.id(), "", 0));
        listY = y + 74;
        pageSize = Math.max(1, (panelHeight - 130) / 24);
        page = Math.max(0, Math.min(page, (CoopPermission.values().length - 1) / pageSize));
        for (int i = page * pageSize; i < Math.min(CoopPermission.values().length, (page + 1) * pageSize); i++) {
            var permission = CoopPermission.values()[i];
            boolean allowed = (entry.permissions() & permission.bit()) != 0;
            var label = Component.literal(allowed ? "[+] " : "[ ] ").append(Component.translatable(permission.key()));
            Button toggle = addRenderableWidget(Button.builder(label, b -> togglePermission(entry.id(), permission))
                    .bounds(x + 10, listY + (i - page * pageSize) * 24, panelWidth - 20, 20).build());
            toggle.setTooltip(Tooltip.create(Component.translatable("abjection.coop.permission_hint", entry.name())));
            toggle.active = !CoopFriendsClient.busy();
        }
        footer(CoopPermission.values().length, () -> { editing = null; page = 0; rebuild(); });
    }
    private void togglePermission(UUID id, CoopPermission permission) {
        if (CoopFriendsClient.busy()) return;
        CoopFriendsClient.entries().stream().filter(e -> e.id().equals(id) && e.relation() == CoopSocialStatePayload.FRIEND)
                .findFirst().ifPresent(current -> CoopFriendsClient.send(CoopSocialPayload.SET_PERMISSIONS,
                        id, "", current.permissions() ^ permission.bit()));
    }

    private void footer(int count, Runnable back) {
        int by = y + panelHeight - 28;
        var previous = button("abjection.coop.previous", x + 10, by, 32, () -> { page--; rebuild(); });
        previous.active = page > 0;
        var next = button("abjection.coop.next", x + 46, by, 32, () -> { page++; rebuild(); });
        next.active = (page + 1) * pageSize < count;
        button("gui.back", x + panelWidth - 88, by, 78, back);
    }
    @Override public void tick() {
        if (!CoopFriendsClient.available() || minecraft.player == null || MedicalClient.blocksInventory(minecraft)) { minecraft.gui.setScreen(null); return; }
        if (revision != CoopFriendsClient.revision()) rebuild();
    }
    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0 && mx >= x && mx < x + panelWidth && my >= listY && my < y + panelHeight - 48) {
            int count = editing == null ? visibleEntries.size() : CoopPermission.values().length;
            int next = Math.max(0, Math.min(page + (vertical < 0 ? 1 : -1), Math.max(0, (count - 1) / pageSize)));
            if (next != page) { page = next; rebuild(); }
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        extractTransparentBackground(g);
        g.fill(x, y, x + panelWidth, y + panelHeight, 0xF0151B1D);
        g.outline(x, y, panelWidth, panelHeight, 0xFF52645C);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        var entry = editing == null ? null : editedEntry();
        g.text(font, entry == null ? title : Component.translatable("abjection.coop.permissions_title", entry.name()), x + 10, y + 10, 0xFFF0F4F1, false);
        if (entry != null) {
            String text = Component.translatable("abjection.coop.granted_count", Long.bitCount(entry.permissions()), CoopPermission.values().length).getString();
            g.text(font, text, x + 10, y + 27, 0xFFA2B8AB, false);
        } else {
            g.text(font, Component.translatable("abjection.coop.friendship_no_rights"), x + 10, y + 83, 0xFFA2B8AB, false);
            if (visibleEntries.isEmpty()) g.text(font, Component.translatable("abjection.coop.empty"), x + 14, listY + 8, 0xFF88988F, false);
            for (int i = page * pageSize; i < Math.min(visibleEntries.size(), (page + 1) * pageSize); i++) {
                var friend = visibleEntries.get(i);
                int rowY = listY + (i - page * pageSize) * 29;
                g.fill(x + 10, rowY - 1, x + panelWidth - 10, rowY + 23, 0x70404A44);
                g.fill(x + 14, rowY + 7, x + 18, rowY + 11, friend.online() ? 0xFF97E5B3 : 0xFF68716C);
                int room = panelWidth - (tab == 1 ? 190 : 137);
                g.text(font, font.plainSubstrByWidth(friend.name(), Math.max(28, room)), x + 24, rowY + 5, 0xFFE7EEE9, false);
            }
        }
        String feedback = CoopFriendsClient.feedback();
        if (!feedback.isEmpty()) {
            String text = font.plainSubstrByWidth(Component.translatable(feedback).getString(), panelWidth - 20);
            g.text(font, text, x + 10, y + panelHeight - 43, 0xFFEBC591, false);
        }
        g.text(font, Component.translatable("abjection.coop.page", page + 1), x + 85, y + panelHeight - 22, 0xFFB0BEB5, false);
        super.extractRenderState(g, mx, my, partialTick);
    }
}
