package io.github.safedecimal.decayingaftermath.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** World-owned lives. Player entity replacement, healing and logging out never replenish this ledger. */
public final class LifeLedger {
    public boolean enabled;
    public int initial = 3;
    public long revision;
    public final Map<UUID, Entry> players = new HashMap<>();
    public final Map<UUID, Integer> released = new HashMap<>();
    public static final class Entry {
        public int remaining, capacity, returnMode;
        public boolean ownedBan;
        public boolean refusalUsed;
        public int berserkTicks, adrenalineCrashTicks;
        public String name = "";
        Entry(int count) { remaining = capacity = count; }
    }
    public Entry player(UUID id) { return players.computeIfAbsent(id, key -> new Entry(initial)); }
    public int lose(UUID id) { Entry e = player(id); e.remaining = Math.max(0, e.remaining - 1); return e.remaining; }
    public JsonObject json() {
        var root = new JsonObject(); root.addProperty("enabled", enabled); root.addProperty("initial", initial);
        root.addProperty("revision", revision); var entries = new JsonObject();
        players.forEach((id,e) -> { var n = new JsonObject(); n.addProperty("remaining",e.remaining);
            n.addProperty("capacity",e.capacity); n.addProperty("returnMode",e.returnMode);
            n.addProperty("ownedBan",e.ownedBan); n.addProperty("name",e.name);
            n.addProperty("refusalUsed",e.refusalUsed);n.addProperty("berserkTicks",e.berserkTicks);
            n.addProperty("adrenalineCrashTicks",e.adrenalineCrashTicks);entries.add(id.toString(),n); });
        root.add("players",entries); var releases = new JsonObject();
        released.forEach((id, mode) -> releases.addProperty(id.toString(),mode)); root.add("released",releases);
        return root;
    }
    public static LifeLedger read(JsonObject root) {
        var data = new LifeLedger(); data.enabled = root.get("enabled").getAsBoolean();
        data.initial = checked(root.get("initial").getAsInt(),1,100); data.revision = root.get("revision").getAsLong();
        root.getAsJsonObject("players").entrySet().forEach(pair -> {
            var n = pair.getValue().getAsJsonObject(); var e = new Entry(checked(n.get("capacity").getAsInt(),1,100));
            e.remaining = checked(n.get("remaining").getAsInt(),0,e.capacity);
            e.returnMode = checked(n.get("returnMode").getAsInt(),0,3);
            e.ownedBan = n.get("ownedBan").getAsBoolean(); e.name = n.get("name").getAsString();
            e.refusalUsed=n.has("refusalUsed")&&n.get("refusalUsed").getAsBoolean();
            e.berserkTicks=n.has("berserkTicks")?checked(n.get("berserkTicks").getAsInt(),0,18000):0;
            e.adrenalineCrashTicks=n.has("adrenalineCrashTicks")?checked(n.get("adrenalineCrashTicks").getAsInt(),0,60):0;
            data.players.put(UUID.fromString(pair.getKey()),e);
        });
        if (root.has("released")) root.getAsJsonObject("released").entrySet().forEach(pair ->
                data.released.put(UUID.fromString(pair.getKey()),checked(pair.getValue().getAsInt(),0,3)));
        return data;
    }
    private static int checked(int value,int low,int high) {
        if(value<low||value>high) throw new IllegalArgumentException("Invalid life ledger value: "+value);
        return value;
    }
}
