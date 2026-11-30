package com.gtnhadjust.mixins.projector;

import net.minecraft.block.Block;
import net.minecraft.util.IIcon;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnewhorizon.structurelib.StructureLibAPI;
import com.gtnhadjust.projector.ProjectorBlueprint;

@Mixin(value = StructureLibAPI.class, remap = false)
public abstract class ProjectorHintCaptureMixin {

    @Inject(
        method = "hintParticle(Lnet/minecraft/world/World;IIILnet/minecraft/block/Block;I)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private static void gtnhadjust$captureBlock(World world, int x, int y, int z, Block block, int meta,
        CallbackInfo result) {
        if (ProjectorBlueprint.captureHint(block, meta)) result.cancel();
    }

    @Inject(
        method = "hintParticle(Lnet/minecraft/world/World;III[Lnet/minecraft/util/IIcon;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private static void gtnhadjust$suppressHint(World world, int x, int y, int z, IIcon[] icons, CallbackInfo result) {
        if (ProjectorBlueprint.captureHint(null, 0)) result.cancel();
    }

    @Inject(
        method = "hintParticleTinted(Lnet/minecraft/world/World;IIILnet/minecraft/block/Block;I[S)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private static void gtnhadjust$captureTinted(World world, int x, int y, int z, Block block, int meta, short[] tint,
        CallbackInfo result) {
        if (ProjectorBlueprint.captureHint(block, meta)) result.cancel();
    }

    @Inject(
        method = "hintParticleTinted(Lnet/minecraft/world/World;III[Lnet/minecraft/util/IIcon;[S)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private static void gtnhadjust$suppressTinted(World world, int x, int y, int z, IIcon[] icons, short[] tint,
        CallbackInfo result) {
        if (ProjectorBlueprint.captureHint(null, 0)) result.cancel();
    }
}
