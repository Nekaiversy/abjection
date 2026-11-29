package io.github.safedecimal.decayingaftermath.medical;

import java.util.Arrays;
import java.util.List;

/**
 * Pharmaceutical synthesis rules and real-life toxicological failure reactions for the Chemical Workbench.
 */
public final class ChemicalRecipeBook {
    public static final int MAX_UNITS = 6;

    public enum Substance {
        WATER("H2O", "Дистиллят", "Distilled Water", 0xFF4BA3E3),
        ETHANOL("EtOH", "Этанол", "Medical Ethanol", 0xFFCDE6F5),
        NACL("NaCl", "Хлорид натрия", "Sodium Chloride", 0xFFE8EEF2),
        ALKALOID("Alk", "Алкалоид", "Alkaloid Base", 0xFF9C59C7),
        AMINE("Amn", "Амино-прекурсор", "Amine Precursor", 0xFFE09243),
        SALICYLATE("Sal", "Салицилат", "Salicylate Acid", 0xFFE8DFC0),
        BIOFERMENT("Bio", "Биофермент", "Bio-Ferment", 0xFF66B86C),
        CATALYST("Cat", "Буфер / кат.", "Acid/Base Buffer", 0xFFD4526E);

        public final String symbol;
        public final String nameRu;
        public final String nameEn;
        public final int color;

        Substance(String symbol, String nameRu, String nameEn, int color) {
            this.symbol = symbol;
            this.nameRu = nameRu;
            this.nameEn = nameEn;
            this.color = color;
        }
    }

    public enum HeatLevel {
        COLD("Холод (20°C)", "Cold (20°C)"),
        WARM("Нагрев (45°C)", "Warm (45°C)"),
        HOT("Кипячение (85°C)", "Boil (85°C)");

        public final String labelRu;
        public final String labelEn;

        HeatLevel(String labelRu, String labelEn) {
            this.labelRu = labelRu;
            this.labelEn = labelEn;
        }
    }

    public enum VesselType {
        SYRINGE("empty_syringe", "Пустой шприц", "Empty Syringe"),
        BOTTLE("glass_bottle", "Стеклянный пузырёк", "Glass Bottle"),
        IV_BAG("empty_iv_bag", "Пустой пакет", "Empty IV Bag");

        public final String itemPath;
        public final String labelRu;
        public final String labelEn;

        VesselType(String itemPath, String labelRu, String labelEn) {
            this.itemPath = itemPath;
            this.labelRu = labelRu;
            this.labelEn = labelEn;
        }
    }

    public enum ChemErrorType {
        OVERDOSE_DEPRESSION("Острая опиоидная интоксикация", "Синтез нарушен: угнетение дыхания и ЦНС"),
        CAUSTIC_BURN("Химический ожог и некроз", "Неверный pH/катализатор: разъедает ткани и сосуды"),
        HYPERTONIC_SHOCK("Осмотический шок / сепсис", "Нестерильный или гипертонический раствор: аритмия и заражение"),
        ADRENERGIC_CRISIS("Адренергический криз", "Токсичный стимулятор: тахикардия, гипертермия и психоз"),
        SOLVENT_TOXICITY("Отравление растворителем", "Избыток этанола/примесей: энцефалопатия и рвота");

        public final String titleRu;
        public final String noteRu;

        ChemErrorType(String titleRu, String noteRu) {
            this.titleRu = titleRu;
            this.noteRu = noteRu;
        }
    }

    public record ChemRecipe(
            String id,
            String resultItemId,
            String titleRu,
            String titleEn,
            int[] counts,
            HeatLevel heat,
            VesselType vessel
    ) {
        public String formulaText() {
            StringBuilder sb = new StringBuilder();
            Substance[] subs = Substance.values();
            for (int i = 0; i < subs.length; i++) {
                if (counts[i] > 0) {
                    if (!sb.isEmpty()) sb.append(" + ");
                    sb.append(counts[i]).append("×").append(subs[i].symbol);
                }
            }
            return sb.toString();
        }
    }

    public record SynthesisResult(ChemRecipe recipe, ChemErrorType error) {
        public boolean isPure() { return recipe != null && error == null; }
    }

