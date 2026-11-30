package com.gtnhadjust.structurelib;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.IStructureElement.BlocksToPlace;
import com.gtnewhorizon.structurelib.structure.IStructureElement.PlaceResult;
import com.gtnhadjust.GTNHAdjust;

/** Places explicitly identified source-fluid structure elements using player or wireless AE supplies. */
public final class HologramFluidPlacement {

    private static final int SOURCE_AMOUNT = 1000;

    private HologramFluidPlacement() {}

    public static <T> Fluid fluid(IStructureElement<T> element, T controller, World world, int x, int y, int z,
        ItemStack trigger, AutoPlaceEnvironment env) {
        BlocksToPlace candidates = element.getBlocksToPlace(controller, world, x, y, z, trigger, env);
        if (candidates == null || candidates.getStacks() == null
            || !candidates.getStacks()
                .iterator()
                .hasNext()) {
            var hint = com.gtnhadjust.projector.ProjectorBlueprint.hint(element, controller, world, x, y, z, trigger);
            return hint.block == null || hint.meta != 0 ? null : fluidFor(hint.block);
        }
        Fluid fluid = null;
        for (ItemStack candidate : candidates.getStacks()) {
            if (candidate == null || candidate.getItem() == null || candidate.getItemDamage() != 0) return null;
            Fluid next = fluidFor(Block.getBlockFromItem(candidate.getItem()));
            if (next == null || next.getBlock() == null || (fluid != null && fluid != next)) return null;
            fluid = next;
        }
        return fluid;
    }

    private static Fluid fluidFor(Block block) {
        if (block == Blocks.water || block == Blocks.flowing_water) return FluidRegistry.WATER;
        if (block == Blocks.lava || block == Blocks.flowing_lava) return FluidRegistry.LAVA;
        return FluidRegistry.lookupFluidForBlock(block);
    }

    public static <T> PlaceResult tryPlace(IStructureElement<T> element, T controller, World world, int x, int y, int z,
        ItemStack trigger, AutoPlaceEnvironment env) {
        if (!(env.getActor() instanceof EntityPlayerMP player) || !world.blockExists(x, y, z)) return null;
        Fluid fluid = fluid(element, controller, world, x, y, z, trigger, env);
        if (fluid == null) return null;
        Block existing = world.getBlock(x, y, z);
        if (fluidFor(existing) == fluid && world.getBlockMetadata(x, y, z) == 0) return PlaceResult.SKIP;
        // Flowing copies of the requested fluid may occupy later structure positions.
        boolean sameFlow = (fluid == FluidRegistry.WATER && existing == Blocks.flowing_water)
            || (fluid == FluidRegistry.LAVA && existing == Blocks.flowing_lava)
            || (fluidFor(existing) == fluid && world.getBlockMetadata(x, y, z) != 0);
        if ((!world.isAirBlock(x, y, z) && !sameFlow) || world.getTileEntity(x, y, z) != null)
            return PlaceResult.REJECT;
        if (!world.canMineBlock(player, x, y, z)
            || !player.canPlayerEdit(x, y, z, ForgeDirection.UP.ordinal(), trigger)) return PlaceResult.REJECT;
        if (fluid == FluidRegistry.WATER && world.provider.isHellWorld) return PlaceResult.REJECT;
        FluidStack wanted = new FluidStack(fluid, SOURCE_AMOUNT);
        if (!com.gtnhadjust.projector.ProjectorFluids.take(player, wanted, true)) {
            env.getChatter()
                .accept(new ChatComponentText("[全息投影仪] 缺少流体：" + fluid.getLocalizedName(wanted) + " (1000 mB)"));
            if (GTNHAdjust.debug)
                GTNHAdjust.LOG.info("[hologram] missing fluid {} at {},{},{}", fluid.getName(), x, y, z);
            return PlaceResult.REJECT;
        }
        BlockSnapshot before = BlockSnapshot.getBlockSnapshot(world, x, y, z);
        if (!world.setBlock(x, y, z, fluid.getBlock(), 0, 3)) return PlaceResult.REJECT;
        if (ForgeEventFactory.onPlayerBlockPlace(player, before, ForgeDirection.UP)
            .isCanceled()) {
            before.restore(true, false);
            return PlaceResult.REJECT;
        }
        if (!com.gtnhadjust.projector.ProjectorFluids.take(player, wanted, false)) {
            before.restore(true, false);
            return PlaceResult.REJECT;
        }
        return PlaceResult.ACCEPT;
    }

}
