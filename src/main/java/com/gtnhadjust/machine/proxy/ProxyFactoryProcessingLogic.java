package com.gtnhadjust.machine.proxy;

import static gregtech.api.util.GTRecipeConstants.COMPRESSION_TIER;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.machine.debug.RecipePoolDebugger;
import com.science.gtnl.common.machine.multiblock.PetrochemicalPlant;
import com.science.gtnl.common.machine.multiblock.wireless.SmeltingMixingFurnace;
import com.xyp.gtneverreset.api.me.RecipeMapPatternInventory;
import com.xyp.gtneverreset.common.machine.hatch.SuperMTEHatchCraftingInputME;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;
import com.xyp.gtneverreset.common.me.PatternRecipeMap;

import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IAEStack;
import cpw.mods.fml.common.Loader;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.VoltageIndex;
import gregtech.api.logic.ProcessingLogic;
import gregtech.api.objects.ItemData;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.OverclockCalculator;
import gregtech.api.util.ParallelHelper;
import gregtech.common.tileentities.machines.IDualInputInventoryWithPattern;
import gregtech.common.tileentities.machines.MTEHatchCraftingInputME;
import gregtech.common.tileentities.machines.multi.compressor.MTEBlackHoleCompressor;

public final class ProxyFactoryProcessingLogic extends RecipeThreadProcessingLogic {

    private final ProxyFactory controller;
    private ICraftingPatternDetails pattern;
    private RecipeMap<?> patternRecipeMap;
    private CheckRecipeResult patternFailure;
    private CheckRecipeResult sourceFailureResult;
    private IDualInputInventoryWithPattern traceInventory;
    private IDualInputInventoryWithPattern activePatternInventory;
    private final List<Runnable> bulkDebits = new ArrayList<>();
    private String tracePattern;
    private ProxyDeepSeiko.Parameters condensate;
    private boolean debugSource;
    private boolean miracleDoorSource;
    private boolean sunFactorySource;
    private int enqingBusViewCount;
    private ProxySunFactory.NetworkPayment enqingPayment;
    private boolean photonAttached;
    private ItemStack startupPhoton;
    private ItemStack verifiedMold;
    private int miracleDoorEnergyFactor = 1;
    private int wirelessOverclocks;
    private int sourceParallelLimit;
    private int sourceOutputMultiplier = 1;
    private int steelCoilTier = 1;
    private long steelWirelessCircuitSquared;
    private BigInteger upfrontWirelessCost = BigInteger.ZERO;
    private ProxyThreadOutputs wirelessOutputs;

    public ProxyFactoryProcessingLogic(ProxyFactory controller) {
        this.controller = controller;
    }

    @Override
    public boolean tryCachePossibleRecipesFromPattern(IDualInputInventoryWithPattern inventory) {
        resetPatternInventory();
        bulkDebits.clear();
        traceInventory = inventory;
        activePatternInventory = inventory;
        tracePattern = null;
        pattern = inventory instanceof SuperMTEHatchCraftingInputME.PatternSlot<?>slot ? slot.getPatternDetails()
            : inventory instanceof MTEHatchCraftingInputME.PatternSlot<?>slot ? slot.getPatternDetails() : null;
        patternRecipeMap = null;
        patternFailure = null;
        debugSource = false;
        miracleDoorSource = false;
        sunFactorySource = false;
        String requestedName = inventory instanceof RecipeMapPatternInventory mapped ? mapped.getRecipeMapName() : null;
        RecipeMap<?> requested = PatternRecipeMap.resolve(requestedName);
        if (requested == null) requested = ProxyExtremeCrafting.resolve(controller, requestedName, pattern);
        if (requested == null && (requestedName == null || requestedName.isEmpty())) {
            patternFailure = SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_missing_map");
            return true;
        }
        if (requested == null || !controller.isRecipeMapUnlocked(requested)) {
            patternFailure = SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_missing_locator");
            return true;
        }
        debugSource = controller.getLocatorPool()
            .isDebugSource(requested);
        if (!debugSource && ProxyExtremeCrafting.isMap(requested) && !GTNHAdjust.proxyExtremeCrafting) {
            patternFailure = CheckRecipeResultRegistry.NO_RECIPE;
            return true;
        }
        patternRecipeMap = requested;
        miracleDoorSource = controller.getLocatorPool()
            .isMiracleDoorSource(requested);
        sunFactorySource = controller.getLocatorPool()
            .isSunFactorySource(requested);
        if (GTNHAdjust.debug && ProxyExtremeCrafting.isMap(requested)) GTNHAdjust.LOG.info(
            "[proxy-extreme] pattern map={} inferred={} outputs={}",
            requested.unlocalizedName,
            requestedName == null,
            pattern == null ? "none" : Arrays.toString(pattern.getCondensedAEOutputs()));
        tracePattern = pattern == null ? "none" : Arrays.toString(pattern.getCondensedAEOutputs());
        // Match current accumulated inputs, including virtual tools and fractional AE deliveries.
        // The native input-only cache cannot distinguish recipes with identical inputs in different maps.
        return true;
    }

