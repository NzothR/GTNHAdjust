package com.futureresourceprotocol.integration.ae2;

import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import com.futureresourceprotocol.FutureResourceProtocol;
import com.futureresourceprotocol.protocol.WorldProtocol;
import com.futureresourceprotocol.recipe.RecipeIndex;

import appeng.api.AEApi;
import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.ISaveProvider;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;

/** Views world marks and routes item transfers to the world ledger. */
public final class AdvanceCellInventory implements IMEInventoryHandler<IAEItemStack> {

    private static final long DISPLAY = Integer.MAX_VALUE;
    private final ISaveProvider host;

    public AdvanceCellInventory(ISaveProvider host) {
        this.host = host;
        AdvanceCellRefresh.track(host);
    }

    private WorldProtocol world() {
        if (!(host instanceof TileEntity) || !AdvanceCellRefresh.isServerThread()) return null;
        TileEntity tile = (TileEntity) host;
        World world = tile.getWorldObj();
        MinecraftServer server = MinecraftServer.getServer();
        if (tile.isInvalid() || world == null
            || world.isRemote
            || server == null
            || server.worldServerForDimension(0) == null
            || server.worldServerForDimension(world.provider.dimensionId) != world) return null;
        return WorldProtocol.get();
    }

    @Override
    public IAEItemStack injectItems(IAEItemStack input, Actionable mode, BaseActionSource src) {
        WorldProtocol world = world();
        if (world == null || !world.isValid() || input.getStackSize() <= 0) return input;
        String key = WorldProtocol.key(input.getItemStack());
        long offered = input.getStackSize();
        long paid;
        if (mode == Actionable.MODULATE) {
            paid = world.settle(key, offered);
            if (paid > 0) AdvanceCellRefresh.inventoryChanged();
        } else {
            long uhv = Math.min(offered, world.debt(key, false));
            paid = uhv + Math.min(offered - uhv, world.debt(key, true));
        }
        return paid == 0 ? input : paid == offered ? null : input.copy().setStackSize(offered - paid);
    }

    @Override
    public IAEItemStack extractItems(IAEItemStack request, Actionable mode, BaseActionSource src) {
        if (request == null || request.getStackSize() <= 0 || src instanceof AeDebtRepayment.RepaymentSource) return null;
        WorldProtocol world = world();
        ItemStack stack = request.getItemStack();
        boolean marked = world != null && world.hasMark(stack);
        if (!marked || !RecipeIndex.eligible(stack, world)) return null;
        String key = WorldProtocol.key(stack);
        boolean uxv = RecipeIndex.classify(stack, world);
        long amount = request.getStackSize();
        if (!world.canRecord(key, uxv, amount)) return null;
        if (mode == Actionable.MODULATE) {
            world.advance(key, uxv, amount);
            AdvanceCellRefresh.inventoryChanged();
            FutureResourceProtocol.debug(
                "AE advance key={} count={} class={} host={}",
                key,
                amount,
                uxv ? "UXV" : "UHV",
                host.getClass()
                    .getName());
        }
        return request.copy();
    }

    @Override
    public IItemList<IAEItemStack> getAvailableItems(IItemList<IAEItemStack> out, int iteration) {
        WorldProtocol world = world();
        if (world == null) return out;
        for (ItemStack stack : world.markedItems()) {
            IAEItemStack entry = AEApi.instance()
                .storage()
                .createItemStack(stack);
            if (entry != null) out.add(entry.setStackSize(DISPLAY));
        }
        return out;
    }

    @Override
    public StorageChannel getChannel() {
        return StorageChannel.ITEMS;
    }

    @Override
    public AccessRestriction getAccess() {
        return AccessRestriction.READ_WRITE;
    }

    @Override
    public boolean isPrioritized(IAEItemStack item) {
        return canAccept(item);
    }

    @Override
    public boolean canAccept(IAEItemStack item) {
        WorldProtocol world = world();
        if (world == null || !world.isValid()) return false;
        String key = WorldProtocol.key(item.getItemStack());
        return world.debt(key, false) > 0 || world.debt(key, true) > 0;
    }

    @Override
    public int getPriority() {
        return 0;
    }

    @Override
    public int getSlot() {
        return 0;
    }

    @Override
    public boolean validForPass(int pass) {
        return true;
    }
}
