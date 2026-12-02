package com.gtnhadjust.mixins.fix;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.xir.NHUtilities.common.events.WarpWardRingEvent", remap = false)
public abstract class WarpWardRingChatMixin {
}
