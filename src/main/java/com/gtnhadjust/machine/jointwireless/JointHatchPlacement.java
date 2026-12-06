package com.gtnhadjust.machine.jointwireless;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

public final class JointHatchPlacement {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlace(BlockEvent.PlaceEvent event) {
        if (event.world.isRemote || event.player == null) return;
        if (event instanceof BlockEvent.MultiPlaceEvent multi) {
            for (BlockSnapshot snapshot : multi.getReplacedBlockSnapshots()) {
                configurePlacedHatch(event.player, event.world, snapshot.x, snapshot.y, snapshot.z);
            }
        } else if (event.placedBlock == GregTechAPI.sBlockMachines) {
            configurePlacedHatch(event.player, event.world, event.x, event.y, event.z);
        }
    }

    public static void configurePlacedHatch(EntityPlayer player, World world, int x, int y, int z) {
        if (world.isRemote || player == null
            || world.getBlock(x, y, z) != GregTechAPI.sBlockMachines
            || !(world.getTileEntity(x, y, z) instanceof IGregTechTileEntity gt)
            || !(gt.getMetaTileEntity() instanceof JointEnergyHatch hatch)
            || hatch.getControllerId() != null) return;

        JointWirelessWorldData data = JointWirelessWorldData.get(world);
        if (data == null) return;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == null || !(stack.getItem() instanceof JointWirelessConfigurator)) continue;
            ConfiguratorSettings settings = ConfiguratorSettings.read(stack);
            if (!settings.autoConnect()) continue;
            UUID id = JointWirelessConfigurator.getControllerId(stack);
            if (!JointWirelessConfigurator.canUseGrid(player, data.find(id))) continue;
            hatch.applyConfigurator(id, settings);
            return;
        }
    }
}
