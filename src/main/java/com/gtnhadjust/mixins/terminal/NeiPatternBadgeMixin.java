package com.gtnhadjust.mixins.terminal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.gtnhadjust.terminal.NeiPatternBadge;

import appeng.util.item.AEStack;

@Mixin(value = AEStack.class, remap = false)
public abstract class NeiPatternBadgeMixin {

    @ModifyArg(
        method = "drawOverlayInGui",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderItemIntoGUI(Lnet/minecraft/client/gui/FontRenderer;Lnet/minecraft/client/renderer/texture/TextureManager;Lnet/minecraft/item/ItemStack;II)V",
            remap = true),
        index = 3,
        require = 1)
    private int gtnhadjust$alignBadgeLeft(int x) {
        return NeiPatternBadge.iconX(x);
    }
}
