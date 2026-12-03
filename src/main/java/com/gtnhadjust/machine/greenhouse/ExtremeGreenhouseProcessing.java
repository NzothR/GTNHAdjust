package com.gtnhadjust.machine.greenhouse;

import static com.gtnhadjust.machine.greenhouse.ExtremeGreenhouse.WATER_PER_SEED;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.cropsnh.farming.registries.HydrationRegistry;
import com.gtnewhorizon.cropsnh.utility.IFDropTable;
import com.gtnhadjust.machine.ThreadOverclockCalculator;
import com.gtnhadjust.machine.mineralintegrator.MineralThreadScheduler;
import com.science.gtnl.api.IGreenHouse;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;

import gregtech.api.enums.GTValues;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.util.ItemEjectionHelper;

/** Plans one crop per thread and commits hydration through GTNR's recipe input transaction. */
final class ExtremeGreenhouseProcessing extends RecipeThreadProcessingLogic {

    private static final int MAX_BATCH_TICKS = 128;

    private final ExtremeGreenhouse greenhouse;
    private final MineralThreadScheduler scheduler = new MineralThreadScheduler();
    private int station;
    private int simultaneous;
    private int[] fluidDebits;
    private IFDropTable plannedRemainder;
    private IFDropTable plannedGuiDrops;
    private MineralThreadScheduler.Choice plannedChoice;

    ExtremeGreenhouseProcessing(ExtremeGreenhouse greenhouse) {
        this.greenhouse = greenhouse;
    }

    /** Builds a thread without changing seed storage, hydration or fractional drops until accepted. */
    CheckRecipeResult plan(long power) {
        plannedRemainder = null;
        plannedChoice = null;
        station = -1;
        simultaneous = 1;
        fluidDebits = null;
        var running = greenhouse.getRecipeThreadTasks();
        int mode = greenhouse.getMachineMode();
        if (mode != IGreenHouse.MODE_FARM) {
            if (!running.isEmpty()) return CheckRecipeResultRegistry.NO_RECIPE;
            CheckRecipeResult result = mode == IGreenHouse.MODE_OUTPUT ? greenhouse.checkProcessingOutputMode()
                : greenhouse.checkProcessingInputMode();
            duration = 5;
            return result;
        }

        int recipeEut = (int) greenhouse.getIndustrialFarmEUt();
        if (greenhouse.getIndustrialFarmTier() < ExtremeGreenhouse.MIN_GLASS_TIER) {
            return CheckRecipeResultRegistry.insufficientVoltage(GTValues.V[ExtremeGreenhouse.MIN_GLASS_TIER]);
        }
        long cost = Math.max(1L, (long) Math.ceil(recipeEut * greenhouse.getEUtMultiplier()));
        if (power < cost) return CheckRecipeResultRegistry.insufficientPower(cost);

        var occupied = new HashSet<Integer>();
        for (var task : running) {
            if (task.getStation() < 0) return CheckRecipeResultRegistry.NO_RECIPE;
            occupied.add(task.getStation());
        }
        var crops = greenhouse.getStoredCrops();
        var choices = new ArrayList<MineralThreadScheduler.Choice>();
        var counts = new int[crops.size()];
        CheckRecipeResult failure = CheckRecipeResultRegistry.NO_RECIPE;
        int parallelLimit = greenhouse.getTrueParallel();
        long possibleParallels = 0;
        for (int i = 0; i < crops.size(); i++) {
            if (occupied.contains(i)) continue;
            var crop = crops.get(i);
            var seed = greenhouse.createRuntimeSeedData(crop.getSeedStack());
            if (seed == null) continue;
            CheckRecipeResult canGrow = greenhouse.validateCanGrow(seed, crop);
            if (!canGrow.wasSuccessful()) {
                failure = canGrow;
                continue;
            }
            counts[i] = Math.min(parallelLimit, greenhouse.getEffectiveStoredCropCount(crop, seed));
            if (counts[i] <= 0) {
                failure = IGreenHouse.BLOCK_UNDER_MISMATCH_FARM;
                continue;
            }
            possibleParallels += counts[i];
            choices.add(new MineralThreadScheduler.Choice(i, null, cost));
        }
        if (choices.isEmpty()) return failure;

        FluidStack[] fluids = greenhouse.getStoredFluids()
            .toArray(new FluidStack[0]);
        long waterSeeds = availableWater(fluids) / WATER_PER_SEED;
        if (waterSeeds <= 0) return IGreenHouse.NOT_ENOUGH_WATER;
        int threadLimit = greenhouse.getMaxSeedTypes();
        int runningInRange = 0;
        for (var task : running) {
            if (task.getThread() < threadLimit) runningInRange++;
        }
        long parallelBudget = Math.min(waterSeeds, power / cost);
        long schedulerPower = Math.min(power, parallelBudget * cost);
        while (!choices.isEmpty()) {
            int slots = Math.min(threadLimit, runningInRange + choices.size());
            var launch = scheduler.next(choices, running, slots, parallelLimit, 0, schedulerPower);
            if (launch == null) return failure;
            var choice = launch.choice();
            var seed = greenhouse.createRuntimeSeedData(
                crops.get(choice.station())
                    .getSeedStack());
            IFDropTable drops = greenhouse.getDropsPerCycle(seed);
            if (drops == null || drops.isEmpty()) {
                choices.remove(choice);
                possibleParallels -= counts[choice.station()];
                failure = IGreenHouse.CANNOT_GROW;
                continue;
            }
            int cropLimit = maxRepresentableCycles(drops);
            if (cropLimit <= 0) {
                choices.remove(choice);
                possibleParallels -= counts[choice.station()];
                failure = CheckRecipeResultRegistry.ITEM_OUTPUT_FULL;
                continue;
            }
            int parallels = Math.min(cropLimit, Math.min(launch.parallel(), counts[choice.station()]));
            int otherStarts = (int) Math.min(slots - runningInRange - 1L, parallelBudget - 1);
            long reservedParallels = Math
                .max(otherStarts, Math.min(possibleParallels - counts[choice.station()], parallelBudget - parallels));
            long overclockPower = power - reservedParallels * cost;
            long cycleBudget = Math.min(cropLimit, waterSeeds - reservedParallels);
            CheckRecipeResult result;
            do {
                result = prepareCrop(choice, drops, fluids, parallels, recipeEut, overclockPower, cycleBudget);
                if (result.wasSuccessful()) return result;
                if (result != CheckRecipeResultRegistry.ITEM_OUTPUT_FULL || parallels == 1) break;
                // A smaller simultaneous run may still fit after trimming its extra batch cycles.
                parallels = Math.max(1, parallels / 2);
                cycleBudget = parallels;
            } while (true);
            failure = result;
            choices.remove(choice);
            possibleParallels -= counts[choice.station()];
        }
        return failure;
    }

