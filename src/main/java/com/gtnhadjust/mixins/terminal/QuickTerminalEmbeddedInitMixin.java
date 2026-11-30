package com.gtnhadjust.mixins.terminal;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(targets = "com.xyp.gtneverreset.client.gui.QuickEncodingTerminalGui$EmbeddedInterfaceTerminal", remap = false)
public abstract class QuickTerminalEmbeddedInitMixin {

    /** The parent window remains the owner of container packets while the embedded view initializes its layout. */
    @WrapMethod(method = "initialize(Lnet/minecraft/client/Minecraft;II)V", require = 1)
    private void gtnhadjust$preserveOpenContainer(Minecraft minecraft, int width, int height,
        Operation<Void> original) {
        EntityPlayer player = minecraft.thePlayer;
        Container openContainer = player.openContainer;
        try {
            original.call(minecraft, width, height);
        } finally {
            player.openContainer = openContainer;
        }
    }
}
