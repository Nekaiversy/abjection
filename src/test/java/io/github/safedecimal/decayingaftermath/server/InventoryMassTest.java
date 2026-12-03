package io.github.safedecimal.decayingaftermath.server;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InventoryMassTest {
    @BeforeAll static void nativeItems() {
        SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
        // Since 26.3 the bootstrap registers item identities; world/data-pack loading binds prototypes.
        // These mass fixtures need only the native common prototype, plus their explicit test contents.
        for(var item:List.of(Items.COBBLESTONE,Items.SHULKER_BOX,Items.BUNDLE,Items.CROSSBOW,
                Items.IRON_INGOT,Items.ARROW,Items.IRON_SWORD)) {
            var holder=item.builtInRegistryHolder();
            if(!holder.areComponentsBound())holder.bindComponents(DataComponents.COMMON_ITEM_COMPONENTS);
        }
    }

    @Test void nestedContainersAndStackedContainerCopiesCannotHideTheirContents() {
        var stones=new ItemStack(Items.COBBLESTONE,64);
        var inner=new ItemStack(Items.SHULKER_BOX);
        inner.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(stones)));
        var outer=new ItemStack(Items.SHULKER_BOX);
        outer.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(inner)));
        assertEquals(48,InventoryMass.mass(stones));
        assertEquals(49.5f,InventoryMass.mass(inner));
        assertEquals(51,InventoryMass.mass(outer));
        outer.setCount(2);
        assertEquals(102,InventoryMass.mass(outer));
    }

    @Test void bundlesAndLoadedProjectilesAreOwnedMass() {
        var bundle=new ItemStack(Items.BUNDLE);
        bundle.set(DataComponents.BUNDLE_CONTENTS,new BundleContents(List.of(new ItemStackTemplate(Items.IRON_INGOT,12))));
        assertEquals(.2f+12*.35f,InventoryMass.mass(bundle),.00001);
        var crossbow=new ItemStack(Items.CROSSBOW);
        float empty=InventoryMass.mass(crossbow);
        crossbow.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(new ItemStackTemplate(Items.ARROW,3)));
        assertEquals(empty+3*.025f,InventoryMass.mass(crossbow),.00001);
    }

    @Test void excessiveNestingCannotTurnATonneIntoAnEmptyBox() {
        var nested=new ItemStack(Items.COBBLESTONE,64);
        for(int depth=0;depth<10;depth++) {
            var parent=new ItemStack(Items.SHULKER_BOX);
            parent.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(nested)));
            nested=parent;
        }
        assertTrue(InventoryMass.mass(nested)>=1000);
        assertEquals(0,InventoryMass.mass(ItemStack.EMPTY));
    }

    @Test void customizationAndWearDoNotEraseThePhysicalItem() {
        var sword=new ItemStack(Items.IRON_SWORD);
        float mass=InventoryMass.mass(sword);
        sword.set(DataComponents.CUSTOM_NAME,Component.literal("Still made of iron"));
        sword.set(DataComponents.DAMAGE,40);
        assertEquals(mass,InventoryMass.mass(sword));
        assertTrue(mass>=1);
    }
}
