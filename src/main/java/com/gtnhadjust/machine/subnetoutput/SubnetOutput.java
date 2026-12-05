package com.gtnhadjust.machine.subnetoutput;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.item.ItemStackHandler;
import com.cleanroommc.modularui.value.ObjectValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ItemDisplayWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.IGrid;
import appeng.api.networking.IMachineSet;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.events.MENetworkPowerStorage;
import appeng.api.networking.events.MENetworkPowerStorage.PowerEventType;
import appeng.api.networking.pathing.ControllerState;
import appeng.api.storage.ICellWorkbenchItem;
import appeng.api.storage.data.IAEStack;
import appeng.me.GridAccessException;
import appeng.tile.inventory.IAEStackInventory;
import gregtech.common.tileentities.machines.outputme.base.MTEHatchOutputMEBase;

public interface SubnetOutput extends IAEPowerStorage {

    MTEHatchOutputMEBase<?> getProvider();

    void dispatchMarkDirty();

    static IMachineSet controllerNodes(IGrid grid) {
        IMachineSet buses = grid.getMachines(SubnetOutputBus.class);
        return buses.isEmpty() ? grid.getMachines(SubnetOutputHatch.class) : buses;
    }

    default boolean controllerOnline() {
        try {
            return getProvider().getProxy()
                .getPath()
                .getControllerState() == ControllerState.CONTROLLER_ONLINE;
        } catch (GridAccessException ignored) {
            return false;
        }
    }

    static String[] description() {
        return new String[] { StatCollector.translateToLocal("gtnhadjust.subnetoutput.description"),
            StatCollector.translateToLocal("gtnhadjust.subnetoutput.wirecutter") };
    }

    default void refreshControllerState() {
        MTEHatchOutputMEBase<?> provider = getProvider();
        if (controllerOnline()) {
            try {
                provider.getProxy()
                    .getGrid()
                    .postEvent(new MENetworkPowerStorage(this, PowerEventType.PROVIDE_POWER));
            } catch (GridAccessException ignored) {
                // The node will register its power again when it rejoins the grid.
            }
        }
        provider.updateCellArray();
    }

    static ModularPanel buildUI(SubnetOutput hatch, ItemStackHandler inventory, PosGuiData data, PanelSyncManager sync,
        UISettings settings) {
        SubnetOutputMode provider = (SubnetOutputMode) hatch.getProvider();
        BooleanSyncValue output = new BooleanSyncValue(provider::gtnhadjust$isExporting, value -> {
            provider.gtnhadjust$setExporting(value);
            hatch.dispatchMarkDirty();
        }).allowC2S();
        String title = hatch instanceof SubnetOutputBus ? "gtnhadjust.subnetoutput.bus"
            : "gtnhadjust.subnetoutput.hatch";
        ModularPanel panel = ModularPanel.defaultPanel("gtnhadjust:subnet_output", 200, 172)
            .bindPlayerInventory()
            .child(
                IKey.lang(title)
                    .asWidget()
                    .pos(8, 6)
                    .maxWidth(184))
            .child(
                new ItemSlot().slot(new ModularSlot(inventory, 0).singletonSlotGroup())
                    .pos(8, 20))
            .child(
                new ToggleButton().value(output)
                    .overlay(GuiTextures.FOLDER)
                    .pos(28, 20)
                    .addTooltipLine(StatCollector.translateToLocal("gtnhadjust.subnetoutput.mode")))
            .child(
                IKey.dynamic(
                    () -> StatCollector.translateToLocal(
                        output.getBoolValue() ? "gtnhadjust.subnetoutput.export" : "gtnhadjust.subnetoutput.internal"))
                    .asWidget()
                    .pos(50, 24))
            .child(
                IKey.dynamic(() -> filterLabel(inventory.getStackInSlot(0)))
                    .asWidget()
                    .pos(8, 42)
                    .maxWidth(184));
        for (int slot = 0; slot < 9; slot++) {
            int filterSlot = slot;
            panel.child(
                new ItemDisplayWidget()
                    .item(
                        new ObjectValue.Dynamic<>(
                            ItemStack.class,
                            () -> filterIcon(inventory.getStackInSlot(0), filterSlot),
                            ignored -> {}))
                    .displayAmount(false)
                    .background(GuiTextures.SLOT_ITEM)
                    .size(18)
                    .pos(8 + 18 * slot, 54));
        }
        return panel;
    }

    static String filterLabel(ItemStack cell) {
        if (cell != null && cell.getItem() instanceof ICellWorkbenchItem workbenchItem) {
            String oreFilter = workbenchItem.getOreFilter(cell);
            if (oreFilter != null && !oreFilter.isEmpty()) return oreFilter;
            IAEStackInventory config = workbenchItem.getConfigAEInventory(cell);
            if (config != null && !config.isEmpty()) {
                return StatCollector.translateToLocal("gtnhadjust.subnetoutput.filters");
            }
        }
        return StatCollector.translateToLocal("gtnhadjust.subnetoutput.unfiltered");
    }

    static ItemStack filterIcon(ItemStack cell, int index) {
        if (cell == null || !(cell.getItem() instanceof ICellWorkbenchItem workbenchItem)) return null;
        IAEStackInventory config = workbenchItem.getConfigAEInventory(cell);
        if (config == null || index >= config.getSizeInventory()) return null;
        IAEStack<?> marking = config.getAEStackInSlot(index);
        return marking == null ? null : marking.getItemStackForNEI();
    }

    @Override
    default double injectAEPower(double amount, Actionable mode) {
        return amount;
    }

    @Override
    default double getAEMaxPower() {
        return 1.0e12;
    }

    @Override
    default double getAECurrentPower() {
        return controllerOnline() ? getAEMaxPower() : 0;
    }

    @Override
    default boolean isAEPublicPowerStorage() {
        return true;
    }

    @Override
    default AccessRestriction getPowerFlow() {
        return AccessRestriction.READ;
    }

    @Override
    default double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
        return controllerOnline() ? amount : 0;
    }
}