    @Override
    public ProcessingLogic setInputItems(ItemStack... items) {
        photonAttached = false;
        enqingBusViewCount = 0;
        verifiedMold = null;
        if (!(activePatternInventory instanceof MatrixBulkPatternBuffer.BulkSlot) && !miracleDoorSource
            && !sunFactorySource) return super.setInputItems(items);
        List<ItemStack> expanded = new ArrayList<>(Arrays.asList(items));
        if (activePatternInventory instanceof MatrixBulkPatternBuffer.BulkSlot slot)
            slot.extendItems(expanded, bulkDebits, this);
        if (miracleDoorSource) {
            if (ProxyMiracleDoor.energyFactor(patternRecipeMap) > 0) {
                ItemStack mold = ProxyMiracleDoor.mold();
                if (controller.hasMiracleDoorMold(activePatternInventory, mold)) {
                    verifiedMold = mold;
                    expanded.add(GTUtility.copyAmountUnsafe(0, mold));
                }
            }
            ItemStack photon = controller.findOrdinaryBusItem(ProxyMiracleDoor.photon());
            if (photon != null) {
                // The last view joins the normal transaction/preflight, then is hidden from recipe matching.
                expanded.add(photon);
                photonAttached = true;
            }
        }
        if (sunFactorySource) {
            List<ItemStack> busViews = controller.enqingBusViews();
            enqingBusViewCount = busViews.size();
            expanded.addAll(busViews);
        }
        return super.setInputItems(expanded.toArray(GTValues.emptyItemStackArray));
    }

    @Override
    public ProcessingLogic setInputFluids(FluidStack... fluids) {
        if (!(activePatternInventory instanceof MatrixBulkPatternBuffer.BulkSlot slot))
            return super.setInputFluids(fluids);
        List<FluidStack> expanded = new ArrayList<>(Arrays.asList(fluids));
        slot.extendFluids(expanded, bulkDebits, this);
        return super.setInputFluids(expanded.toArray(GTValues.emptyFluidStackArray));
    }

    void commitBulkDebits() {
        bulkDebits.forEach(Runnable::run);
    }

    void clearBulkDebits() {
        bulkDebits.clear();
    }

