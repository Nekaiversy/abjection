package io.github.safedecimal.decayingaftermath.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Source is a hotbar menu slot for equip, or a worn-case action. No client-provided item data. */
public record BriefcaseAction(int mount, int source) implements CustomPacketPayload {
    public static final int OPEN = -1, DETACH = -2;
    public static final Type<BriefcaseAction> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("abjection", "briefcase_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BriefcaseAction> CODEC =
            CustomPacketPayload.codec((action, buf) -> buf.writeByte(action.mount).writeByte(action.source),
                    buf -> new BriefcaseAction(buf.readByte(), buf.readByte()));
    @Override public Type<BriefcaseAction> type() { return TYPE; }
}
