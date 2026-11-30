package com.gtnhadjust.mixins.gtnl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.Widget;
import com.science.gtnl.common.gui.modularui.multiblock.SteamGreenhouseModuleGui;
import com.science.gtnl.common.machine.multiblock.module.steamElevator.SteamGreenhouseModule;

@Mixin(value = SteamGreenhouseModuleGui.class, remap = false)
public abstract class SteamGreenhouseGuiMixin {

    /** Build the insertion widget in seed view even if capacity has yet to sync. */
    @Redirect(
        method = "createCropInventoryWidget",
        at = @At(
            value = "INVOKE",
            target = "Lcom/science/gtnl/common/machine/multiblock/module/steamElevator/SteamGreenhouseModule;getMaxSeedCount()I"),
        require = 1)
    private int gtnhadjust$buildInsertionSlot(SteamGreenhouseModule machine) {
        return Integer.MAX_VALUE;
    }

    /** Uses the server's synchronized capacity and seed count to show or hide the slot. */
    @Inject(method = "createInsertionSlotButton", at = @At("RETURN"), require = 1)
    private void gtnhadjust$syncInsertionSlot(PanelSyncManager sync, CallbackInfoReturnable<IWidget> result) {
        IntSyncValue capacity = sync.findSyncHandler("steamGreenhouseMaxSeedCount", IntSyncValue.class);
        IntSyncValue seeds = sync.findSyncHandler("steamGreenhouseUsedSeedCount", IntSyncValue.class);
        ((Widget<?>) result.getReturnValue()).setEnabledIf(widget -> seeds.getIntValue() < capacity.getIntValue());
    }
}