    @Override
    @Nonnull
    protected CheckRecipeResult processRecipe() {
        CheckRecipeResult result = CheckRecipeResultRegistry.NO_RECIPE;
        sourceFailureResult = null;
        sourceOutputMultiplier = 1;
        condensate = null;
        miracleDoorEnergyFactor = 1;
        steelCoilTier = 1;
        steelWirelessCircuitSquared = 0;
        upfrontWirelessCost = BigInteger.ZERO;
        startupPhoton = null;
        enqingPayment = null;
        ItemStack[] enqingViews = GTValues.emptyItemStackArray;
        if (enqingBusViewCount > 0) {
            int first = inputItems.length - enqingBusViewCount;
            enqingViews = Arrays.copyOfRange(inputItems, first, inputItems.length);
            inputItems = Arrays.copyOf(inputItems, first);
        }
        if (photonAttached) {
            startupPhoton = inputItems[inputItems.length - 1];
            inputItems = Arrays.copyOf(inputItems, inputItems.length - 1);
        }
        try {
            if (miracleDoorSource && ProxyMiracleDoor.energyFactor(patternRecipeMap) > 0 && verifiedMold == null)
                patternFailure = SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_miracle_mold");
            result = patternFailure != null ? patternFailure
                : pattern == null || patternRecipeMap == null ? CheckRecipeResultRegistry.NO_RECIPE
                    : super.processRecipe();
            if (result.wasSuccessful() && miracleDoorSource) startupPhoton.stackSize--;
            if (result.wasSuccessful() && sunFactorySource && !planEnqing(enqingViews))
                result = ProxySunFactory.missingEnqing();
            return result;
        } finally {
            if (!result.wasSuccessful()) bulkDebits.clear();
            if (activePatternInventory != null) controller.recordPatternResult(
                activePatternInventory,
                pattern,
                patternRecipeMap,
                result,
                result.equals(sourceFailureResult));
            activePatternInventory = null;
            pattern = null;
            patternRecipeMap = null;
            patternFailure = null;
            debugSource = false;
            miracleDoorSource = false;
            sunFactorySource = false;
            enqingBusViewCount = 0;
            photonAttached = false;
            startupPhoton = null;
            verifiedMold = null;
            wirelessOverclocks = 0;
            steelCoilTier = 1;
            steelWirelessCircuitSquared = 0;
            resetPatternInventory();
            controller.setProcessingRecipeMap(null);
        }
    }

    /** Price the final batch duration after overclocking and batch calculation. */
    private boolean planEnqing(ItemStack[] busViews) {
        int required = Math.max(1, getDuration());
        enqingPayment = ProxySunFactory.findNetworkPayment(controller, required);
        if (enqingPayment != null) return true;
        int remaining = required;
        for (ItemStack view : busViews) remaining -= Math.min(remaining, view.stackSize);
        if (remaining > 0) return false;
        remaining = required;
        for (ItemStack view : busViews) {
            int used = Math.min(remaining, view.stackSize);
            view.stackSize -= used;
            remaining -= used;
            if (remaining == 0) break;
        }
        return true;
    }

    ProxySunFactory.NetworkPayment enqingPayment() {
        return enqingPayment;
    }

    @Override
    @Nonnull
    protected Stream<GTRecipe> findRecipeMatches(@Nullable RecipeMap<?> selected) {
        RecipeMap<?> target = patternRecipeMap;
        if (!debugSource && ProxyFactoryEssentia.requiresEssentiaCell(target) && !controller.hasCreativeEssentiaCell())
            return Stream.empty();
        ItemStack[] lookupItems = ProxyFactoryEssentia.requiresEssentiaCell(target) && inputItems != null
            ? Arrays.stream(inputItems)
                .filter(stack -> !ProxyFactoryEssentia.isAspectDisplay(stack))
                .toArray(ItemStack[]::new)
            : inputItems;
        if (target == RecipeMaps.furnaceRecipes) {
            if (lookupItems == null) return Stream.empty();
            return Arrays.stream(lookupItems)
                .filter(item -> item != null && item.stackSize > 0)
                .flatMap(
                    item -> target.findRecipeQuery()
                        .items(item)
                        .fluids(inputFluids)
                        .findAll())
                .peek(recipe -> controller.setProcessingRecipeMap(target))
                .filter(this::matchesPatternOutputs)
                .filter(recipe -> consumesPatternInputs(recipe, target));
        }
        // Debug sources match the registered inputs directly, bypassing backend special-slot and metadata gates.
        if (debugSource && !target.getAllRecipes()
            .isEmpty()) {
            return target.getAllRecipes()
                .stream()
                .filter(recipe -> recipe.mEnabled && !recipe.mFakeRecipe)
                .filter(this::matchesPatternOutputs)
                .filter(recipe -> consumesPatternInputs(recipe, target))
                .filter(recipe -> recipe.isRecipeInputEqual(false, false, inputFluids, lookupItems))
                .peek(recipe -> controller.setProcessingRecipeMap(target));
        }
        return (target == null ? Stream.<RecipeMap<?>>empty() : Stream.of(target)).flatMap(
            map -> map.findRecipeQuery()
                .items(lookupItems)
                .fluids(inputFluids)
                .specialSlot(specialSlotItem)
                .findAll()
                .peek(recipe -> controller.setProcessingRecipeMap(map)))
            .filter(this::matchesPatternOutputs)
            .filter(recipe -> consumesPatternInputs(recipe, target));
    }

