package com.gtnhadjust.mixins.projector;

import java.util.function.Consumer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IChatComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IItemSource;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;

@Mixin(value = AutoPlaceEnvironment.class, remap = false)
public interface ProjectorPlacementEnvironment {

    @Invoker("<init>")
    static AutoPlaceEnvironment gtnhadjust$create(IItemSource source, EntityPlayer player,
        Consumer<IChatComponent> messages, IStructureDefinition<?> definition, String piece, ExtendedFacing facing,
        int[] offset, int[] baseOffset) {
        throw new AssertionError();
    }
}
