package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client preference for the player's voice; the server associates it with the sender. */
public record VoicePreferencePayload(boolean female) implements CustomPacketPayload {
    public static final Type<VoicePreferencePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("abjection", "voice_preference_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VoicePreferencePayload> CODEC =
            CustomPacketPayload.codec(
                    (payload, buffer) -> buffer.writeBoolean(payload.female),
                    buffer -> new VoicePreferencePayload(buffer.readBoolean()));

    @Override
    public Type<VoicePreferencePayload> type() {
        return TYPE;
    }
}