    @Override
    @Nonnull
    protected OverclockCalculator createOverclockCalculator(@Nonnull GTRecipe recipe) {
        int duration = Math.max(1, recipe.mDuration / steelCoilTier);
        OverclockCalculator calculator = super.createOverclockCalculator(recipe).setDuration(duration)
            .setDurationModifier(1)
            .setEUtDiscount(recipeEUtMultiplier());
        if (controller.isWirelessMode()) {
            return calculator.setDuration(Math.max(1, duration >> wirelessOverclocks))
                .setNoOverclock(true);
        }
        if (!allowsOverclock(recipe)) return calculator.setNoOverclock(true);
        return calculator.setDurationDecreasePerOC(2)
            .setEUtIncreasePerOC(2)
            .setMaxOverclocks(31 - Integer.numberOfLeadingZeros(duration));
    }

    @Override
    protected double calculateDuration(@Nonnull GTRecipe recipe, @Nonnull ParallelHelper helper,
        @Nonnull OverclockCalculator calculator) {
        if (condensate != null) return condensate.duration(recipe, helper.getCurrentParallel());
        double duration = super.calculateDuration(recipe, helper, calculator);
        if (steelWirelessCircuitSquared == 0) return duration;
        upfrontWirelessCost = BigInteger.valueOf(calculator.getConsumption())
            .multiply(BigInteger.valueOf((long) duration))
            .multiply(BigInteger.valueOf(steelWirelessCircuitSquared));
        return Math.max(1, 4800L / steelWirelessCircuitSquared);
    }

    BigInteger upfrontWirelessCost() {
        return upfrontWirelessCost;
    }

    boolean changeWirelessBalance(BigInteger delta) {
        return controller.changeWirelessBalance(delta);
    }

    ProxyDeepSeiko.Monitor getPreparedCondensate() {
        return condensate == null ? null : condensate.monitor();
    }

    private double recipeEUtMultiplier() {
        return condensate == null ? Math.scalb((double) miracleDoorEnergyFactor, wirelessOverclocks)
            : condensate.euFactor();
    }

    private boolean allowsOverclock(GTRecipe recipe) {
        return condensate == null && steelWirelessCircuitSquared == 0 && recipe.mEUt > 0;
    }

    /** Wireless overclocking reserves its per-recipe EU/t before selecting parallels. */
    private int planWirelessOverclocks(GTRecipe recipe) {
        if (!controller.isWirelessMode() || !allowsOverclock(recipe)) return 0;
        long power = controller.availableThreadPower();
        long eut = (long) recipe.mEUt * miracleDoorEnergyFactor;
        int duration = recipe.mDuration;
        int limit = controller.getWirelessMaxOverclocks();
        int overclocks = 0;
        while (overclocks < limit && duration >= 2 && eut <= power / 2) {
            eut *= 2;
            duration /= 2;
            overclocks++;
        }
        return overclocks;
    }

    /** Keep the same EU multiplier in power admission and in the final calculator. */
    @Override
    @Nonnull
    protected ParallelHelper createParallelHelper(@Nonnull GTRecipe recipe) {
        wirelessOverclocks = planWirelessOverclocks(recipe);
        ParallelHelper helper = super.createParallelHelper(recipe).setMaxParallel(sourceParallelLimit)
            .setEUtModifier(recipeEUtMultiplier());
        GTRecipe parallelRecipe = combineFixedFluidInputs(recipe);
        if (parallelRecipe != recipe) helper.setMaxParallelCalculator(
            (current, limit, fluids, items) -> parallelRecipe.maxParallelCalculatedByInputs(limit, fluids, items));
        if (!controller.isWirelessMode()) return helper;
        wirelessOutputs = new ProxyThreadOutputs(
            recipe.mOutputs == null ? null
                : Arrays.copyOf(recipe.mOutputs, Math.min(recipe.mOutputs.length, controller.getItemOutputLimit())),
            recipe.mFluidOutputs == null ? null
                : Arrays.copyOf(
                    recipe.mFluidOutputs,
                    Math.min(recipe.mFluidOutputs.length, controller.getFluidOutputLimit())));
        return helper.setCustomItemOutputCalculation(parallels -> {
            for (int i = 0; i < wirelessOutputs.items.length; i++) {
                if (recipe.mOutputs[i] != null)
                    wirelessOutputs.itemAmounts[i] = BigInteger.valueOf(recipe.mOutputs[i].stackSize)
                        .multiply(chancedMultiplier(recipe.getOutputChance(i), parallels));
            }
            return GTValues.emptyItemStackArray;
        })
            .setCustomFluidOutputCalculation(parallels -> {
                for (int i = 0; i < wirelessOutputs.fluids.length; i++) {
                    if (recipe.mFluidOutputs[i] != null)
                        wirelessOutputs.fluidAmounts[i] = BigInteger.valueOf(recipe.mFluidOutputs[i].amount)
                            .multiply(chancedMultiplier(recipe.getFluidOutputChance(i), parallels));
                }
                return GTValues.emptyFluidStackArray;
            });
    }

