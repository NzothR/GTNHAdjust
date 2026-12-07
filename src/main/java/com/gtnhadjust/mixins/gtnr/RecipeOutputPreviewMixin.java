package com.gtnhadjust.mixins.gtnr;

import java.math.BigInteger;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.gtnhadjust.LateMixinsLoader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.common.gui.modularui.multiblock.GTNRMultiBlockBaseGui;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadOutputs;

@Mixin(value = GTNRMultiBlockBaseGui.class, remap = false)
public abstract class RecipeOutputPreviewMixin {

    @Unique
    private static final BigInteger gtnhadjust$previewLimit = BigInteger.valueOf(Integer.MAX_VALUE);

    @Unique
    private static final BigInteger gtnhadjust$itemPreviewLimit = BigInteger
        .valueOf(LateMixinsLoader.gtnrItemPreviewLimit());

    /** Send one bounded preview stack per output slot, regardless of the actual ledger amount. */
    @WrapOperation(
        method = "collectItemOutputs",
        at = @At(
            value = "INVOKE",
            target = "Lcom/xyp/gtneverreset/common/machine/multiMachineBase/processing/RecipeThreadOutputs;appendDisplayItems(Ljava/util/List;)V"),
        require = 1)
    private void gtnhadjust$compactItemPreview(RecipeThreadOutputs outputs, List<ItemStack> preview,
        Operation<Void> original) {
        var ledger = (RecipeOutputPreviewAccessor) (Object) outputs;
        ItemStack[] types = ledger.gtnhadjust$previewItemTypes();
        BigInteger[] amounts = ledger.gtnhadjust$previewItemAmounts();
        for (int i = 0; i < types.length; i++) {
            if (amounts[i].signum() <= 0) continue;
            ItemStack display = types[i].copy();
            display.stackSize = amounts[i].min(gtnhadjust$itemPreviewLimit)
                .intValue();
            preview.add(display);
        }
    }

    /** Keep the original fluid identity and tag while bounding its GUI-only quantity. */
    @WrapOperation(
        method = "collectFluidOutputs",
        at = @At(
            value = "INVOKE",
            target = "Lcom/xyp/gtneverreset/common/machine/multiMachineBase/processing/RecipeThreadOutputs;appendDisplayFluids(Ljava/util/List;)V"),
        require = 1)
    private void gtnhadjust$compactFluidPreview(RecipeThreadOutputs outputs, List<FluidStack> preview,
        Operation<Void> original) {
        var ledger = (RecipeOutputPreviewAccessor) (Object) outputs;
        FluidStack[] types = ledger.gtnhadjust$previewFluidTypes();
        BigInteger[] amounts = ledger.gtnhadjust$previewFluidAmounts();
        for (int i = 0; i < types.length; i++) {
            if (amounts[i].signum() <= 0) continue;
            FluidStack display = types[i].copy();
            display.amount = amounts[i].min(gtnhadjust$previewLimit)
                .intValue();
            preview.add(display);
        }
    }
}
