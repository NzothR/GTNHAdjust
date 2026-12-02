package com.gtnhadjust.machine;

import gregtech.api.enums.GTValues;
import gregtech.api.util.GTUtility;
import gregtech.api.util.OverclockCalculator;

/** Applies overclocks after the scheduler and output checks have determined the parallel count. */
public final class ThreadOverclockCalculator extends OverclockCalculator {

    private final long powerBudget;

    public ThreadOverclockCalculator(long powerBudget) {
        this.powerBudget = powerBudget;
    }

    @Override
    public double calculateMultiplierUnderOneTick() {
        return 1;
    }

    @Override
    protected void calculateOverclock() {
        double basePower = recipeEUt * parallel * eutModifier;
        int limit = 0;
        while (limit < GTValues.V.length - 1
            && Math.ceil(basePower * GTUtility.powInt(eutIncreasePerOC, limit + 1)) <= powerBudget) {
            limit++;
        }
        setMaxOverclocks(limit);
        super.calculateOverclock();
    }
}
