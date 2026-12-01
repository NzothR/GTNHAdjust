package com.gtnhadjust.mixins.terminal;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.common.util.ForgeDirection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.science.gtnl.common.packet.KeyBindingHandler;
import com.xyp.gtneverreset.common.item.items.ItemWirelessDualInterfaceTerminal;

import appeng.api.networking.security.IActionHost;
import appeng.core.sync.GuiBridge;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;

@Mixin(value = KeyBindingHandler.class, remap = false)
public abstract class GtnlWirelessCraftSlotMixin {

    @WrapOperation(
        method = "startCraft",
        at = @At(
            value = "INVOKE",
            target = "Lcom/science/gtnl/compat/ae2fc/FluidCraftItems;openWirelessCraftAmount(Lappeng/api/networking/security/IActionHost;Lnet/minecraft/entity/player/EntityPlayerMP;)Z"),
        require = 1)
    private boolean gtnhadjust$openFromTerminalSlot(IActionHost target, EntityPlayerMP player,
        Operation<Boolean> original) {
        if (target instanceof WirelessTerminalGuiObject host && host.getItemStack() != null
            && host.getItemStack()
                .getItem() instanceof ItemWirelessDualInterfaceTerminal) {
            Platform
                .openGUI(player, null, ForgeDirection.UNKNOWN, GuiBridge.GUI_CRAFTING_AMOUNT, host.getInventorySlot());
            return true;
        }
        return original.call(target, player);
    }
}