    public static final List<ChemRecipe> RECIPES = List.of(
            recipe("fentanyl", "fentanyl", "Фентанил", "Fentanyl",
                    HeatLevel.HOT, VesselType.SYRINGE,
                    0, 1, 0, 2, 1, 0, 0, 1),
            recipe("anesthetic", "anesthetic", "Местный анестетик", "Local Anesthetic",
                    HeatLevel.WARM, VesselType.SYRINGE,
                    1, 1, 1, 0, 1, 0, 0, 0),
            recipe("naloxone", "naloxone", "Налоксон", "Naloxone",
                    HeatLevel.WARM, VesselType.SYRINGE,
                    1, 0, 0, 1, 0, 0, 0, 2),
            recipe("combatpen", "combatpen", "Боевой стимулятор", "Combat Stimulant",
                    HeatLevel.HOT, VesselType.SYRINGE,
                    0, 0, 1, 0, 2, 0, 0, 1),
            recipe("saline", "saline", "Физраствор NaCl 0.9%", "Saline IV",
                    HeatLevel.WARM, VesselType.IV_BAG,
                    3, 0, 1, 0, 0, 0, 0, 0),
            recipe("blood_bag", "blood_bag", "Кровезаменитель", "Synthetic Blood Bag",
                    HeatLevel.COLD, VesselType.IV_BAG,
                    2, 0, 1, 0, 0, 0, 1, 1),
            recipe("antibiotics", "antibiotics", "Антибиотики", "Antibiotics",
                    HeatLevel.WARM, VesselType.BOTTLE,
                    1, 0, 0, 0, 0, 0, 2, 1),
            recipe("painkillers", "painkillers", "Обезболивающее", "Painkillers",
                    HeatLevel.WARM, VesselType.BOTTLE,
                    1, 0, 0, 0, 0, 2, 0, 1),
            recipe("coagulant", "coagulant", "Коагулянт", "Coagulant",
                    HeatLevel.COLD, VesselType.BOTTLE,
                    0, 0, 1, 0, 0, 0, 1, 2),
            recipe("antidepressants", "antidepressants", "Антидепрессант (СИОЗС)", "Antidepressants",
                    HeatLevel.HOT, VesselType.BOTTLE,
                    0, 1, 0, 0, 1, 1, 0, 1),
            recipe("anxiolytic", "anxiolytic", "Успокоительное", "Anxiolytic",
                    HeatLevel.COLD, VesselType.BOTTLE,
                    0, 1, 0, 0, 0, 1, 1, 0),
            recipe("antiseptic", "antiseptic", "Антисептик", "Antiseptic",
                    HeatLevel.COLD, VesselType.BOTTLE,
                    1, 2, 0, 0, 0, 0, 0, 1)
    );

    public static final int STARTER_MASK = (1 << 4) | (1 << 11); // saline + antiseptic
    public static final int ALL_MASK = (1 << RECIPES.size()) - 1;

    private ChemicalRecipeBook() { }

    public static int recipeIndex(String id) {
        for (int i = 0; i < RECIPES.size(); i++) {
            if (RECIPES.get(i).id().equals(id)) return i;
        }
        return -1;
    }

    public static int recipeIndexByResultItem(String itemId) {
        for (int i = 0; i < RECIPES.size(); i++) {
            if (RECIPES.get(i).resultItemId().equals(itemId)) return i;
        }
        return -1;
    }

    public static boolean isUnlocked(int mask, int index) {
        return index >= 0 && index < RECIPES.size() && ((mask | STARTER_MASK) & (1 << index)) != 0;
    }

    public static int unlock(int mask, int index) {
        if (index < 0 || index >= RECIPES.size()) return mask | STARTER_MASK;
        return mask | STARTER_MASK | (1 << index);
    }

    public static int nextLockedIndex(int mask, long seed) {
        int effective = mask | STARTER_MASK;
        int[] locked = new int[RECIPES.size()];
        int count = 0;
        for (int i = 0; i < RECIPES.size(); i++) {
            if ((effective & (1 << i)) == 0) locked[count++] = i;
        }
        if (count == 0) return -1;
        return locked[Math.floorMod(seed, count)];
    }

    private static ChemRecipe recipe(String id, String resultItemId, String titleRu, String titleEn,
            HeatLevel heat, VesselType vessel,
            int water, int ethanol, int nacl, int alkaloid, int amine, int salicylate, int bio, int catalyst) {
        return new ChemRecipe(id, resultItemId, titleRu, titleEn,
                new int[]{water, ethanol, nacl, alkaloid, amine, salicylate, bio, catalyst}, heat, vessel);
    }

    public static int totalUnits(int[] counts) {
        if (counts == null) return 0;
        int total = 0;
        for (int c : counts) total += Math.max(0, c);
        return total;
    }

    public static int mixedColor(int[] counts) {
        if (counts == null || totalUnits(counts) == 0) return 0xFF3A454D;
        Substance[] subs = Substance.values();
        long r = 0, g = 0, b = 0, w = 0;
        for (int i = 0; i < Math.min(subs.length, counts.length); i++) {
            int c = Math.max(0, counts[i]);
            if (c == 0) continue;
            int rgb = subs[i].color;
            r += ((rgb >> 16) & 0xFF) * (long) c;
            g += ((rgb >> 8) & 0xFF) * (long) c;
            b += (rgb & 0xFF) * (long) c;
            w += c;
        }
        if (w == 0) return 0xFF3A454D;
        return 0xFF000000 | ((int) (r / w) << 16) | ((int) (g / w) << 8) | (int) (b / w);
    }

