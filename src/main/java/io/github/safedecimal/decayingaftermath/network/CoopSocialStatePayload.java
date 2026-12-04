package io.github.safedecimal.decayingaftermath.network;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Only the recipient's own friends/requests and grants are disclosed. */
public record CoopSocialStatePayload(List<Entry> entries, String feedbackKey) implements CustomPacketPayload {
    public static final int FRIEND = CoopSocialData.FRIEND, INCOMING = CoopSocialData.INCOMING, OUTGOING = CoopSocialData.OUTGOING;
    public static final int MAX_ENTRIES = CoopSocialData.MAX_CONNECTIONS * 3;
    public static final Type<CoopSocialStatePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("abjection", "coop_social_state_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CoopSocialStatePayload> CODEC =
            CustomPacketPayload.codec(CoopSocialStatePayload::write, CoopSocialStatePayload::read);
    public record Entry(UUID id, String name, int relation, long permissions, boolean online) {
        public Entry {
            if (id == null || !CoopSocialData.validName(name) || relation < FRIEND || relation > OUTGOING
                    || !CoopPermission.validMask(permissions)) throw new IllegalArgumentException("Invalid social entry");
        }
    }
    public CoopSocialStatePayload {
        if (entries == null || entries.size() > MAX_ENTRIES || feedbackKey == null || feedbackKey.length() > 96)
            throw new IllegalArgumentException("Invalid social state");
        entries = List.copyOf(entries);
    }
    @Override public Type<CoopSocialStatePayload> type() { return TYPE; }
    private void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(entries.size());
        for (Entry e : entries) {
            b.writeUUID(e.id); b.writeUtf(e.name, 16); b.writeVarInt(e.relation); b.writeLong(e.permissions); b.writeBoolean(e.online);
        }
        b.writeUtf(feedbackKey, 96);
    }
    private static CoopSocialStatePayload read(RegistryFriendlyByteBuf b) {
        int count = b.readVarInt();
        if (count < 0 || count > MAX_ENTRIES) throw new IllegalArgumentException("Too many social entries");
        List<Entry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) entries.add(new Entry(b.readUUID(), b.readUtf(16), b.readVarInt(), b.readLong(), b.readBoolean()));
        return new CoopSocialStatePayload(entries, b.readUtf(96));
    }
}
