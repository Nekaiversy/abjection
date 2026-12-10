package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record LifeChoicePayload(int lives, long revision) implements CustomPacketPayload {
    public static final Type<LifeChoicePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("abjection", "life_choice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LifeChoicePayload> CODEC = CustomPacketPayload.codec(
            (p,b) -> { b.writeVarInt(p.lives); b.writeLong(p.revision); }, b -> new LifeChoicePayload(b.readVarInt(), b.readLong()));
    @Override public Type<LifeChoicePayload> type() { return TYPE; }
}
