package com.gtnhadjust.compat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.gtnhadjust.GTNHAdjust;
import com.xyp.gtneverreset.common.me.CircuitPatternCodec;
import com.xyp.gtneverreset.common.me.CircuitRecipeInputs;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTRecipe.RecipeItemInput;
import gregtech.api.util.GTUtility;

/** Resolves a definition independently of the real inventory, preferring all known non-consumed tools. */
public final class GtnrPatternRecipe {

    private enum Match {
        NONE,
        PARTIAL,
        EXACT
    }

    private GtnrPatternRecipe() {}

    /** New metadata makes recipe identity complete: validate its consumed quantities, NCs and encoded output batch. */
    public static boolean matchesRecordedPattern(GTRecipe recipe, ICraftingPatternDetails details) {
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (IAEStack<?> input : details.getAEInputs()) {
            if (input instanceof IAEItemStack item) items.add(item.getItemStack());
            else if (input instanceof IAEFluidStack fluid) fluids.add(fluid.getFluidStack());
        }
        for (ItemStack tool : GtnrToolPatterns.recorded(details.getPattern())) if (items.stream()
            .noneMatch(item -> GTUtility.areStacksEqual(item, tool, false))) items.add(tool.copy());
        return match(recipe, items.toArray(new ItemStack[0]), fluids.toArray(new FluidStack[0]), details) != Match.NONE;
    }

