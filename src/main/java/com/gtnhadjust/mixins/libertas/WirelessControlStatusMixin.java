package com.gtnhadjust.mixins.libertas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import neuvillette.libertas.gui.GuiWirelessControlCenter;

@Mixin(value = GuiWirelessControlCenter.class, remap = false)
public class WirelessControlStatusMixin {

    @ModifyConstant(method = "statusText", constant = @Constant(stringValue = "libertas.wireless.paused"), require = 1)
    private static String gtnhadjust$pausedStatus(String key) {
        return "gtnhadjust.libertas.wireless.paused";
    }
}
