package io.github.safedecimal.decayingaftermath.network;

import com.google.gson.JsonParser;
import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialStore;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** World-scoped, server-authoritative friendship and revocable per-player consent. */
public final class CoopSocialNetwork {
    private static final Map<MinecraftServer, WorldState> WORLDS = new WeakHashMap<>();
    private static final int REQUESTS_PER_SECOND = 16;
    private static boolean registered;
    private static final class WorldState {
        CoopSocialData data;
        final Path path;
        final Map<UUID, Rate> rates = new HashMap<>();
        boolean available = true;
        WorldState(Path path) {
            this.path = path;
            try { data = CoopSocialStore.load(path); }
            catch (Exception exception) {
                data = new CoopSocialData(); available = false;
                DecayingAftermath.LOGGER.error("Coop consent data could not be loaded; access denied and file left untouched: {}", path, exception);
            }
        }
    }
    private static final class Rate { long second; int count; }
    private CoopSocialNetwork() { }
    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.serverboundPlay().register(CoopSocialPayload.TYPE, CoopSocialPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CoopSocialStatePayload.TYPE, CoopSocialStatePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CoopSocialPayload.TYPE, (packet, context) ->
                context.server().execute(() -> handle(context.player(), packet)));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> importExistingVisitors(server, world(server)));
        ServerPlayerEvents.JOIN.register(player -> {
            MinecraftServer server = player.level().getServer(); WorldState state = world(server);
            if (state.available) {
                CoopSocialData next = copy(state.data);
                if (next.joined(player.getUUID(), player.getPlainTextName())) persist(state, next);
            }
            broadcast(server, null);
        });
        ServerPlayerEvents.LEAVE.register(player -> {
            MinecraftServer server = player.level().getServer();
            world(server).rates.remove(player.getUUID()); broadcast(server, player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(WORLDS::remove);
    }
    public static boolean enabled(MinecraftServer server) { return server != null && (server.isDedicatedServer() || server.isPublished()); }
    /** The owner grants rights over their body/items to actor; the inverse grant is unrelated. */
    public static long permissions(ServerPlayer owner, ServerPlayer actor) {
        if (owner == null || actor == null || owner.level().getServer() != actor.level().getServer()) return 0;
        if (owner.getUUID().equals(actor.getUUID())) return CoopPermission.ALL_MASK;
        MinecraftServer server = owner.level().getServer();
        if (!enabled(server)) return 0;
        WorldState state = world(server);
        return state.available ? state.data.permissions(owner.getUUID(), actor.getUUID()) : 0;
    }
    public static boolean allows(ServerPlayer owner, ServerPlayer actor, CoopPermission permission) {
        return permission != null && (permissions(owner, actor) & permission.bit()) != 0;
    }
    public static boolean friends(ServerPlayer one, ServerPlayer two) {
        if (one == null || two == null || one.level().getServer() != two.level().getServer()) return false;
        WorldState state = world(one.level().getServer());
        return state.available && state.data.friends(one.getUUID(), two.getUUID());
    }
    private static WorldState world(MinecraftServer server) {
        return WORLDS.computeIfAbsent(server, key -> new WorldState(key.getWorldPath(LevelResource.DATA).resolve("abjection-coop.json")));
    }
    private static CoopSocialData copy(CoopSocialData data) { return CoopSocialData.fromJson(data.toJson()); }
    private static boolean persist(WorldState state, CoopSocialData next) {
        try {
            CoopSocialStore.save(state.path, next); state.data = next; return true;
        } catch (Exception exception) {
            // The old graph remains active. An unsaved permission change must never appear successful.
            DecayingAftermath.LOGGER.error("Cannot save coop consent data; requested change was not applied: {}", state.path, exception);
            return false;
        }
    }
    private static void handle(ServerPlayer actor, CoopSocialPayload request) {
        MinecraftServer server = actor.level().getServer(); WorldState state = world(server);
        long second = server.overworld().getGameTime() / 20;
        Rate rate = state.rates.computeIfAbsent(actor.getUUID(), ignored -> new Rate());
        if (rate.second != second) { rate.second = second; rate.count = 0; }
        if (++rate.count > REQUESTS_PER_SECOND) return;
        if (!enabled(server)) { send(actor, "abjection.coop.feedback.multiplayer_only", null); return; }
        if (!state.available) { send(actor, "abjection.coop.feedback.storage_error", null); return; }
        if (!validShape(request)) { send(actor, CoopSocialData.Result.INVALID.key(), null); return; }
        if (request.action() == CoopSocialPayload.GET) { send(actor, "", null); return; }
        CoopSocialData next = copy(state.data);
        UUID id = actor.getUUID(), target = request.target();
        CoopSocialData.Result result;
        if (request.action() == CoopSocialPayload.SEND) {
            result = next.request(id, request.name()); target = next.findName(request.name());
        } else if (id.equals(target)) result = CoopSocialData.Result.SELF;
        else result = switch (request.action()) {
            case CoopSocialPayload.ACCEPT -> next.accept(id, target);
            case CoopSocialPayload.DECLINE -> next.decline(id, target);
            case CoopSocialPayload.CANCEL -> next.cancel(id, target);
            case CoopSocialPayload.REMOVE -> next.remove(id, target);
            case CoopSocialPayload.SET_PERMISSIONS -> next.setPermissions(id, target, request.mask());
            default -> CoopSocialData.Result.INVALID;
        };
        boolean changed = switch (result) {
            case REQUEST_SENT, ACCEPTED, DECLINED, CANCELLED, REMOVED, PERMISSIONS_SAVED -> true;
            default -> false;
        };
        if (changed && !persist(state, next)) { send(actor, "abjection.coop.feedback.storage_error", null); return; }
        send(actor, result.key(), null);
        if (changed && target != null) {
            ServerPlayer other = server.getPlayerList().getPlayer(target);
            if (other != null) send(other, "", null);
        }
    }
    private static boolean validShape(CoopSocialPayload p) {
        if (p.action() == CoopSocialPayload.GET)
            return p.target().equals(CoopSocialPayload.NO_TARGET) && p.name().isEmpty() && p.mask() == 0;
        if (p.action() == CoopSocialPayload.SEND)
            return p.target().equals(CoopSocialPayload.NO_TARGET) && CoopSocialData.validName(p.name()) && p.mask() == 0;
        return !p.target().equals(CoopSocialPayload.NO_TARGET) && p.name().isEmpty()
                && (p.action() == CoopSocialPayload.SET_PERMISSIONS ? CoopPermission.validMask(p.mask()) : p.mask() == 0);
    }
    private static void broadcast(MinecraftServer server, UUID leaving) {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            if (!player.getUUID().equals(leaving)) send(player, "", leaving);
    }
    private static void send(ServerPlayer player, String feedback, UUID leaving) {
        if (!ServerPlayNetworking.canSend(player, CoopSocialStatePayload.TYPE)) return;
        MinecraftServer server = player.level().getServer(); WorldState state = world(server);
        List<CoopSocialStatePayload.Entry> entries = state.available ? state.data.entries(player.getUUID()).stream()
                .map(entry -> new CoopSocialStatePayload.Entry(entry.id(), entry.name(), entry.relation(), entry.permissions(),
                        !entry.id().equals(leaving) && server.getPlayerList().getPlayer(entry.id()) != null)).toList() : List.of();
        ServerPlayNetworking.send(player, new CoopSocialStatePayload(entries, feedback));
    }
    /** Migrate only cached identities with an actual player save in THIS world. No network profile lookup. */
    private static void importExistingVisitors(MinecraftServer server, WorldState state) {
        if (!state.available) return;
        Path cache = server.getServerDirectory().resolve("usercache.json");
        if (!Files.isRegularFile(cache)) return;
        try {
            if (Files.size(cache) > CoopSocialStore.MAX_FILE_BYTES) return;
            var parsed = JsonParser.parseString(Files.readString(cache, StandardCharsets.UTF_8));
            if (!parsed.isJsonArray()) return;
            CoopSocialData next = copy(state.data); boolean changed = false;
            for (var element : parsed.getAsJsonArray()) {
                try {
                    var entry = element.getAsJsonObject(); UUID id = UUID.fromString(entry.get("uuid").getAsString());
                    String name = entry.get("name").getAsString();
                    if (!next.knows(id) && Files.isRegularFile(server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat")))
                        changed |= next.joined(id, name);
                } catch (RuntimeException ignored) { /* One malformed cache entry cannot grant access or invalidate saved consent. */ }
            }
            if (changed) persist(state, next);
        } catch (Exception exception) {
            DecayingAftermath.LOGGER.warn("Could not import old world visitors for coop; new joins will still be recorded", exception);
        }
    }
}
