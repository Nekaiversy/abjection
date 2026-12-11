package io.github.safedecimal.decayingaftermath.medical;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** The duration and one-use permission belong to the world life ledger, not a removable potion. */
public final class BerserkEffects {
    public static final int DURATION=20*60*15;
    public static final Holder<MobEffect> MAXIMUM=Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            Identifier.fromNamespaceAndPath("abjection","berserk_maximum"),new Maximum());
    private BerserkEffects(){}
    public static void register(){}
    private static final class Maximum extends MobEffect {
        Maximum(){
            super(MobEffectCategory.BENEFICIAL,0xFFD43B);
            addAttributeModifier(Attributes.ATTACK_DAMAGE,id("damage"),8,AttributeModifier.Operation.ADD_VALUE);
            addAttributeModifier(Attributes.ATTACK_SPEED,id("attack_speed"),1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            addAttributeModifier(Attributes.MOVEMENT_SPEED,id("speed"),.4,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            addAttributeModifier(Attributes.KNOCKBACK_RESISTANCE,id("knockback"),1,AttributeModifier.Operation.ADD_VALUE);
        }
        private static Identifier id(String suffix){return Identifier.fromNamespaceAndPath("abjection","berserk_"+suffix);}
    }
}
