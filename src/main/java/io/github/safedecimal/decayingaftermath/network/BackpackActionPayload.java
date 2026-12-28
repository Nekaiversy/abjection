package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Hotbar menu index to equip, or -1 to take the pack off. */
public record BackpackActionPayload(int slot) implements CustomPacketPayload {
    public static final Type<BackpackActionPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath("abjection", "backpack_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BackpackActionPayload> CODEC =
            CustomPacketPayload.codec((payload, buffer) -> buffer.writeVarInt(payload.slot),
                    buffer -> new BackpackActionPayload(buffer.readVarInt()));

    @Override public Type<BackpackActionPayload> type() { return TYPE; }
}
