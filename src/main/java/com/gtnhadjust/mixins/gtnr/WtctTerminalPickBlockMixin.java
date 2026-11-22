package com.gtnhadjust.mixins.gtnr;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.xyp.gtneverreset.common.terminal.WirelessTerminalSession;

@Pseudo
@Mixin(targets = "com.asdflj.wtct.loader.KeybindLoader", remap = false)
public abstract class WtctTerminalPickBlockMixin {

    /** Preserve GTNR's WTCT behavior when the shared upstream mixin has been replaced. */
    @Inject(
        method = "getTargetBlock(Lnet/minecraft/world/World;Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0)
    private static void gtnhadjust$preferDualTerminal(World world, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> callback) {
        if (WirelessTerminalSession.findDualInterfaceTerminal(player) >= 0) callback.setReturnValue(null);
    }
}
