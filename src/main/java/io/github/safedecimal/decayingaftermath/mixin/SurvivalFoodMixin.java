package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.medical.FoodMoodPolicy;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eating remains vanilla. It supplies metabolism and mood response, not vanilla HP or instantaneous tissue repair. */
@Mixin(FoodProperties.class)
public abstract class SurvivalFoodMixin {
    @Inject(method="onConsume",at=@At("TAIL"))
    private void decayingAftermath$feedReserves(Level level,LivingEntity entity,ItemStack stack,
            Consumable consumable,CallbackInfo ci) {
        if(entity instanceof ServerPlayer player && ServerMedicalSystem.canAct(player)) {
            int nutrition=((FoodProperties)(Object)this).nutrition();
            var body = ServerMedicalSystem.get(player);
            body.consume(Math.max(0,nutrition)*.05f,0);
            var impact = FoodMoodPolicy.forStack(stack, nutrition, body.profile().withAcquired(
                    body.survival().mental().acquiredPhobiasMask(),
                    body.survival().mental().acquiredDislikesMask()));
            var cat = FoodMoodPolicy.foodCategory(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
            body.survival().mental().noteConsumedFoodCategory(cat);
            if (impact.moodDelta() != 0 || impact.stressDelta() > 0 || impact.psychosisDelta() > 0) {
                body.consumeMood(impact.moodDelta(), impact.stressDelta(), impact.psychosisDelta());
            }
        }
    }
}