    /**
     * Count repeated fixed fluid slots together so the first slot cannot reserve stock needed by later slots.
     * Keep the original recipe for input consumption and output calculation.
     */
    private static GTRecipe combineFixedFluidInputs(GTRecipe recipe) {
        FluidStack[] inputs = recipe.mFluidInputs;
        if (inputs.length < 2 || recipe.mAltFluidInputs != null) return recipe;
        FluidStack[] combined = null;
        for (int i = 1; i < inputs.length; i++) {
            FluidStack input = inputs[i];
            if (input == null || input.amount <= 0) continue;
            for (int j = 0; j < i; j++) {
                FluidStack previous = combined == null ? inputs[j] : combined[j];
                if (previous == null || previous.amount <= 0 || !previous.isFluidEqual(input)) continue;
                long total = (long) previous.amount + input.amount;
                if (total > Integer.MAX_VALUE) return recipe;
                if (combined == null) combined = inputs.clone();
                combined[j] = previous.copy();
                combined[j].amount = (int) total;
                combined[i] = null;
                break;
            }
        }
        if (combined == null) return recipe;
        GTRecipe result = recipe.copyShallow();
        result.mFluidInputs = Arrays.stream(combined)
            .filter(stack -> stack != null)
            .toArray(FluidStack[]::new);
        return result;
    }

    /** Keep guaranteed chance multiples out of the native int multiplication at MAX parallel. */
    private static BigInteger chancedMultiplier(int chance, int parallels) {
        long guaranteed = (long) (chance / 10000) * parallels;
        return BigInteger
            .valueOf(guaranteed + ParallelHelper.calculateIntegralChancedOutputMultiplier(chance % 10000, parallels));
    }

    /** The compact ledger is committed with the same transaction as the consumed inputs. */
    ProxyThreadOutputs getPreparedOutputs() {
        ProxyThreadOutputs outputs = controller.isWirelessMode() ? wirelessOutputs
            : new ProxyThreadOutputs(getOutputItems(), getOutputFluids());
        if (sourceOutputMultiplier != 1) outputs.multiply(sourceOutputMultiplier);
        return outputs;
    }

