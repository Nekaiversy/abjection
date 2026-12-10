package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Server-authoritative Chemical Workbench menu.
 * Button IDs:
 * 0..7 = add 1 unit of Substance[id]
 * 10..12 = set HeatLevel (0=COLD, 1=WARM, 2=HOT)
 * 20 = drain/clear beaker
 * 21 = synthesize and pour into vessel slot
 * 100..111 = select recipe in recipe book
 */
public final class ChemicalWorkbenchMenu extends AbstractContainerMenu {
    public static final int SLOT_VESSEL = 0;
    public static final int SLOT_OUTPUT = 1;
    public static final int DATA_COUNT = 11; // 0..7 substances, 8 heat, 9 selectedRecipe, 10 discoveredMask

    private final Container container;
    private final ContainerLevelAccess access;
    private final ContainerData data;

    public ChemicalWorkbenchMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL);
    }

    public ChemicalWorkbenchMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        super(MedicalItems.CHEMICAL_WORKBENCH_MENU, containerId);
        this.access = access;
        this.container = new SimpleContainer(2) {
            @Override
            public void setChanged() {
                super.setChanged();
            }
        };
        this.data = new SimpleContainerData(DATA_COUNT);
        this.data.set(9, 4); // Start on unlocked starter recipe (saline)
        if (playerInventory.player instanceof ServerPlayer server) {
            int mask = server.getAbilities().instabuild
                    ? ChemicalRecipeBook.ALL_MASK
                    : ServerMedicalSystem.get(server).discoveredChemRecipes();
            this.data.set(10, mask);
        } else {
            this.data.set(10, ChemicalRecipeBook.STARTER_MASK);
        }
        addDataSlots(data);

        // Vessel / sample slot (empty syringe / glass bottle / IV bag, or med sample to analyze)
        addSlot(new Slot(container, SLOT_VESSEL, 126, 24, Slot.Section.INPUT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return vesselTypeFor(stack) != null || analyzableRecipeIndex(stack) >= 0;
            }
        });

        // Output slot
        addSlot(new Slot(container, SLOT_OUTPUT, 126, 56, Slot.Section.RESULT) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        // Player inventory (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18, Slot.Section.INVENTORY));
            }
        }
        // Hotbar
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 142, Slot.Section.HOTBAR));
        }
    }

    public int substanceCount(int index) {
        return index >= 0 && index < 8 ? data.get(index) : 0;
    }

    public int[] substanceCounts() {
        int[] counts = new int[8];
        for (int i = 0; i < 8; i++) counts[i] = data.get(i);
        return counts;
    }

    public ChemicalRecipeBook.HeatLevel heatLevel() {
        var vals = ChemicalRecipeBook.HeatLevel.values();
        return vals[Math.clamp(data.get(8), 0, vals.length - 1)];
    }

    public int selectedRecipeIndex() {
        return Math.clamp(data.get(9), 0, ChemicalRecipeBook.RECIPES.size() - 1);
    }

    public ChemicalRecipeBook.ChemRecipe selectedRecipe() {
        return ChemicalRecipeBook.RECIPES.get(selectedRecipeIndex());
    }

    public int discoveredMask() {
        return data.get(10) | ChemicalRecipeBook.STARTER_MASK;
    }

    public boolean isRecipeUnlocked(int index) {
        return ChemicalRecipeBook.isUnlocked(discoveredMask(), index);
    }

    public static int analyzableRecipeIndex(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1;
        Identifier key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!"abjection".equals(key.getNamespace())) return -1;
        return ChemicalRecipeBook.recipeIndexByResultItem(key.getPath());
    }

    public static ChemicalRecipeBook.VesselType vesselTypeFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Item item = stack.getItem();
        if (item == MedicalItems.EMPTY_SYRINGE) return ChemicalRecipeBook.VesselType.SYRINGE;
        if (item == Items.GLASS_BOTTLE) return ChemicalRecipeBook.VesselType.BOTTLE;
        if (item == MedicalItems.EMPTY_IV_BAG) return ChemicalRecipeBook.VesselType.IV_BAG;
        return null;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id >= 0 && id < 8) {
            if (ChemicalRecipeBook.totalUnits(substanceCounts()) < ChemicalRecipeBook.MAX_UNITS) {
                data.set(id, data.get(id) + 1);
            }
            broadcastChanges();
            return true;
        }
        if (id >= 10 && id <= 12) {
            data.set(8, id - 10);
            broadcastChanges();
            return true;
        }
        if (id == 20) {
            for (int i = 0; i < 8; i++) data.set(i, 0);
            broadcastChanges();
            return true;
        }
        if (id >= 100 && id < 100 + ChemicalRecipeBook.RECIPES.size()) {
            data.set(9, id - 100);
            broadcastChanges();
            return true;
        }
        if (id == 21) {
            return trySynthesizeAndPour(player);
        }
        if (id == 22) {
            return tryAnalyzeSample(player);
        }
        return false;
    }

    private boolean tryAnalyzeSample(Player player) {
        ItemStack sample = container.getItem(SLOT_VESSEL);
        int idx = analyzableRecipeIndex(sample);
        if (idx < 0) return false;
        if (player instanceof ServerPlayer server) {
            BodyModel body = ServerMedicalSystem.get(server);
            if (!body.unlockChemRecipe(idx)) {
                MedicalNetwork.thought(server, "Этот рецепт уже изучен.");
                return true;
            }
            data.set(10, body.discoveredChemRecipes());
            data.set(9, idx);
            if (!server.getAbilities().instabuild) {
                sample.shrink(1);
                if (sample.isEmpty()) container.setItem(SLOT_VESSEL, ItemStack.EMPTY);
                container.setChanged();
            }
            var recipe = ChemicalRecipeBook.RECIPES.get(idx);
            MedicalNetwork.sync(server, body.snapshot());
            MedicalNetwork.thought(server, "Изучен состав: " + recipe.titleRu() + " (" + recipe.formulaText() + ")");
            broadcastChanges();
        }
        return true;
    }

    private boolean trySynthesizeAndPour(Player player) {
        int[] counts = substanceCounts();
        if (ChemicalRecipeBook.totalUnits(counts) == 0) return false;
        ItemStack vesselStack = container.getItem(SLOT_VESSEL);
        ChemicalRecipeBook.VesselType vessel = vesselTypeFor(vesselStack);
        if (vessel == null) return false;

        var result = ChemicalRecipeBook.evaluate(counts, heatLevel(), vessel);
        ItemStack produced;
        if (result.isPure()) {
            Item outItem = BuiltInRegistries.ITEM.getValue(
                    Identifier.fromNamespaceAndPath("abjection", result.recipe().resultItemId()));
            if (outItem == Items.AIR) return false;
            produced = new ItemStack(outItem);
            if (player instanceof ServerPlayer server) {
                int idx = ChemicalRecipeBook.recipeIndex(result.recipe().id());
                BodyModel body = ServerMedicalSystem.get(server);
                if (idx >= 0 && body.unlockChemRecipe(idx)) {
                    data.set(10, body.discoveredChemRecipes());
                    MedicalNetwork.sync(server, body.snapshot());
                    MedicalNetwork.thought(server, "Открыт новый рецепт: " + result.recipe().titleRu() + "!");
                }
            }
        } else {
            boolean useSyringe = vessel == ChemicalRecipeBook.VesselType.SYRINGE
                    || vessel == ChemicalRecipeBook.VesselType.IV_BAG;
            produced = new ItemStack(useSyringe ? MedicalItems.BOTCHED_SYRINGE : MedicalItems.BOTCHED_BOTTLE);
            BotchedChemistryItem.setError(produced, result.error());
        }

        ItemStack currentOut = container.getItem(SLOT_OUTPUT);
        if (!currentOut.isEmpty()) {
            if (!ItemStack.isSameItemSameComponents(currentOut, produced)
                    || currentOut.getCount() >= currentOut.getMaxStackSize()) {
                return false;
            }
            currentOut.grow(1);
        } else {
            container.setItem(SLOT_OUTPUT, produced);
        }

        vesselStack.shrink(1);
        if (vesselStack.isEmpty()) container.setItem(SLOT_VESSEL, ItemStack.EMPTY);
        for (int i = 0; i < 8; i++) data.set(i, 0);
        container.setChanged();
        broadcastChanges();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == SLOT_OUTPUT) {
            if (!moveItemStackTo(stack, 2, 38, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, copy);
        } else if (index == SLOT_VESSEL) {
            if (!moveItemStackTo(stack, 2, 38, false)) return ItemStack.EMPTY;
        } else {
            if (vesselTypeFor(stack) != null || analyzableRecipeIndex(stack) >= 0) {
                if (!moveItemStackTo(stack, SLOT_VESSEL, SLOT_VESSEL + 1, false)) return ItemStack.EMPTY;
            } else if (index >= 2 && index < 29) {
                if (!moveItemStackTo(stack, 29, 38, false)) return ItemStack.EMPTY;
            } else if (index >= 29 && index < 38) {
                if (!moveItemStackTo(stack, 2, 29, false)) return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, container));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, MedicalItems.CHEMICAL_WORKBENCH_BLOCK);
    }
}
