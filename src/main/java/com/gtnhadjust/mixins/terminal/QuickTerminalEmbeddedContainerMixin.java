package com.gtnhadjust.mixins.terminal;

import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.xyp.gtneverreset.client.gui.QuickEncodingTerminalGui;

@Mixin(value = QuickEncodingTerminalGui.class, remap = false)
public abstract class QuickTerminalEmbeddedContainerMixin {

    /** AE2's embedded interface layout expects the interface delegate owned by GTNR's outer container. */
    @ModifyArg(
        method = "<init>(Lnet/minecraft/entity/player/InventoryPlayer;Lappeng/api/storage/ITerminalHost;Lcom/xyp/gtneverreset/common/gui/container/QuickEncodingTerminalContainer;)V",
        at = @At(
            value = "INVOKE",
            target = "Lcom/xyp/gtneverreset/client/gui/QuickEncodingTerminalGui$EmbeddedInterfaceTerminal;<init>(Lnet/minecraft/inventory/Container;)V"),
        index = 0,
        require = 1)
    private Container gtnhadjust$useInterfaceDelegate(Container outer) {
        return ((QuickTerminalInterfaceDelegateAccessor) outer).gtnhadjust$getInterfaceDelegate();
    }
}
