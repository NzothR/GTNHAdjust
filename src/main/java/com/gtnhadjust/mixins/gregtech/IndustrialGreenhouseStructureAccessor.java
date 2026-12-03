package com.gtnhadjust.mixins.gregtech;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import kubatech.tileentity.gregtech.multiblock.MTEExtremeIndustrialGreenhouse;

@Mixin(value = MTEExtremeIndustrialGreenhouse.class, remap = false)
public interface IndustrialGreenhouseStructureAccessor {

    /** Reads the installed KubaTech greenhouse's current structure layout. */
    @Accessor("STRUCTURE_MAIN")
    static String[][] gtnhadjust$getMainStructure() {
        throw new AssertionError();
    }
}
