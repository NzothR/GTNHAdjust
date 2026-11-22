package com.gtnhadjust.mixins.gtnr;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xyp.gtneverreset.common.terminal.WirelessTerminalSession;

@Pseudo
@Mixin(targets = "com.asdflj.ae2thing.loader.KeybindLoader", remap = false)
public abstract class Ae2ThingTerminalPickBlockMixin {

    /** Defer to GTNR's own handler if the player has its dual-interface terminal. */
    @Inject(
        method = "getTargetBlock(Lnet/minecraft/client/Minecraft;)Lnet/minecraft/item/ItemStack;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0)
    private static void gtnhadjust$preferDualTerminal(Minecraft client, CallbackInfoReturnable<ItemStack> callback) {
        if (client.thePlayer != null && WirelessTerminalSession.findDualInterfaceTerminal(client.thePlayer) >= 0)
            callback.setReturnValue(null);
    }
}
