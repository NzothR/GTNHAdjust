package com.gtnhadjust.terminal;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.gtnhlib.util.ServerThreadUtil;
import com.xyp.gtneverreset.common.item.items.ItemWirelessDualInterfaceTerminal;

import appeng.api.config.SecurityPermissions;
import appeng.api.networking.security.ISecurityGrid;
import appeng.container.AEBaseContainer;
import appeng.container.implementations.ContainerCraftAmount;
import appeng.core.sync.GuiBridge;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;
import appeng.util.item.AEItemStack;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

public final class TerminalCraftRequests {

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("gtnha_neicraft");

    private TerminalCraftRequests() {}

    public static void init() {
        CHANNEL.registerMessage(Handler.class, Request.class, 0, Side.SERVER);
    }

    public static WirelessTerminalGuiObject terminal(AEBaseContainer container) {
        if (container.getTarget() instanceof WirelessTerminalGuiObject host && host.getItemStack() != null
            && host.getItemStack()
                .getItem() instanceof ItemWirelessDualInterfaceTerminal)
            return host;
        return null;
    }

    public static void send(int window, ItemStack stack, long amount) {
        Request request = new Request();
        request.window = window;
        request.item = stack.copy();
        request.item.stackSize = 1;
        request.amount = amount;
        CHANNEL.sendToServer(request);
    }

    private static void openAmount(EntityPlayerMP player, Request request) {
        if (!(player.openContainer instanceof AEBaseContainer container) || container.windowId != request.window
            || !container.isValidContainer()
            || request.item == null
            || request.amount < 1) return;
        WirelessTerminalGuiObject host = terminal(container);
        if (host == null || container.getOpenContext() == null) return;

        int slot = host.getInventorySlot();
        ItemStack installed = Platform.getItemFromPlayerInventoryBySlotIndex(player, slot);
        if (installed != host.getItemStack()) return;
        var node = host.getActionableNode();
        if (node == null || node.getGrid() == null) return;
        ISecurityGrid security = node.getGrid()
            .getCache(ISecurityGrid.class);
        if (security == null || !security.hasPermission(player, SecurityPermissions.CRAFT)) return;

        var target = host.getItemInventory()
            .getStorageList()
            .findPrecise(AEItemStack.create(request.item));
        if (target == null || !target.isCraftable()) return;

        var original = container.createPrimaryGui();
        Platform.openGUI(player, null, ForgeDirection.UNKNOWN, GuiBridge.GUI_CRAFTING_AMOUNT, slot);
        if (player.openContainer instanceof ContainerCraftAmount amount) {
            amount.setPrimaryGui(original);
            amount.setItemToCraft(target.copy());
            amount.setInitialCraftAmount(request.amount);
            amount.detectAndSendChanges();
        }
    }

    public static final class Request implements IMessage {

        private int window;
        private ItemStack item;
        private long amount;

        @Override
        public void fromBytes(ByteBuf buffer) {
            window = buffer.readInt();
            item = ByteBufUtils.readItemStack(buffer);
            amount = buffer.readLong();
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeInt(window);
            ByteBufUtils.writeItemStack(buffer, item);
            buffer.writeLong(amount);
        }
    }

    public static final class Handler implements IMessageHandler<Request, IMessage> {

        @Override
        public IMessage onMessage(Request message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            ServerThreadUtil.addScheduledTask(() -> openAmount(player, message));
            return null;
        }
    }
}
