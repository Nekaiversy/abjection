package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import java.util.UUID;

/** Actor identity always comes from the authenticated connection, never this packet. */
public record CoopSocialPayload(int action, UUID target, String name, long mask) implements CustomPacketPayload {
    public static final int GET = 0, SEND = 1, ACCEPT = 2, DECLINE = 3, CANCEL = 4, REMOVE = 5, SET_PERMISSIONS = 6;
    public static final UUID NO_TARGET = new UUID(0, 0);
    public static final Type<CoopSocialPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("abjection", "coop_social_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CoopSocialPayload> CODEC =
            CustomPacketPayload.codec(CoopSocialPayload::write, CoopSocialPayload::read);
    public CoopSocialPayload {
        if (target == null || name == null || name.length() > 16 || action < GET || action > SET_PERMISSIONS)
            throw new IllegalArgumentException("Invalid social request");
    }
    @Override public Type<CoopSocialPayload> type() { return TYPE; }
    private void write(RegistryFriendlyByteBuf b) { b.writeVarInt(action); b.writeUUID(target); b.writeUtf(name, 16); b.writeLong(mask); }
    private static CoopSocialPayload read(RegistryFriendlyByteBuf b) {
        return new CoopSocialPayload(b.readVarInt(), b.readUUID(), b.readUtf(16), b.readLong());
    }
}
