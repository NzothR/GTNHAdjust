package com.gtnhadjust.mixins.projector;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.StructureUtility;
import com.gtnhadjust.projector.FixedProjectorBlock;

@Mixin(value = StructureUtility.class, remap = false)
public abstract class ProjectorFixedBlockMixin {

    /** Captures the acceptance block, not the possibly different creative or preview block. */
    @Inject(
        method = "ofBlock(Lnet/minecraft/block/Block;ILnet/minecraft/block/Block;I)Lcom/gtnewhorizon/structurelib/structure/IStructureElement;",
        at = @At("RETURN"),
        require = 1)
    private static void gtnhadjust$captureFixedBlock(Block block, int meta, Block hint, int hintMeta,
        CallbackInfoReturnable<IStructureElement<?>> cir) {
        if (block != Blocks.air) FixedProjectorBlock.register(cir.getReturnValue(), block, meta);
    }
}
