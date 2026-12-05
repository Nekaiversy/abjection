package io.github.safedecimal.decayingaftermath.coop;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** World-local friendship graph. A request, friendship and directional consent are distinct. */
public final class CoopSocialData {
    public static final int MAX_CONNECTIONS = 256;
    public static final int MAX_PLAYERS = 100_000;
    public static final int FRIEND = 0, INCOMING = 1, OUTGOING = 2;
    private final Map<UUID, Profile> players = new LinkedHashMap<>();

    public enum Result {
        REQUEST_SENT, ACCEPTED, DECLINED, CANCELLED, REMOVED, PERMISSIONS_SAVED,
        UNKNOWN_PLAYER, SELF, ALREADY_FRIENDS, ALREADY_PENDING, INCOMING_EXISTS,
        NO_REQUEST, NOT_FRIENDS, INVALID, FULL;
        public String key() { return "abjection.coop.feedback." + name().toLowerCase(java.util.Locale.ROOT); }
    }
    public record Entry(UUID id, String name, int relation, long permissions) { }
    private static final class Profile {
        String name;
        final Map<UUID, Long> friends = new HashMap<>();
        final Set<UUID> incoming = new HashSet<>();
        Profile(String name) { this.name = name; }
    }
    public static boolean validName(String name) { return name != null && name.matches("[A-Za-z0-9_]{1,16}"); }
    public boolean knows(UUID id) { return players.containsKey(id); }
    public int playerCount() { return players.size(); }
    public boolean joined(UUID id, String name) {
        if (id == null || !validName(name)) return false;
        Profile profile = players.get(id);
        if (profile == null) {
            if (players.size() >= MAX_PLAYERS) return false;
            players.put(id, new Profile(name)); return true;
        }
        if (name.equals(profile.name)) return false;
        // A Minecraft name can move to a different UUID. An old name must not shadow a current visitor.
        profile.name = name; return true;
    }
    public String name(UUID id) { Profile p = players.get(id); return p == null ? "" : p.name; }
    public UUID findName(String name) {
        if (!validName(name)) return null;
        UUID found = null;
        for (var entry : players.entrySet()) if (entry.getValue().name.equalsIgnoreCase(name)) {
            if (found != null) return null; // Ambiguous historical name: never grant rights to a guessed UUID.
            found = entry.getKey();
        }
        return found;
    }
    public boolean friends(UUID a, UUID b) {
        Profile one = players.get(a), two = players.get(b);
        return one != null && two != null && one.friends.containsKey(b) && two.friends.containsKey(a);
    }
    public long permissions(UUID owner, UUID actor) {
        if (owner != null && owner.equals(actor)) return CoopPermission.ALL_MASK;
        return friends(owner, actor) ? players.get(owner).friends.get(actor) & CoopPermission.ALL_MASK : 0;
    }
    public boolean allows(UUID owner, UUID actor, CoopPermission permission) {
        return permission != null && (permissions(owner, actor) & permission.bit()) != 0;
    }
    public Result request(UUID actor, String targetName) {
        if (!validName(targetName)) return Result.INVALID;
        UUID target = findName(targetName);
        if (target == null || !players.containsKey(actor)) return Result.UNKNOWN_PLAYER;
        if (actor.equals(target)) return Result.SELF;
        Profile from = players.get(actor), to = players.get(target);
        if (friends(actor, target)) return Result.ALREADY_FRIENDS;
        if (to.incoming.contains(actor)) return Result.ALREADY_PENDING;
        if (from.incoming.contains(target)) return Result.INCOMING_EXISTS;
        if (to.incoming.size() >= MAX_CONNECTIONS || outgoingCount(actor) >= MAX_CONNECTIONS
                || from.friends.size() >= MAX_CONNECTIONS || to.friends.size() >= MAX_CONNECTIONS) return Result.FULL;
        to.incoming.add(actor); return Result.REQUEST_SENT;
    }
    public Result accept(UUID actor, UUID target) {
        Profile owner = players.get(actor), from = players.get(target);
        if (owner == null || from == null || !owner.incoming.contains(target)) return Result.NO_REQUEST;
        if (owner.friends.size() >= MAX_CONNECTIONS || from.friends.size() >= MAX_CONNECTIONS) return Result.FULL;
        owner.incoming.remove(target); from.incoming.remove(actor);
        owner.friends.put(target, 0L); from.friends.put(actor, 0L);
        return Result.ACCEPTED;
    }
    public Result decline(UUID actor, UUID target) {
        Profile owner = players.get(actor);
        return owner != null && owner.incoming.remove(target) ? Result.DECLINED : Result.NO_REQUEST;
    }
    public Result cancel(UUID actor, UUID target) {
        Profile to = players.get(target);
        return to != null && to.incoming.remove(actor) ? Result.CANCELLED : Result.NO_REQUEST;
    }
    public Result remove(UUID actor, UUID target) {
        if (!friends(actor, target)) return Result.NOT_FRIENDS;
        players.get(actor).friends.remove(target); players.get(target).friends.remove(actor);
        players.get(actor).incoming.remove(target); players.get(target).incoming.remove(actor);
        return Result.REMOVED;
    }
    public Result setPermissions(UUID actor, UUID target, long mask) {
        if (!CoopPermission.validMask(mask)) return Result.INVALID;
        if (!friends(actor, target)) return Result.NOT_FRIENDS;
        players.get(actor).friends.put(target, mask); return Result.PERMISSIONS_SAVED;
    }
    public List<Entry> entries(UUID actor) {
        Profile own = players.get(actor);
        if (own == null) return List.of();
        List<Entry> result = new ArrayList<>();
        own.friends.forEach((id, mask) -> {
            if (friends(actor, id)) result.add(new Entry(id, name(id), FRIEND, mask));
        });
        own.incoming.forEach(id -> { if (players.containsKey(id)) result.add(new Entry(id, name(id), INCOMING, 0)); });
        players.forEach((id, p) -> { if (p.incoming.contains(actor)) result.add(new Entry(id, p.name, OUTGOING, 0)); });
        result.sort(Comparator.comparingInt(Entry::relation).thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }
    private int outgoingCount(UUID id) {
        int count = 0;
        for (Profile profile : players.values()) if (profile.incoming.contains(id)) count++;
        return count;
    }
    public JsonObject toJson() {
        JsonObject root = new JsonObject(); root.addProperty("version", 1);
        JsonArray array = new JsonArray();
        players.forEach((id, p) -> {
            JsonObject item = new JsonObject(); item.addProperty("id", id.toString()); item.addProperty("name", p.name);
            JsonObject grants = new JsonObject(); p.friends.forEach((friend, mask) -> grants.addProperty(friend.toString(), mask));
            item.add("friends", grants);
            JsonArray pending = new JsonArray(); p.incoming.stream().sorted().forEach(from -> pending.add(from.toString()));
            item.add("incoming", pending); array.add(item);
        });
        root.add("players", array); return root;
    }
    public static CoopSocialData fromJson(JsonObject root) {
        if (root == null || !root.has("version") || root.get("version").getAsInt() != 1
                || !root.has("players") || !root.get("players").isJsonArray()) throw new IllegalArgumentException("Unknown coop data format");
        JsonArray array = root.getAsJsonArray("players");
        if (array.size() > MAX_PLAYERS) throw new IllegalArgumentException("Too many known players");
        CoopSocialData data = new CoopSocialData();
        for (var element : array) {
            JsonObject item = element.getAsJsonObject(); UUID id = UUID.fromString(item.get("id").getAsString());
            String name = item.get("name").getAsString();
            if (!validName(name) || data.players.putIfAbsent(id, new Profile(name)) != null)
                throw new IllegalArgumentException("Invalid or duplicate player");
        }
        for (var element : array) {
            JsonObject item = element.getAsJsonObject(); UUID owner = UUID.fromString(item.get("id").getAsString());
            Profile p = data.players.get(owner); var grants = item.getAsJsonObject("friends"); var pending = item.getAsJsonArray("incoming");
            if (grants == null || pending == null || grants.size() > MAX_CONNECTIONS || pending.size() > MAX_CONNECTIONS)
                throw new IllegalArgumentException("Invalid relationship collection");
            for (var grant : grants.entrySet()) {
                UUID friend = UUID.fromString(grant.getKey()); long mask = grant.getValue().getAsLong();
                if (friend.equals(owner) || !data.players.containsKey(friend) || !CoopPermission.validMask(mask))
                    throw new IllegalArgumentException("Invalid permission grant");
                p.friends.put(friend, mask);
            }
            for (var request : pending) {
                UUID from = UUID.fromString(request.getAsString());
                if (from.equals(owner) || !data.players.containsKey(from) || !p.incoming.add(from))
                    throw new IllegalArgumentException("Invalid friend request");
            }
        }
        Map<UUID, Integer> outgoingCounts = new HashMap<>();
        for (Profile profile : data.players.values()) for (UUID from : profile.incoming)
            outgoingCounts.merge(from, 1, Integer::sum);
        for (var entry : data.players.entrySet()) {
            UUID owner = entry.getKey(); Profile p = entry.getValue();
            for (UUID friend : p.friends.keySet()) if (!data.friends(owner, friend))
                throw new IllegalArgumentException("Asymmetric friendship");
            for (UUID from : p.incoming) if (p.friends.containsKey(from) || data.players.get(from).incoming.contains(owner))
                throw new IllegalArgumentException("Conflicting friend request");
            if (outgoingCounts.getOrDefault(owner, 0) > MAX_CONNECTIONS) throw new IllegalArgumentException("Too many outgoing requests");
        }
        return data;
    }
}
