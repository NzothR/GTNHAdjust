package com.gtnhadjust.machine.mineralintegrator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.github.bsideup.jabel.Desugar;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;

import gregtech.api.util.GTRecipe;

/** Plans new starts while GTNR owns running tasks and their saved outputs. */
public final class MineralThreadScheduler {

    private int nextStation = -1;

    /**
     * Reserves power for one parallel on as many free threads as possible, then balances extra parallels.
     * A zero base duration means the saved counts already represent simultaneous parallels.
     */
    public Launch next(List<Choice> choices, List<RecipeThreadTask> tasks, int threadLimit, int parallelLimit,
        int baseDuration, long power) {
        if (choices.isEmpty() || power <= 0) return null;
        long cheapest = choices.stream()
            .mapToLong(Choice::cost)
            .min()
            .orElseThrow(IllegalStateException::new);
        int freeThreads = threadLimit;
        Map<Integer, Long> running = new HashMap<>();
        for (RecipeThreadTask task : tasks) {
            if (task.getThread() >= threadLimit) continue;
            freeThreads--;
            if (!task.isFinished()) {
                // Batch mode adds sequential work to both count and duration.
                long parallel = baseDuration == 0 ? task.getParallels()
                    : Math.max(1, Math.round((double) task.getParallels() * baseDuration / task.getDuration()));
                running.merge(task.getStation(), parallel, Long::sum);
            }
        }
        int starts = (int) Math.min(freeThreads, power / cheapest);
        if (starts <= 0) return null;
        // The first launch may spend the remainder after reserving a start for each other thread.
        long launchPower = power - (starts - 1L) * cheapest;

        List<Allocation> allocations = new ArrayList<>(choices.size());
        for (Choice choice : choices) {
            allocations.add(new Allocation(choice, running.getOrDefault(choice.station(), 0L)));
        }
        allocations.sort(Comparator.comparingInt(allocation -> allocation.choice.station()));
        Allocation first = null;
        int cursor = nextStation;
        for (int i = 0; i < starts; i++) {
            long spendable = power - (starts - i - 1L) * cheapest;
            Allocation best = null;
            for (Allocation allocation : allocations) {
                if (allocation.choice.cost() > spendable) continue;
                if (best == null || allocation.total < best.total
                    || (allocation.total == best.total && prefers(allocation, best, cursor))) best = allocation;
            }
            if (first == null) {
                first = best;
                if (parallelLimit == 1) return new Launch(first.choice, 1, launchPower);
            }
            cursor = best.choice.station();
            best.threads++;
            best.total++;
            power -= best.choice.cost();
        }

        if (parallelLimit > 1 && power >= cheapest) balance(allocations, parallelLimit, power);
        return new Launch(first.choice, 1 + (int) ((first.extra + first.threads - 1L) / first.threads), launchPower);
    }

    public void started(Choice choice) {
        nextStation = choice.station();
    }

    /** Raise all eligible recipe totals together and settle an incomplete round by smallest total. */
    private static void balance(List<Allocation> allocations, int parallelLimit, long power) {
        List<Allocation> eligible = new ArrayList<>();
        for (Allocation allocation : allocations) {
            allocation.capacity = (parallelLimit - 1L) * allocation.threads;
            if (allocation.capacity > 0 && allocation.choice.cost() <= power) eligible.add(allocation);
        }
        while (!eligible.isEmpty()) {
            long high = 0;
            for (Allocation allocation : eligible) {
                high = Math.max(high, allocation.total + allocation.capacity - allocation.extra);
            }
            long low = 0;
            while (low < high) {
                long level = low + (high - low + 1) / 2;
                if (affordable(eligible, level, power)) low = level;
                else high = level - 1;
            }
            for (Allocation allocation : eligible) {
                long extra = allocation.extraAt(low);
                allocation.extra += extra;
                allocation.total += extra;
                power -= extra * allocation.choice.cost();
            }

            eligible.sort(Comparator.comparingLong(allocation -> allocation.total));
            for (Allocation allocation : eligible) {
                if (allocation.extra == allocation.capacity || allocation.choice.cost() > power) continue;
                allocation.extra++;
                allocation.total++;
                power -= allocation.choice.cost();
            }
            long remaining = power;
            eligible.removeIf(
                allocation -> allocation.extra == allocation.capacity || allocation.choice.cost() > remaining);
        }
    }

    private static boolean affordable(List<Allocation> allocations, long level, long power) {
        for (Allocation allocation : allocations) {
            long cost = allocation.choice.cost();
            long extra = allocation.extraAt(level);
            if (extra > power / cost) return false;
            power -= extra * cost;
        }
        return true;
    }

    private static boolean prefers(Allocation candidate, Allocation current, int cursor) {
        int a = candidate.choice.station();
        int b = current.choice.station();
        if ((a > cursor) != (b > cursor)) return a > cursor;
        return a < b;
    }

    @Desugar
    public record Choice(int station, GTRecipe recipe, long cost) {}

    @Desugar
    public record Launch(Choice choice, int parallel, long powerBudget) {}

    private static final class Allocation {

        private final Choice choice;
        private long total;
        private int threads;
        private long extra;
        private long capacity;

        private Allocation(Choice choice, long running) {
            this.choice = choice;
            total = running;
        }

        private long extraAt(long level) {
            return Math.min(capacity - extra, Math.max(0, level - total));
        }
    }
}
