package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** Botched chemical syringe or bottle synthesized on the Chemical Workbench. */
public final class BotchedChemistryItem extends Item {
    public static final String ERROR_KEY = "abjection_chem_error";
    private final boolean syringe;

    public BotchedChemistryItem(Properties properties, boolean syringe) {
        super(properties);
        this.syringe = syringe;
    }

    public static void setError(ItemStack stack, ChemicalRecipeBook.ChemErrorType error) {
        if (stack == null || stack.isEmpty() || error == null) return;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(ERROR_KEY, error.ordinal()));
    }

    public static ChemicalRecipeBook.ChemErrorType getError(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ChemicalRecipeBook.ChemErrorType.CAUSTIC_BURN;
        var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int idx = tag.getIntOr(ERROR_KEY, ChemicalRecipeBook.ChemErrorType.CAUSTIC_BURN.ordinal());
        var vals = ChemicalRecipeBook.ChemErrorType.values();
        return vals[Math.clamp(idx, 0, vals.length - 1)];
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server && !ServerMedicalSystem.canAct(server)) {
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        if (syringe && level.isClientSide()) {
            player.playSound(SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath("abjection", "procedure_syringe")), 0.65f, 1.0f);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return syringe ? 24 : 32;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return syringe ? ItemUseAnimation.BOW : ItemUseAnimation.DRINK;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            if (!ServerMedicalSystem.canAct(player)) return stack;
            var error = getError(stack);
            BodyModel body = ServerMedicalSystem.get(player);
            BodyPart site = syringe ? BodyPart.LEFT_ARM : BodyPart.TORSO;
            String thought = ChemicalRecipeBook.applyBotchedChemistry(body, site, error, syringe);
            ServerMedicalSystem.mirrorHealth(player);
            MedicalNetwork.sync(player, body.snapshot());
            if (thought != null) MedicalNetwork.thought(player, thought);
            if (!syringe) player.playSound(SoundEvents.GENERIC_DRINK.value(), 1.0f, 0.9f);
        }
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            stack.shrink(1);
            ItemStack returned = new ItemStack(syringe ? MedicalItems.EMPTY_SYRINGE : Items.GLASS_BOTTLE);
            if (stack.isEmpty()) return returned;
            if (!player.getInventory().add(returned)) {
                player.drop(returned, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        var error = getError(stack);
        tooltip.accept(Component.literal("§c" + error.titleRu));
        tooltip.accept(Component.literal("§7" + error.noteRu));
    }
}