    /** Resolves the recipe only when the encoded ingredients, including NC tools, identify it completely. */
    public static GTRecipe identify(RecipeMap<?> map, ICraftingPatternDetails details) {
        if (details == null || details.isCraftable() || details.isInputOnly()) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
                "[gtnr-virtual-tools] invalid processing definition in {}: details={}, craftable={}, inputOnly={}",
                map.unlocalizedName,
                details != null,
                details != null && details.isCraftable(),
                details != null && details.isInputOnly());
            return null;
        }
        int circuit = CircuitPatternCodec.circuit(details);
        ItemStack[] molds = CircuitPatternCodec.storedMolds(details.getPattern());
        if (circuit == -2 || molds == null) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG
                .info("[gtnr-virtual-tools] invalid tool metadata in {}: circuit={}", map.unlocalizedName, circuit);
            return null;
        }
        List<ItemStack> items = new ArrayList<>();
        List<FluidStack> fluids = new ArrayList<>();
        for (IAEStack<?> input : details.getAEInputs()) {
            if (input instanceof IAEItemStack item) items.add(item.getItemStack());
            else if (input instanceof IAEFluidStack fluid) fluids.add(fluid.getFluidStack());
        }
        if (circuit >= 0 && items.stream()
            .noneMatch(GTUtility::isAnyIntegratedCircuit)) items.add(GTUtility.getIntegratedCircuit(circuit));
        for (ItemStack tool : GtnrToolPatterns.recorded(details.getPattern())) if (items.stream()
            .noneMatch(item -> GTUtility.areStacksEqual(item, tool, false))) items.add(tool.copy());
        for (ItemStack mold : molds) if (items.stream()
            .noneMatch(item -> GTUtility.areStacksEqual(item, mold, false))) items.add(mold.copy());
        ItemStack[] inputs = items.toArray(new ItemStack[0]);
        FluidStack[] liquid = fluids.toArray(new FluidStack[0]);
        Iterable<GTRecipe> candidates = map.getAllRecipes();
        if (map.getBackend()
            .doesOverwriteFindRecipe()) {
            List<GTRecipe> dynamic = new ArrayList<>(map.getAllRecipes());
            map.findRecipeQuery()
                .items(inputs)
                .fluids(liquid)
                .findAll()
                .forEach(dynamic::add);
            candidates = dynamic;
        }
        int inspected = 0;
        for (GTRecipe recipe : candidates) {
            inspected++;
            if (match(recipe, inputs, liquid, details) == Match.EXACT) return recipe;
        }
        if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
            "[gtnr-virtual-tools] no match in {}: inspected={}, encodedItems={}, encodedFluids={}, outputs={}",
            map.unlocalizedName,
            inspected,
            Arrays.toString(inputs),
            Arrays.toString(liquid),
            Arrays.toString(details.getCondensedAEOutputs()));
        return null;
    }

    /** Uses GT's input consumer on copies, so ore alternatives, NBT and whole encoded batches retain GT semantics. */
    private static Match match(GTRecipe recipe, ItemStack[] inputs, FluidStack[] fluids,
        ICraftingPatternDetails details) {
        if (!recipe.mEnabled || recipe.mFakeRecipe || recipe.mEUt < 0 || recipe.mDuration < 1) return Match.NONE;
        List<ItemStack> consumed = new ArrayList<>();
        List<ItemStack> knownTools = new ArrayList<>();
        RecipeItemInput[] required = recipe.getCachedCombinedItemInputs();
        for (ItemStack item : inputs) {
            boolean tool = Arrays.stream(required)
                .anyMatch(input -> input.inputAmount == 0 && matches(input, item))
                || GtnrToolPatterns.specialTool(recipe, item);
            if (tool) knownTools.add(item);
            else {
                // Zero-count metadata cannot turn into a consumable. Unmatched positive inputs must be consumed below.
                if (item.stackSize <= 0) return Match.NONE;
                consumed.add(item);
            }
        }
        List<ItemStack> simulation = new ArrayList<>(consumed);
        boolean exact = true;
        for (RecipeItemInput input : required) if (input.inputAmount == 0) {
            ItemStack supplied = knownTools.stream()
                .filter(tool -> matches(input, tool))
                .findFirst()
                .orElse(null);
            if (supplied == null) exact = false;
            ItemStack representative = supplied == null ? input.unifiedStack : supplied;
            if (representative == null) return Match.NONE;
            ItemStack tool = representative.copy();
            tool.stackSize = 1;
            simulation.add(tool);
        }
        if (GtnrToolPatterns.hasRecord(details.getPattern()) && !exact) return Match.NONE;
        List<FluidStack> consumedLiquid = new ArrayList<>();
        List<FluidStack> simulationLiquid = new ArrayList<>();
        for (FluidStack fluid : fluids) {
            boolean tool = Arrays.stream(recipe.mFluidInputs)
                .anyMatch(input -> input != null && input.amount == 0 && input.isFluidEqual(fluid));
            if (!tool && fluid.amount > 0) consumedLiquid.add(fluid);
        }
        simulationLiquid.addAll(consumedLiquid);
        for (FluidStack input : recipe.mFluidInputs) if (input != null && input.amount == 0) {
            if (Arrays.stream(fluids)
                .noneMatch(input::isFluidEqual)) exact = false;
            FluidStack tool = input.copy();
            tool.amount = 1;
            simulationLiquid.add(tool);
        }
        ItemStack[] consumedItems = consumed.toArray(new ItemStack[0]);
        FluidStack[] consumedFluids = consumedLiquid.toArray(new FluidStack[0]);
        boolean hasConsumables = Arrays.stream(required)
            .anyMatch(input -> input.inputAmount > 0)
            || Arrays.stream(recipe.mFluidInputs)
                .anyMatch(input -> input != null && input.amount > 0);
        long batches = hasConsumables ? CircuitRecipeInputs.quantityBatches(recipe, consumedItems, consumedFluids)
            : outputBatches(recipe, details);
        if (batches <= 0 || batches > Integer.MAX_VALUE) return Match.NONE;
        ItemStack[] copiedItems = simulation.stream()
            .map(ItemStack::copy)
            .toArray(ItemStack[]::new);
        FluidStack[] copiedFluids = simulationLiquid.stream()
            .map(FluidStack::copy)
            .toArray(FluidStack[]::new);
        // Recipe identity must not sample probabilistic consumption. Execution still uses the original recipe.
        GTRecipe check = recipe.copy();
        check.mInputChances = null;
        check.mFluidInputChances = null;
        check.mAltFluidInputs = recipe.mAltFluidInputs;
        if (!check.isRecipeInputEqual(true, false, (int) batches, copiedFluids, copiedItems)) return Match.NONE;
        for (int i = 0; i < consumed.size(); i++) if (copiedItems[i].stackSize > 0) return Match.NONE;
        for (int i = 0; i < consumedLiquid.size(); i++) if (copiedFluids[i].amount > 0) return Match.NONE;
        if (!outputsMatch(recipe, details, batches)) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
                "[gtnr-virtual-tools] complete inputs but output mismatch: batches={}, encoded={}, recipeItems={}, itemChances={}, recipeFluids={}, fluidChances={}",
                batches,
                Arrays.toString(details.getCondensedAEOutputs()),
                Arrays.toString(recipe.mOutputs),
                Arrays.toString(recipe.mOutputChances),
                Arrays.toString(recipe.mFluidOutputs),
                Arrays.toString(recipe.mFluidOutputChances));
            return Match.NONE;
        }
        return exact ? Match.EXACT : Match.PARTIAL;
    }

    /** With no consumed ingredients, infer whole encoded batches from products, then verify every encoded output. */
    private static long outputBatches(GTRecipe recipe, ICraftingPatternDetails pattern) {
        for (IAEStack<?> output : pattern.getCondensedAEOutputs()) {
            if (output == null || output.getStackSize() <= 0) continue;
            List<Long> units = new ArrayList<>();
            long total = 0, guaranteed = 0;
            if (output instanceof IAEItemStack item) {
                for (int i = 0; i < recipe.mOutputs.length; i++) {
                    ItemStack product = recipe.mOutputs[i];
                    if (product == null || !GTUtility.areStacksEqual(product, item.getItemStack(), false)) continue;
                    total += product.stackSize;
                    if (recipe.getOutputChance(i) == 10000) guaranteed += product.stackSize;
                    units.add((long) product.stackSize);
                }
            } else if (output instanceof IAEFluidStack fluid) {
                for (int i = 0; i < recipe.mFluidOutputs.length; i++) {
                    FluidStack product = recipe.mFluidOutputs[i];
                    if (product == null || !product.isFluidEqual(fluid.getFluidStack())) continue;
                    total += product.amount;
                    if (recipe.getFluidOutputChance(i) == 10000) guaranteed += product.amount;
                    units.add((long) product.amount);
                }
            }
            units.add(0, total);
            units.add(1, guaranteed);
            for (long unit : units) {
                if (unit <= 0 || output.getStackSize() % unit != 0) continue;
                long batches = output.getStackSize() / unit;
                if (batches <= Integer.MAX_VALUE && outputsMatch(recipe, pattern, batches)) {
                    if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
                        "[gtnr-virtual-tools] no-consumable pattern: batches={}, outputs={}",
                        batches,
                        Arrays.toString(pattern.getCondensedAEOutputs()));
                    return batches;
                }
            }
            return 0;
        }
        return 0;
    }

    private static boolean matches(RecipeItemInput input, ItemStack item) {
        return input.matchesRecipe(GTOreDictUnificator.getAssociation(item), item);
    }

    /**
     * Keeps guaranteed yield separate from optional same-type chance outputs; complete or single-slot yields also
     * match.
     */
    private static boolean outputsMatch(GTRecipe recipe, ICraftingPatternDetails pattern, long batches) {
        boolean any = false;
        for (IAEStack<?> output : pattern.getCondensedAEOutputs()) {
            if (output == null || output.getStackSize() <= 0) continue;
            any = true;
            if (output.getStackSize() % batches != 0) return false;
            long requested = output.getStackSize() / batches;
            long amount = 0, guaranteed = 0;
            boolean singleSlot = false;
            if (output instanceof IAEItemStack item) {
                for (int i = 0; i < recipe.mOutputs.length; i++) {
                    ItemStack product = recipe.mOutputs[i];
                    if (product != null && GTUtility.areStacksEqual(product, item.getItemStack(), false)) {
                        amount += product.stackSize;
                        if (recipe.getOutputChance(i) == 10000) guaranteed += product.stackSize;
                        if (requested == product.stackSize) singleSlot = true;
                    }
                }
            } else if (output instanceof IAEFluidStack fluid) {
                for (int i = 0; i < recipe.mFluidOutputs.length; i++) {
                    FluidStack product = recipe.mFluidOutputs[i];
                    if (product != null && product.isFluidEqual(fluid.getFluidStack())) {
                        amount += product.amount;
                        if (recipe.getFluidOutputChance(i) == 10000) guaranteed += product.amount;
                        if (requested == product.amount) singleSlot = true;
                    }
                }
            }
            if (amount == 0 || requested != amount && requested != guaranteed && !singleSlot) return false;
        }
        return any;
    }
}
