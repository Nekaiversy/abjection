package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A single press on the local player's crisis screen. */
public record CrisisClickPayload(int step) implements CustomPacketPayload {
    public static final Type<CrisisClickPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("abjection", "crisis_click"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CrisisClickPayload> CODEC =
            CustomPacketPayload.codec((p,b) -> b.writeByte(p.step), b -> new CrisisClickPayload(b.readUnsignedByte()));

    @Override public Type<CrisisClickPayload> type() { return TYPE; }
}
