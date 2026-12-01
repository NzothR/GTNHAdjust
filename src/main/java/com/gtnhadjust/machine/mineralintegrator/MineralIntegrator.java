package com.gtnhadjust.machine.mineralintegrator;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.InputBus;
import static gregtech.api.enums.HatchElement.InputHatch;
import static gregtech.api.enums.HatchElement.OutputBus;
import static gregtech.api.enums.HatchElement.OutputHatch;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Stream;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.xyp.gtneverreset.common.machine.hatch.FragmentDimensionHatch;
import com.xyp.gtneverreset.common.machine.hatch.ParameterModuleHatch;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadProcessingLogic;
import com.xyp.gtneverreset.common.machine.tooltip.StructureTooltipHooks;
import com.xyp.gtneverreset.utils.enums.GTNRItemList;
import com.xyp.gtneverreset.utils.enums.MachineModuleType;
import com.xyp.gtneverreset.utils.structure.MultiblockStructureLoader;

import galacticgreg.api.enums.DimensionDef;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.Textures;
import gregtech.api.interfaces.IHatchElement;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.api.util.OverclockCalculator;
import gregtech.common.tileentities.machines.IDualInputHatch;

/** A local or remote dimension collector with a circuit-selected output form. */
@IMetaTileEntity.SkipGenerateDescription
public final class MineralIntegrator extends CrossRecipeMultiblockBase<MineralIntegrator>
    implements ISurvivalConstructable {

    private static final String NAME = "gtnhadjust.machine.mineral_integrator";
    private static final String PIECE = "main";
    private static final int ID = 31000;
    private static final int CASING = GTUtility.getCasingTextureIndex(GregTechAPI.sBlockCasings2, 0);
    private static final IHatchElement<MTEMultiBlockBase> ENERGY = Energy.or(ExoticEnergy);
    private static ItemStack controller;
    private static final ItemStack CIRCUIT = GTUtility.getIntegratedCircuit(0);

    private final List<FragmentDimensionHatch> dimensionHatches = new ArrayList<>();
    private int nextDimension;

    private MineralIntegrator() {
        super(ID, NAME, "Mineral Integrator");
    }

    private MineralIntegrator(String name) {
        super(name);
    }

    /** Registers the controller during pre-initialization, before GregTech closes MTE registration. */
    public static void register() {
        controller = new MineralIntegrator().getStackForm(1);
        // Initialize the recipe maps before NEI registers GregTech handlers.
        MineralRecipes.initializeMaps();
    }

    public static ItemStack controllerStack() {
        return controller.copy();
    }

    /** Runs after GTNR has installed its recipe sources. */
    public static void scheduleRecipes() {
        GTModHandler.addShapelessCraftingRecipe(
            controllerStack(),
            new Object[] { GTNRItemList.FragmentWorldCollector.get(1), GTNRItemList.LargeOreProcessor.get(1) });
        if (GregTechAPI.sGTCompleteLoad == null) MineralRecipes.load();
        else GregTechAPI.sGTCompleteLoad.add(MineralRecipes::load);
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new MineralIntegrator(mName);
    }

    private static final class StructureHolder {

        private static final IStructureDefinition<MineralIntegrator> DEFINITION = StructureDefinition
            .<MineralIntegrator>builder()
            .addShape(PIECE, transpose(MultiblockStructureLoader.load("large_ore_processor")))
            .addElement(
                'A',
                ofChain(
                    StructureTooltipHooks.describeAsHatch(
                        ofHatchAdder(MineralIntegrator::addDimensionHatch, CASING, 1),
                        FragmentDimensionHatch.NAME_KEY),
                    StructureTooltipHooks.describeAsHatch(
                        ofHatchAdder(MineralIntegrator::addParameterModuleToMachineList, CASING, 1),
                        ParameterModuleHatch.NAME_KEY),
                    buildHatchAdder(MineralIntegrator.class).anyOf(InputBus, InputHatch, OutputBus, OutputHatch, ENERGY)
                        .casingIndex(CASING)
                        .hint(1)
                        .buildAndChain(GregTechAPI.sBlockCasings2, 0)))
            .build();
    }

    @Override
    public IStructureDefinition<MineralIntegrator> getStructureDefinition() {
        return StructureHolder.DEFINITION;
    }

    @Override
    public void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(PIECE, stack, hintsOnly, 1, 2, 0);
    }

    @Override
    public int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment environment) {
        return mMachine ? -1 : survivalBuildPiece(PIECE, stack, 1, 2, 0, budget, environment, false, true);
    }

    @Override
    protected void checkMachineStructure(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        checkPiece(PIECE, 1, 2, 0, errors);
    }

    @Override
    protected void checkMachineHatches(List<StructureError> errors) {
        checkHatchRange(errors, ENERGY, 1, 1);
    }

    private boolean addDimensionHatch(IGregTechTileEntity tile, int texture) {
        if (!(tile.getMetaTileEntity() instanceof FragmentDimensionHatch hatch)) return false;
        hatch.updateTexture(texture);
        if (!dimensionHatches.contains(hatch)) {
            addIfSmartInput(hatch);
            dimensionHatches.add(hatch);
        }
        return true;
    }

    @Override
    public void clearHatches() {
        super.clearHatches();
        dimensionHatches.clear();
    }

    @Override
    public List<RecipeMap<?>> getAvailableRecipeMaps() {
        return MineralRecipes.MAPS;
    }

    @Override
    protected RecipeThreadProcessingLogic createRecipeThreadProcessingLogic() {
        return new MineralProcessingLogic();
    }

    @Override
    protected List<IDualInputHatch> getRecipePatternInputs() {
        return Collections.emptyList();
    }

    @Override
    protected CheckRecipeResult doCheckRecipe() {
        var logic = (MineralProcessingLogic) processingLogic;
        var inputs = getStoredInputs();
        int circuit = circuitNumber(getStackInSlot(1));
        if (circuit == 0) {
            for (ItemStack input : inputs) {
                circuit = circuitNumber(input);
                if (circuit != 0) break;
            }
        }
        if (circuit == 0) return CheckRecipeResultRegistry.NO_RECIPE;
        if (!voidMode()) {
            var recipes = MineralRecipes
                .forDimension(DimensionDef.getDimensionName(getBaseMetaTileEntity().getWorld()));
            return recipes == null ? CheckRecipeResultRegistry.NO_RECIPE : logic.run(recipes.recipe(circuit));
        }
        var unique = new LinkedHashSet<MineralRecipes.DimensionRecipes>();
        for (var hatch : dimensionHatches) {
            if (!hatch.isValid()) continue;
            var marker = hatch.getDimensionMarker();
            if (marker != null) unique.add(MineralRecipes.forMarker(marker));
        }
        for (ItemStack input : inputs) {
            if (input.stackSize > 0) unique.add(MineralRecipes.forMarker(input));
        }
        unique.remove(null);
        var candidates = new ArrayList<>(unique);
        CheckRecipeResult result = CheckRecipeResultRegistry.NO_RECIPE;
        for (int i = 0; i < candidates.size(); i++) {
            int position = Math.floorMod(nextDimension, candidates.size());
            nextDimension = position + 1;
            var attempt = logic.run(
                candidates.get(position)
                    .recipe(circuit));
            if (attempt.wasSuccessful()) return attempt;
            if (attempt != CheckRecipeResultRegistry.NO_RECIPE) result = attempt;
        }
        return result;
    }

    private static int circuitNumber(@Nullable ItemStack stack) {
        if (stack == null || stack.getItem() != CIRCUIT.getItem()) return 0;
        int number = stack.getItemDamage();
        return number >= 1 && number <= 5 ? number : 0;
    }

    private boolean voidMode() {
        return getMachineMode() == 1;
    }

    /** Keep the current thread capacity until existing work has finished. */
    @Override
    public void setMachineMode(int index) {
        if (index == 0 && voidMode() && !getRecipeThreadTasks().isEmpty()) return;
        super.setMachineMode(index);
    }

    @Override
    public int getMaxRecipeThreads() {
        return voidMode() ? 64 : 1;
    }

    @Override
    protected int getThreadModuleBonus() {
        return voidMode() ? super.getThreadModuleBonus() : 0;
    }

    @Override
    public int getParameterModuleLimit(MachineModuleType type) {
        return type == MachineModuleType.Overclock ? 0 : super.getParameterModuleLimit(type);
    }

    @Override
    protected double getBaseSpeedMultiplier() {
        return 1.5;
    }

    @Override
    protected double getBaseEUtMultiplier() {
        return 1.5;
    }

    @Override
    public boolean getDefaultHasMaintenanceChecks() {
        return false;
    }

    @Override
    public boolean shouldCheckMaintenance() {
        return false;
    }

    @Override
    public boolean supportsSingleRecipeLocking() {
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
        return "gtnhadjust-mineral-integrator";
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(getLocalName())
            .addInfo(StatCollector.translateToLocal(NAME + ".circuits"))
            .addInfo(StatCollector.translateToLocal(NAME + ".maintenance"))
            .beginStructureBlock(3, 3, 2, false)
            .addController(StatCollector.translateToLocal(NAME + ".controller"))
            .toolTipFinisher();
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection facing, int color,
        boolean active, boolean redstone) {
        ITexture casing = Textures.BlockIcons.getCasingTextureForId(CASING);
        if (side != facing) return new ITexture[] { casing };
        return new ITexture[] { casing, TextureFactory.builder()
            .addIcon(
                active ? Textures.BlockIcons.OVERLAY_FRONT_ORE_FACTORY_ACTIVE
                    : Textures.BlockIcons.OVERLAY_FRONT_ORE_FACTORY)
            .extFacing()
            .build() };
    }

    private static final class MineralProcessingLogic extends RecipeThreadProcessingLogic {

        private GTRecipe selected;

        private CheckRecipeResult run(@Nullable GTRecipe recipe) {
            if (recipe == null) return CheckRecipeResultRegistry.NO_RECIPE;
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
        @Nonnull
        protected Stream<GTRecipe> findRecipeMatches(@Nullable RecipeMap<?> map) {
            return Stream.of(selected);
        }

        @Override
        @Nonnull
        protected OverclockCalculator createOverclockCalculator(@Nonnull GTRecipe recipe) {
            return super.createOverclockCalculator(recipe).setNoOverclock(true);
        }
    }
}
