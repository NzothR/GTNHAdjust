package com.gtnhadjust.mixins.projector;

import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.StructureUtility;
import com.gtnewhorizon.structurelib.structure.adders.IBlockAdder;
import com.gtnhadjust.structurelib.FixedBlockAdderPlacement;

@Mixin(value = StructureUtility.class, remap = false)
public abstract class ProjectorBlockAdderPlacementMixin {

    @Inject(
        method = "ofBlockAdder(Lcom/gtnewhorizon/structurelib/structure/adders/IBlockAdder;Lnet/minecraft/block/Block;I)Lcom/gtnewhorizon/structurelib/structure/IStructureElement;",
        at = @At("RETURN"),
        cancellable = true,
        require = 1)
    private static <T> void gtnhadjust$addPlacementChoices(IBlockAdder<T> adder, Block block, int meta,
        CallbackInfoReturnable<IStructureElement<T>> result) {
        result.setReturnValue(new FixedBlockAdderPlacement<>(result.getReturnValue(), block, meta));
    }
}
