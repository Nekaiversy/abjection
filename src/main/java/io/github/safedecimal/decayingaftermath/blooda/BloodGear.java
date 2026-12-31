package io.github.safedecimal.decayingaftermath.blooda;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** A single pigment travels with the stack through inventory, drops and saves. */
public final class BloodGear {
    private static final String KEY="abjection:blood_rgb";
    private BloodGear() {}

    static void onHit(LivingEntity victim,DamageSource source,BodyPart part,int rgb) {
        if(source.getDirectEntity() instanceof LivingEntity attacker && attacker!=victim) {
            var weapon=attacker.getMainHandItem();
            if(weapon.is(ItemTags.SWORDS)||weapon.is(ItemTags.AXES)) stain(weapon,rgb);
        }
        stain(victim.getItemBySlot(slot(part)),rgb);
    }

    static EquipmentSlot slot(BodyPart part) {
        return part==BodyPart.HEAD ? EquipmentSlot.HEAD : part.isLeg()?EquipmentSlot.LEGS:EquipmentSlot.CHEST;
    }

    static void stain(ItemStack stack,int rgb) {
        if(stack.isEmpty() || stack.getMaxStackSize()!=1)return;
        int previous=color(stack);
        int pigment=previous<0 ? rgb : BloodColor.mix(previous,rgb,.65);
        if(previous!=pigment)CustomData.update(DataComponents.CUSTOM_DATA,stack,tag->tag.putInt(KEY,pigment));
    }

    public static int color(ItemStack stack) {
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if(data==null)return -1;
        int rgb=data.copyTag().getIntOr(KEY,-1);
        return rgb>=0 && rgb<=0xffffff?rgb:-1;
    }
}
