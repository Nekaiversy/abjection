package io.github.safedecimal.decayingaftermath.blooda;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import org.junit.jupiter.api.BeforeAll;
import static org.junit.jupiter.api.Assertions.*;

class BloodGearTest {
    @BeforeAll static void prepare() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if(!Items.IRON_SWORD.builtInRegistryHolder().areComponentsBound())
            Items.IRON_SWORD.builtInRegistryHolder().bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);
        if(!Items.STONE.builtInRegistryHolder().areComponentsBound())
            Items.STONE.builtInRegistryHolder().bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);

    }

    @org.junit.jupiter.api.Test void stackCopyKeepsPigmentAndOtherMetadata() {
        var sword=new ItemStack(Items.IRON_SWORD);
        sword.set(DataComponents.MAX_STACK_SIZE,1);
        CustomData.update(DataComponents.CUSTOM_DATA,sword,tag->tag.putInt("other",24));
        assertEquals(-1,BloodGear.color(sword));
        BloodGear.stain(sword,0x821012);
        var copy=sword.copy();
        assertEquals(0x821012,BloodGear.color(copy));
        assertEquals(24,copy.get(DataComponents.CUSTOM_DATA).copyTag().getIntOr("other",0));
        BloodGear.stain(copy,0x551122);
        assertNotEquals(BloodGear.color(copy),BloodGear.color(sword));
        var stack=new ItemStack(Items.STONE,3);
        BloodGear.stain(stack,0x821012);
        assertEquals(-1,BloodGear.color(stack));
    }
}
