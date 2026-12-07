package com.gtnhadjust.machine.gtnr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import javax.annotation.Nonnull;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.compat.GtnrPatternRecipe;
import com.gtnhadjust.compat.GtnrToolPatterns;
import com.gtnhadjust.mixins.gtnr.OfflinePatternMapAccessor;
import com.xyp.gtneverreset.common.machine.hatch.CrossRecipeMEPatternBuffer;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeProcessingLogic;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;
import com.xyp.gtneverreset.common.machine.multiblock.HadronCatalyticRefinery;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;
import com.xyp.gtneverreset.common.me.CircuitPatternCodec;
import com.xyp.gtneverreset.common.me.PatternRecipeMap;
import com.xyp.gtneverreset.common.me.wildcard.WildcardPatternCache;
import com.xyp.gtneverreset.common.me.wildcard.WildcardPatternGenerator;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.OverclockCalculator;
import gregtech.api.util.ParallelHelper;

/** Admits distinct offline recipes before allowing ordinary recipe-map lookup. GTNR commits each selected start. */
public final class OfflinePatternProcessing extends CrossRecipeProcessingLogic {

    private final CrossRecipeMultiblockBase<?> controller;
    private final Map<ItemStack, WildcardPatternCache<List<Pattern>>> decodedPatterns = new WeakHashMap<>();
    private final Map<String, Candidate> ready = new LinkedHashMap<>();
    private final Set<String> runningRecipes = new HashSet<>();
    private List<Pattern> patterns = Collections.emptyList();
    private Pattern checkingPattern;
    private Candidate selected;
    private long recipePower;
    private boolean probing;
    private boolean singleOperation;
    private boolean ordinaryInputs;
    private String startedRecipe;

    public OfflinePatternProcessing(CrossRecipeMultiblockBase<?> controller) {
        super(controller);
        this.controller = controller;
    }

    public static boolean supports(CrossRecipeMultiblockBase<?> controller) {
        return controller instanceof HadronCatalyticRefinery || controller instanceof UniversalJointFactory;
    }

    /** Drop a marker left by a failed commit before GTNR tries another order or input group. */
    @Override
    public void prepareRecipe(long power) {
        startedRecipe = null;
        super.prepareRecipe(power);
    }

    /** Probe one operation at base power, then reserve enough EU/t to admit the cheapest distinct recipes. */
    public CheckRecipeResult checkNativeInputs(Supplier<CheckRecipeResult> check, long remainingPower) {
        int total = controller.getTotalRecipeThreads();
        int free = total;
        for (RecipeThreadTask task : controller.getRecipeThreadTasks()) {
            if (task.getThread() < total) free--;
            String recipe = ((TaskRecipe) (Object) task).offlineRecipe();
            if (recipe != null) runningRecipes.add(recipe);
        }

        try {
            patterns = installedPatterns();
            CheckRecipeResult result = CheckRecipeResultRegistry.NO_RECIPE;
            if (!patterns.isEmpty()) {
                recipePower = remainingPower;
                probing = true;
                result = check.get();
                probing = false;

                List<Candidate> candidates = new ArrayList<>(ready.values());
                candidates.sort(Comparator.comparingLong(Candidate::power));
                int count = 0;
                long reserved = 0;
                for (Candidate candidate : candidates) {
                    if (count == free || candidate.power > remainingPower - reserved) break;
                    reserved += candidate.power;
                    count++;
                }
                for (Candidate candidate : candidates) {
                    if (count > 0) {
                        reserved -= candidate.power;
                        count--;
                    }
                    selected = candidate;
                    recipePower = remainingPower - reserved;
                    singleOperation = count > 0;
                    CheckRecipeResult found = check.get();
                    if (found.wasSuccessful()) return found;
                    if (found != CheckRecipeResultRegistry.NO_RECIPE) result = found;
                }
                selected = null;
            }
            CheckRecipeResult fallback = check.get();
            return fallback == CheckRecipeResultRegistry.NO_RECIPE ? result : fallback;
        } finally {
            probing = false;
            singleOperation = false;
            selected = null;
            patterns = Collections.emptyList();
            ready.clear();
            runningRecipes.clear();
        }
    }

