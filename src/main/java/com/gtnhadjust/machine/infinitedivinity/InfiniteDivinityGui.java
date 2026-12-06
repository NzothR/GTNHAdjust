package com.gtnhadjust.machine.infinitedivinity;

import java.util.Locale;
import java.util.StringJoiner;

import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ListWidget;

import gregtech.common.gui.modularui.multiblock.base.MTEMultiBlockBaseGui;
import gtneioreplugin.util.DimensionHelper;

final class InfiniteDivinityGui extends MTEMultiBlockBaseGui<InfiniteDivinity> {

    private static final String SOURCES = "infiniteDivinitySources";

    private String lastSources;
    private String sourceLines = "";

    InfiniteDivinityGui(InfiniteDivinity machine) {
        super(machine);
    }

    @Override
    protected void registerSyncValues(PanelSyncManager sync) {
        super.registerSyncValues(sync);
        sync.syncValue(SOURCES, new StringSyncValue(multiblock::paidSourceText));
    }

    @Override
    protected ListWidget<IWidget, ?> createTerminalTextWidget(PanelSyncManager sync, ModularPanel parent) {
        var progress = sync.findSyncHandler("progressTime", IntSyncValue.class);
        var duration = sync.findSyncHandler("maxProgressTime", IntSyncValue.class);
        var sources = sync.findSyncHandler(SOURCES, StringSyncValue.class);
        var terminal = super.createTerminalTextWidget(sync, parent);
        terminal.addChild(
            IKey.dynamic(
                () -> String
                    .format(Locale.ROOT, "%.1fs / %.1fs", progress.getIntValue() / 20.0, duration.getIntValue() / 20.0))
                .asWidget()
                .fullWidth()
                .marginBottom(2)
                .setEnabledIf(widget -> duration.getIntValue() > 0),
            0);
        terminal.addChild(
            IKey.dynamic(() -> sourceLines(sources.getStringValue()))
                .asWidget()
                .fullWidth()
                .marginBottom(2)
                .setEnabledIf(
                    widget -> duration.getIntValue() > 0 && !sources.getStringValue()
                        .isEmpty()),
            1);
        return terminal;
    }

    private String sourceLines(String sources) {
        if (!sources.equals(lastSources)) {
            var lines = new StringJoiner("\n");
            for (String entry : sources.split("\n")) {
                if (entry.length() < 2) continue;
                String id = entry.substring(1);
                String name = switch (entry.charAt(0)) {
                    case 'D' -> DimensionHelper.getDimLocalizedName(id);
                    case 'T' -> StatCollector.translateToLocal(id);
                    case 'E' -> {
                        String key = "entity." + id + ".name";
                        yield StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : id;
                    }
                    default -> id;
                };
                lines.add(
                    StatCollector.translateToLocalFormatted("gtnhadjust.machine.infinite_divinity.computing", name));
            }
            lastSources = sources;
            sourceLines = lines.toString();
        }
        return sourceLines;
    }
}
