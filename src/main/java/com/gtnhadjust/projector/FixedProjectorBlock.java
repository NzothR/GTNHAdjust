package com.gtnhadjust.projector;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.block.Block;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;

import com.gtnewhorizon.structurelib.structure.ICustomBlockSetting;
import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.IStructureElement.BlocksToPlace;

/** Exact body blocks whose acceptance rule comes from StructureLib's fixed-block factory. */
public final class FixedProjectorBlock {

    private static final Map<IStructureElement<?>, FixedProjectorBlock> DEFINITIONS = new WeakHashMap<>();

    private final Block block;
    private final int meta;

    private FixedProjectorBlock(Block block, int meta) {
        this.block = block;
        this.meta = meta;
    }

    public static synchronized void register(IStructureElement<?> element, Block block, int meta) {
        if (!(block instanceof ICustomBlockSetting) && !block.hasTileEntity(meta)
            && !block.getMaterial()
                .isLiquid())
            DEFINITIONS.put(element, new FixedProjectorBlock(block, meta));
    }

    static synchronized FixedProjectorBlock of(IStructureElement<?> element) {
        return DEFINITIONS.get(element);
    }

    ItemStack material() {
        ItemStack stack = ProjectorBlueprint.first(BlocksToPlace.create(block, meta));
        return stack != null && stack.getItem() instanceof ItemBlock ? stack : null;
    }

    boolean matches(Block current, World world, ChunkCoordinates pos) {
        return current == block && block.getDamageValue(world, pos.posX, pos.posY, pos.posZ) == meta;
    }
}
