package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerAftermathSystem;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import io.github.safedecimal.decayingaftermath.medical.MedicalDeathPolicy;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ServerPlayer.class,priority=1500)
public abstract class AftermathDeathMixin {
    @Inject(method="findRespawnPositionAndUseSpawnBlock",at=@At("HEAD"),cancellable=true)
    private void abjection$arriveInAsh(boolean consume, TeleportTransition.PostTeleportTransition post,
                                      CallbackInfoReturnable<TeleportTransition> result) {
        var transition=ServerAftermathSystem.destination((ServerPlayer)(Object)this,post);
        if(transition!=null) result.setReturnValue(transition);
    }

    @Inject(method="isInvulnerableTo",at=@At("HEAD"),cancellable=true)
    private void abjection$invulnerable(CallbackInfoReturnable<Boolean> result) {
        if(ServerAftermathSystem.active((ServerPlayer)(Object)this)) result.setReturnValue(true);
    }

    @Inject(method={"awardStat","resetStat","awardRecipesByKey","giveExperiencePoints","giveExperienceLevels"},
            at=@At("HEAD"),cancellable=true)
    private void abjection$freezeProgress(CallbackInfo ci) {
        if(ServerAftermathSystem.active((ServerPlayer)(Object)this)) ci.cancel();
    }

    @Inject(method="awardRecipes",at=@At("HEAD"),cancellable=true)
    private void abjection$freezeRecipes(CallbackInfoReturnable<Integer> result) {
        if(ServerAftermathSystem.active((ServerPlayer)(Object)this)) result.setReturnValue(0);
    }

    @Inject(method="die(Lnet/minecraft/world/damagesource/DamageSource;)V",at=@At("HEAD"),cancellable=true)
    private void decayingAftermath$blackoutIsNotDeath(DamageSource source,CallbackInfo ci) {
        ServerPlayer player=(ServerPlayer)(Object)this;
        if(ServerAftermathSystem.active(player)) {ci.cancel();return;}
        boolean explicit=source.is(DamageTypes.GENERIC_KILL)||source.is(DamageTypes.FELL_OUT_OF_WORLD);
        var body=ServerMedicalSystem.get(player).snapshot();
        if((explicit||body.mode()==io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode.DEAD)
                && io.github.safedecimal.decayingaftermath.server.ServerLifeSystem.tryRefuseDeath(player)){
            ci.cancel();return;
        }
        if(MedicalDeathPolicy.rejectBlackoutDeath(body,explicit) || (body.mode()!=io.github.safedecimal.decayingaftermath.medical.BodySnapshot.Mode.DEAD && !explicit)) {
            // Only true medical Mode.DEAD or explicit void/kill may kill the player; never vanilla HP=0.
            ServerMedicalSystem.mirrorHealth(player);MedicalNetwork.sync(player,body);ci.cancel();
        }
    }
    // Only reached after death vetoes, before vanilla drops or keepInventory.
    @Inject(method="die", at=@At(value="INVOKE", target="Lnet/minecraft/server/level/ServerPlayer;removeEntitiesOnShoulder()V"))
    private void abjection$dropPack(DamageSource source, CallbackInfo ci) {
        io.github.safedecimal.decayingaftermath.ragdola.RagWorld.death((ServerPlayer)(Object)this,source);
        io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem.dropOnDeath((ServerPlayer)(Object)this);
    }

    @Inject(method="die(Lnet/minecraft/world/damagesource/DamageSource;)V",at=@At("TAIL"))
    private void decayingAftermath$beginAfterlife(DamageSource source,CallbackInfo ci) {
        ServerPlayer player=(ServerPlayer)(Object)this;
        boolean lastLife=io.github.safedecimal.decayingaftermath.server.ServerLifeSystem.onDeath(player);
        ServerAftermathSystem.onDeath(player,lastLife);
    }
}
