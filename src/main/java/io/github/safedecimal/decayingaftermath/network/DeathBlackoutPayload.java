package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent on death, echoed when playback finishes. The server owns the minimum wait. */
public record DeathBlackoutPayload(long token,boolean surprise) implements CustomPacketPayload {
    public static final Type<DeathBlackoutPayload> TYPE=new Type<>(Identifier.fromNamespaceAndPath("abjection","death_blackout"));
    public static final StreamCodec<RegistryFriendlyByteBuf,DeathBlackoutPayload> CODEC=CustomPacketPayload.codec(
            (p,b)->{ b.writeLong(p.token); b.writeBoolean(p.surprise); },
            b->new DeathBlackoutPayload(b.readLong(),b.readBoolean()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
