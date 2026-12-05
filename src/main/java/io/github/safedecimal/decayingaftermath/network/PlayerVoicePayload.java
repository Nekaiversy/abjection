package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Timing for the owner's spatial voice clip; audio itself uses the normal server sound packet. */
public record PlayerVoicePayload(String event, int durationTicks, int breathPhase) implements CustomPacketPayload {
    public static final Type<PlayerVoicePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("abjection", "voice_clip_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerVoicePayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> {
                buffer.writeUtf(payload.event, 128);
                buffer.writeVarInt(payload.durationTicks);
                buffer.writeByte(payload.breathPhase);
            },
            buffer -> new PlayerVoicePayload(buffer.readUtf(128), buffer.readVarInt(), buffer.readUnsignedByte()));

    @Override public Type<PlayerVoicePayload> type() { return TYPE; }
}
