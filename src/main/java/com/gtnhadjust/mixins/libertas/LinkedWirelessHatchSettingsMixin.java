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
import com.cleanroommc.modularui.value.sync.InteractionSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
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
    private boolean gtnhadjust$manualVoltage;
    @Unique
    private boolean gtnhadjust$manualAmperage;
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
        if ((!gtnhadjust$manualVoltage && !gtnhadjust$manualAmperage) || !maximum.isEnabled()) return maximum;
        return new WirelessPowerProfile(
            gtnhadjust$manualVoltage ? Math.min(gtnhadjust$voltage, maximum.voltage) : maximum.voltage,
            gtnhadjust$manualAmperage ? Math.min(gtnhadjust$amperage, maximum.amperage) : maximum.amperage);
    }

    @Inject(method = "saveNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$saveLimits(NBTTagCompound tag, CallbackInfo ci) {
        if (!gtnhadjust$manualVoltage && !gtnhadjust$manualAmperage) {
            tag.removeTag("GTNHAdjustLinkedPower");
            return;
        }
        NBTTagCompound limits = new NBTTagCompound();
        limits.setBoolean("ManualVoltage", gtnhadjust$manualVoltage);
        limits.setBoolean("ManualAmperage", gtnhadjust$manualAmperage);
        limits.setLong("Voltage", gtnhadjust$voltage);
        limits.setLong("Amperage", gtnhadjust$amperage);
        tag.setTag("GTNHAdjustLinkedPower", limits);
    }

    @Inject(method = "loadNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$loadLimits(NBTTagCompound tag, CallbackInfo ci) {
        NBTTagCompound limits = tag.getCompoundTag("GTNHAdjustLinkedPower");
        gtnhadjust$manualVoltage = limits.getBoolean("ManualVoltage");
        // The old compound was present only in manual mode. Migrate its amperage and resume voltage sync.
        gtnhadjust$manualAmperage = limits.hasKey("ManualAmperage") ? limits.getBoolean("ManualAmperage")
            : tag.hasKey("GTNHAdjustLinkedPower", 10);
        gtnhadjust$voltage = gtnhadjust$manualVoltage ? Math.max(1, limits.getLong("Voltage")) : Long.MAX_VALUE;
        gtnhadjust$amperage = gtnhadjust$manualAmperage ? Math.max(1, limits.getLong("Amperage")) : Long.MAX_VALUE;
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
        BooleanSyncValue syncVoltage = new BooleanSyncValue(
            () -> !gtnhadjust$manualVoltage,
            value -> gtnhadjust$setAutomatic(data, value, true)).allowC2S();
        BooleanSyncValue syncAmperage = new BooleanSyncValue(
            () -> !gtnhadjust$manualAmperage,
            value -> gtnhadjust$setAutomatic(data, value, false)).allowC2S();
        BooleanSyncValue online = new BooleanSyncValue(() -> {
            Controller center = controller();
            return center != null && center.profile.isEnabled();
        });
        syncManager.syncValue("online", online);
        StringSyncValue voltage = new StringSyncValue(
            () -> Long.toString(profile().voltage),
            value -> gtnhadjust$setLimit(data, value, true)).allowC2S();
        StringSyncValue amperage = new StringSyncValue(
            () -> Long.toString(profile().amperage),
            value -> gtnhadjust$setLimit(data, value, false)).allowC2S();

        return ModularPanel.defaultPanel("gtnhadjust:linked_wireless_energy", 254, 106)
            .child(
                IKey.lang("gt.blockmachines.hatch.linkedwirelessenergy.name")
                    .asWidget()
                    .pos(8, 7))
            .child(
                new ToggleButton().value(syncVoltage)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                    .pos(8, 22)
                    .size(14, 14))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.sync_voltage")
                    .asWidget()
                    .pos(27, 24))
            .child(
                new ToggleButton().value(syncAmperage)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                    .pos(8, 41)
                    .size(14, 14))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.sync_amperage")
                    .asWidget()
                    .pos(27, 43))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.voltage")
                    .asWidget()
                    .pos(8, 64))
            .child(
                IKey.lang("gtnhadjust.libertas.linked.amperage")
                    .asWidget()
                    .pos(8, 84))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(voltage)
                    .pos(106, 61)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(amperage)
                    .pos(106, 81)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncAmperage.getBoolValue() && online.getBoolValue()))
            .child(
                IKey.dynamic(voltage::getValue)
                    .asWidget()
                    .pos(108, 64)
                    .setEnabledIf(widget -> syncVoltage.getBoolValue() || !online.getBoolValue()))
            .child(
                IKey.dynamic(amperage::getValue)
                    .asWidget()
                    .pos(108, 84)
                    .setEnabledIf(widget -> syncAmperage.getBoolValue() || !online.getBoolValue()))
            .child(
                gtnhadjust$voltageButton(data, false, 202)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()))
            .child(
                gtnhadjust$voltageButton(data, true, 225)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()));
    }

    @Unique
    private ButtonWidget<?> gtnhadjust$voltageButton(PosGuiData data, boolean increase, int x) {
        return new ButtonWidget<>().overlay(IKey.str(increase ? "×4" : "÷4"))
            .pos(x, 61)
            .size(21, 15)
            .syncHandler(new InteractionSyncHandler().setOnMousePressed(click -> {
                if (!gtnhadjust$canEdit(data) || !gtnhadjust$manualVoltage) return;
                Controller center = controller();
                if (center == null || !center.profile.isEnabled()) return;
                long maximum = center.profile.voltage;
                long current = Math.min(gtnhadjust$voltage, maximum);
                long next = increase ? (current > maximum / 4 ? maximum : current * 4) : Math.max(1, current / 4);
                gtnhadjust$storeLimit(next, true);
            }));
    }

    @Unique
    private boolean gtnhadjust$canEdit(PosGuiData data) {
        return !data.isClient() && getBaseMetaTileEntity().isUseableByPlayer(data.getPlayer());
    }

    @Unique
    private void gtnhadjust$setAutomatic(PosGuiData data, boolean automatic, boolean voltage) {
        if (!gtnhadjust$canEdit(data) || automatic != (voltage ? gtnhadjust$manualVoltage : gtnhadjust$manualAmperage))
            return;
        WirelessPowerProfile current = profile();
        if (voltage) {
            gtnhadjust$manualVoltage = !automatic;
            gtnhadjust$voltage = current.isEnabled() ? current.voltage : Long.MAX_VALUE;
        } else {
            gtnhadjust$manualAmperage = !automatic;
            gtnhadjust$amperage = current.isEnabled() ? current.amperage : Long.MAX_VALUE;
        }
        markDirty();
        refreshProfile();
    }

    @Unique
    private void gtnhadjust$setLimit(PosGuiData data, String text, boolean voltage) {
        if (!gtnhadjust$canEdit(data) || !(voltage ? gtnhadjust$manualVoltage : gtnhadjust$manualAmperage)) return;
        Controller center = controller();
        if (center == null || !center.profile.isEnabled()) return;
        long maximum = voltage ? center.profile.voltage : center.profile.amperage;
        long limit = gtnhadjust$parseLimit(text.trim(), voltage, maximum);
        if (limit > 0) gtnhadjust$storeLimit(limit, voltage);
    }

    @Unique
    private void gtnhadjust$storeLimit(long limit, boolean voltage) {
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
