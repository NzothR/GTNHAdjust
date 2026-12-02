package com.gtnhadjust.mixins.fix;

import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.common.me.AssemblerMatrixPatternState;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.items.misc.ItemEncodedPattern;

@Mixin(value = AssemblerMatrixPatternState.class, remap = false)
public abstract class MatrixPatternDecodeMixin {

    /** AE2 can mark decoding failures in-place. Let it write only to a detached stack. */
    @WrapOperation(
        method = "decodePattern",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/api/implementations/ICraftingPatternItem;getPatternForItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/world/World;)Lappeng/api/networking/crafting/ICraftingPatternDetails;"))
    private ICraftingPatternDetails gtnhadjust$decodeCopy(ICraftingPatternItem item, ItemStack stack, World world,
        Operation<ICraftingPatternDetails> original) {
        return original.call(item, item instanceof ItemEncodedPattern ? stack.copy() : stack, world);
    }
}
