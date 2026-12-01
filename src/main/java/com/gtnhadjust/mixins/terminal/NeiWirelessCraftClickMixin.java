package com.gtnhadjust.mixins.terminal;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.github.vfyjxf.nee.network.NEENetworkHandler;
import com.github.vfyjxf.nee.network.packet.PacketCraftingRequest;
import com.xyp.gtneverreset.common.item.items.ItemWirelessDualInterfaceTerminal;
import com.xyp.gtneverreset.compat.nei.TerminalNeiCrafting;

import appeng.api.implementations.guiobjects.IGuiItemObject;
import appeng.client.gui.implementations.GuiMEMonitorable;
import appeng.container.AEBaseContainer;
import appeng.util.item.AEItemStack;
import codechicken.nei.BookmarkPanel;
import codechicken.nei.ItemPanel;
import codechicken.nei.NEIClientUtils;
import codechicken.nei.PanelWidget;
import codechicken.nei.recipe.StackInfo;

@Mixin(value = { ItemPanel.class, BookmarkPanel.class }, priority = 1100, remap = false)
public abstract class NeiWirelessCraftClickMixin {

    @Inject(method = "handleClick", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$requestCraft(int x, int y, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button != 0 || !NEIClientUtils.altKey()
            || !(Minecraft.getMinecraft().currentScreen instanceof GuiMEMonitorable gui)
            || !(gui.inventorySlots instanceof AEBaseContainer container)
            || !(container.getTarget() instanceof IGuiItemObject host)
            || !(host.getItemStack()
                .getItem() instanceof ItemWirelessDualInterfaceTerminal))
            return;

        PanelWidget panel = (PanelWidget) (Object) this;
        ItemStack hovered = panel.getStackMouseOver(x, y);
        if (hovered == null) return;
        var item = AEItemStack.create(hovered);
        if (!TerminalNeiCrafting.isCraftable(gui, item)) return;

        NEENetworkHandler.getInstance()
            .sendToServer(
                new PacketCraftingRequest(
                    "appliedenergistics2",
                    PacketCraftingRequest.COMMAND_OPEN_CRAFT_CONFIRM,
                    item.toNBTGeneric(),
                    Math.max(1, StackInfo.getAmount(hovered)),
                    true));
        cir.setReturnValue(true);
    }
}
