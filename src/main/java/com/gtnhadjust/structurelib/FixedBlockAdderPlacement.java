package com.gtnhadjust.structurelib;

import java.util.function.Consumer;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;

import com.gtnewhorizon.structurelib.StructureLibAPI;
import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IItemSource;
import com.gtnewhorizon.structurelib.structure.IStructureElement;

/** Exposes the same concrete block that the legacy block adder places. */
public final class FixedBlockAdderPlacement<T> implements IStructureElement<T> {

    private final IStructureElement<T> delegate;
    private final Block block;
    private final int meta;

    public FixedBlockAdderPlacement(IStructureElement<T> delegate, Block block, int meta) {
        this.delegate = delegate;
        this.block = block;
        this.meta = meta;
    }

    @Override
    public boolean couldBeValid(T machine, World world, int x, int y, int z, ItemStack trigger) {
        return delegate.couldBeValid(machine, world, x, y, z, trigger);
    }

    @Override
    public boolean check(T machine, World world, int x, int y, int z) {
        return delegate.check(machine, world, x, y, z);
    }

    @Override
    public boolean spawnHint(T machine, World world, int x, int y, int z, ItemStack trigger) {
        return delegate.spawnHint(machine, world, x, y, z, trigger);
    }

    @Override
    public boolean placeBlock(T machine, World world, int x, int y, int z, ItemStack trigger) {
        return delegate.placeBlock(machine, world, x, y, z, trigger);
    }

    @Override
    public PlaceResult survivalPlaceBlock(T machine, World world, int x, int y, int z, ItemStack trigger,
        AutoPlaceEnvironment env) {
        return delegate.survivalPlaceBlock(machine, world, x, y, z, trigger, env);
    }

    @Deprecated
    @Override
    public PlaceResult survivalPlaceBlock(T machine, World world, int x, int y, int z, ItemStack trigger,
        IItemSource source, EntityPlayerMP actor, Consumer<IChatComponent> chatter) {
        return delegate.survivalPlaceBlock(machine, world, x, y, z, trigger, source, actor, chatter);
    }

    @Override
    public BlocksToPlace getBlocksToPlace(T machine, World world, int x, int y, int z, ItemStack trigger,
        AutoPlaceEnvironment env) {
        if (block == StructureLibAPI.getBlockHint() || !(Item.getItemFromBlock(block) instanceof ItemBlock))
            return null;
        return BlocksToPlace.create(block, meta);
    }
}
