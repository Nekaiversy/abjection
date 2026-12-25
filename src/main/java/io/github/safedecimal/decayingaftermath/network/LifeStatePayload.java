package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A snapshot is silent even when it re-synchronizes an ongoing animation or effect. */
public record LifeStatePayload(boolean enabled, boolean dedicated, boolean banOnZero,
        int remaining, int capacity, int event, long revision) implements CustomPacketPayload {
    public static final int SNAPSHOT = 0, SETUP = 1, ENABLED = 2, LOST = 3, CHANGED = 4,
            REFUSED = 5, BERSERK_WARNING = 6, BERSERK_END = 7;
    public static final Type<LifeStatePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("abjection", "life_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LifeStatePayload> CODEC = CustomPacketPayload.codec(
            (p,b) -> { b.writeBoolean(p.enabled); b.writeBoolean(p.dedicated); b.writeBoolean(p.banOnZero);
                b.writeVarInt(p.remaining); b.writeVarInt(p.capacity); b.writeVarInt(p.event); b.writeLong(p.revision); },
            b -> new LifeStatePayload(b.readBoolean(), b.readBoolean(), b.readBoolean(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readLong()));
    @Override public Type<LifeStatePayload> type() { return TYPE; }
}
