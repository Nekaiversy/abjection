package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.medical.FoodMoodPolicy;
import io.github.safedecimal.decayingaftermath.server.ServerFoodAppetite;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FoodProperties.class)
public abstract class SurvivalFoodMixin {
    @Inject(method="onConsume",at=@At("TAIL"))
    private void decayingAftermath$feedReserves(Level level,LivingEntity entity,ItemStack stack,
            Consumable consumable,CallbackInfo ci) {
        if(entity instanceof ServerPlayer player && ServerMedicalSystem.isReady(player)
                && !player.isCreative() && !player.isSpectator()) {
            if(!ServerMedicalSystem.canAct(player))return;
            FoodProperties food = (FoodProperties) (Object) this;
            int nutrition = food.nutrition();
            if (nutrition > 0 && !food.canAlwaysEat()) ServerFoodAppetite.ate(player, stack.getItem());
            var body = ServerMedicalSystem.get(player);
            body.consume(Math.max(0,nutrition)*.05f,0);
            var impact = FoodMoodPolicy.forStack(stack, nutrition, body.profile().withAcquired(
                    body.survival().mental().acquiredPhobiasMask(),
                    body.survival().mental().acquiredDislikesMask()));
            var cat = FoodMoodPolicy.foodCategory(
                    BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
            body.survival().mental().noteConsumedFoodCategory(cat);
            if (impact.moodDelta() != 0 || impact.stressDelta() > 0 || impact.psychosisDelta() > 0) {
                body.consumeMood(impact.moodDelta(), impact.stressDelta(), impact.psychosisDelta());
            }
        }
    }

    @Redirect(method="onConsume",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
    private void abjection$deferVanillaNutrition(FoodData data,FoodProperties food,Level level,
            LivingEntity entity,ItemStack stack,Consumable consumable) {
        if(entity instanceof Player player && !player.isCreative() && !player.isSpectator()) {
            if(player instanceof ServerPlayer server && ServerMedicalSystem.isReady(server))return;
            if(level.isClientSide() && io.github.safedecimal.decayingaftermath.client.ClientMedicalState.received())return;
        }
        data.eat(food);
    }

    @Mixin(Consumable.class)
    public abstract static class ConsumableUse {
        @Inject(method = "startConsuming", at = @At("HEAD"), cancellable = true)
        private void abjection$checkAppetite(LivingEntity entity, ItemStack stack, InteractionHand hand,
                CallbackInfoReturnable<InteractionResult> cir) {
            if (!(entity instanceof ServerPlayer player)) return;
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null || food.nutrition() <= 0) return;
            if (!ServerMedicalSystem.canAct(player) || !ServerMedicalSystem.get(player).snapshot().survival().canIngest(food.canAlwaysEat()) || (!food.canAlwaysEat() && player.canEat(false)
                    && ServerFoodAppetite.refuses(player, stack.getItem()))) cir.setReturnValue(InteractionResult.FAIL);
        }
    }

    @Mixin(CakeBlock.class)
    public abstract static class Cake {
        @Inject(method = "eat", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/entity/player/Player;awardStat(Lnet/minecraft/resources/Identifier;)V"),
                cancellable = true)
        private static void abjection$eatCake(LevelAccessor level, BlockPos pos, BlockState state, Player eater,
                CallbackInfoReturnable<InteractionResult> cir) {
            if (!(eater instanceof ServerPlayer player)) return;
            if (!ServerMedicalSystem.canAct(player) || ServerFoodAppetite.refuses(player, Items.CAKE)) {
                cir.setReturnValue(InteractionResult.FAIL);
                return;
            }
            ServerFoodAppetite.ate(player, Items.CAKE);
            var body = ServerMedicalSystem.get(player);
            body.consume(.10f, 0);
            body.consumeMood(.09f, 0, 0);
        }
        @Redirect(method="eat",at=@At(value="INVOKE",target="Lnet/minecraft/world/food/FoodData;eat(IF)V"))
        private static void abjection$deferCakeNutrition(FoodData data,int nutrition,float saturation,
                LevelAccessor level,BlockPos pos,BlockState state,Player eater) {
            if(!eater.isCreative() && !eater.isSpectator()) {
                if(eater instanceof ServerPlayer player && ServerMedicalSystem.isReady(player))return;
                if(eater.level().isClientSide() && io.github.safedecimal.decayingaftermath.client.ClientMedicalState.received())return;
            }
            data.eat(nutrition,saturation);
        }

    }
}
