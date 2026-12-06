package com.gtnhadjust.machine.jointwireless;

import java.util.function.Consumer;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.modularui2.GTWidgetThemes;

final class JointWirelessConfiguratorGui {

    private JointWirelessConfiguratorGui() {}

    static ModularPanel build(PlayerInventoryGuiData data, PanelSyncManager syncManager) {
        BooleanSyncValue syncVoltage = new BooleanSyncValue(
            () -> ConfiguratorSettings.read(data.getUsedItemStack())
                .syncVoltage(),
            sync -> edit(data, tag -> tag.setBoolean(ConfiguratorSettings.MANUAL_VOLTAGE, !sync))).allowC2S();
        BooleanSyncValue syncAmperage = new BooleanSyncValue(
            () -> ConfiguratorSettings.read(data.getUsedItemStack())
                .syncAmperage(),
            sync -> edit(data, tag -> tag.setBoolean(ConfiguratorSettings.MANUAL_AMPERAGE, !sync))).allowC2S();
        BooleanSyncValue autoConnect = new BooleanSyncValue(
            () -> ConfiguratorSettings.read(data.getUsedItemStack())
                .autoConnect(),
            enabled -> edit(data, tag -> tag.setBoolean(ConfiguratorSettings.AUTO_CONNECT, enabled))).allowC2S();
        StringSyncValue voltage = new StringSyncValue(
            () -> Long.toString(
                ConfiguratorSettings.read(data.getUsedItemStack())
                    .voltage()),
            text -> setLimit(data, text, true)).allowC2S();
        StringSyncValue amperage = new StringSyncValue(
            () -> Long.toString(
                ConfiguratorSettings.read(data.getUsedItemStack())
                    .amperage()),
            text -> setLimit(data, text, false)).allowC2S();

        return ModularPanel.defaultPanel("gtnhadjust:joint_wireless_configurator", 254, 133)
            .child(
                IKey.lang("item.jointWirelessConfigurator.name")
                    .asWidget()
                    .widgetTheme(GTWidgetThemes.TEXT_TITLE)
                    .pos(9, 8))
            .child(toggle(syncVoltage, 26))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.sync_voltage")
                    .asWidget()
                    .pos(27, 29))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.voltage")
                    .asWidget()
                    .pos(27, 48))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(voltage)
                    .pos(144, 45)
                    .size(100, 15)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue()))
            .child(toggle(syncAmperage, 64))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.sync_amperage")
                    .asWidget()
                    .pos(27, 67))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.amperage")
                    .asWidget()
                    .pos(27, 86))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(amperage)
                    .pos(144, 83)
                    .size(100, 15)
                    .setEnabledIf(widget -> !syncAmperage.getBoolValue()))
            .child(toggle(autoConnect, 107))
            .child(
                IKey.lang("gtnhadjust.jointwireless.card.auto_connect")
                    .asWidget()
                    .pos(27, 110));
    }

    private static ToggleButton toggle(BooleanSyncValue value, int y) {
        return new ToggleButton().value(value)
            .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
            .pos(9, y)
            .size(14, 14);
    }

    private static void setLimit(PlayerInventoryGuiData data, String text, boolean voltage) {
        ConfiguratorSettings preset = ConfiguratorSettings.read(data.getUsedItemStack());
        if (voltage ? preset.syncVoltage() : preset.syncAmperage()) return;
        long value = ConfiguratorSettings.parseLimit(text, voltage);
        if (value > 0) {
            edit(
                data,
                tag -> tag.setLong(voltage ? ConfiguratorSettings.VOLTAGE : ConfiguratorSettings.AMPERAGE, value));
        }
    }

    private static void edit(PlayerInventoryGuiData data, Consumer<NBTTagCompound> editor) {
        if (data.isClient() || data.getPlayer().inventory.currentItem != data.getSlotIndex()) return;
        // Minecraft copies the held stack after right-click, so resolve the live stack on every edit.
        ItemStack stack = data.getUsedItemStack();
        if (stack == null || !(stack.getItem() instanceof JointWirelessConfigurator)) return;
        editor.accept(ConfiguratorSettings.editableTag(stack));
        data.getPlayer().inventory.markDirty();
    }
}
