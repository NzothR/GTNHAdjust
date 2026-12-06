package com.gtnhadjust.machine.jointwireless;

import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiData;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiFactory;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.ModularScreen;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.modularui2.GTGuiThemes;
import gregtech.api.modularui2.GTModularScreen;
import gregtech.common.misc.spaceprojects.SpaceProjectManager;

/** Records a controller and applies a reusable power preset to joint energy hatches. */
public class JointWirelessConfigurator extends Item implements IGuiHolder<PlayerInventoryGuiData> {

    private static final String LINK_TAG = "WirelessController";

    public JointWirelessConfigurator() {
        setCreativeTab(GregTechAPI.TAB_GREGTECH);
        setUnlocalizedName("jointWirelessConfigurator");
        setTextureName("gtnhadjust:wireless_configuration_card_icon");
        setMaxStackSize(1);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player.isSneaking() && !world.isRemote && player.getHeldItem() == stack)
            PlayerInventoryGuiFactory.INSTANCE.openFromMainHand(player);
        return stack;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        TileEntity tile = world.getTileEntity(x, y, z);
        boolean centerTarget = tile instanceof JointWirelessControlCenterTile;
        boolean hatchTarget = tile instanceof IGregTechTileEntity gt
            && gt.getMetaTileEntity() instanceof JointEnergyHatch;
        if (!centerTarget && !hatchTarget) return false;
        // Forge runs onItemUseFirst on the server; let the normal client item-use path send the interaction packet.
        if (world.isRemote) return false;
        if (!player.canPlayerEdit(x, y, z, side, stack)) return true;
        if (tile instanceof JointWirelessControlCenterTile center) {
            if (!player.isSneaking()) {
                player.addChatMessage(new ChatComponentTranslation("msg.gtnhadjust.jointwireless.sneak"));
            } else if (!center.canConfigure(player) || center.getControllerId() == null) {
                player.addChatMessage(new ChatComponentTranslation("msg.gtnhadjust.jointwireless.denied"));
            } else {
                center.publish();
                NBTTagCompound link = new NBTTagCompound();
                link.setString(
                    "Id",
                    center.getControllerId()
                        .toString());
                link.setInteger("Dimension", world.provider.dimensionId);
                link.setInteger("X", x);
                link.setInteger("Y", y);
                link.setInteger("Z", z);
                stack.setTagInfo(LINK_TAG, link);
                player.inventory.markDirty();
                player.addChatMessage(new ChatComponentTranslation("msg.gtnhadjust.jointwireless.selected", x, y, z));
            }
            return true;
        }
        IGregTechTileEntity gt = (IGregTechTileEntity) tile;
        JointEnergyHatch hatch = (JointEnergyHatch) gt.getMetaTileEntity();
        applyToHatch(stack, player, world, gt, hatch);
        return true;
    }

    private static void applyToHatch(ItemStack stack, EntityPlayer player, World world, IGregTechTileEntity gt,
        JointEnergyHatch hatch) {
        JointWirelessWorldData data = JointWirelessWorldData.get(world);
        UUID id = hatch.getControllerId();
        JointWirelessWorldData.Controller controller = data == null ? null : data.find(id);
        boolean alreadyConnected = controller != null;
        if (!alreadyConnected && data != null) {
            id = getControllerId(stack);
            controller = data.find(id);
        }
        String message;
        if (controller == null) {
            message = "missing";
        } else if (!gt.isUseableByPlayer(player) || !canUseGrid(player, controller)) {
            message = "denied";
        } else {
            hatch.applyConfigurator(id, ConfiguratorSettings.read(stack));
            message = alreadyConnected ? "applied" : "connected";
        }
        player.addChatMessage(new ChatComponentTranslation("msg.gtnhadjust.jointwireless." + message));
    }

    static boolean canUseGrid(EntityPlayer player, JointWirelessWorldData.Controller controller) {
        return controller != null && SpaceProjectManager.getLeader(controller.owner)
            .equals(SpaceProjectManager.getLeader(player.getUniqueID()));
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        // A handled block click keeps the client from also sending an air-use packet.
        if (player.isSneaking()) return true;
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile instanceof JointWirelessControlCenterTile
            || (tile instanceof IGregTechTileEntity gt && gt.getMetaTileEntity() instanceof JointEnergyHatch);
    }

    @Override
    public ModularPanel buildUI(PlayerInventoryGuiData data, PanelSyncManager syncManager, UISettings uiSettings) {
        return JointWirelessConfiguratorGui.build(data, syncManager);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public ModularScreen createScreen(PlayerInventoryGuiData data, ModularPanel mainPanel) {
        return new GTModularScreen(mainPanel, GTGuiThemes.STANDARD);
    }

    public static UUID getControllerId(ItemStack stack) {
        return stack != null && stack.hasTagCompound() ? JointWirelessWorldData.readUuid(
            stack.getTagCompound()
                .getCompoundTag(LINK_TAG),
            "Id") : null;
    }

    @Override
    public void addInformation(ItemStack stack, EntityPlayer player, List tooltip, boolean advanced) {
        tooltip.add(StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.card.select"));
        tooltip.add(StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.card.connect"));
        tooltip.add(StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.card.settings"));
        tooltip.add(StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.card.display"));
        UUID id = getControllerId(stack);
        if (id == null) {
            tooltip.add(StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.card.empty"));
        } else {
            NBTTagCompound link = stack.getTagCompound()
                .getCompoundTag(LINK_TAG);
            tooltip.add(
                StatCollector.translateToLocalFormatted(
                    "tooltip.gtnhadjust.jointwireless.card.location",
                    link.getInteger("Dimension"),
                    link.getInteger("X"),
                    link.getInteger("Y"),
                    link.getInteger("Z")));
            if (advanced) tooltip.add(id.toString());
        }
    }
}
