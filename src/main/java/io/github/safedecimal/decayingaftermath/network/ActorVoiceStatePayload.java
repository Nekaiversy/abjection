package io.github.safedecimal.decayingaftermath.network;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Cancels only the named actor's entity-bound voice, including delayed echoes. */
public record ActorVoiceStatePayload(UUID actor, boolean silent) implements CustomPacketPayload {
    public static final Type<ActorVoiceStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("abjection", "actor_voice_state_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActorVoiceStatePayload> CODEC = CustomPacketPayload.codec(
            (payload, buffer) -> { buffer.writeUUID(payload.actor); buffer.writeBoolean(payload.silent); },
            buffer -> new ActorVoiceStatePayload(buffer.readUUID(), buffer.readBoolean()));
    @Override public Type<ActorVoiceStatePayload> type() { return TYPE; }
}
