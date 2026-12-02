package com.gtnhadjust.machine.advancedspawner;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.sync.GenericListSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ListWidget;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.github.bsideup.jabel.Desugar;
import com.xyp.gtneverreset.common.gui.modularui.multiblock.CrossRecipeMultiblockGui;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;

import cpw.mods.fml.common.network.ByteBufUtils;

/** Displays a bounded page of thread summaries in the controller's running panel. */
final class AdvancedSpawnerGui extends CrossRecipeMultiblockGui<AdvancedSpawner> {

    private static final String TEXT = "gtnhadjust.machine.advanced_spawner.threads.";
    private static final int ROWS_PER_PAGE = 6;
    private static final int[] COLUMN_WIDTHS = { 48, 103, 77, 78, 43 };

    private int page;
    private final Map<Integer, String> mobNames = new HashMap<>();

    AdvancedSpawnerGui(AdvancedSpawner machine) {
        super(machine);
    }

    @Override
    protected int getBasePanelWidth() {
        return getTerminalRowWidth() + 8;
    }

    @Override
    protected int getTerminalRowWidth() {
        return 355;
    }

    @Override
    protected void registerSyncValues(PanelSyncManager sync) {
        super.registerSyncValues(sync);
        // GTNR's default handlers collect every task's full output stacks. This panel only needs counters.
        sync.syncValue(
            "itemOutput",
            new GenericListSyncHandler<ItemStack>(
                Collections::emptyList,
                ignored -> {},
                NetworkUtils::readItemStack,
                NetworkUtils::writeItemStack,
                ItemStack::areItemStacksEqual,
                ItemStack::copy));
        sync.syncValue(
            "fluidOutput",
            new GenericListSyncHandler<FluidStack>(
                Collections::emptyList,
                ignored -> {},
                NetworkUtils::readFluidStack,
                NetworkUtils::writeFluidStack,
                FluidStack::equals,
                FluidStack::copy));
        sync.syncValue(
            "spawnerThreadPage",
            new IntSyncValue(() -> page, value -> page = Math.max(0, value)).allowC2S());
        sync.syncValue("spawnerThreadPageCount", new IntSyncValue(this::pageCount));
        sync.syncValue(
            "spawnerThreads",
            new GenericListSyncHandler<ThreadRow>(
                this::threadPage,
                null,
                buffer -> new ThreadRow(
                    buffer.readInt(),
                    ByteBufUtils.readUTF8String(buffer),
                    buffer.readInt(),
                    buffer.readInt(),
                    buffer.readLong(),
                    buffer.readInt()),
                (buffer, row) -> {
                    buffer.writeInt(row.thread());
                    ByteBufUtils.writeUTF8String(buffer, row.mob());
                    buffer.writeInt(row.elapsed());
                    buffer.writeInt(row.duration());
                    buffer.writeLong(row.eut());
                    buffer.writeInt(row.parallels());
                },
                ThreadRow::equals,
                row -> row));
    }

    private int pageCount() {
        int size = multiblock.getRecipeThreadTasks()
            .size();
        return Math.max(1, (int) ((size + ROWS_PER_PAGE - 1L) / ROWS_PER_PAGE));
    }

    private List<ThreadRow> threadPage() {
        List<RecipeThreadTask> tasks = multiblock.getRecipeThreadTasks();
        int current = Math.min(page, Math.max(0, (tasks.size() - 1) / ROWS_PER_PAGE));
        return tasks.stream()
            .sorted(Comparator.comparingInt(RecipeThreadTask::getThread))
            .skip((long) current * ROWS_PER_PAGE)
            .limit(ROWS_PER_PAGE)
            .map(this::threadRow)
            .collect(Collectors.toList());
    }

    private ThreadRow threadRow(RecipeThreadTask task) {
        String mob = mobNames.computeIfAbsent(task.getStation(), station -> {
            String id = multiblock.mobForStation(station);
            return id.isEmpty() ? null : id;
        });
        return new ThreadRow(
            task.getThread(),
            mob == null ? "" : mob,
            task.getProgress(),
            task.getDuration(),
            task.getEUt(),
            task.getParallels());
    }