    @Override
    @Nonnull
    protected CheckRecipeResult validateRecipe(@Nonnull GTRecipe recipe) {
        RecipeMap<?> current = patternRecipeMap;
        if (current == null) return CheckRecipeResultRegistry.NO_RECIPE;
        if (!debugSource && ProxyFactoryEssentia.requiresEssentiaCell(current) && !controller.hasCreativeEssentiaCell())
            return CheckRecipeResultRegistry.NO_RECIPE;
        if (!matchesPatternOutputs(recipe) || !consumesPatternInputs(recipe, current))
            return CheckRecipeResultRegistry.NO_RECIPE;
        condensate = null;
        CheckRecipeResult sourceResult = controller.getLocatorPool()
            .checkStart(controller, current, recipe, (record, source) -> {
                if (ProxySunFactory.isSource(source)) {
                    CheckRecipeResult access = ProxySunFactory.check(source, current);
                    if (!access.wasSuccessful()) return access;
                }
                if (ProxyMiracleDoor.isSource(source)) {
                    if (startupPhoton == null || startupPhoton.stackSize <= 0)
                        return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_miracle_photon");
                    int factor = ProxyMiracleDoor.energyFactor(current);
                    if (factor > 0 && verifiedMold == null)
                        return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_miracle_mold");
                    miracleDoorEnergyFactor = Math.max(1, factor);
                }
                if (ProxyTangshanSteel.MAP.equals(current.unlocalizedName) && ProxyTangshanSteel.isSource(source)) {
                    if (ProxyTangshanSteel.heat(source) < recipe.mSpecialValue)
                        return CheckRecipeResultRegistry.insufficientHeat(recipe.mSpecialValue);
                    if (controller.isWirelessMode())
                        steelWirelessCircuitSquared = ProxyTangshanSteel.circuitSquared(source);
                    else steelCoilTier = ProxyTangshanSteel.coilTier(source);
                }
                if (current == RecipeMaps.plasmaForgeRecipes && Loader.isModLoaded("sciencenotleisure")
                    && source instanceof SmeltingMixingFurnace
                    && !GTUtility
                        .areStacksEqual(ItemList.Transdimensional_Alignment_Matrix.get(1), source.getControllerSlot()))
                    return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_missing_alignment_matrix");
                if ((current == RecipeMaps.compressorRecipes || current == RecipeMaps.neutroniumCompressorRecipes)
                    && recipe.getMetadataOrDefault(COMPRESSION_TIER, 0) == 2
                    && !hasStableBlackHole(source)
                    && !debugSource) return CheckRecipeResultRegistry.NO_BLACK_HOLE;
                CheckRecipeResult spaceAssembly = ProxySpaceAssembler.check(source, current, recipe);
                if (!spaceAssembly.wasSuccessful()) return spaceAssembly;
                CheckRecipeResult ballLightning = ProxyBallLightning.check(source, current);
                if (!ballLightning.wasSuccessful()) return ballLightning;
                boolean debugController = source instanceof RecipePoolDebugger;
                if (!debugController && ProxyDeepSeiko.isMap(current)) {
                    CheckRecipeResult admission = ProxyDeepSeiko.check(source, recipe);
                    if (!admission.wasSuccessful()) return admission;
                    condensate = ProxyDeepSeiko.parameters(record, source);
                }
                // Each thread uses the final controller's live cap, including its power-panel setting.
                sourceParallelLimit = debugController ? Integer.MAX_VALUE
                    : ProxyBallLightning.parallelLimit(source, current);
                sourceOutputMultiplier = ProxyDiracTide.outputMultiplier(source);
                if (Loader.isModLoaded("sciencenotleisure") && source instanceof PetrochemicalPlant plant
                    && current == plant.getRecipeMap()) {
                    int voltageTier = controller.isWirelessMode() ? VoltageIndex.MAX
                        : GTUtility.getTier(controller.getMaxInputVoltage());
                    sourceOutputMultiplier = (plant.getMCoilLevel()
                        .getTier() + 1) * voltageTier * 6;
                }
                if (GTNHAdjust.debug) GTNHAdjust.LOG
                    .info("[proxy-parallel] map={} limit={}", current.unlocalizedName, sourceParallelLimit);
                return CheckRecipeResultRegistry.SUCCESSFUL;
            });
        if (!sourceResult.wasSuccessful()) sourceFailureResult = sourceResult;
        return sourceResult.wasSuccessful() ? super.validateRecipe(recipe) : sourceResult;
    }

    /** GT reports active stable, superstable and supermassive black holes as states 2, 4 and 5. */
    private static boolean hasStableBlackHole(gregtech.api.metatileentity.implementations.MTEMultiBlockBase source) {
        return source instanceof MTEBlackHoleCompressor compressor && switch (compressor.getUpdateData()) {
            case 2, 4, 5 -> true;
            default -> false;
        };
    }

