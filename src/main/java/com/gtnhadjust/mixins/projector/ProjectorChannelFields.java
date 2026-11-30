package com.gtnhadjust.mixins.projector;

import net.minecraft.client.gui.GuiTextField;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.gtnewhorizon.structurelib.gui.GuiScreenConfigureChannels;

@Mixin(value = GuiScreenConfigureChannels.class, remap = false)
public interface ProjectorChannelFields {

    @Accessor("key")
    GuiTextField gtnhadjust$key();

    @Accessor("value")
    GuiTextField gtnhadjust$value();
}