    @Override
    protected ListWidget<IWidget, ?> createTerminalTextWidget(PanelSyncManager sync, ModularPanel parent) {
        IntSyncValue pageValue = sync.findSyncHandler("spawnerThreadPage", IntSyncValue.class);
        IntSyncValue pageCount = sync.findSyncHandler("spawnerThreadPageCount", IntSyncValue.class);
        @SuppressWarnings("unchecked")
        GenericListSyncHandler<ThreadRow> rows = sync.findSyncHandler("spawnerThreads", GenericListSyncHandler.class);
        var terminal = super.createTerminalTextWidget(sync, parent);
        terminal.child(
            Flow.row()
                .fullWidth()
                .height(14)
                .child(pageButton("<", -1, pageValue, pageCount))
                .child(
                    IKey.dynamic(
                        () -> StatCollector.translateToLocalFormatted(
                            TEXT + "page",
                            currentPage(pageValue, pageCount) + 1,
                            Math.max(1, pageCount.getIntValue())))
                        .asWidget()
                        .textAlign(Alignment.Center)
                        .size(63, 14))
                .child(pageButton(">", 1, pageValue, pageCount)));
        Flow header = Flow.row()
            .fullWidth()
            .height(13);
        String[] columns = { "number", "mob", "time", "power", "parallel" };
        for (int column = 0; column < columns.length; column++) {
            String label = TEXT + columns[column];
            header.child(cell(() -> StatCollector.translateToLocal(label), column));
        }
        terminal.child(header);
        for (int i = 0; i < ROWS_PER_PAGE; i++) {
            int index = i;
            Flow line = Flow.row()
                .fullWidth()
                .height(12)
                .setEnabledIf(
                    widget -> rows.getValue() != null && index < rows.getValue()
                        .size());
            for (int column = 0; column < columns.length; column++) {
                int field = column;
                line.child(cell(() -> {
                    List<ThreadRow> values = rows.getValue();
                    return values == null || index >= values.size() ? ""
                        : values.get(index)
                            .label(field);
                }, column));
            }
            terminal.child(line);
        }
        return terminal;
    }

    private static int currentPage(IntSyncValue page, IntSyncValue count) {
        return Math.min(page.getIntValue(), Math.max(0, count.getIntValue() - 1));
    }

    private static IWidget pageButton(String text, int direction, IntSyncValue page, IntSyncValue count) {
        return new ButtonWidget<>().size(16, 14)
            .overlay(IKey.str(text))
            .onMousePressed(button -> {
                int current = currentPage(page, count);
                int next = current + direction;
                if (next >= 0 && next < count.getIntValue()) page.setIntValue(next, true, true);
                return true;
            });
    }

    private static IWidget cell(Supplier<String> text, int column) {
        return IKey.dynamic(text)
            .asWidget()
            .textAlign(Alignment.CenterLeft)
            .maxWidth(COLUMN_WIDTHS[column] - 2)
            .size(COLUMN_WIDTHS[column], 12);
    }

    private static String seconds(int ticks) {
        int hundredths = (ticks % 20) * 5;
        if (hundredths == 0) return ticks / 20 + "s";
        if (hundredths % 10 == 0) return ticks / 20 + "." + hundredths / 10 + "s";
        return ticks / 20 + "." + hundredths + "s";
    }

    @Desugar
    private record ThreadRow(int thread, String mob, int elapsed, int duration, long eut, int parallels) {

        private String label(int column) {
            return switch (column) {
                case 0 -> StatCollector.translateToLocalFormatted(TEXT + "row", thread);
                case 1 -> localizedMob();
                case 2 -> seconds(elapsed) + "/" + seconds(duration);
                case 3 -> eut + " EU/t";
                case 4 -> parallels + "x";
                default -> "";
            };
        }

        private String localizedMob() {
            if (mob.isEmpty()) return "—";
            String key = "entity." + mob + ".name";
            return StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : mob;
        }
    }
}
