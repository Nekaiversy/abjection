package io.github.safedecimal.decayingaftermath.network;

import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy.Phase;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** The timer and cinematic come from the server. No client action completes a session. */
public record AftermathPayload(Phase phase, boolean depression,int remainingTicks,long token)
        implements CustomPacketPayload {
    public static final AftermathPayload NONE=new AftermathPayload(Phase.INACTIVE,false,0,0);
    public static final Type<AftermathPayload> TYPE=new Type<>(Identifier.fromNamespaceAndPath("abjection","afterlife"));
    public static final StreamCodec<RegistryFriendlyByteBuf,AftermathPayload> CODEC=CustomPacketPayload.codec(
            (p,b)->{ b.writeEnum(p.phase); b.writeBoolean(p.depression);
                      b.writeVarInt(p.remainingTicks); b.writeLong(p.token); },
            b->new AftermathPayload(b.readEnum(Phase.class),b.readBoolean(),b.readVarInt(),b.readLong()));
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
