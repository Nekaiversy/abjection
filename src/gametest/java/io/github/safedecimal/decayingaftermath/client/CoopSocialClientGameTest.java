package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialStore;
import io.github.safedecimal.decayingaftermath.network.CoopSocialNetwork;
import io.github.safedecimal.decayingaftermath.network.CoopSocialStatePayload;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.HttpUtil;

/** Real owner connection/UI, with an explicitly synthetic offline visitor fixture (not a second client). */
public final class CoopSocialClientGameTest implements FabricClientGameTest {
    private static final UUID FRIEND = UUID.fromString("537f8702-0cd5-4b41-9e2a-37d07c6402ba");
    private static final String FRIEND_NAME = "OfflineFriend";

    @Override public void runTest(ClientGameTestContext context) {
        int originalScale = context.computeOnClient(c -> c.options.guiScale().get());
        String originalOptionLanguage = context.computeOnClient(c -> c.options.languageCode);
        String originalSelectedLanguage = context.computeOnClient(c -> c.getLanguageManager().getSelected());
        try {
            var russian = context.computeOnClient(c -> {
                c.options.guiScale().set(1); c.resizeGui();
                c.options.languageCode = "ru_ru";
                c.getLanguageManager().setSelected("ru_ru");
                return c.reloadResourcePacks();
            });
            context.waitFor(c -> russian.isDone());
            russian.join();
            context.runOnClient(c -> {
                String label = Component.translatable("abjection.coop.friends").getString();
                if (label.codePoints().noneMatch(cp -> cp >= 0x400 && cp <= 0x4ff))
                    throw new AssertionError("Coop screenshots require the actual Russian native font translation");
            });
            try (var world = context.worldBuilder().create()) {
                world.getServer().runCommand("gamemode survival @a");
                context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received() && !c.player.isCreative());
                var soloInventory = context.computeOnClient(c -> {
                    if (CoopFriendsClient.available()) throw new AssertionError("Friends feature exposed in unpublished solo world");
                    var screen = new MedicalInventoryScreen(c.player); c.gui.setScreen(screen);
                    inventoryClick(screen, MedicalInventoryLayout.FRIENDS_X + 12, MedicalInventoryLayout.FRIENDS_Y + 12);
                    if (c.gui.screen() != screen) throw new AssertionError("Hidden solo friends button still responds");
                    return screen;
                });
                context.takeScreenshot("coop-friends-hidden-solo");
                context.runOnClient(c -> c.gui.setScreen(null));
                world.getServer().runOnServer(server -> {
                    if (!server.publishServer(MinecraftServer.MultiplayerScope.LAN, false, HttpUtil.getAvailablePort()))
                        throw new AssertionError("Could not publish disposable local test world");
                    Object state = state(server); CoopSocialData data = data(state);
                    data.joined(FRIEND, FRIEND_NAME); save(state, data);
                });
                context.waitFor(c -> CoopFriendsClient.available());
                var inventory = context.computeOnClient(c -> {
                    var screen = new MedicalInventoryScreen(c.player); c.gui.setScreen(screen); return screen;
                });
                context.takeScreenshot("coop-friends-visible-lan");
                context.runOnClient(c -> inventoryClick(inventory, MedicalInventoryLayout.FRIENDS_X + 12, MedicalInventoryLayout.FRIENDS_Y + 12));
                context.waitForScreen(CoopFriendsScreen.class);
                context.runOnClient(c -> ((EditBox)field(c.gui.screen(), "nickname")).setValue(FRIEND_NAME));
                clickButton(context, "abjection.coop.add");
                context.waitFor(c -> entry(CoopSocialStatePayload.OUTGOING, 0));
                world.getServer().runOnServer(server -> {
                    UUID actor = server.getPlayerList().getPlayers().getFirst().getUUID();
                    var persisted = load(state(server));
                    if (persisted.friends(actor, FRIEND) || persisted.permissions(actor, FRIEND) != 0
                            || persisted.entries(FRIEND).stream().noneMatch(e -> e.id().equals(actor) && e.relation() == CoopSocialData.INCOMING))
                        throw new AssertionError("Offline request did not persist as pending without consent");
                });
                clickButton(context, "abjection.coop.tab.outgoing");
                context.takeScreenshot("coop-offline-request-pending");
                clickButton(context, "abjection.coop.cancel");
                context.waitFor(c -> CoopFriendsClient.entries().isEmpty());
                // This is a fixture for the other player's request, not a claim of a second connected client.
                world.getServer().runOnServer(server -> {
                    Object state = state(server); CoopSocialData data = data(state);
                    String actor = server.getPlayerList().getPlayers().getFirst().getPlainTextName();
                    if (data.request(FRIEND, actor) != CoopSocialData.Result.REQUEST_SENT)
                        throw new AssertionError("Could not seed synthetic friend's incoming request");
                    save(state, data);
                });
                context.runOnClient(c -> CoopFriendsClient.refresh());
                context.waitFor(c -> entry(CoopSocialStatePayload.INCOMING, 0));
                clickButton(context, "abjection.coop.tab.incoming");
                context.takeScreenshot("coop-incoming-request");
                clickButton(context, "abjection.coop.accept");
                context.waitFor(c -> entry(CoopSocialStatePayload.FRIEND, 0));
                world.getServer().runOnServer(server -> {
                    UUID actor = server.getPlayerList().getPlayers().getFirst().getUUID();
                    var persisted = load(state(server));
                    if (!persisted.friends(actor, FRIEND) || persisted.permissions(actor, FRIEND) != 0 || persisted.permissions(FRIEND, actor) != 0)
                        throw new AssertionError("Accepting friendship auto-granted rights or failed to persist");
                });
                clickButton(context, "abjection.coop.tab.friends");
                context.takeScreenshot("coop-friend-no-rights");
                clickButton(context, "abjection.coop.edit_icon");
                clickButton(context, "abjection.coop.grant_all");
                context.waitFor(c -> entry(CoopSocialStatePayload.FRIEND, CoopPermission.ALL_MASK));
                context.waitTicks(2);
                context.takeScreenshot("coop-permissions-all");
                world.getServer().runOnServer(server -> {
                    UUID actor = server.getPlayerList().getPlayers().getFirst().getUUID();
                    var persisted = load(state(server));
                    if (persisted.permissions(actor, FRIEND) != CoopPermission.ALL_MASK || persisted.permissions(FRIEND, actor) != 0)
                        throw new AssertionError("Grant all was not directional/persistent");
                });
                clickButton(context, "abjection.coop.revoke_all");
                context.waitFor(c -> entry(CoopSocialStatePayload.FRIEND, 0));
                context.waitTicks(2);
                Button[] staleToggles = context.computeOnClient(c -> new Button[]{
                        permissionButton(c.gui.screen(), CoopPermission.INVENTORY_TAKE),
                        permissionButton(c.gui.screen(), CoopPermission.INVENTORY_PUT)});
                clickButtonContaining(context, Component.translatable(CoopPermission.INVENTORY_VIEW.key()).getString());
                context.waitFor(c -> entry(CoopSocialStatePayload.FRIEND, CoopPermission.INVENTORY_VIEW.bit()));
                context.waitFor(c -> !CoopFriendsClient.busy());
                context.runOnClient(c -> {
                    // Deliberately retain callbacks built for the old zero mask after authoritative state changes.
                    // A callback that captured entry.permissions() would erase VIEW here.
                    pressCallback(staleToggles[0]);
                    if (!CoopFriendsClient.busy()) throw new AssertionError("Permission mutation did not enter acknowledgement wait");
                    // Simulate a second queued press in the same client turn, before widgets can rebuild.
                    pressCallback(staleToggles[1]);
                });
                long twoRights = CoopPermission.INVENTORY_VIEW.bit() | CoopPermission.INVENTORY_TAKE.bit();
                context.waitFor(c -> entry(CoopSocialStatePayload.FRIEND, twoRights) && !CoopFriendsClient.busy());
                world.getServer().runOnServer(server -> {
                    UUID actor = server.getPlayerList().getPlayers().getFirst().getUUID();
                    if (load(state(server)).permissions(actor, FRIEND) != twoRights)
                        throw new AssertionError("Stale widget lost an acknowledged right or a busy second callback mutated consent");
                });
                context.waitTicks(2);
                context.takeScreenshot("coop-permissions-individual");
                for (int scale : new int[]{1, 2, 0}) {
                    clickButton(context, "gui.back");
                    clickButton(context, "gui.back");
                    context.waitFor(c -> c.gui.screen() == inventory);
                    context.runOnClient(c -> {
                        c.options.guiScale().set(scale); c.resizeGui();
                        if (c.gui.screen() != inventory) throw new AssertionError("GUI resize changed the inventory parent");
                    });
                    context.getInput().setCursorPos(3, 3);
                    context.waitTicks(2);
                    context.takeScreenshot("coop-inventory-friends-ru-scale-" + scale);
                    context.runOnClient(c -> inventoryClick(inventory, MedicalInventoryLayout.FRIENDS_X + 12, MedicalInventoryLayout.FRIENDS_Y + 12));
                    context.waitForScreen(CoopFriendsScreen.class);
                    assertWidgetsFit(context);
                    context.takeScreenshot("coop-friends-list-ru-scale-" + scale);
                    clickButton(context, "abjection.coop.edit_icon");
                    assertWidgetsFit(context);
                    context.takeScreenshot("coop-permissions-first-ru-scale-" + scale);
                    while (context.computeOnClient(c -> button(c.gui.screen(), Component.translatable("abjection.coop.next").getString(), true).active)) {
                        clickButton(context, "abjection.coop.next");
                        assertWidgetsFit(context);
                    }
                    context.takeScreenshot("coop-permissions-last-ru-scale-" + scale);
                    System.out.println("REAL_COOP_SOCIAL_LAYOUT_PASS: language=ru_ru;requested_gui_scale=" + scale
                            + ";inventory_friends_button;friends_list;all_permission_pages_inside_viewport;native_font;real_page_navigation");
                }
                clickButton(context, "gui.back");
                clickButton(context, "abjection.coop.remove");
                context.waitFor(c -> CoopFriendsClient.entries().isEmpty());
                world.getServer().runOnServer(server -> {
                    UUID actor = server.getPlayerList().getPlayers().getFirst().getUUID();
                    var persisted = load(state(server));
                    if (persisted.friends(actor, FRIEND) || persisted.permissions(actor, FRIEND) != 0 || persisted.permissions(FRIEND, actor) != 0)
                        throw new AssertionError("Removing friend did not revoke persisted rights in both directions");
                });
                clickButton(context, "gui.back");
                context.waitFor(c -> c.gui.screen() == inventory);
                context.runOnClient(c -> c.gui.setScreen(null));
                world.getServer().runOnServer(server -> {
                    if (!server.unpublishServer()) throw new AssertionError("Could not unpublish test world");
                });
                context.waitFor(c -> !CoopFriendsClient.available());
                System.out.println("REAL_COOP_SOCIAL_PASS: solo_button_hidden;LAN_button;real_owner_packets;offline_fixture_request_disk_reload;incoming_accept_no_rights;directional_all_none_individual;stale_callback_uses_current_mask;second_callback_blocked_while_busy;RU_GUI_1_2_Auto;remove_revokes;no_second_client_claim");
            }
        } finally {
            var restore = context.computeOnClient(c -> {
                c.options.guiScale().set(originalScale); c.resizeGui();
                c.options.languageCode = originalOptionLanguage;
                c.getLanguageManager().setSelected(originalSelectedLanguage);
                return c.reloadResourcePacks();
            });
            context.waitFor(c -> restore.isDone());
            restore.join();
        }
    }
    private static Button permissionButton(Screen screen, CoopPermission permission) {
        return button(screen, Component.translatable(permission.key()).getString(), false);
    }
    private static Button button(Screen screen, String text, boolean exact) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> exact ? b.getMessage().getString().equals(text) : b.getMessage().getString().contains(text))
                .findFirst().orElseThrow(() -> new AssertionError("Missing button: " + text));
    }
    private static void pressCallback(Button button) {
        button.onPress(new MouseButtonEvent(button.getX() + button.getWidth() / 2.0,
                button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0)));
    }
    private static void assertWidgetsFit(ClientGameTestContext context) {
        context.waitTicks(2);
        context.runOnClient(c -> {
            Screen screen = c.gui.screen();
            if (!(screen instanceof CoopFriendsScreen)) throw new AssertionError("Missing friends UI during scale check");
            for (var child : screen.children()) if (child instanceof Button b) {
                if (b.getX() < 0 || b.getY() < 0 || b.getX() + b.getWidth() > screen.width || b.getY() + b.getHeight() > screen.height)
                    throw new AssertionError("Coop button escaped viewport: " + b.getMessage().getString());
                if (c.font.width(b.getMessage()) > b.getWidth() - 8)
                    throw new AssertionError("Russian coop button label clips: " + b.getMessage().getString());
                if (b.getMessage().getString().contains("abjection.coop."))
                    throw new AssertionError("Untranslated coop button label");
            }
        });
    }
    private static boolean entry(int relation, long mask) {
        return CoopFriendsClient.entries().stream().anyMatch(e -> e.id().equals(FRIEND) && e.relation() == relation && e.permissions() == mask && !e.online());
    }
    private static void inventoryClick(MedicalInventoryScreen screen, double x, double y) {
        float scale = (float)field(screen, "scale");
        var event = new MouseButtonEvent((int)field(screen, "originX") + x * scale,
                (int)field(screen, "originY") + y * scale, new MouseButtonInfo(1, 0));
        screen.mouseClicked(event, false); screen.mouseReleased(event);
    }
    private static void clickButton(ClientGameTestContext context, String key) {
        clickButtonContaining(context, Component.translatable(key).getString(), true);
    }
    private static void clickButtonContaining(ClientGameTestContext context, String text) {
        clickButtonContaining(context, text, false);
    }
    private static void clickButtonContaining(ClientGameTestContext context, String text, boolean exact) {
        context.waitTicks(2);
        context.runOnClient(c -> {
            Screen screen = c.gui.screen();
            Button button = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(b -> b.active && (exact ? b.getMessage().getString().equals(text) : b.getMessage().getString().contains(text)))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing active button: " + text));
            var event = new MouseButtonEvent(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0, new MouseButtonInfo(1, 0));
            screen.mouseClicked(event, false); screen.mouseReleased(event);
        });
    }
    private static Object state(MinecraftServer server) {
        try {
            var method = CoopSocialNetwork.class.getDeclaredMethod("world", MinecraftServer.class); method.setAccessible(true);
            return method.invoke(null, server);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }
    private static CoopSocialData data(Object state) { return (CoopSocialData)field(state, "data"); }
    private static CoopSocialData load(Object state) {
        try { return CoopSocialStore.load((Path)field(state, "path")); }
        catch (Exception exception) { throw new AssertionError(exception); }
    }
    private static void save(Object state, CoopSocialData data) {
        try { CoopSocialStore.save((Path)field(state, "path"), data); }
        catch (Exception exception) { throw new AssertionError(exception); }
    }
    private static Object field(Object object, String name) {
        try { Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object); }
        catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }
}
