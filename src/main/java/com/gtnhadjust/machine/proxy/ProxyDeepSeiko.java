package com.gtnhadjust.machine.proxy;

import net.minecraft.nbt.NBTTagCompound;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;
import com.newmaa.othtech.machine.OTEDeepSeiko;
import com.newmaa.othtech.machine.machineclass.DeepSeikoMath;

import cpw.mods.fml.common.Loader;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.recipe.check.SimpleCheckRecipeResult;
import gregtech.api.util.GTRecipe;

/** Binds the matrix to the real condensate controller and reuses its processing formulas. */
final class ProxyDeepSeiko {

    static final String MAP_NAME = "otht.recipe.DeepSeikoBEC";
    static final float UNAVAILABLE = 0;
    static final float NO_CARD = -1;

    private ProxyDeepSeiko() {}

    static boolean isMap(RecipeMap<?> map) {
        return MAP_NAME.equals(map.unlocalizedName);
    }

    static boolean isController(IMetaTileEntity machine) {
        return Loader.isModLoaded("123Technology") && Oth.isController(machine);
    }

    static CheckRecipeResult check(IMetaTileEntity machine, GTRecipe recipe) {
        if (!isController(machine)) return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_wrong_controller");
        return Oth.check(machine, recipe);
    }

    /** Sample the live source once per tick; an unavailable source pauses progress. */
    static float readRate(MachineLocatorRecord record) {
        IMetaTileEntity machine = ProxyLocatorPool.findFormedSource(record);
        return isController(machine) ? Oth.readRate(machine) : UNAVAILABLE;
    }

    /** Snapshot power and duration inputs; only the point rate varies during the thread. */
    static Parameters parameters(MachineLocatorRecord record, IMetaTileEntity machine) {
        return Oth.parameters(record, machine);
    }

    // Keep optional 123Technology class references behind the mod check.
    private static final class Oth {

        private static boolean isController(IMetaTileEntity machine) {
            return machine instanceof OTEDeepSeiko;
        }

        private static CheckRecipeResult check(IMetaTileEntity machine, GTRecipe recipe) {
            OTEDeepSeiko source = (OTEDeepSeiko) machine;
            if (!source.isBecUnlocked()) return SimpleCheckRecipeResult.ofFailure("ds_need_adapter");
            if (!isMap(source.getRecipeMap())) return SimpleCheckRecipeResult.ofFailure("gtnhadjust_proxy_ds_mode");
            if (recipe.mSpecialValue > source.getNaniteTier())
                return SimpleCheckRecipeResult.ofFailure("ds_nanite_low");
            if (source.getComputeCardCoefficientSafe() <= 0) return SimpleCheckRecipeResult.ofFailure("ds_need_card");
            return CheckRecipeResultRegistry.SUCCESSFUL;
        }

        private static float readRate(IMetaTileEntity machine) {
            OTEDeepSeiko source = (OTEDeepSeiko) machine;
            if (source.getComputeCardCoefficientSafe() <= 0) return NO_CARD;
            return isMap(source.getRecipeMap()) ? source.getBecCurrentRate() : UNAVAILABLE;
        }

        private static Parameters parameters(MachineLocatorRecord record, IMetaTileEntity machine) {
            OTEDeepSeiko source = (OTEDeepSeiko) machine;
            return new Parameters(
                new Monitor(record, Math.max(1, source.getBecPointsPerTick())),
                source.getEuFactor(),
                source.isSpeedUnlocked(),
                source.getTimeLevel(),
                source.getStabLevel(),
                source.getComputeCardMultiplier(),
                source.getThroughputFactor());
        }

        private static int duration(long points, int parallels, Parameters parameters) {
            int ticks = DeepSeikoMath.becDurationTicks(
                points,
                parallels,
                parameters.ultimate,
                parameters.timeLevel,
                parameters.stabilityLevel,
                parameters.computeMultiplier);
            return Math.max(20, Math.round(ticks / parameters.throughput));
        }
    }

    @Desugar
    record Parameters(Monitor monitor, float euFactor, boolean ultimate, int timeLevel, int stabilityLevel,
        float computeMultiplier, float throughput) {

        /** The recipe's duration stores points; the native formula applies its parallel time cap. */
        int duration(GTRecipe recipe, int parallels) {
            int duration = Oth.duration(recipe.mDuration, parallels, this);
            if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
                "[proxy-condensate] points={} parallels={} eutFactor={} timeRing={} stabilityRing={} compute={} "
                    + "throughput={} ticks={}",
                recipe.mDuration,
                parallels,
                euFactor,
                timeLevel,
                stabilityLevel,
                computeMultiplier,
                throughput,
                duration);
            return duration;
        }
    }

    /** Position keys share the live read across threads; the snapshot also checks controller identity. */
    @Desugar
    record Position(int dimension, int x, int y, int z) {}

    @Desugar
    record Reading(MachineLocatorRecord source, float rate) {}

    static final class Monitor {

        final MachineLocatorRecord source;
        final Position position;
        private final float baseRate;
        private double progressRemainder;
        private float rate;

        Monitor(MachineLocatorRecord source, float baseRate) {
            this.source = source;
            this.position = new Position(source.dimension, source.x, source.y, source.z);
            this.baseRate = baseRate;
        }

        boolean update(float rate) {
            this.rate = rate;
            return rate != NO_CARD;
        }

        boolean canAdvance() {
            return rate > UNAVAILABLE;
        }

        /** Apply the original controller's live-to-start rate ratio, retaining fractional ticks. */
        int advance() {
            float ratio = Math.max(0.02F, Math.min(20F, rate / baseRate));
            progressRemainder += ratio;
            int ticks = (int) progressRemainder;
            progressRemainder -= ticks;
            return ticks;
        }

        NBTTagCompound save() {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setTag("source", source.save());
            tag.setFloat("baseRate", baseRate);
            tag.setDouble("remainder", progressRemainder);
            return tag;
        }

        static Monitor load(NBTTagCompound tag) {
            MachineLocatorRecord source = MachineLocatorRecord.load(tag.getCompoundTag("source"));
            if (source == null) throw new IllegalArgumentException("Missing condensate source in saved proxy thread");
            Monitor monitor = new Monitor(source, tag.getFloat("baseRate"));
            monitor.progressRemainder = tag.getDouble("remainder");
            return monitor;
        }
    }
}
