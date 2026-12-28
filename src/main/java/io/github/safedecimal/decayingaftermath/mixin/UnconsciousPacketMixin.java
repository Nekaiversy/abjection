package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.server.ServerAftermathSystem;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Enforce unconsciousness on the server after vanilla has transferred the packet to its server thread. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class UnconsciousPacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method={"handleContainerClick","handlePlaceRecipe","handleSetCreativeModeSlot"},
            at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
                    shift=At.Shift.AFTER),cancellable=true)
    private void abjection$afterlifeHasNoStorage(CallbackInfo ci) {
        if(ServerAftermathSystem.active(player)) ci.cancel();
    }

    @Inject(method="handleTeleportToEntityPacket",at=@At(value="INVOKE",
            target="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift=At.Shift.AFTER),cancellable=true)
    private void decayingAftermath$noSpectatorTeleport(CallbackInfo ci) {
        if (ServerAftermathSystem.active(player)) ci.cancel();
    }
    @Inject(method="handleClientCommand",at=@At(value="INVOKE",
            target="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift=At.Shift.AFTER),cancellable=true)
    private void decayingAftermath$noEarlyRespawn(ServerboundClientCommandPacket packet,CallbackInfo ci) {
        if (ServerAftermathSystem.active(player) && packet.getAction()==ServerboundClientCommandPacket.Action.PERFORM_RESPAWN) ci.cancel();
    }

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void decayingAftermath$blockUnconsciousMovement(CallbackInfo ci) {
        if (!ServerMedicalSystem.canMove(player)) {
            // Correct the client as well as refusing its movement, so a modified client cannot walk while unconscious.
            if (io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(player)==null) player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$blockUnconsciousInput(CallbackInfo ci) {
        if (!ServerMedicalSystem.canMove(player)) ci.cancel();
    }

    @Shadow public abstract void ackBlockChangesUpTo(int sequence);

    @Inject(method = {"handleAttack","handlePunch"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$checkAttack(CallbackInfo ci) {
        if (!ServerMedicalSystem.canAct(player) || !ServerMedicalSystem.canGrip(player,InteractionHand.MAIN_HAND)) ci.cancel();
    }

    @Inject(method = "handleInteract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$checkInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (!ServerMedicalSystem.canAct(player) || !ServerMedicalSystem.canGrip(player,packet.hand())) ci.cancel();
    }

    @Inject(method = "handleUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$checkUseItem(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (!ServerMedicalSystem.canAct(player) || !ServerMedicalSystem.canGrip(player,packet.hand())) {
            ackBlockChangesUpTo(packet.sequence());
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$checkUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (!ServerMedicalSystem.canAct(player) || !ServerMedicalSystem.canGrip(player,packet.hand())) {
            ackBlockChangesUpTo(packet.sequence());
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void abjection$checkPlayerAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        boolean blocked=switch(packet.getAction()) {
            case START_DESTROY_BLOCK, CHANGE_DESTROY_DIRECTION, STOP_DESTROY_BLOCK, STAB ->
                    !ServerMedicalSystem.canGrip(player,InteractionHand.MAIN_HAND);
            case RELEASE_USE_ITEM -> player.isUsingItem() && !ServerMedicalSystem.canGrip(player,player.getUsedItemHand());
            default -> false;
        };
        if (blocked || !ServerMedicalSystem.canAct(player)) {
            if (player.isUsingItem() && !ServerMedicalSystem.canGrip(player,player.getUsedItemHand())) player.stopUsingItem();
            ackBlockChangesUpTo(packet.getSequence());
            ci.cancel();
        }
    }
}
