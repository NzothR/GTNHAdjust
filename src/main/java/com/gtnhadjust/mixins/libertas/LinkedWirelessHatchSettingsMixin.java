package com.gtnhadjust.mixins.libertas;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import gregtech.api.enums.GTValues;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.modularui2.GTGuiTextures;
import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;
import neuvillette.libertas.wireless.WirelessControlWorldData.Controller;
import neuvillette.libertas.wireless.WirelessPowerProfile;

@Mixin(value = MTEHatchLinkedWirelessEnergy.class, remap = false)
public abstract class LinkedWirelessHatchSettingsMixin extends MTEHatchEnergy {

    @Unique
    private boolean gtnhadjust$manual;
    @Unique
    private long gtnhadjust$voltage = Long.MAX_VALUE;
    @Unique
    private long gtnhadjust$amperage = Long.MAX_VALUE;

    protected LinkedWirelessHatchSettingsMixin(String name) {
        super(name, 0, null, null);
    }

    @Shadow
    private Controller controller() {
        throw new AssertionError();
    }

    @Shadow
    private WirelessPowerProfile profile() {
        throw new AssertionError();
    }

    @Shadow
    private void refreshProfile() {
        throw new AssertionError();
    }

    // Power detection, the wireless budget and status displays all use the same capped output.
    @Redirect(
        method = { "profile", "getEUVar", "setEUVar", "statusText", "getWailaNBTData" },
        at = @At(
            value = "FIELD",
            target = "Lneuvillette/libertas/wireless/WirelessControlWorldData$Controller;profile:Lneuvillette/libertas/wireless/WirelessPowerProfile;"),
        require = 7)
    private WirelessPowerProfile gtnhadjust$effectiveProfile(Controller controller) {
        WirelessPowerProfile maximum = controller.profile;
        if (!gtnhadjust$manual || !maximum.isEnabled()) return maximum;
        return new WirelessPowerProfile(
            Math.min(gtnhadjust$voltage, maximum.voltage),
            Math.min(gtnhadjust$amperage, maximum.amperage));
    }

    @Inject(method = "saveNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$saveLimits(NBTTagCompound tag, CallbackInfo ci) {
        if (!gtnhadjust$manual) return;
        NBTTagCompound limits = new NBTTagCompound();
        limits.setLong("Voltage", gtnhadjust$voltage);
        limits.setLong("Amperage", gtnhadjust$amperage);
        tag.setTag("GTNHAdjustLinkedPower", limits);
    }

    @Inject(method = "loadNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$loadLimits(NBTTagCompound tag, CallbackInfo ci) {
        gtnhadjust$manual = tag.hasKey("GTNHAdjustLinkedPower", 10);
        NBTTagCompound limits = tag.getCompoundTag("GTNHAdjustLinkedPower");
        gtnhadjust$voltage = gtnhadjust$manual ? Math.max(1, limits.getLong("Voltage")) : Long.MAX_VALUE;
        gtnhadjust$amperage = gtnhadjust$manual ? Math.max(1, limits.getLong("Amperage")) : Long.MAX_VALUE;
    }

    @Override
    public boolean onRightclick(IGregTechTileEntity base, EntityPlayer player) {
        if (base.isServerSide() && base.isUseableByPlayer(player)) openGui(player);
        return true;
    }

    @Override
    protected boolean forceUseMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings uiSettings) {
        BooleanSyncValue automatic = new BooleanSyncValue(
            () -> !gtnhadjust$manual,
            value -> gtnhadjust$setAutomatic(data, value)).allowC2S();
        BooleanSyncValue online = new BooleanSyncValue(() -> profile().isEnabled());
        syncManager.syncValue("online", online);
        StringSyncValue voltage = new StringSyncValue(
            () -> Long.toString(profile().voltage),
            value -> gtnhadjust$setLimit(data, value, true)).allowC2S();
        StringSyncValue amperage = new StringSyncValue(
            () -> Long.toString(profile().amperage),
            value -> gtnhadjust$setLimit(data, value, false)).allowC2S();

        return ModularPanel.defaultPanel("gtnhadjust:linked_wireless_energy", 230, 89)
            .child(
                IKey.lang("gt.blockmachines.hatch.linkedwirelessenergy.name")
                    .asWidget()
                    .pos(8, 7))
            .child(
                new ToggleButton().value(automatic)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                    .pos(8, 22)
                    .size(14, 14))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.sync")
                    .asWidget()
                    .pos(27, 24))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.voltage")
                    .asWidget()
                    .pos(8, 45))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.amperage")
                    .asWidget()
                    .pos(8, 65))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(voltage)
                    .pos(118, 42)
                    .size(104, 15)
                    .setEnabledIf(widget -> !automatic.getBoolValue() && online.getBoolValue()))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(amperage)
                    .pos(118, 62)
                    .size(104, 15)
                    .setEnabledIf(widget -> !automatic.getBoolValue() && online.getBoolValue()))
            .child(
                IKey.dynamic(voltage::getValue)
                    .asWidget()
                    .pos(120, 45)
                    .setEnabledIf(widget -> automatic.getBoolValue() || !online.getBoolValue()))
            .child(
                IKey.dynamic(amperage::getValue)
                    .asWidget()
                    .pos(120, 65)
                    .setEnabledIf(widget -> automatic.getBoolValue() || !online.getBoolValue()));
    }

    @Unique
    private void gtnhadjust$setAutomatic(PosGuiData data, boolean automatic) {
        if (data.isClient() || automatic != gtnhadjust$manual
            || !getBaseMetaTileEntity().isUseableByPlayer(data.getPlayer())) return;
        WirelessPowerProfile current = profile();
        gtnhadjust$voltage = current.isEnabled() ? current.voltage : Long.MAX_VALUE;
        gtnhadjust$amperage = current.isEnabled() ? current.amperage : Long.MAX_VALUE;
        gtnhadjust$manual = !automatic;
        markDirty();
        refreshProfile();
    }

    @Unique
    private void gtnhadjust$setLimit(PosGuiData data, String text, boolean voltage) {
        if (data.isClient() || !gtnhadjust$manual || !getBaseMetaTileEntity().isUseableByPlayer(data.getPlayer()))
            return;
        Controller center = controller();
        if (center == null || !center.profile.isEnabled()) return;
        long maximum = voltage ? center.profile.voltage : center.profile.amperage;
        long limit = gtnhadjust$parseLimit(text.trim(), voltage, maximum);
        if (limit <= 0) return;
        if (voltage) gtnhadjust$voltage = limit;
        else gtnhadjust$amperage = limit;
        markDirty();
        refreshProfile();
    }

    @Unique
    private static long gtnhadjust$parseLimit(String text, boolean voltage, long maximum) {
        if (voltage) {
            for (int tier = 0; tier < GTValues.VN.length && tier < GTValues.V.length; tier++) {
                if (GTValues.VN[tier].equalsIgnoreCase(text)) return Math.min(maximum, GTValues.V[tier]);
            }
        }
        if (!text.matches("[0-9]{1,24}")) return 0;
        try {
            return Math.min(maximum, Long.parseLong(text));
        } catch (NumberFormatException e) {
            return maximum;
        }
    }
}
