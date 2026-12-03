package com.gtnhadjust.machine.mineralintegrator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import javax.annotation.Nonnull;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.api.screen.UIBuildContext;
import com.gtnewhorizons.modularui.common.widget.TextWidget;
import com.gtnewhorizons.modularui.common.widget.textfield.NumericWidget;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGridNode;
import appeng.api.networking.events.MENetworkCellArrayUpdate;
import appeng.api.networking.events.MENetworkChannelsChanged;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.networking.events.MENetworkPowerStatusChange;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.MachineSource;
import appeng.api.storage.ICellContainer;
import appeng.api.storage.IMEInventory;
import appeng.api.storage.IMEInventoryHandler;
import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.api.util.AECableType;
import appeng.api.util.DimensionalCoord;
import appeng.me.GridAccessException;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import gregtech.api.enums.Textures;
import gregtech.api.gui.modularui.GTUITextures;
import gregtech.api.interfaces.IMEConnectable;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.api.render.TextureFactory;

public final class MineralMEHatch extends MTEHatch implements ICellContainer, IGridProxyable, IMEConnectable {

    private static final String NAME = "gtnhadjust.hatch.mineral_me";
    static final String NAME_KEY = "gt.blockmachines." + NAME + ".name";
    private static final int ID = 31005;
    private static ItemStack registeredStack;

    private final BaseActionSource source = new MachineSource(this);
    private AENetworkProxy proxy;
    private MineralIntegrator owner;
    private MineralInfiniteProducts products;
    private InfiniteInventory<?> items;
    private InfiniteInventory<?> fluids;
    private int priority;
    private boolean refreshPending;

    private MineralMEHatch() {
        super(
            ID,
            NAME,
            "Mineral Integrator ME Hatch",
            3,
            0,
            new String[] { StatCollector.translateToLocal(NAME + ".tooltip") });
    }

    private MineralMEHatch(String name, int tier, String[] description, ITexture[][][] textures) {
        super(name, tier, 0, description, textures);
    }

    static void register() {
        registeredStack = new MineralMEHatch().getStackForm(1);
    }

    static ItemStack stack() {
        return registeredStack.copy();
    }

    boolean availableTo(MineralIntegrator machine) {
        return owner == null || owner == machine || !owner.isValid();
    }

    void publish(MineralIntegrator machine, MineralInfiniteProducts next) {
        if (!availableTo(machine) || (next == null && owner != machine)) return;
        owner = next == null ? null : machine;
        if (products == next) return;
        var previousItems = items;
        var previousFluids = fluids;
        products = next;
        items = next == null || next.items.isEmpty() ? null : new InfiniteInventory<>(StorageChannel.ITEMS, next.items);
        fluids = next == null || next.fluids.isEmpty() ? null
            : new InfiniteInventory<>(StorageChannel.FLUIDS, next.fluids);
        refresh();
        if (previousItems != null) previousItems.notifyStorage(-1);
        if (previousFluids != null) previousFluids.notifyStorage(-1);
        if (items != null) items.notifyStorage(1);
        if (fluids != null) fluids.notifyStorage(1);
    }

    @MENetworkEventSubscribe
    public void onNetworkPower(MENetworkPowerStatusChange event) {
        if (products != null) refreshPending = true;
    }

    @MENetworkEventSubscribe
    public void onNetworkChannels(MENetworkChannelsChanged event) {
        if (products != null) refreshPending = true;
    }

    private void refresh() {
        try {
            AENetworkProxy network = getProxy();
            if (network != null) network.getGrid()
                .postEvent(new MENetworkCellArrayUpdate());
            refreshPending = false;
        } catch (GridAccessException ignored) {
            refreshPending = true;
        }
    }

    @Override
    public void onPostTick(IGregTechTileEntity tile, long tick) {
        super.onPostTick(tile, tick);
        if (!tile.isServerSide()) return;
        if (owner != null && !owner.canExposeInfiniteProducts(this)) publish(owner, null);
        if (refreshPending && tick % 20 == 0) refresh();
    }

    @Override
    public void onRemoval() {
        if (owner != null) publish(owner, null);
        super.onRemoval();
    }

    @Override
    public void onUnload() {
        if (owner != null) publish(owner, null);
        super.onUnload();
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new MineralMEHatch(mName, mTier, mDescriptionArray, mTextures);
    }

    @Override
    public void onFirstTick(IGregTechTileEntity tile) {
        super.onFirstTick(tile);
        if (getProxy() != null) getProxy().onReady();
    }

    @Override
    public AENetworkProxy getProxy() {
        if (proxy == null && getBaseMetaTileEntity() instanceof IGridProxyable) {
            proxy = new AENetworkProxy(this, "mineralME", stack(), true);
            proxy.setFlags(GridFlags.REQUIRE_CHANNEL);
            proxy.setIdlePowerUsage(0);
            proxy.setValidSides(EnumSet.complementOf(EnumSet.of(ForgeDirection.UNKNOWN)));
            var tile = getBaseMetaTileEntity();
            if (tile.getWorld() != null) proxy.setOwner(
                tile.getWorld()
                    .getPlayerEntityByName(tile.getOwnerName()));
        }
        return proxy;
    }

    @Override
    public IGridNode getGridNode(ForgeDirection direction) {
        return getActionableNode();
    }

