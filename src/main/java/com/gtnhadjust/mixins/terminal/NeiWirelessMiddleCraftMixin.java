package com.gtnhadjust.mixins.terminal;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.terminal.TerminalCraftRequests;
import com.xyp.gtneverreset.compat.nei.TerminalNeiCrafting;

import appeng.client.gui.implementations.GuiMEMonitorable;
import appeng.container.AEBaseContainer;
import appeng.util.item.AEItemStack;
import codechicken.nei.NEIClientUtils;
import codechicken.nei.recipe.StackInfo;

@Mixin(value = TerminalNeiCrafting.class, remap = false)
public abstract class NeiWirelessMiddleCraftMixin {

    @Inject(method = "requestCraft", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$requestAmount(GuiScreen screen, ItemStack stack,
        CallbackInfoReturnable<Boolean> cir) {
        if (!NEIClientUtils.altKey() || !(screen instanceof GuiMEMonitorable gui)
            || !(gui.inventorySlots instanceof AEBaseContainer container)
            || TerminalCraftRequests.terminal(container) == null
            || StackInfo.getFluid(stack) != null
            || !TerminalNeiCrafting.isCraftable(gui, AEItemStack.create(stack))) return;

        TerminalCraftRequests.send(container.windowId, stack, Math.max(1, StackInfo.getAmount(stack)));
        cir.setReturnValue(true);
    }
}