    /** Calculates overclocks after reserving simultaneous work on the other threads, then adds batch cycles. */
    private CheckRecipeResult prepareCrop(MineralThreadScheduler.Choice choice, IFDropTable drops, FluidStack[] fluids,
        int parallels, int recipeEut, long power, long cycleBudget) {
        var calculator = new ThreadOverclockCalculator(power).setRecipeEUt(recipeEut)
            .setEUt(GTValues.V[greenhouse.getIndustrialFarmTier()])
            .setAmperage(1)
            .setAmperageOC(false)
            .setDuration(greenhouse.getCycleDuration())
            .setDurationModifier(1 / greenhouse.getSpeedMultiplier())
            .setEUtDiscount(greenhouse.getEUtMultiplier())
            .setDurationDecreasePerOC(greenhouse.getOverclockTimeReduction())
            .setEUtIncreasePerOC(greenhouse.getOverclockPowerIncrease())
            .setParallel(parallels)
            .calculate();
        int cycleTicks = Math.max(1, calculator.getDuration());
        int repeats = Math.min(greenhouse.batchLimit(), Math.max(1, MAX_BATCH_TICKS / cycleTicks));
        int cycles = (int) Math.min(cycleBudget, (long) parallels * repeats);
        if (cycles < parallels) return IGreenHouse.NOT_ENOUGH_WATER;

        IFDropTable next;
        IFDropTable current;
        ItemStack[] outputs;
        while (true) {
            current = new IFDropTable();
            drops.addTo(current, cycles * greenhouse.getGreenHouseOutputMultiplier());
            next = new IFDropTable();
            greenhouse.getIndustrialFarmDropTracker()
                .addTo(next);
            current.addTo(next);
            outputs = next.getDrops(false);
            if (canFit(outputs)) break;
            if (cycles == parallels) return CheckRecipeResultRegistry.ITEM_OUTPUT_FULL;
            cycles = Math.max(parallels, cycles / 2);
        }

        fluidDebits = hydrationDebits(fluids, (long) cycles * WATER_PER_SEED);
        if (fluidDebits == null) return IGreenHouse.NOT_ENOUGH_WATER;
        station = choice.station();
        simultaneous = parallels;
        calculatedEut = Math.max(1, calculator.getConsumption());
        duration = (int) (((long) cycleTicks * cycles + parallels - 1) / parallels);
        outputItems = outputs;
        plannedChoice = choice;
        plannedRemainder = next;
        plannedGuiDrops = current;
        setInputItems();
        setInputFluids(fluids);
        return process();
    }