    @Override
    public IGridNode getActionableNode() {
        return getProxy() == null ? null : getProxy().getNode();
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection direction) {
        return AECableType.SMART;
    }

    @Override
    public DimensionalCoord getLocation() {
        var tile = getBaseMetaTileEntity();
        return new DimensionalCoord(tile.getWorld(), tile.getXCoord(), tile.getYCoord(), tile.getZCoord());
    }

    @Override
    public void securityBreak() {}

    @Override
    @SuppressWarnings("rawtypes")
    public List<IMEInventoryHandler> getCellArray(StorageChannel channel) {
        var inventory = channel == StorageChannel.ITEMS ? items : fluids;
        return inventory == null ? Collections.emptyList() : Collections.singletonList(inventory);
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void saveChanges(IMEInventory inventory) {}

    @Override
    public int getPriority() {
        return priority;
    }

    private boolean online() {
        return isValid() && owner != null
            && owner.canExposeInfiniteProducts(this)
            && getProxy() != null
            && getProxy().isActive();
    }

    @Override
    public boolean isFacingValid(ForgeDirection direction) {
        return true;
    }

    @Override
    public boolean connectsToAllSides() {
        return true;
    }

    @Override
    public void setConnectsToAllSides(boolean connects) {}

    @Override
    public ITexture[] getTexturesActive(ITexture casing) {
        return new ITexture[] { casing, TextureFactory.of(Textures.BlockIcons.OVERLAY_PIPE_IN) };
    }

    @Override
    public ITexture[] getTexturesInactive(ITexture casing) {
        return getTexturesActive(casing);
    }

    @Override
    public boolean onRightclick(IGregTechTileEntity tile, EntityPlayer player) {
        if (tile.isServerSide() && canSetPriority(player)) openGui(player);
        return true;
    }

    private boolean canSetPriority(EntityPlayer player) {
        if (getProxy() == null) return false;
        try {
            return getProxy().getSecurity()
                .hasPermission(player, SecurityPermissions.BUILD);
        } catch (GridAccessException ignored) {
            return true; // An unconnected hatch can be configured before attaching a cable.
        }
    }

    @Override
    public void addUIWidgets(ModularWindow.Builder builder, UIBuildContext context) {
        builder.widget(
            TextWidget.localised(NAME + ".priority")
                .setPos(8, 10)
                .setSize(150, 14))
            .widget(
                new NumericWidget().setGetter(() -> priority)
                    .setSetter(value -> {
                        if (context.getPlayer().worldObj.isRemote || !canSetPriority(context.getPlayer())) return;
                        int next = (int) value;
                        if (next == priority) return;
                        priority = next;
                        getBaseMetaTileEntity().markDirty();
                        if (products != null) refresh();
                    })
                    .setBounds(Integer.MIN_VALUE, Integer.MAX_VALUE)
                    .setBackground(GTUITextures.BACKGROUND_TEXT_FIELD)
                    .setPos(8, 28)
                    .setSize(100, 18));
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        tag.setInteger("priority", priority);
        if (getProxy() != null) getProxy().writeToNBT(tag);
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        priority = tag.getInteger("priority");
        if (getProxy() != null) getProxy().readFromNBT(tag);
    }

    private final class InfiniteInventory<T extends IAEStack<T>> implements IMEInventoryHandler<T> {

        private final StorageChannel channel;
        private final IItemList<T> stock;

        private InfiniteInventory(StorageChannel channel, IItemList<T> stock) {
            this.channel = channel;
            this.stock = stock;
        }

        @Override
        public T injectItems(T input, Actionable mode, BaseActionSource source) {
            return canAccept(input) ? null : input;
        }

        @Override
        public T extractItems(T request, Actionable mode, BaseActionSource source) {
            return canAccept(request) ? request.copy() : null;
        }

        @Override
        public IItemList<T> getAvailableItems(IItemList<T> out, int iteration) {
            // AE also reads retired handlers when removing their previous contribution.
            for (T stack : stock) out.add(stack.copy());
            return out;
        }

        @Override
        public T getAvailableItem(@Nonnull T request, int iteration) {
            T match = isCurrent() ? stock.findPrecise(request) : null;
            return match == null ? null : match.copy();
        }

        @Override
        public StorageChannel getChannel() {
            return channel;
        }

        @Override
        public AccessRestriction getAccess() {
            return AccessRestriction.READ_WRITE;
        }

        @Override
        public int getPriority() {
            return priority;
        }

        @Override
        public int getSlot() {
            return channel.ordinal();
        }

        @Override
        public boolean isPrioritized(T input) {
            return canAccept(input);
        }

        @Override
        public boolean canAccept(T input) {
            return input != null && isCurrent() && stock.findPrecise(input) != null;
        }

        private void notifyStorage(int direction) {
            if (getProxy() == null || !getProxy().isActive()) return;
            var changes = new ArrayList<T>();
            for (T stack : stock) changes.add(
                stack.copy()
                    .setStackSize(direction * stack.getStackSize()));
            try {
                getProxy().getStorage()
                    .postAlterationOfStoredItems(channel, changes, source);
            } catch (GridAccessException ignored) {
                // Joining or rejoining the grid advertises the current cell array.
            }
        }

        private boolean isCurrent() {
            return (this == items || this == fluids) && online();
        }

        @Override
        public boolean validForPass(int pass) {
            return true;
        }
    }
}
