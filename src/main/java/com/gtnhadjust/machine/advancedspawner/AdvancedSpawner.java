package com.gtnhadjust.machine.advancedspawner;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.enums.HatchElement.OutputHatch;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.EntityList;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnhadjust.machine.mineralintegrator.MineralThreadScheduler;
import com.science.gtnl.common.material.GTNLRecipeMaps;
import com.xyp.gtneverreset.common.machine.hatch.ParameterModuleHatch;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;
import com.xyp.gtneverreset.common.machine.tooltip.StructureTooltipHooks;
import com.xyp.gtneverreset.utils.enums.MachineModuleType;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.Textures;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.OverclockCalculator;
import gregtech.api.util.ParallelHelper;
import gregtech.common.tileentities.machines.IDualInputHatch;
import gtPlusPlus.xmod.gregtech.common.tileentities.machines.multi.production.turbines.MTELargerTurbineBaseLegacy;

@IMetaTileEntity.SkipGenerateDescription
public final class AdvancedSpawner extends CrossRecipeMultiblockBase<AdvancedSpawner>
    implements ISurvivalConstructable {

    private static final String NAME = "gtnhadjust.machine.advanced_spawner";
    private static final String MAIN = "main";
    private static final int RECIPE_EUT = 30;
    private static final int HATCH_TEXTURE = GTUtility.getCasingTextureIndex(GregTechAPI.sBlockCasings3, 11);
    private static ItemStack controller;
    private static Item poweredSpawner;
    private static Item brokenSpawner;
    private static Item soulVial;
    private static Item cottonSwab;

    private final MineralThreadScheduler scheduler = new MineralThreadScheduler();

    private AdvancedSpawner() {
        super(31003, NAME, "Advanced Magic Spawner");
    }

    private AdvancedSpawner(String name) {
        super(name);
    }

    public static void register() {
        controller = new AdvancedSpawner().getStackForm(1);
    }

    /** Resolves the five input forms and registers the controller assembly. */
    public static void registerRecipe() {
        poweredSpawner = Item.getItemFromBlock(GameRegistry.findBlock("EnderIO", "blockPoweredSpawner"));
        brokenSpawner = GameRegistry.findItem("EnderIO", "itemBrokenSpawner");
        soulVial = GameRegistry.findItem("EnderIO", "itemSoulVessel");
        cottonSwab = GameRegistry.findItem("libertas", "cottonSwab");
        GTValues.RA.stdBuilder()
            .itemInputs(
                new ItemStack(GameRegistry.findBlock("libertas", "magicSpawner")),
                ItemList.Robot_Arm_HV.get(1),
                ItemList.Electric_Motor_HV.get(1),
                GTUtility.getIntegratedCircuit(1))
            .itemOutputs(controller.copy())
            .eut(512)
            .duration(128)
            .addTo(RecipeMaps.assemblerRecipes);
    }

    private static final class StructureHolder {

        private static final IStructureDefinition<AdvancedSpawner> DEFINITION = StructureDefinition
            .<AdvancedSpawner>builder()
            .addShape(
                MAIN,
                transpose(new String[][] { { "AAA", "AAA", "AAA" }, { "A~A", "A-A", "AAA" }, { "AAA", "AAA", "AAA" } }))
            .addElement(
                'A',
                ofChain(
                    StructureTooltipHooks.describeAsHatch(
                        ofHatchAdder(AdvancedSpawner::addParameterModuleToMachineList, HATCH_TEXTURE, 1),
                        ParameterModuleHatch.NAME_KEY),
                    buildHatchAdder(AdvancedSpawner.class)
                        .atLeast(Maintenance, Energy.or(ExoticEnergy), InputBus, OutputBus, OutputHatch)
                        .casingIndex(HATCH_TEXTURE)
                        .hint(1)
                        .buildAndChain(GameRegistry.findBlock("miscutils", "blockBlackGate"), 0)))
            .build();
    }

    @Override
    public IStructureDefinition<AdvancedSpawner> getStructureDefinition() {
        return StructureHolder.DEFINITION;
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, 1, 1, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment env) {
        return mMachine ? -1 : survivalBuildPiece(MAIN, stack, 1, 1, 0, budget, env, false, true);
    }

    @Override
    protected void checkMachineStructure(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        checkPiece(MAIN, 1, 1, 0, errors);
    }

    @Override
    protected void checkMachineHatches(List<StructureError> errors) {
        checkHatchRange(errors, Maintenance, 1, 1);
    }

    @Override
    public List<RecipeMap<?>> getAvailableRecipeMaps() {
        return Collections.singletonList(GTNLRecipeMaps.ExtremeExtremeEntityCrusherRecipes);
    }

    @Override
    protected List<IDualInputHatch> getRecipePatternInputs() {
        return Collections.emptyList();
    }

    @Override
    protected boolean usesRecipeInputTransactions() {
        return false;
    }

    @Override
    protected RecipeThreadProcessingLogic createRecipeThreadProcessingLogic() {
        return new SpawnerProcessingLogic();
    }

    /** Resolves a mob ID using the same tags as the item providers. */
    private static String mobId(ItemStack stack) {
        Item item = stack.getItem();
        if (item == Items.spawn_egg) return EntityList.getStringFromID(stack.getItemDamage());
        if (!stack.hasTagCompound()) return null;
        var tag = stack.getTagCompound();
        if (item == poweredSpawner || item == brokenSpawner) return tag.getString("mobType");
        if (item == soulVial) return tag.getString("id");
        if (item == cottonSwab) return tag.getString("libertasRecordedEntity");
        return null;
    }

    /** Allocates a first parallel to each available thread before adding more work per thread. */
    @Override
    protected CheckRecipeResult doCheckRecipe() {
        if (getMaxInputVoltage() < GTValues.V[1]) return CheckRecipeResultRegistry.insufficientPower(RECIPE_EUT);
        Set<String> mobs = new LinkedHashSet<>();
        for (ItemStack input : getStoredInputs()) {
            String mob = mobId(input);
            if (mob != null && !mob.isEmpty()) mobs.add(mob);
        }
        if (mobs.isEmpty()) return CheckRecipeResultRegistry.NO_RECIPE;

        var choices = new ArrayList<MineralThreadScheduler.Choice>();
        long cost = Math.max(1, (long) Math.ceil(RECIPE_EUT * getEUtMultiplier()));
        for (GTRecipe source : getRecipeMap().getAllRecipes()) {
            if (!source.mEnabled || source.mFakeRecipe) continue;
            String mob = recipeMob(source);
            if (mobs.remove(mob)) {
                choices.add(new MineralThreadScheduler.Choice(station(mob), source, cost));
            }
        }
        if (choices.isEmpty()) return CheckRecipeResultRegistry.NO_RECIPE;

        var logic = (SpawnerProcessingLogic) processingLogic;
        var tasks = getRecipeThreadTasks();
        int chanceBonus = (voltageBonus() + turbineBonus()) * 100;
        CheckRecipeResult result = CheckRecipeResultRegistry.NO_RECIPE;
        while (!choices.isEmpty()) {
            var launch = scheduler
                .next(choices, tasks, getTotalRecipeThreads(), getTrueParallel(), 0, remainingPower());
            if (launch == null)
                return remainingPower() < cost ? CheckRecipeResultRegistry.insufficientPower(cost) : result;

            var choice = launch.choice();
            result = logic.run(runtimeRecipe(choice.recipe(), chanceBonus), launch);
            if (result.wasSuccessful()) {
                scheduler.started(choice);
                return result;
            }
            choices.remove(choice);
        }
        return result;
    }

    private static int station(String mob) {
        // A stable value keeps saved tasks associated with the same mob after reload.
        return mob.hashCode() & Integer.MAX_VALUE;
    }

    private static String recipeMob(GTRecipe recipe) {
        if (recipe.mInputs.length == 0) return null;
        ItemStack marker = recipe.mInputs[0];
        return marker != null && marker.getItem() == poweredSpawner ? mobId(marker) : null;
    }

    /** Resolves saved task stations even when their original carriers have been removed. */
    String mobForStation(int taskStation) {
        for (GTRecipe recipe : getRecipeMap().getAllRecipes()) {
            String mob = recipeMob(recipe);
            if (mob != null && !mob.isEmpty() && station(mob) == taskStation) return mob;
        }
        return "";
    }

    @Override
    protected AdvancedSpawnerGui getGui() {
        return new AdvancedSpawnerGui(this);
    }

    @Override
    public boolean showRecipeTextInGUI() {
        return false;
    }

    /** Filters outputs before capacity checks and keeps each remaining stack paired with its original chance. */
    private static GTRecipe runtimeRecipe(GTRecipe source, int bonus) {
        GTRecipe recipe = source.copy();
        recipe.mInputs = GTValues.emptyItemStackArray;
        recipe.mEUt = RECIPE_EUT;
        var outputs = new ArrayList<ItemStack>(recipe.mOutputs.length);
        int[] chances = new int[recipe.mOutputs.length];
        for (int i = 0; i < recipe.mOutputs.length; i++) {
            ItemStack output = recipe.mOutputs[i];
            if (output == null || excludesDrop(output)) continue;
            chances[outputs.size()] = Math.min(10_000, source.getOutputChance(i) + bonus);
            outputs.add(output);
        }
        recipe.mOutputs = outputs.toArray(new ItemStack[0]);
        recipe.setOutputChances(Arrays.copyOf(chances, outputs.size()));
        return recipe;
    }

    /** Detects both vanilla/Forge durability and GT tool stats, plus applied or stored enchantments. */
    private static boolean excludesDrop(ItemStack stack) {
        if (stack.getMaxDamage() > 0 || stack.getItem()
            .getMaxDamage() > 0 || stack.getItem() == Items.enchanted_book) return true;
        if (!stack.hasTagCompound()) return false;
        var tag = stack.getTagCompound();
        return tag.hasKey("GT.ToolStats", 10) || tag.getTagList("ench", 10)
            .tagCount() > 0
            || tag.getTagList("StoredEnchantments", 10)
                .tagCount() > 0;
    }

    private int voltageBonus() {
        return Math.max(0, GTUtility.getTier(getMaxInputVoltage()) - 1);
    }

    private int turbineBonus() {
        ItemStack turbine = getControllerSlot();
        if (!MTELargerTurbineBaseLegacy.isValidTurbine(turbine) || !turbine.hasTagCompound()) return 0;
        // GT stores the rotor's primary material in the generated tool's stats.
        String material = turbine.getTagCompound()
            .getCompoundTag("GT.ToolStats")
            .getString("PrimaryMaterial");
        return Math.max(0, Materials.getRealMaterial(material).mToolQuality);
    }

    @Override
    protected int getBaseParallelRecipes() {
        return 1 << voltageBonus();
    }

    @Override
    public int getParameterModuleLimit(MachineModuleType type) {
        return type == MachineModuleType.Overclock ? 0 : super.getParameterModuleLimit(type);
    }

    @Override
    public boolean supportsInputSeparation() {
        return false;
    }

    @Override
    public boolean supportsSingleRecipeLocking() {
        return false;
    }

    @Override
    public boolean supportsMachineModeSwitch() {
        return false;
    }

    @Override
    public String getLocalNameKey() {
        return NAME;
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    public String getTooltipPath() {
        return "gtnhadjust-advanced-spawner";
    }

    @Override
    public String getTooltipMachineType() {
        return getLocalName();
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new AdvancedSpawner(mName);
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection front, int color,
        boolean active, boolean redstone) {
        ITexture casing = TextureFactory.of(Textures.BlockIcons.CONTAINMENT_FRAME);
        if (side != front) return new ITexture[] { casing };
        return new ITexture[] { casing, TextureFactory.builder()
            .addIcon(
                active ? Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE
                    : Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT)
            .extFacing()
            .build() };
    }

    private static final class SpawnerProcessingLogic extends RecipeThreadProcessingLogic {

        private GTRecipe selected;
        private int station;
        private long powerBudget;
        private int simultaneousParallels;

        private CheckRecipeResult run(GTRecipe recipe, MineralThreadScheduler.Launch launch) {
            station = launch.choice()
                .station();
            powerBudget = launch.powerBudget();
            setMaxParallelSupplier(launch::parallel);
            selected = recipe;
            try {
                setInputItems();
                setInputFluids();
                return process();
            } finally {
                selected = null;
            }
        }

        @Override
        protected int getThreadStation() {
            return station;
        }

        @Override
        @Nonnull
        protected Stream<GTRecipe> findRecipeMatches(@Nullable RecipeMap<?> map) {
            return Stream.of(selected);
        }

        /** Keeps the saved task and GUI count at the actual simultaneous parallel, before batch repeats. */
        @Override
        public int getCurrentParallels() {
            return simultaneousParallels;
        }

        @Override
        @Nonnull
        protected CheckRecipeResult applyRecipe(@Nonnull GTRecipe recipe, @Nonnull ParallelHelper helper,
            @Nonnull OverclockCalculator calculator, @Nonnull CheckRecipeResult result) {
            simultaneousParallels = calculator.getCurrentParallel();
            return super.applyRecipe(recipe, helper, calculator, result);
        }

        @Override
        @Nonnull
        protected OverclockCalculator createOverclockCalculator(@Nonnull GTRecipe recipe) {
            long budget = powerBudget;
            return new OverclockCalculator() {

                @Override
                public double calculateMultiplierUnderOneTick() {
                    // The scheduler has already assigned the simultaneous parallel limit.
                    return 1;
                }

                @Override
                protected void calculateOverclock() {
                    // The helper has resolved the actual parallel against output capacity before calling this.
                    double basePower = recipeEUt * parallel * eutModifier;
                    int limit = 0;
                    while (limit < GTValues.V.length - 1
                        && Math.ceil(basePower * GTUtility.powInt(eutIncreasePerOC, limit + 1)) <= budget) {
                        limit++;
                    }
                    setMaxOverclocks(limit);
                    super.calculateOverclock();
                }
            }.setRecipeEUt(recipe.mEUt)
                .setEUt(availableVoltage)
                .setAmperage(availableAmperage)
                .setDuration(recipe.mDuration)
                .setDurationModifier(speedBoost)
                .setEUtDiscount(euModifier)
                .setAmperageOC(false)
                .setDurationDecreasePerOC(overClockTimeReduction)
                .setEUtIncreasePerOC(overClockPowerIncrease);
        }
    }
}
