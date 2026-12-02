package com.gtnhadjust.mixins.thaumcraft;

import java.util.ArrayList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import thaumcraft.common.lib.network.playerdata.PacketSyncScannedItems;

@Mixin(value = PacketSyncScannedItems.class, remap = false)
public interface ThaumcraftScannedItemsAccessor {

    @Accessor("data")
    void gtnhadjust$setScans(ArrayList<String> scans);
}
