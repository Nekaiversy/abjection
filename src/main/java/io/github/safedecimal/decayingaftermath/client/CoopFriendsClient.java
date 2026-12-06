package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.network.CoopSocialPayload;
import io.github.safedecimal.decayingaftermath.network.CoopSocialStatePayload;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Connection-local cache; only server snapshots can change friendship and granted rights. */
public final class CoopFriendsClient {
    private static final UUID NO_TARGET = new UUID(0, 0);
    private static List<CoopSocialStatePayload.Entry> entries = List.of();
    private static String feedback = "";
    private static long revision;
    private static boolean awaiting;
    private static int waitTicks;
    private CoopFriendsClient() {}

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(CoopSocialStatePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    entries = List.copyOf(payload.entries());
                    feedback = payload.feedbackKey();
                    if (!feedback.isEmpty()) { awaiting = false; waitTicks = 0; }
                    revision++;
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (awaiting && ++waitTicks > 100) {
                awaiting = false; waitTicks = 0; feedback = "abjection.coop.feedback.timeout"; revision++;
                refresh();
            }
        });
    }

    public static void reset() { entries = List.of(); feedback = ""; awaiting = false; waitTicks = 0; revision++; }
    public static boolean busy() { return awaiting; }
    public static boolean available() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.getConnection() == null || !ClientPlayNetworking.canSend(CoopSocialPayload.TYPE)) return false;
        var server = client.getSingleplayerServer();
        return server == null || server.isPublished();
    }
    public static List<CoopSocialStatePayload.Entry> entries() { return entries; }
    public static String feedback() { return feedback; }
    public static long revision() { return revision; }
    public static int incoming() { return (int)entries.stream().filter(e -> e.relation() == CoopSocialStatePayload.INCOMING).count(); }
    public static void send(int action, UUID target, String name, long mask) {
        if (!available() || (awaiting && action != CoopSocialPayload.GET)) return;
        if (action != CoopSocialPayload.GET) { awaiting = true; waitTicks = 0; revision++; }
        ClientPlayNetworking.send(new CoopSocialPayload(action, target == null ? NO_TARGET : target, name, mask));
    }
    public static void refresh() { send(CoopSocialPayload.GET, null, "", 0); }
    public static void open(Screen parent) {
        if (!available()) return;
        feedback = "";
        refresh();
        Minecraft.getInstance().gui.setScreen(new CoopFriendsScreen(parent));
    }
}
