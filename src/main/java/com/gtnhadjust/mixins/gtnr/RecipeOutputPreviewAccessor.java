package com.gtnhadjust.mixins.gtnr;

import java.math.BigInteger;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadOutputs;

@Mixin(value = RecipeThreadOutputs.class, remap = false)
public interface RecipeOutputPreviewAccessor {

    @Accessor("items")
    ItemStack[] gtnhadjust$previewItemTypes();

    @Accessor("fluids")
    FluidStack[] gtnhadjust$previewFluidTypes();

    @Accessor("itemAmounts")
    BigInteger[] gtnhadjust$previewItemAmounts();

    @Accessor("fluidAmounts")
    BigInteger[] gtnhadjust$previewFluidAmounts();
}
