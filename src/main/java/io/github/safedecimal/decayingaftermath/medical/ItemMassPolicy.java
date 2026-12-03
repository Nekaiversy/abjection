package io.github.safedecimal.decayingaftermath.medical;

import java.util.Map;

/** Kilograms for scaled, portable Minecraft materials; an inventory block is a building supply unit. */
public final class ItemMassPolicy {
    private ItemMassPolicy(){ }
    private static final Map<String,Float> FIXED=Map.ofEntries(
            Map.entry("minecraft:iron_ingot",.35f),Map.entry("minecraft:gold_ingot",.65f),
            Map.entry("minecraft:copper_ingot",.2f),Map.entry("minecraft:netherite_ingot",.5f),
            Map.entry("minecraft:raw_iron",.35f),Map.entry("minecraft:raw_gold",.65f),Map.entry("minecraft:raw_copper",.2f),
            Map.entry("minecraft:diamond",.03f),Map.entry("minecraft:emerald",.03f),
            Map.entry("minecraft:coal",.12f),Map.entry("minecraft:charcoal",.12f),
            Map.entry("minecraft:lapis_lazuli",.08f),Map.entry("minecraft:redstone",.03f),
            Map.entry("minecraft:quartz",.08f),Map.entry("minecraft:torch",.04f),
            Map.entry("minecraft:arrow",.025f),Map.entry("minecraft:feather",.005f),
            Map.entry("minecraft:bucket",.5f),Map.entry("minecraft:water_bucket",5.5f),
            Map.entry("minecraft:lava_bucket",8.5f),Map.entry("minecraft:milk_bucket",5.5f),
            Map.entry("minecraft:powder_snow_bucket",2.5f),Map.entry("minecraft:shulker_box",1.5f),
            Map.entry("minecraft:bow",.8f),Map.entry("minecraft:crossbow",2.5f),
            Map.entry("minecraft:trident",2f),Map.entry("minecraft:mace",7f),Map.entry("minecraft:shield",5f),
            Map.entry("minecraft:fishing_rod",.5f),Map.entry("minecraft:shears",.3f),
            Map.entry("minecraft:flint_and_steel",.15f),Map.entry("minecraft:brush",.15f),
            Map.entry("minecraft:glass_bottle",.1f),Map.entry("minecraft:potion",.4f),
            Map.entry("minecraft:splash_potion",.4f),Map.entry("minecraft:lingering_potion",.4f),
            Map.entry("minecraft:bundle",.2f),Map.entry("abjection:backpack",2f),
            Map.entry("abjection:water_bottle",.5f),Map.entry("abjection:dirty_water_bottle",.5f),
            Map.entry("abjection:blood_bag",.45f),Map.entry("abjection:saline",.5f));
    public static float unitMass(String id,boolean block,float blockMass,float ordinaryMass,Map<String,Float> overrides) {
        Float custom=overrides.get(id);
        if(custom!=null&&Float.isFinite(custom)&&custom>=0)return custom;
        Float fixed=FIXED.get(id); if(fixed!=null)return fixed;
        String name=id.substring(id.indexOf(':')+1);
        // Compacting materials preserves their mass (and uses configured ingredient overrides).
        String ingredient=switch(name) {
            case "iron_block" -> "iron_ingot"; case "gold_block" -> "gold_ingot";
            case "copper_block" -> "copper_ingot"; case "netherite_block" -> "netherite_ingot";
            case "raw_iron_block" -> "raw_iron"; case "raw_gold_block" -> "raw_gold"; case "raw_copper_block" -> "raw_copper";
            case "diamond_block" -> "diamond"; case "emerald_block" -> "emerald";
            case "coal_block" -> "coal"; case "lapis_block" -> "lapis_lazuli"; case "redstone_block" -> "redstone";
            default -> null;
        };
        if(id.startsWith("minecraft:")&&ingredient!=null)
            return 9*unitMass("minecraft:"+ingredient,false,blockMass,ordinaryMass,overrides);
        if(id.startsWith("minecraft:")&&name.endsWith("_nugget")) {
            String ingot="minecraft:"+name.substring(0,name.length()-7)+"_ingot";
            if(FIXED.containsKey(ingot))return unitMass(ingot,false,blockMass,ordinaryMass,overrides)/9;
        }
        if(name.endsWith("shulker_box"))return 1.5f;
        if(name.endsWith("_bucket"))return 5.6f;
        float armour=armourMass(name); if(armour>0)return armour;
        if(name.endsWith("_sword")||name.endsWith("_axe")||name.endsWith("_pickaxe")
                ||name.endsWith("_shovel")||name.endsWith("_hoe")||name.endsWith("_spear")) {
            float material=name.startsWith("wooden_")?.45f:name.startsWith("stone_")?.8f:
                    name.startsWith("golden_")?1.5f:name.startsWith("netherite_")?1.5f:1.1f;
            return name.endsWith("_shovel")||name.endsWith("_hoe")?material*.75f:material;
        }
        if(block) {
            if(name.endsWith("_leaves"))return .05f;
            if(name.endsWith("_wool"))return .15f;
            if(name.endsWith("_planks"))return .3f;
            if(name.endsWith("_log")||name.endsWith("_wood")||name.endsWith("_stem")||name.endsWith("_hyphae"))return .5f;
            if(name.endsWith("glass")||name.endsWith("_glass"))return .4f;
            if(name.endsWith("_ore"))return 1.2f;
        }
        return Math.max(0,block?blockMass:ordinaryMass);
    }
    private static float armourMass(String name) {
        float base=name.endsWith("_chestplate")?4:name.endsWith("_leggings")?3:
                name.endsWith("_helmet")||name.endsWith("_boots")?1.5f:0;
        if(base==0)return 0;
        float scale=name.startsWith("iron_")?1.8f:name.startsWith("golden_")?2.6f:
                name.startsWith("chainmail_")?1.2f:name.startsWith("leather_")?.65f:
                name.startsWith("netherite_")?1.4f:1;
        return base*scale;
    }
    /** 100 kg is burdensome, 150–200 kg can be moved slowly, twice capacity is immovable. */
    public static float movementPenalty(float ratio) {
        if(!Float.isFinite(ratio)||ratio>=2)return 1;
        return Math.clamp(ratio<=1?(ratio-.5f)*.4f:.2f+(ratio-1)*.8f,0,1);
    }
}
