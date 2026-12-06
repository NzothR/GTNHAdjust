package com.gtnhadjust.machine.jointwireless;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import com.github.bsideup.jabel.Desugar;

import gregtech.api.enums.GTValues;

@Desugar
record ConfiguratorSettings(boolean syncVoltage, boolean syncAmperage, long voltage, long amperage,
    boolean autoConnect) {

    private static final String TAG = "JointWirelessSettings";
    static final String MANUAL_VOLTAGE = "ManualVoltage";
    static final String MANUAL_AMPERAGE = "ManualAmperage";
    static final String VOLTAGE = "Voltage";
    static final String AMPERAGE = "Amperage";
    static final String AUTO_CONNECT = "AutoConnect";

    static ConfiguratorSettings read(ItemStack stack) {
        NBTTagCompound tag = stack != null && stack.hasTagCompound() ? stack.getTagCompound()
            .getCompoundTag(TAG) : new NBTTagCompound();
        long voltage = tag.getLong(VOLTAGE);
        long amperage = tag.getLong(AMPERAGE);
        return new ConfiguratorSettings(
            !tag.getBoolean(MANUAL_VOLTAGE),
            !tag.getBoolean(MANUAL_AMPERAGE),
            voltage > 0 ? voltage : GTValues.V[1],
            amperage > 0 ? amperage : 1,
            tag.getBoolean(AUTO_CONNECT));
    }

    static NBTTagCompound editableTag(ItemStack stack) {
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound()
            .getCompoundTag(TAG) : new NBTTagCompound();
        stack.setTagInfo(TAG, tag);
        return tag;
    }

    /** Returns zero for invalid or zero input and saturates positive overflow. */
    static long parseLimit(String text, boolean voltage) {
        String value = text.trim();
        if (voltage) {
            for (int tier = 0; tier < GTValues.VN.length && tier < GTValues.V.length; tier++) {
                if (GTValues.VN[tier].equalsIgnoreCase(value)) return GTValues.V[tier];
            }
        }
        if (!value.matches("[0-9]{1,24}")) return 0;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }
}
