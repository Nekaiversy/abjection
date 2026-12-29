package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Registered Minecraft items; all procedures consume inventory on the server. */
public final class MedicalItems {
    public static final Item BANDAGE = item("bandage", 16);
    public static final Item PRESSURE_DRESSING = item("pressure_dressing", 16);
    public static final Item SPLINT = item("splint", 16);
    public static final Item TOURNIQUET = item("tourniquet", 16);
    public static final Item FENTANYL = item("fentanyl", 1);
    public static final Item ANESTHETIC = item("anesthetic", 16);
    public static final Item ANTISEPTIC = item("antiseptic", 16);
    public static final Item LOBOTOMY_KIT = item("lobotomy_kit", 1);
    public static final Item MANUAL_DEFIBRILLATOR = defibrillator("manual_defibrillator",12,false);
    public static final Item AED = defibrillator("aed",8,true);
    public static final Item EMPTY_SYRINGE = item("empty_syringe", 16);
    public static final Item EMPTY_IV_BAG = item("empty_iv_bag", 16);
    public static final Item BOTCHED_SYRINGE = botchedItem("botched_syringe", true);
    public static final Item BOTCHED_BOTTLE = botchedItem("botched_bottle", false);
    public static final Item CHEM_NOTES = chemNotesItem("chem_notes");
    public static final Block CHEMICAL_WORKBENCH_BLOCK = registerWorkbenchBlock();
    public static final Item CHEMICAL_WORKBENCH = registerWorkbenchItem();
    public static final MenuType<ChemicalWorkbenchMenu> CHEMICAL_WORKBENCH_MENU = Registry.register(
            BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, "chemical_workbench"),
            new MenuType<>(ChemicalWorkbenchMenu::new, FeatureFlags.VANILLA_SET));
    private static boolean registered;

    private MedicalItems() { }

    public static void register() {
        if (registered) return;
        registered = true;
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
            output.accept(BANDAGE);
            output.accept(PRESSURE_DRESSING);
            output.accept(SPLINT);
            output.accept(TOURNIQUET);
            output.accept(FENTANYL);
            output.accept(ANESTHETIC);
            output.accept(ANTISEPTIC);
            output.accept(LOBOTOMY_KIT);
            output.accept(MANUAL_DEFIBRILLATOR);
            output.accept(AED);
            output.accept(CHEMICAL_WORKBENCH);
            output.accept(EMPTY_SYRINGE);
            output.accept(EMPTY_IV_BAG);
            output.accept(CHEM_NOTES);
        });
    }

    /** Null means this item cannot be dragged onto the medical body. */
    public static TreatmentKind treatment(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Item item = stack.getItem();
        if (item == BANDAGE) return TreatmentKind.BANDAGE;
        if (item == PRESSURE_DRESSING) return TreatmentKind.PRESSURE_DRESSING;
        if (item == SPLINT) return TreatmentKind.SPLINT;
        if (item == TOURNIQUET) return TreatmentKind.TOURNIQUET;
        if (item == FENTANYL) return TreatmentKind.FENTANYL;
        if (item == ANESTHETIC) return TreatmentKind.ANESTHETIC;
        if (item == ANTISEPTIC) return TreatmentKind.ANTISEPTIC;
        if (item == LOBOTOMY_KIT) return TreatmentKind.LOBOTOMY;
        if(item==SurvivalItems.NALOXONE)return TreatmentKind.NALOXONE;
        if(item==SurvivalItems.COMBAT_PEN)return TreatmentKind.COMBAT_STIMULANT;
        if(item==SurvivalItems.BLOOD_BAG)return TreatmentKind.BLOOD_BAG;
        if(item==SurvivalItems.SALINE)return TreatmentKind.SALINE;
        if(item==SurvivalItems.ICE_PACK)return TreatmentKind.ICE_PACK;
        if(item==SurvivalItems.CHEST_DRAIN)return TreatmentKind.CHEST_DRAIN;
        if(item==SurvivalItems.TWEEZERS)return TreatmentKind.REMOVE_FOREIGN_BODY;
        if(item==BOTCHED_SYRINGE)return TreatmentKind.BOTCHED_INJECTION;
        if (!isRegularPotion(stack)) return null;

        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        boolean regeneration = false;
        for (var effect : contents.getAllEffects()) {
            if (effect.getEffect().equals(MobEffects.INSTANT_HEALTH)) return TreatmentKind.HEALING_POTION;
            if (effect.getEffect().equals(MobEffects.REGENERATION)) regeneration = true;
        }
        return regeneration ? TreatmentKind.REGENERATION_POTION : TreatmentKind.POTION;
    }

    /** Defibrillators are dragged onto the torso in the inventory and open their own minigame. */
    public static boolean isDefibrillator(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof DefibrillatorItem;
    }

    /** Blades/axes/shears can be dragged onto limbs in the medical inventory to open amputation. */
    public static boolean isAmputationTool(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(Items.SHEARS));
    }

    /** Only healing/regeneration drinkable potions receive the wasted-drink rule. */
    public static boolean isHealingPotion(ItemStack stack) {
        if (!isRegularPotion(stack)) return false;
        PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        for (var effect : contents.getAllEffects()) {
            if (effect.getEffect().equals(MobEffects.INSTANT_HEALTH)
                    || effect.getEffect().equals(MobEffects.REGENERATION)) return true;
        }
        return false;
    }

    private static boolean isRegularPotion(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof PotionItem
                && !(stack.getItem() instanceof ThrowablePotionItem);
    }

    private static Item defibrillator(String name,int uses,boolean automatic) {
        var id=Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID,name);
        ResourceKey<Item> key=ResourceKey.create(Registries.ITEM,id);
        return Registry.register(BuiltInRegistries.ITEM,key,new DefibrillatorItem(new Item.Properties().setId(key).durability(uses),automatic));
    }

    private static Item item(String name, int stackSize) {
        Identifier id = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new Item(new Item.Properties().setId(key).stacksTo(stackSize)));
    }

    private static Item botchedItem(String name, boolean syringe) {
        Identifier id = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new BotchedChemistryItem(new Item.Properties().setId(key).stacksTo(1), syringe));
    }

    private static Item chemNotesItem(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, name);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new ChemNotesItem(new Item.Properties().setId(key).stacksTo(16)));
    }

    private static Block registerWorkbenchBlock() {
        Identifier id = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, "chemical_workbench");
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
        return Registry.register(BuiltInRegistries.BLOCK, key,
                new ChemicalWorkbenchBlock(BlockBehaviour.Properties.of()
                        .setId(key).noOcclusion().mapColor(MapColor.METAL).strength(2.5f).sound(BlockSoundSets.COPPER)));
    }

    private static Item registerWorkbenchItem() {
        Identifier id = Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, "chemical_workbench");
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new BlockItem(CHEMICAL_WORKBENCH_BLOCK, new Item.Properties().setId(key)));
    }
}
