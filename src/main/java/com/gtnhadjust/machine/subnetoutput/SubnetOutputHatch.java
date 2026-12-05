package com.gtnhadjust.machine.subnetoutput;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;

import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;

import appeng.api.networking.events.MENetworkControllerChange;
import appeng.api.networking.events.MENetworkEventSubscribe;
import appeng.api.util.AECableType;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.common.tileentities.machines.outputme.MTEHatchOutputME;

public class SubnetOutputHatch extends MTEHatchOutputME implements SubnetOutput {

    public SubnetOutputHatch(int id, String name, String translatedName) {
        super(id, name, translatedName);
    }

    private SubnetOutputHatch(String name, int tier, String[] description, ITexture[][][] textures) {
        super(name, tier, description, textures);
    }

    @Override
    public MetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new SubnetOutputHatch(mName, mTier, getDescription(), mTextures);
    }

    @Override
    public AECableType getCableConnectionType(ForgeDirection side) {
        return connectsToAllSides() || side == getBaseMetaTileEntity().getFrontFacing() ? AECableType.DENSE
            : AECableType.NONE;
    }

    @MENetworkEventSubscribe
    public void onSubnetControllerChange(MENetworkControllerChange event) {
        refreshControllerState();
        notifyOutputSpaceChanged();
    }

    @Override
    public boolean isActive() {
        return controllerOnline() && super.isActive();
    }

    @Override
    public long getDefaultCapacity() {
        return Long.MAX_VALUE;
    }

    @Override
    public String[] getDescription() {
        return SubnetOutput.description();
    }

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager sync, UISettings settings) {
        return SubnetOutput.buildUI(this, inventoryHandler, data, sync, settings);
    }

    @Override
    public void onScrewdriverRightClick(ForgeDirection side, EntityPlayer player, float x, float y, float z,
        ItemStack tool) {}

    @Override
    public boolean acceptsConfigCopy() {
        return false;
    }
}
