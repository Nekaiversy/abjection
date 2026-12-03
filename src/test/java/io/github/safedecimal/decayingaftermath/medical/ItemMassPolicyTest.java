package io.github.safedecimal.decayingaftermath.medical;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemMassPolicyTest {
    private static float mass(String id,boolean block) {
        return ItemMassPolicy.unitMass(id,block,.75f,.05f,Map.of());
    }

    @Test void stoneIsPortableBuildingSupplyAndAFullStackWeighsFortyEightKg() {
        assertEquals(.75f,mass("minecraft:cobblestone",true));
        assertEquals(3,mass("minecraft:cobblestone",true)*4);
        assertEquals(48,mass("minecraft:cobblestone",true)*64);
        assertTrue(mass("minecraft:cobblestone",true)*64*20>900);
    }

    @Test void compactMetalAndRawOreBlocksWeighNineIngredients() {
        for(String material:new String[]{"iron","gold","copper","netherite"}) {
            assertEquals(mass("minecraft:"+material+"_ingot",false)*9,mass("minecraft:"+material+"_block",true),.00001);
        }
        for(String material:new String[]{"iron","gold","copper"}) {
            assertEquals(mass("minecraft:raw_"+material,false)*9,mass("minecraft:raw_"+material+"_block",true),.00001);
        }
        assertEquals(9*2,ItemMassPolicy.unitMass("minecraft:iron_block",true,.75f,.05f,
                Map.of("minecraft:iron_ingot",2f)));
    }

    @Test void gearAndFluidsHaveMassAndUnknownItemsKeepConfiguredFallbacks() {
        assertTrue(mass("minecraft:iron_chestplate",false)>mass("minecraft:leather_chestplate",false));
        assertTrue(mass("minecraft:water_bucket",false)>mass("minecraft:bucket",false));
        assertTrue(mass("minecraft:lava_bucket",false)>mass("minecraft:water_bucket",false));
        assertEquals(.75f,mass("example:odd_block",true));
        assertEquals(.05f,mass("example:odd_item",false));
        assertEquals(7.5f,ItemMassPolicy.unitMass("example:odd_item",false,.75f,.05f,Map.of("example:odd_item",7.5f)));
        for(String material:new String[]{"leather","chainmail","iron","golden","diamond","netherite"}) {
            float armour=0;
            for(String part:new String[]{"helmet","chestplate","leggings","boots"}) {
                float piece=mass("minecraft:"+material+"_"+part,false);
                assertTrue(piece>=.9f); armour+=piece;
            }
            assertTrue(armour>=6&&armour<=30);
        }
    }

    @Test void hundredToTwoHundredKgRemainMovableWhileOneTonneDoesNot() {
        assertTrue(ItemMassPolicy.movementPenalty(100f/120)<.3f);
        assertTrue(ItemMassPolicy.movementPenalty(150f/120)>.3f);
        assertTrue(ItemMassPolicy.movementPenalty(200f/120)<1);
        assertTrue(ItemMassPolicy.movementPenalty(200f/120)>ItemMassPolicy.movementPenalty(150f/120));
        assertEquals(1,ItemMassPolicy.movementPenalty(1000f/120));
        assertEquals(1,ItemMassPolicy.movementPenalty(240f/120));
    }
}
