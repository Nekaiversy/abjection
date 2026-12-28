package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.server.ServerBodyOwner;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.safedecimal.decayingaftermath.compat.MedicalDamageContext;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Removes vanilla player HP & HP-death; routes all hits directly to anatomical medical body parts. */
@Mixin(Player.class)
public abstract class PlayerBodyMixin {
    @Inject(method="touch",at=@At("HEAD"),cancellable=true)
    private void abjection$noPickupsInAsh(Entity entity, CallbackInfo ci) {
        if ((Object)this instanceof ServerPlayer player
                && io.github.safedecimal.decayingaftermath.server.ServerAftermathSystem.active(player)) ci.cancel();
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void decayingAftermath$noUnconsciousAttack(Entity target, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && (!ServerMedicalSystem.canAct(player)
                || !ServerMedicalSystem.canGrip(player,net.minecraft.world.InteractionHand.MAIN_HAND))) ci.cancel();
    }

    @Inject(method = "canBeSeenAsEnemy", at = @At("HEAD"), cancellable = true)
    private void abjection$ignoreProtectedPlayer(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer player && ServerMedicalSystem.hiddenFromHostiles(player)) {
            cir.setReturnValue(false);
        }
    }

    /** Check before vanilla applies hit reactions, equipment damage or knockback, including arrows already in flight. */
    @Inject(method = "isInvulnerableTo", at = @At("HEAD"), cancellable = true)
    private void abjection$lastStandMobDamage(ServerLevel level, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayer player
                && (source.getEntity() instanceof Mob || source.getDirectEntity() instanceof Mob)
                && ServerMedicalSystem.inLastStand(player)) cir.setReturnValue(true);
    }

    @Inject(method = "canEat", at = @At("RETURN"), cancellable = true)
    private void abjection$allowEatingByMedicalNutrition(boolean alwaysEdible, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player && (player.isCreative() || player.isSpectator())) return;
        if ((Object) this instanceof ServerPlayer player && ServerMedicalSystem.isReady(player)) {
            cir.setReturnValue(ServerMedicalSystem.get(player).snapshot().survival().canIngest(alwaysEdible));
        } else if ((Object) this instanceof Player player && player.level().isClientSide()
                && io.github.safedecimal.decayingaftermath.client.ClientMedicalState.received()) {
            cir.setReturnValue(io.github.safedecimal.decayingaftermath.client.ClientMedicalState.snapshot().survival().canIngest(alwaysEdible));
        }
    }

    @WrapMethod(method = "actuallyHurt")
    private void decayingAftermath$damageBody(ServerLevel level, DamageSource source,
            float unmitigatedAmount, Operation<Void> original) {
        if ((Object) this instanceof ServerPlayer player) {
            if (player.isInvulnerableTo(level, source)) return;
            try (var scope = MedicalDamageContext.begin(player, source)) {
                ServerMedicalSystem.applyIncomingHit(player, level, source, unmitigatedAmount);
                scope.complete();
            }
        } else original.call(level, source, unmitigatedAmount);
    }

    /** LivingEntity owns inherited health methods; vanilla player HP variable is completely excised. */
    @Mixin(LivingEntity.class)
    public abstract static class Health implements ServerBodyOwner {
        @Shadow protected boolean dead;
        @Shadow public int deathTime;
        @Unique private BodyModel decayingAftermath$body;
        @Unique private boolean decayingAftermath$bodyReady;

        /** Covers direct sight checks outside the usual combat and non-combat target selectors. */
        @Inject(method = "hasLineOfSight(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;D)Z",
                at = @At("HEAD"), cancellable = true)
        private void abjection$hideLastStandFromMobSight(Entity target, ClipContext.Block blocks, ClipContext.Fluid fluids,
                double targetY, CallbackInfoReturnable<Boolean> cir) {
            if ((Object) this instanceof Mob && target instanceof ServerPlayer player && ServerMedicalSystem.inLastStand(player))
                cir.setReturnValue(false);
        }

        @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
        private void abjection$noMobPushDuringLastStand(Entity other, CallbackInfo ci) {
            Object self = this;
            if (self instanceof ServerPlayer player && other instanceof Mob && ServerMedicalSystem.inLastStand(player))
                ci.cancel();
            else if (self instanceof Mob && other instanceof ServerPlayer target && ServerMedicalSystem.inLastStand(target))
                ci.cancel();
        }

        @Inject(method = "increaseAirSupply", at = @At("RETURN"), cancellable = true)
        private void abjection$gradualAirRecovery(int currentAir, CallbackInfoReturnable<Integer> cir) {
            if ((Object) this instanceof Player player && !player.isCreative() && !player.isSpectator()) {
                // Vanilla refills five points per tick (three seconds from empty). Use fifteen
                // seconds and preserve lower results supplied by other breathing mechanics.
                cir.setReturnValue(Math.min(cir.getReturnValueI(), currentAir + 1));
            }
        }

        @Override public boolean decayingAftermath$isVanillaDead() { return dead; }

        @Override public BodyModel decayingAftermath$getBody() {
            if (decayingAftermath$body == null) decayingAftermath$body = new BodyModel();
            return decayingAftermath$body;
        }
        @Override public void decayingAftermath$setBody(BodyModel body) {
            decayingAftermath$body = java.util.Objects.requireNonNull(body);
            decayingAftermath$bodyReady = true;
        }
        @Override public boolean decayingAftermath$isBodyReady() { return decayingAftermath$bodyReady; }
        @Override public void decayingAftermath$setBodyReady(boolean ready) { decayingAftermath$bodyReady = ready; }
        @Override @Invoker("checkTotemDeathProtection")
        public abstract boolean decayingAftermath$tryTotem(DamageSource source);
        @Override @Invoker("getDamageAfterMagicAbsorb")
        public abstract float decayingAftermath$afterMagic(DamageSource source, float amount);
        @Override @Invoker("doHurtEquipment")
        public abstract void decayingAftermath$hurtEquipment(DamageSource source, float amount, EquipmentSlot... slots);

        @Inject(method = "getHealth", at = @At("HEAD"), cancellable = true)
        private void abjection$medicalHealthOnly(CallbackInfoReturnable<Float> cir) {
            if ((Object) this instanceof ServerPlayer player) {
                BodyModel body = decayingAftermath$body;
                cir.setReturnValue(body != null && body.mode() == BodySnapshot.Mode.DEAD ? 0.0F : player.getMaxHealth());
            }
        }

        @Inject(method = "setHealth", at = @At("HEAD"), cancellable = true)
        private void abjection$removeVanillaHealthWrite(float value, CallbackInfo ci) {
            if ((Object) this instanceof Player) {
                ci.cancel();
            }
        }

        @Inject(method = "isDeadOrDying", at = @At("HEAD"), cancellable = true)
        private void abjection$medicalDeathCheckOnly(CallbackInfoReturnable<Boolean> cir) {
            if ((Object) this instanceof ServerPlayer) {
                BodyModel body = decayingAftermath$body;
                cir.setReturnValue(body != null && body.mode() == BodySnapshot.Mode.DEAD);
            }
        }

        @Inject(method = "kill", at = @At("HEAD"), cancellable = true)
        private void abjection$medicalKill(ServerLevel level, CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer player) {
                ServerMedicalSystem.killMedically(player, player.damageSources().genericKill());
                ci.cancel();
            }
        }

        @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
        private void abjection$preventStaleServerDeathTime(CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer player) {
                BodyModel body = decayingAftermath$body;
                if (body == null || body.mode() != BodySnapshot.Mode.DEAD) {
                    this.deathTime = 0;
                    ci.cancel();
                }
            }
        }

        @Inject(method = "heal", at = @At("HEAD"), cancellable = true)
        private void decayingAftermath$adaptHealing(float amount, CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer player && decayingAftermath$bodyReady
                    && !ServerMedicalSystem.isHealthBridge()) {
                ServerMedicalSystem.adaptHealing(player, amount);
                ci.cancel();
            }
        }

        @Inject(method = "readAdditionalSaveData", at = @At("HEAD"))
        private void decayingAftermath$beginLoad(ValueInput input, CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer) decayingAftermath$bodyReady = false;
        }
        @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
        private void decayingAftermath$loadBody(ValueInput input, CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer player) ServerMedicalSystem.load(player, input);
        }
        @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
        private void decayingAftermath$saveBody(ValueOutput output, CallbackInfo ci) {
            if ((Object) this instanceof ServerPlayer player) ServerMedicalSystem.save(player, output);
        }
    }
}
