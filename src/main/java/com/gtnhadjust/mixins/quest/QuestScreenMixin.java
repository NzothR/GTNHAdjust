package com.gtnhadjust.mixins.quest;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.util.StatCollector;

import org.lwjgl.util.vector.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.quest.QuestAeNetwork;

import betterquesting.api.questing.IQuest;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiPadding;
import betterquesting.api2.client.gui.misc.GuiTransform;
import betterquesting.api2.client.gui.misc.IGuiRect;
import betterquesting.api2.client.gui.panels.CanvasEmpty;
import betterquesting.client.gui2.GuiQuest;

@Mixin(value = GuiQuest.class, remap = false)
public abstract class QuestScreenMixin {

    @Shadow
    @Final
    private UUID questID;
    @Shadow
    private IQuest quest;
    @Shadow
    private CanvasEmpty cvInner;
    @Shadow
    private IGuiRect rectTask;
    @Unique
    private PanelButton gtnhadjust$aeButton;

    /** Reserves a separate button row before BetterQuesting lays out the task list. */
    @Inject(
        method = "initPanel()V",
        at = @At(value = "INVOKE", target = "Lbetterquesting/client/gui2/GuiQuest;refreshTaskPanel()V"))
    private void gtnhadjust$button(CallbackInfo ci) {
        ((GuiTransform) rectTask).getPadding().b = 34;
        gtnhadjust$aeButton = new PanelButton(
            new GuiTransform(new Vector4f(0.5F, 1F, 1F, 1F), new GuiPadding(8, -34, 0, 18), 0),
            918215,
            StatCollector.translateToLocal("gtnhadjust.quest.ae_detect"));
        gtnhadjust$aeButton.setClickAction(button -> QuestAeNetwork.request(questID));
        cvInner.addPanel(gtnhadjust$aeButton);
        gtnhadjust$aeButton.setActive(quest.canSubmit(Minecraft.getMinecraft().thePlayer));
    }

    @Inject(method = "updateButtons()V", at = @At("RETURN"))
    private void gtnhadjust$update(CallbackInfo ci) {
        if (gtnhadjust$aeButton != null && quest != null)
            gtnhadjust$aeButton.setActive(quest.canSubmit(Minecraft.getMinecraft().thePlayer));
    }
}