    /** Physical AE links are meaningful even when the linked grid lacks power or channels. */
    private List<Pattern> installedPatterns() {
        List<Pattern> installed = new ArrayList<>();
        for (var hatch : controller.mDualInputHatches) {
            if (!(hatch instanceof CrossRecipeMEPatternBuffer buffer)) continue;
            var node = buffer.getProxy()
                .getNode();
            if (node == null || !node.getConnections()
                .isEmpty()) continue;
            var inventory = buffer.getPatterns();
            World world = buffer.getBaseMetaTileEntity()
                .getWorld();
            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);
                if (stack == null) continue;
                installed.addAll(
                    decodedPatterns.computeIfAbsent(stack, key -> new WildcardPatternCache<>())
                        .get(stack, world, () -> decode(stack.copy(), world)));
            }
        }
        return installed;
    }

    /** Expand wildcard patterns using the same generator as the GTNR crafting provider. */
    private static List<Pattern> decode(ItemStack stack, World world) {
        List<Pattern> decoded = new ArrayList<>();
        if (WildcardPatternGenerator.isWildcardPattern(stack) && !WildcardPatternGenerator.isGeneratedPattern(stack)) {
            for (var details : WildcardPatternGenerator.generateAllDetails(stack, world)) {
                addPattern(decoded, details.getPattern(), world);
            }
        } else {
            addPattern(decoded, stack, world);
        }
        return decoded;
    }

    private static void addPattern(List<Pattern> decoded, ItemStack stack, World world) {
        var details = CircuitPatternCodec.decode(CircuitPatternCodec.editablePattern(stack), world);
        if (details != null && !details.isCraftable() && !details.isInputOnly()) {
            decoded.add(new Pattern(PatternRecipeMap.name(stack), details));
        }
    }

    public boolean isOfflinePass() {
        return probing || selected != null;
    }

    /** Used only at GT's ordinary input bus and hatch call sites. A probe considers all native input groups. */
    public CheckRecipeResult processOrdinaryInputs(Supplier<CheckRecipeResult> process) {
        ordinaryInputs = true;
        try {
            if (!isOfflinePass()) return process.get();
            if ((inputItems == null || inputItems.length == 0) && (inputFluids == null || inputFluids.length == 0)) {
                return CheckRecipeResultRegistry.NO_RECIPE;
            }

            long oldVoltage = availableVoltage;
            long oldAmperage = availableAmperage;
            availableVoltage = Math.min(oldVoltage, recipePower);
            availableAmperage = availableVoltage == 0 ? 0 : recipePower / availableVoltage;
            try {
                if (!probing) return processPattern(selected.pattern, process);
                CheckRecipeResult result = CheckRecipeResultRegistry.NO_RECIPE;
                for (Pattern pattern : patterns) {
                    CheckRecipeResult found = processPattern(pattern, process);
                    // Successful probes only record candidates. Keep scanning other patterns and input groups.
                    if (!found.wasSuccessful() && found != CheckRecipeResultRegistry.NO_RECIPE) result = found;
                }
                return result;
            } finally {
                availableVoltage = oldVoltage;
                availableAmperage = oldAmperage;
            }
        } finally {
            ordinaryInputs = false;
        }
    }

    private CheckRecipeResult processPattern(Pattern pattern, Supplier<CheckRecipeResult> process) {
        RecipeMap<?> map = PatternRecipeMap.resolve(pattern.mapName);
        if (pattern.mapName != null && (map == null || !controller.getAvailableRecipeMaps()
            .contains(map))) {
            return CheckRecipeResultRegistry.NO_RECIPE;
        }
        // Use GTNR's map selection and machine validation with the full offline pattern matcher below.
        ((OfflinePatternMapAccessor) (Object) this).gtnhadjust$setPatternRecipeMap(map);
        checkingPattern = pattern;
        try {
            return process.get();
        } finally {
            checkingPattern = null;
        }
    }

    @Override
    @Nonnull
    protected ParallelHelper createParallelHelper(@Nonnull GTRecipe recipe) {
        ParallelHelper helper = super.createParallelHelper(recipe);
        if (checkingPattern == null) return helper;
        helper.setAvailableEUt(recipePower);
        if (probing) helper.setRecipeLocked(recipeLockableMachine, false)
            .setOutputCalculation(false)
            .setInputConsumer((match, parallels, fluids, items) -> {});
        // Preserve shared ingredients for the other admitted recipes before increasing parallel or batch size.
        if (probing || singleOperation) helper.setMaxParallel(1)
            .enableBatchMode(1)
            .setMaxParallelCalculator(
                (match, limit, fluids, items) -> match
                    .maxParallelCalculatedByInputs(Math.min(1, limit), fluids, items));
        return helper;
    }

    @Override
    @Nonnull
    protected OverclockCalculator createOverclockCalculator(@Nonnull GTRecipe recipe) {
        OverclockCalculator calculator = super.createOverclockCalculator(recipe);
        return probing ? calculator.setMaxOverclocks(0) : calculator;
    }

    @Override
    @Nonnull
    protected CheckRecipeResult validateRecipe(@Nonnull GTRecipe recipe) {
        CheckRecipeResult result = super.validateRecipe(recipe);
        if (!result.wasSuccessful() || !ordinaryInputs) return result;
        if (!runningRecipes.isEmpty() && runningRecipes.contains(recipeKey(recipe))) {
            return CheckRecipeResultRegistry.NO_RECIPE;
        }
        if (checkingPattern != null && ((selected != null && !selected.key.equals(recipeKey(recipe)))
            || !matchesPattern(recipe, checkingPattern.details))) {
            return CheckRecipeResultRegistry.NO_RECIPE;
        }
        return result;
    }

    private boolean matchesPattern(GTRecipe recipe, ICraftingPatternDetails details) {
        return GtnrToolPatterns.hasRecord(details.getPattern()) ? GtnrToolPatterns.supplied(recipe, details, inputItems)
            : GtnrPatternRecipe.matchesRecordedPattern(recipe, details);
    }

    @Override
    @Nonnull
    protected CheckRecipeResult applyRecipe(@Nonnull GTRecipe recipe, @Nonnull ParallelHelper helper,
        @Nonnull OverclockCalculator calculator, @Nonnull CheckRecipeResult result) {
        if (probing) {
            long power = calculator.getConsumption();
            if (power >= 0 && power <= recipePower && calculator.getDuration() < Integer.MAX_VALUE) {
                String key = recipeKey(recipe);
                ready.putIfAbsent(key, new Candidate(key, checkingPattern, power));
            }
            return result;
        }
        CheckRecipeResult applied = super.applyRecipe(recipe, helper, calculator, result);
        if (checkingPattern != null && applied.wasSuccessful()) startedRecipe = recipeKey(recipe);
        return applied;
    }

    /** Persist the recipe identity with the committed task so a reload cannot start a duplicate. */
    public void tagTask(RecipeThreadTask task) {
        if (startedRecipe == null) return;
        ((TaskRecipe) (Object) task).setOfflineRecipe(startedRecipe);
        if (GTNHAdjust.debug) {
            GTNHAdjust.LOG.info(
                "[gtnr-offline-patterns] started thread={} recipe={} EU/t={} parallels={}",
                task.getThread(),
                startedRecipe,
                task.getEUt(),
                task.getParallels());
        }
        startedRecipe = null;
    }

    private String recipeKey(GTRecipe recipe) {
        return controller.getRecipeMap().unlocalizedName + ':'
            + Arrays.toString(
                new int[] { recipe.mEUt, recipe.mDuration, recipe.mSpecialValue, hashItems(recipe.mInputs),
                    hashItems(recipe.mOutputs), hashFluids(recipe.mFluidInputs), hashFluids(recipe.mFluidOutputs),
                    Arrays.hashCode(recipe.mOutputChances), Arrays.hashCode(recipe.mFluidOutputChances) });
    }

    private static int hashItems(ItemStack[] stacks) {
        int hash = 1;
        if (stacks != null)
            for (ItemStack stack : stacks) hash = 31 * hash + GTUtility.persistentHash(stack, true, true);
        return hash;
    }

    private static int hashFluids(FluidStack[] stacks) {
        int hash = 1;
        if (stacks != null)
            for (FluidStack stack : stacks) hash = 31 * hash + GTUtility.persistentHash(stack, true, true);
        return hash;
    }

    @Desugar
    private record Pattern(String mapName, ICraftingPatternDetails details) {}

    @Desugar
    private record Candidate(String key, Pattern pattern, long power) {}

    public interface TaskRecipe {

        String offlineRecipe();

        void setOfflineRecipe(String recipe);
    }
}
