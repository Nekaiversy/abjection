package io.github.safedecimal.decayingaftermath.medical;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChemicalWorkbenchTest {
    @Test
    void everyChemicalRecipeSynthesizesPureOutputAndHasDistinctRecipe() {
        Set<String> ids = new HashSet<>();
        for (var recipe : ChemicalRecipeBook.RECIPES) {
            assertTrue(ids.add(recipe.id()), "Duplicate recipe id: " + recipe.id());
            assertTrue(ChemicalRecipeBook.totalUnits(recipe.counts()) <= ChemicalRecipeBook.MAX_UNITS);
            var res = ChemicalRecipeBook.evaluate(recipe.counts(), recipe.heat(), recipe.vessel());
            assertTrue(res.isPure(), "Recipe should synthesize cleanly: " + recipe.id());
            assertEquals(recipe.id(), res.recipe().id());
            assertNull(res.error());
        }
    }

    @Test
    void wrongProportionsHeatOrVesselProducesBotchedChemistryWithRealLifeEffects() {
        var fentanyl = ChemicalRecipeBook.RECIPES.stream()
                .filter(r -> r.id().equals("fentanyl")).findFirst().orElseThrow();

        // Wrong heat on opioid -> botched
        var wrongHeat = ChemicalRecipeBook.evaluate(fentanyl.counts(),
                ChemicalRecipeBook.HeatLevel.COLD, ChemicalRecipeBook.VesselType.SYRINGE);
        assertFalse(wrongHeat.isPure());
        assertEquals(ChemicalRecipeBook.ChemErrorType.OVERDOSE_DEPRESSION, wrongHeat.error());

        // Injecting overdose botched mixture causes severe respiratory depression & opiate load
        BodyModel overdoseBody = new BodyModel();
        String thought = ChemicalRecipeBook.applyBotchedChemistry(
                overdoseBody, BodyPart.LEFT_ARM, wrongHeat.error(), true);
        assertNotNull(thought);
        assertTrue(overdoseBody.snapshot().drug() >= 1.5f);
        assertTrue(overdoseBody.snapshot().oxygen() < 0.7f);

        // Caustic burn mixture inflicts real chemical burn & pain
        BodyModel burnBody = new BodyModel();
        ChemicalRecipeBook.applyBotchedChemistry(
                burnBody, BodyPart.LEFT_ARM, ChemicalRecipeBook.ChemErrorType.CAUSTIC_BURN, true);
        assertTrue(burnBody.snapshot().part(BodyPart.LEFT_ARM).burn() > 0f);
        assertTrue(burnBody.snapshot().part(BodyPart.LEFT_ARM).integrity() < 0.8f);

        // Adrenergic crisis spikes heart rate / stimulant & temperature
        BodyModel stimBody = new BodyModel();
        ChemicalRecipeBook.applyBotchedChemistry(
                stimBody, BodyPart.TORSO, ChemicalRecipeBook.ChemErrorType.ADRENERGIC_CRISIS, true);
        assertTrue(stimBody.snapshot().survival().stimulant() >= 1.5f);
        assertTrue(stimBody.snapshot().survival().temperature() > 38.5f);
    }

    @Test
    void allNonChemicalCraftableItemsHaveRecipeJsonsAndTextures() throws Exception {
        for (String name : new String[]{
                "chemical_workbench", "empty_syringe", "empty_iv_bag",
                "chest_drain", "coffee",
                "bandage", "pressure_dressing", "splint", "tourniquet",
                "herbal_tea", "ice_pack", "pemmican", "tweezers", "backpack",
                "water_bottle", "manual_defibrillator", "aed"
        }) {
            assertNotNull(getClass().getClassLoader().getResource("data/abjection/recipe/" + name + ".json"),
                    "Missing recipe JSON for " + name);
        }
        for (String item : new String[]{"chemical_workbench", "empty_syringe", "empty_iv_bag", "botched_syringe", "botched_bottle", "chem_notes"}) {
            assertNotNull(getClass().getClassLoader().getResource("assets/abjection/items/" + item + ".json"),
                    "Missing item model definition for " + item);
        }
        assertNotNull(getClass().getClassLoader().getResource("data/abjection/loot_table/blocks/chemical_workbench.json"));
    }

    @Test
    void dirtyWaterIsNotCraftedFromTheCleanWaterItProduces() {
        assertNull(getClass().getClassLoader().getResource("data/abjection/recipe/dirty_water_bottle.json"));
    }

    @Test
    void recipeDiscoveryStartsWithBasicRecipesAndPersistsAcrossDeathAndSave() {
        BodyModel body = new BodyModel();
        int starter = body.discoveredChemRecipes();
        assertEquals(ChemicalRecipeBook.STARTER_MASK, starter);

        int fentanylIdx = ChemicalRecipeBook.recipeIndex("fentanyl");
        assertTrue(fentanylIdx >= 0);
        assertFalse(ChemicalRecipeBook.isUnlocked(starter, fentanylIdx), "Fentanyl must start locked");

        int salineIdx = ChemicalRecipeBook.recipeIndex("saline");
        assertTrue(ChemicalRecipeBook.isUnlocked(starter, salineIdx), "Basic saline starter recipe is unlocked");

        assertTrue(body.unlockChemRecipe(fentanylIdx));
        assertTrue(ChemicalRecipeBook.isUnlocked(body.discoveredChemRecipes(), fentanylIdx));

        BodyModel respawned = body.respawnAfterDeath();
        assertTrue(ChemicalRecipeBook.isUnlocked(respawned.discoveredChemRecipes(), fentanylIdx),
                "Discovered chemical recipes must survive death");
    }

    @Test
    void botchedSyringeMustBeAppliedInMedicalInventoryNotHotbarRmb() throws Exception {
        assertTrue(TreatmentKind.BOTCHED_INJECTION.injection());
        String botchedCode = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/io/github/safedecimal/decayingaftermath/medical/BotchedChemistryItem.java"));
        assertTrue(botchedCode.contains("if (syringe) {"));
        assertTrue(botchedCode.contains("return InteractionResult.PASS;"));
    }
}