    /** Limits one batch to the count Eden's integer output stacks can hold without clipping. */
    private int maxRepresentableCycles(IFDropTable drops) {
        double largest = 0;
        for (var entry : drops.entrySet()) largest = Math.max(largest, entry.getValue());
        return (int) (Integer.MAX_VALUE / (largest * greenhouse.getGreenHouseOutputMultiplier()));
    }

    /** Checks the protected item buses with the already accepted threads' output reservations. */
    private boolean canFit(ItemStack[] outputs) {
        if (outputs.length == 0 || !greenhouse.protectsExcessItem()) return true;
        var reserved = new ArrayList<ItemStack>();
        for (var task : greenhouse.getRecipeThreadTasks()) task.getOutputs()
            .appendDisplayItems(reserved);
        reserved.addAll(Arrays.asList(outputs));
        return new ItemEjectionHelper(new ArrayList<>(greenhouse.getOutputBus()), true).ejectItems(reserved, 1) > 0;
    }

    /** Counts usable hydration in the same units as the Eden cycle. */
    private static long availableWater(FluidStack[] fluids) {
        long water = 0;
        for (FluidStack fluid : fluids) {
            if (fluid == null || fluid.amount <= 0) continue;
            var potency = HydrationRegistry.instance.getPotency(fluid.getFluid());
            if (potency == null || potency.getPotency() <= 0) continue;
            water += (long) (fluid.amount / potency.getUnitsConsumedPerApplication()) * potency.getPotency();
        }
        return water;
    }

    /** Allocates hydration in storage order, including fluids with non-unit potency. */
    private static int[] hydrationDebits(FluidStack[] fluids, long water) {
        int[] debits = new int[fluids.length];
        for (int i = 0; i < fluids.length && water > 0; i++) {
            FluidStack fluid = fluids[i];
            if (fluid == null || fluid.amount <= 0) continue;
            var potency = HydrationRegistry.instance.getPotency(fluid.getFluid());
            if (potency == null || potency.getPotency() <= 0) continue;
            int units = potency.getUnitsConsumedPerApplication();
            long applications = Math
                .min(fluid.amount / units, (water + potency.getPotency() - 1) / potency.getPotency());
            debits[i] = (int) applications * units;
            water -= applications * potency.getPotency();
        }
        return water > 0 ? null : debits;
    }

    @Override
    protected CheckRecipeResult processRecipe() {
        for (int i = 0; i < fluidDebits.length; i++) {
            if (fluidDebits[i] != 0) inputFluids[i].amount -= fluidDebits[i];
        }
        return CheckRecipeResultRegistry.SUCCESSFUL;
    }

    /** Publishes the crop remainder and status only after GTNR has accepted the recipe and its inputs. */
    void finishLaunch(boolean success) {
        if (success && plannedChoice != null) {
            scheduler.started(plannedChoice);
            greenhouse.setIndustrialFarmDropTracker(plannedRemainder);
            greenhouse.setIndustrialFarmGuiDropTracker(plannedGuiDrops);
            greenhouse.markDirty();
        }
        plannedChoice = null;
        plannedRemainder = null;
        plannedGuiDrops = null;
    }

    @Override
    protected int getThreadStation() {
        return station;
    }

    @Override
    public int getCurrentParallels() {
        return simultaneous;
    }
}
