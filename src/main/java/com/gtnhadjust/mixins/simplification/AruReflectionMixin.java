package com.gtnhadjust.mixins.simplification;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Energy;
import static gregtech.api.enums.HatchElement.ExoticEnergy;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.enums.HatchElement.MultiAmpEnergy;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTStructureUtility.ofHatchAdder;

import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnewhorizon.structurelib.structure.IStructureDefinition;

import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEExtendedPowerMultiBlockBase;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.structure.error.StructureError;
import gregtech.api.structure.error.StructureErrors;
import gregtech.api.util.MultiblockTooltipBuilder;
import tectech.thing.casing.BlockGTCasingsTT;
import tectech.thing.casing.TTCasingsContainer;
import tectech.thing.metaTileEntity.hatch.MTEHatchDataOutput;

@Pseudo
@Mixin(targets = "com.qionsi.simplification.machine.MTEAruReflection", remap = false)
public abstract class AruReflectionMixin extends MTEExtendedPowerMultiBlockBase<AruReflectionMixin> {

    @Unique
    private static final String GTNHADJUST$LANG = "gtnhadjust.aruReflection.";
    @Unique
    private static final int GTNHADJUST$CASING = BlockGTCasingsTT.textureOffset + 1;

    @Shadow
    @Final
    private static String[][] shape;

    @Shadow
    @Final
    public List<MTEHatchDataOutput> mDataOutHatches;

    protected AruReflectionMixin(String name) {
        super(name);
    }

    @Shadow
    public abstract boolean addDataOutputToMachineList(IGregTechTileEntity tile, int casing);

    @Shadow
    protected abstract void produceComputation(long eu);

    @Unique
    private static boolean gtnhadjust$usesFallback() {
        return shape.length == 1 && shape[0].length == 1 && "~".equals(shape[0][0]);
    }

    @Inject(method = "prepareStructure", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$skipPlaceholderMessage(CallbackInfo ci) {
        if (gtnhadjust$usesFallback()) ci.cancel();
    }

    @Inject(method = "buildDefinition", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$provideFallback(
        CallbackInfoReturnable<IStructureDefinition<AruReflectionMixin>> cir) {
        if (!gtnhadjust$usesFallback()) return;
        cir.setReturnValue(
            IStructureDefinition.<AruReflectionMixin>builder()
                .addShape(
                    "main",
                    transpose(
                        new String[][] { { "~CC", "CCC", "CCC" }, { "CCC", "C-C", "CCC" }, { "CCC", "CDC", "CCC" } }))
                .addElement(
                    'C',
                    buildHatchAdder(AruReflectionMixin.class).atLeast(
                        Maintenance,
                        Energy.or(MultiAmpEnergy)
                            .or(ExoticEnergy))
                        .casingIndex(GTNHADJUST$CASING)
                        .hint(1)
                        .buildAndChain(ofBlock(TTCasingsContainer.sBlockCasingsTT, 1)))
                .addElement('D', ofHatchAdder(AruReflectionMixin::addDataOutputToMachineList, GTNHADJUST$CASING, 2))
                .build());
    }

    @Override
    public void clearHatches() {
        super.clearHatches();
        if (mDataOutHatches != null) {
            mDataOutHatches.clear();
        }
    }

    @Inject(method = "checkMachine", at = @At("RETURN"), require = 1)
    private void gtnhadjust$checkDataOutput(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors,
        CallbackInfo ci) {
        if (gtnhadjust$usesFallback() && mDataOutHatches.isEmpty()) {
            errors.add(StructureErrors.of(GTNHADJUST$LANG + "dataOutputMissing"));
        }
    }

    @Override
    public CheckRecipeResult checkProcessing() {
        if (!gtnhadjust$usesFallback()) return super.checkProcessing();
        mEfficiency = Math.max(1000, 10000 - (getIdealStatus() - getRepairStatus()) * 1000);
        long power = Math.min(getMaxInputEu(), Integer.MAX_VALUE * 5L) * mEfficiency / 10000;
        if (mDataOutHatches.isEmpty() || power < 100) return CheckRecipeResultRegistry.NO_RECIPE;
        lEUt = -(power - power % 100);
        mMaxProgresstime = 20;
        mEfficiencyIncrease = 10000;
        return CheckRecipeResultRegistry.SUCCESSFUL;
    }

    @Override
    public boolean onRunningTick(ItemStack stack) {
        if (!super.onRunningTick(stack)) return false;
        if (gtnhadjust$usesFallback()) produceComputation(-lEUt);
        return true;
    }

    @Inject(method = "getCasingTexture", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$changeCasingTexture(CallbackInfoReturnable<ITexture> cir) {
        if (gtnhadjust$usesFallback()) cir.setReturnValue(TextureFactory.of(TTCasingsContainer.sBlockCasingsTT, 1));
    }

    @Inject(method = "getTexture", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$changeSideTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection facing,
        int color, boolean active, boolean redstone, CallbackInfoReturnable<ITexture[]> cir) {
        if (gtnhadjust$usesFallback() && side != facing) {
            cir.setReturnValue(new ITexture[] { TextureFactory.of(TTCasingsContainer.sBlockCasingsTT, 1) });
        }
    }

    @Inject(method = "getStructureDescription", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$describeStructure(ItemStack stack, CallbackInfoReturnable<String[]> cir) {
        if (gtnhadjust$usesFallback()) cir.setReturnValue(new String[] { gtnhadjust$text("layout") });
    }

    @Inject(method = "createTooltip", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$describeMachine(CallbackInfoReturnable<MultiblockTooltipBuilder> cir) {
        if (!gtnhadjust$usesFallback()) return;
        cir.setReturnValue(
            new MultiblockTooltipBuilder().addMachineType(gtnhadjust$text("type"))
                .addInfo(gtnhadjust$text("operation"))
                .addInfo(gtnhadjust$text("layout"))
                .beginStructureBlock(3, 3, 3, true)
                .addMaintenanceHatch(gtnhadjust$text("casing"), 1)
                .addEnergyHatch(gtnhadjust$text("casing"), 1)
                .addOtherStructurePart(gtnhadjust$text("dataOutput"), gtnhadjust$text("rear"), 2)
                .toolTipFinisher());
    }

    @Unique
    private static String gtnhadjust$text(String key) {
        return StatCollector.translateToLocal(GTNHADJUST$LANG + key);
    }
}