    /** Describes the exact copies that will be committed, before their source amounts change. */
    String describePlannedInputs() {
        StringBuilder result = new StringBuilder();
        result.append("inventory=")
            .append(
                traceInventory == null ? "none"
                    : traceInventory.getClass()
                        .getName())
            .append("@")
            .append(traceInventory == null ? "none" : Integer.toHexString(System.identityHashCode(traceInventory)))
            .append(" patternOutputs=")
            .append(tracePattern)
            .append(" items=[");
        if (inputItems != null) for (ItemStack item : inputItems) {
            if (item != null && getPlannedConsumption(item) > 0) result.append(item)
                .append(" consume=")
                .append(getPlannedConsumption(item))
                .append(';');
        }
        result.append("] fluids=[");
        if (inputFluids != null) for (FluidStack fluid : inputFluids) {
            if (fluid != null && getPlannedConsumption(fluid) > 0) result.append(fluid)
                .append(" consume=")
                .append(getPlannedConsumption(fluid))
                .append(';');
        }
        return result.append(']')
            .toString();
    }

    private boolean consumesPatternInputs(GTRecipe recipe, RecipeMap<?> map) {
        if (pattern == null) return true;
        if (!debugSource && !com.gtnhadjust.compat.GtnrToolPatterns.supplied(recipe, pattern, inputItems)) return false;
        IAEStack<?>[] inputs = pattern.getAEInputs();
        if (inputs == null || inputs.length == 0) return true;
        GTRecipe.RecipeItemInput[] itemInputs = recipe.getCachedCombinedItemInputs();
        for (IAEStack<?> input : inputs) {
            if (input == null || input.getStackSize() <= 0) continue;
            if (input instanceof IAEItemStack item) {
                ItemStack stack = item.getItemStack();
                if (verifiedMold != null && GTUtility.areStacksEqual(verifiedMold, stack, false)) continue;
                if (ProxyFactoryEssentia.requiresEssentiaCell(map) && ProxyFactoryEssentia.isAspectDisplay(stack))
                    continue;
                ItemData association = GTOreDictUnificator.getAssociation(stack);
                boolean matched = false;
                for (GTRecipe.RecipeItemInput candidate : itemInputs) {
                    if (candidate.matchesRecipe(association, stack)) {
                        matched = true;
                        break;
                    }
                }
                if (!matched) return false;
            } else if (input instanceof IAEFluidStack fluid && !consumesFluid(recipe, fluid.getFluidStack())) {
                return false;
            }
        }
        return true;
    }

    private static boolean consumesFluid(GTRecipe recipe, FluidStack fluid) {
        if (recipe.mFluidInputs == null || fluid == null) return false;
        for (int i = 0; i < recipe.mFluidInputs.length; i++) {
            FluidStack[] alternatives = recipe.mAltFluidInputs != null && i < recipe.mAltFluidInputs.length
                && recipe.mAltFluidInputs[i] != null ? recipe.mAltFluidInputs[i]
                    : recipe.mFluidInputs[i] == null ? null : new FluidStack[] { recipe.mFluidInputs[i] };
            if (alternatives == null) continue;
            for (FluidStack candidate : alternatives) {
                if (candidate != null && candidate.isFluidEqual(fluid)) return true;
            }
        }
        return false;
    }

    private boolean matchesPatternOutputs(GTRecipe recipe) {
        if (!debugSource && ProxyExtremeCrafting.isMap(patternRecipeMap))
            return ProxyExtremeCrafting.matches(recipe, pattern);
        if (pattern == null) return true;
        IAEStack<?>[] outputs = pattern.getAEOutputs();
        if (outputs == null || outputs.length == 0) return false;
        for (IAEStack<?> output : outputs) {
            if (output == null || output.getStackSize() <= 0) continue;
            boolean matched = false;
            if (output instanceof IAEItemStack item && recipe.mOutputs != null) {
                ItemStack expected = item.getItemStack();
                for (ItemStack actual : recipe.mOutputs) {
                    if (actual != null && actual.isItemEqual(expected)
                        && ItemStack.areItemStackTagsEqual(actual, expected)) {
                        matched = true;
                        break;
                    }
                }
            } else if (output instanceof IAEFluidStack fluid && recipe.mFluidOutputs != null) {
                for (FluidStack actual : recipe.mFluidOutputs) {
                    if (actual != null && actual.isFluidEqual(fluid.getFluidStack())) {
                        matched = true;
                        break;
                    }
                }
            }
            if (!matched) return false;
        }
        return true;
    }
}
