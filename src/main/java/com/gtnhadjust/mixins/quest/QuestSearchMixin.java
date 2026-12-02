package com.gtnhadjust.mixins.quest;

import java.util.ArrayDeque;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import betterquesting.api2.client.gui.panels.lists.CanvasQuestSearch;
import betterquesting.misc.QuestSearchEntry;

@Mixin(value = CanvasQuestSearch.class, remap = false)
public abstract class QuestSearchMixin {

    /** Skips quest-line entries whose quest is absent from the client database. */
    @Inject(
        method = "queryMatches(Lbetterquesting/misc/QuestSearchEntry;Ljava/lang/String;Ljava/util/ArrayDeque;)V",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private void gtnhadjust$skipMissingQuest(QuestSearchEntry entry, String query, ArrayDeque<QuestSearchEntry> results,
        CallbackInfo ci) {
        if (entry.getQuest()
            .getValue() == null) ci.cancel();
    }
}
