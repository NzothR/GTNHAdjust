package com.gtnhadjust.mixins.terminal;

import net.minecraft.entity.player.EntityPlayerMP;

import org.spongepowered.asm.mixin.Mixin;

import com.github.vfyjxf.nee.network.packet.PacketCraftingRequest;
import com.gtnewhorizon.gtnhlib.util.ServerThreadUtil;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.xyp.gtneverreset.common.item.items.ItemWirelessDualInterfaceTerminal;

import appeng.api.implementations.guiobjects.IGuiItemObject;
import appeng.api.networking.IGrid;
import appeng.api.storage.data.IAEStack;
import appeng.container.AEBaseContainer;

@Mixin(value = PacketCraftingRequest.class, remap = false)
public abstract class NeiWirelessCraftRequestMixin {

    @WrapMethod(method = "openAEContainerCraftConfirm", require = 1)
    private void gtnhadjust$openOnServerThread(AEBaseContainer container, IGrid grid, IAEStack<?> stack,
        EntityPlayerMP player, Operation<Void> original) {
        if (!(container.getTarget() instanceof IGuiItemObject host) || !(host.getItemStack()
            .getItem() instanceof ItemWirelessDualInterfaceTerminal)
            || ServerThreadUtil.isCallingFromMinecraftThread()) {
            original.call(container, grid, stack, player);
            return;
        }
        ServerThreadUtil.addScheduledTask(() -> {
            if (player.openContainer == container && container.isValidContainer())
                original.call(container, grid, stack, player);
        });
    }
}
