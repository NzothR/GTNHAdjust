package com.gtnhadjust.mixins.terminal;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.xyp.gtneverreset.common.gui.container.QuickEncodingTerminalContainer;

import appeng.container.implementations.ContainerInterfaceTerminal;

@Mixin(value = QuickEncodingTerminalContainer.class, remap = false)
public interface QuickTerminalInterfaceDelegateAccessor {

    @Accessor("interfaceDelegate")
    ContainerInterfaceTerminal gtnhadjust$getInterfaceDelegate();
}
