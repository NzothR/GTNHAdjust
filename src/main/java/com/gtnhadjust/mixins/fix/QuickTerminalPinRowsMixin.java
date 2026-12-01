package com.gtnhadjust.mixins.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.client.gui.QuickEncodingTerminalGui;

import appeng.api.config.PinsRows;
import appeng.core.sync.packets.PacketPinsUpdate;
import appeng.helpers.IPinsHandler;

@Mixin(value = PacketPinsUpdate.class, remap = false)
public abstract class QuickTerminalPinRowsMixin {

    /** The combined terminal applies its six-column row settings from GTNR's container sync. */
    @WrapOperation(
        method = "clientPacketData",
        at = @At(
            value = "INVOKE",
            target = "Lappeng/helpers/IPinsHandler;setPinsRows(Lappeng/api/config/PinsRows;Lappeng/api/config/PinsRows;)V"),
        require = 1)
    private void gtnhadjust$keepTerminalPinLayout(IPinsHandler terminal, PinsRows crafting, PinsRows player,
        Operation<Void> original) {
        if (!(terminal instanceof QuickEncodingTerminalGui)) original.call(terminal, crafting, player);
    }
}
