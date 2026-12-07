package com.gtnhadjust.mixins.terminal;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import com.science.gtnl.client.GTNLInputHandler;

import appeng.api.storage.data.IAEItemStack;
import appeng.util.item.AEFluidStack;
import codechicken.nei.recipe.StackInfo;

@Mixin(value = GTNLInputHandler.class, remap = false)
public abstract class GtnlNeiFluidCraftMixin {

    /** Pass the fluid represented by an NEI display stack to AE's crafting lookup. */
    @ModifyArgs(
        method = "startAEWork",
        at = @At(
            value = "INVOKE",
            target = "Lcom/science/gtnl/common/packet/KeyBindingHandler;<init>(Ljava/lang/String;Lappeng/api/storage/data/IAEStack;Z)V"),
        require = 1)
    private void gtnhadjust$useFluidCraftTarget(Args args) {
        if (!"gui.ae_start_craft".equals(args.get(0)) || !(args.get(1) instanceof IAEItemStack item)) return;
        ItemStack display = item.getItemStack();
        if (!StackInfo.isFluidDisplayItem(display)) return;
        FluidStack fluid = StackInfo.getFluid(display);
        if (fluid != null) args.set(
            1,
            AEFluidStack.create(fluid)
                .setStackSize(Math.max(1, fluid.amount)));
    }
}
