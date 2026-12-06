package com.gtnhadjust.machine.jointwireless;

import java.util.function.Consumer;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PlayerInventoryGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.InteractionSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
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
            sync -> setSync(data, sync, true)).allowC2S();
        BooleanSyncValue syncAmperage = new BooleanSyncValue(
            () -> ConfiguratorSettings.read(data.getUsedItemStack())
                .syncAmperage(),
            sync -> setSync(data, sync, false)).allowC2S();
        BooleanSyncValue autoConnect = new BooleanSyncValue(
            () -> ConfiguratorSettings.read(data.getUsedItemStack())
                .autoConnect(),
            enabled -> edit(data, tag -> tag.setBoolean(ConfiguratorSettings.AUTO_CONNECT, enabled))).allowC2S();
        StringSyncValue voltage = new StringSyncValue(
            () -> limitText(data, true),
            text -> setLimit(data, ConfiguratorSettings.parseLimit(text, true), true)).allowC2S();
        StringSyncValue amperage = new StringSyncValue(
            () -> limitText(data, false),
            text -> setLimit(data, ConfiguratorSettings.parseLimit(text, false), false)).allowC2S();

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
                    .pos(9, 48))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(voltage)
                    .pos(106, 45)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue()))
            .child(
                IKey.dynamic(voltage::getValue)
                    .asWidget()
                    .pos(108, 48)
                    .setEnabledIf(widget -> syncVoltage.getBoolValue()))
            .child(scaleButton(data, syncVoltage, true, false, 202, 45))
            .child(scaleButton(data, syncVoltage, true, true, 225, 45))
            .child(toggle(syncAmperage, 64))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.sync_amperage")
                    .asWidget()
                    .pos(27, 67))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.amperage")
                    .asWidget()
                    .pos(9, 86))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(amperage)
                    .pos(106, 83)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncAmperage.getBoolValue()))
            .child(
                IKey.dynamic(amperage::getValue)
                    .asWidget()
                    .pos(108, 86)
                    .setEnabledIf(widget -> syncAmperage.getBoolValue()))
            .child(scaleButton(data, syncAmperage, false, false, 202, 83))
            .child(scaleButton(data, syncAmperage, false, true, 225, 83))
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

    private static String limitText(PlayerInventoryGuiData data, boolean voltage) {
        ItemStack stack = data.getUsedItemStack();
        ConfiguratorSettings preset = ConfiguratorSettings.read(stack);
        if (!(voltage ? preset.syncVoltage() : preset.syncAmperage())) {
            return Long.toString(voltage ? preset.voltage() : preset.amperage());
        }
        long current = controllerLimit(data, voltage);
        return current < 0 ? "—" : Long.toString(current);
    }

    private static long controllerLimit(PlayerInventoryGuiData data, boolean voltage) {
        JointWirelessWorldData grids = JointWirelessWorldData.get(data.getWorld());
        var center = grids == null ? null
            : grids.find(JointWirelessConfigurator.getControllerId(data.getUsedItemStack()));
        if (!JointWirelessConfigurator.canUseGrid(data.getPlayer(), center)) return -1;
        return voltage ? center.profile.voltage : center.profile.amperage;
    }

    private static void setSync(PlayerInventoryGuiData data, boolean sync, boolean voltage) {
        edit(data, tag -> {
            String mode = voltage ? ConfiguratorSettings.MANUAL_VOLTAGE : ConfiguratorSettings.MANUAL_AMPERAGE;
            if (tag.getBoolean(mode) == !sync) return;
            if (!sync) {
                long current = controllerLimit(data, voltage);
                if (current > 0) {
                    tag.setLong(voltage ? ConfiguratorSettings.VOLTAGE : ConfiguratorSettings.AMPERAGE, current);
                }
            }
            tag.setBoolean(mode, !sync);
        });
    }

    private static ButtonWidget<?> scaleButton(PlayerInventoryGuiData data, BooleanSyncValue sync, boolean voltage,
        boolean increase, int x, int y) {
        return new ButtonWidget<>().overlay(IKey.str(increase ? "×4" : "÷4"))
            .pos(x, y)
            .size(21, 15)
            .setEnabledIf(widget -> !sync.getBoolValue())
            .syncHandler(new InteractionSyncHandler().setOnMousePressed(click -> {
                ConfiguratorSettings preset = ConfiguratorSettings.read(data.getUsedItemStack());
                long current = voltage ? preset.voltage() : preset.amperage();
                long next = increase ? (current > Long.MAX_VALUE / 4 ? Long.MAX_VALUE : current * 4)
                    : Math.max(1, current / 4);
                setLimit(data, next, voltage);
            }));
    }

    private static void setLimit(PlayerInventoryGuiData data, long value, boolean voltage) {
        ConfiguratorSettings preset = ConfiguratorSettings.read(data.getUsedItemStack());
        if (value <= 0 || (voltage ? preset.syncVoltage() : preset.syncAmperage())) return;
        edit(data, tag -> tag.setLong(voltage ? ConfiguratorSettings.VOLTAGE : ConfiguratorSettings.AMPERAGE, value));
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
