package com.gtnhadjust.machine.jointwireless;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.BlockEvent;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

public final class JointHatchPlacement {

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlace(BlockEvent.PlaceEvent event) {
        EntityPlayer player = event.player;
        if (event.world.isRemote || player == null
            || event.placedBlock != GregTechAPI.sBlockMachines
            || !(event.world.getTileEntity(event.x, event.y, event.z) instanceof IGregTechTileEntity gt)
            || !(gt.getMetaTileEntity() instanceof JointEnergyHatch hatch)
            || hatch.getControllerId() != null) return;

        JointWirelessWorldData data = JointWirelessWorldData.get(event.world);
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