    public static SynthesisResult evaluate(int[] counts, HeatLevel heat, VesselType vessel) {
        if (counts == null || counts.length != Substance.values().length || totalUnits(counts) == 0 || vessel == null) {
            return new SynthesisResult(null, null);
        }
        for (ChemRecipe r : RECIPES) {
            if (r.heat() == heat && r.vessel() == vessel && Arrays.equals(r.counts(), counts)) {
                return new SynthesisResult(r, null);
            }
        }
        return new SynthesisResult(null, classifyError(counts, heat, vessel));
    }

    private static ChemErrorType classifyError(int[] counts, HeatLevel heat, VesselType vessel) {
        int ethanol = counts[Substance.ETHANOL.ordinal()];
        int alkaloid = counts[Substance.ALKALOID.ordinal()];
        int amine = counts[Substance.AMINE.ordinal()];
        int catalyst = counts[Substance.CATALYST.ordinal()];
        int bio = counts[Substance.BIOFERMENT.ordinal()];

        if (alkaloid >= 2 || (alkaloid >= 1 && vessel == VesselType.SYRINGE)) {
            return ChemErrorType.OVERDOSE_DEPRESSION;
        }
        if (amine >= 2 || (amine >= 1 && heat == HeatLevel.HOT)) {
            return ChemErrorType.ADRENERGIC_CRISIS;
        }
        if (ethanol >= 2 || (ethanol >= 1 && vessel == VesselType.SYRINGE)) {
            return ChemErrorType.SOLVENT_TOXICITY;
        }
        if (catalyst >= 2 || (catalyst >= 1 && heat == HeatLevel.HOT)) {
            return ChemErrorType.CAUSTIC_BURN;
        }
        if (bio >= 1 || vessel == VesselType.IV_BAG) {
            return ChemErrorType.HYPERTONIC_SHOCK;
        }
        return ChemErrorType.CAUSTIC_BURN;
    }

    /** Real-life physiological reaction when a botched chemical mixture is injected or ingested. */
    public static String applyBotchedChemistry(BodyModel body, BodyPart targetPart, ChemErrorType error, boolean injected) {
        return applyBotchedChemistry(body, targetPart, error, injected, 1.0f);
    }

    public static String applyBotchedChemistry(BodyModel body, BodyPart targetPart, ChemErrorType error,
            boolean injected, float fraction) {
        if (body == null || error == null || !Float.isFinite(fraction) || fraction <= 0f) return null;
        float f = Math.clamp(fraction, 0.05f, 1.0f);
        BodyPart site = targetPart != null ? targetPart : (injected ? BodyPart.LEFT_ARM : BodyPart.TORSO);
        float routeMult = (injected ? 1.20f : 0.90f) * f;
        switch (error) {
            case OVERDOSE_DEPRESSION -> {
                float totalFent = 2.7f * f;
                while (totalFent > 0f) {
                    float dose = Math.min(1f, totalFent);
                    body.treat(site, TreatmentKind.FENTANYL, dose);
                    totalFent -= dose;
                }
                body.reduceOxygen(0.38f * routeMult);
                body.poison(0.55f * routeMult);
                return "Дыхание резко пропадает... в растворе была смертельная концентрация опиоида!";
            }
            case CAUSTIC_BURN -> {
                body.damage(site, 10.5f * routeMult, DamageKind.CHEMICAL);
                if (!injected) body.damage(BodyPart.HEAD, 3.5f * f, DamageKind.CHEMICAL);
                body.poison(0.35f * f);
                return "Жгучая боль разливается по телу — состав разъедает ткани изнутри!";
            }
            case HYPERTONIC_SHOCK -> {
                body.poison(0.85f * routeMult);
                body.contaminateWound(site, (injected ? 0.35f : 0.15f) * f);
                body.damage(site, 4.5f * routeMult, DamageKind.CHEMICAL);
                body.treat(BodyPart.TORSO, TreatmentKind.COMBAT_STIMULANT, Math.min(1f, 0.85f * f));
                return "Сердце бешено колотится и сбивается с ритма — нестерильная гипертоническая смесь!";
            }
            case ADRENERGIC_CRISIS -> {
                float totalStim = 2.0f * f;
                while (totalStim > 0f) {
                    float dose = Math.min(1f, totalStim);
                    body.treat(BodyPart.TORSO, TreatmentKind.COMBAT_STIMULANT, dose);
                    totalStim -= dose;
                }
                body.survival().heatFromLava(2.4f * f);
                body.poison(0.45f * routeMult);
                body.survival().mental().onTrauma(9f * f);
                return "Давление зашкаливает, в ушах звенит, сердце сейчас разорвётся!";
            }
            case SOLVENT_TOXICITY -> {
                body.poison(1.25f * routeMult);
                body.damage(BodyPart.HEAD, 4.5f * routeMult, DamageKind.CHEMICAL);
                body.drinkContaminated(0.25f * f, 0.35f * f);
                return "Всё плывёт, к горлу подкатывает тошнота... это был чистый яд!";
            }
        }
        return null;
    }
}
