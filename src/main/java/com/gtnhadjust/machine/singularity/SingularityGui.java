package com.gtnhadjust.machine.singularity;

import java.util.Collections;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.GenericListSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ListWidget;

import gregtech.common.gui.modularui.multiblock.base.MTEMultiBlockBaseGui;

final class SingularityGui extends MTEMultiBlockBaseGui<Singularity> {

    private static final String POWER = "singularityRequiredPower";
    private static final String PRODUCT_KINDS = "singularityProductKinds";

    SingularityGui(Singularity machine) {
        super(machine);
    }

    @Override
    protected void registerSyncValues(PanelSyncManager sync) {
        super.registerSyncValues(sync);
        // GT registers the list syncers even with its recipe detail widgets disabled.
        sync.syncValue(
            "itemOutput",
            new GenericListSyncHandler<ItemStack>(
                Collections::emptyList,
                ignored -> {},
                NetworkUtils::readItemStack,
                NetworkUtils::writeItemStack,
                ItemStack::areItemStacksEqual,
                ItemStack::copy));
        sync.syncValue(
            "fluidOutput",
            new GenericListSyncHandler<FluidStack>(
                Collections::emptyList,
                ignored -> {},
                NetworkUtils::readFluidStack,
                NetworkUtils::writeFluidStack,
                FluidStack::equals,
                FluidStack::copy));
        sync.syncValue(POWER, new LongSyncValue(multiblock::requiredPower));
        sync.syncValue(PRODUCT_KINDS, new IntSyncValue(multiblock::productKinds));
    }

    @Override
    protected ListWidget<IWidget, ?> createTerminalTextWidget(PanelSyncManager sync, ModularPanel parent) {
        IntSyncValue duration = sync.findSyncHandler("maxProgressTime", IntSyncValue.class);
        IntSyncValue kinds = sync.findSyncHandler(PRODUCT_KINDS, IntSyncValue.class);
        LongSyncValue power = sync.findSyncHandler(POWER, LongSyncValue.class);
        return super.createTerminalTextWidget(sync, parent)
            .child(
                IKey.dynamic(multiblock::generateCurrentRecipeInfoString)
                    .asWidget()
                    .fullWidth()
                    .marginBottom(2)
                    .setEnabledIf(widget -> duration.getIntValue() > 0))
            .child(
                IKey.dynamic(() -> Singularity.productKindsText(kinds.getIntValue()))
                    .asWidget()
                    .fullWidth()
                    .marginBottom(2)
                    .setEnabledIf(widget -> kinds.getIntValue() > 0))
            .child(
                IKey.dynamic(() -> Singularity.powerText(power.getLongValue()))
                    .asWidget()
                    .fullWidth()
                    .marginBottom(2)
                    .setEnabledIf(widget -> power.getLongValue() > 0));
    }
}
