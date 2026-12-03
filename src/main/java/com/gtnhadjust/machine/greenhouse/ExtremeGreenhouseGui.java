// Based on GT-Not-Leisure. Original project authors include HFstudio, LineBroke and other contributors.
// Licensed under GPL-3.0 and the GT-Not-Leisure terms in META-INF/LICENSE-GT-Not-Leisure-ADDITIONAL-TERMS.md.
package com.gtnhadjust.machine.greenhouse;

import static gregtech.api.metatileentity.BaseTileEntity.TOOLTIP_DELAY;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.network.NetworkUtils;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.sync.DynamicSyncHandler;
import com.cleanroommc.modularui.value.sync.GenericListSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.EmptyWidget;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.DynamicSyncedWidget;
import com.cleanroommc.modularui.widgets.ListWidget;
import com.cleanroommc.modularui.widgets.layout.Flow;
import com.github.bsideup.jabel.Desugar;
import com.gtnewhorizon.cropsnh.utility.CropsNHUtils;
import com.gtnewhorizon.gtnhlib.util.numberformatting.NumberFormatUtil;
import com.gtnewhorizon.gtnhlib.util.numberformatting.options.CompactOptions;
import com.science.gtnl.common.gui.modularui.GreenHouseModularContainer;
import com.science.gtnl.utils.ColorUtils;
import com.science.gtnl.utils.machine.greenHouseManager.GreenHouseStoredCrop;
import com.science.gtnl.utils.machine.greenHouseManager.GreenHouseViewMode;
import com.xyp.gtneverreset.common.gui.modularui.multiblock.GTNRMultiBlockBaseGui;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;

import cpw.mods.fml.common.network.ByteBufUtils;
import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.modularui2.GTWidgetThemes;
import gregtech.common.modularui2.widget.SlotLikeButtonWidget;

public class ExtremeGreenhouseGui extends GTNRMultiBlockBaseGui<ExtremeGreenhouse> {

    private static final String VIEW_MODE_SYNC_KEY = "edenGardenViewMode";
    private static final String CROP_SLOT_LIST_SYNC_KEY = "edenGardenCropSlots";
    private static final String CROP_SLOT_WIDGET_SYNC_KEY = "edenGardenCropSlotWidget";
    private static final String MAX_SEED_TYPES_SYNC_KEY = "extremeGreenhouseMaxSeedTypes";
    private static final String USED_SEED_COUNT_SYNC_KEY = "edenGardenUsedSeedCount";
    private static final String CROP_SLOT_CLICK_SYNC_KEY = "edenGardenCropSlotClick";
    private static final String BLOCK_SLOT_CLICK_SYNC_KEY = "edenGardenBlockSlotClick";
    private static final int CROP_INSERTION_CLICK_FLAG = 1 << 30;
    private static final int BLOCK_INSERTION_CLICK_FLAG = 1 << 29;
    private static final CompactOptions COUNT_FORMAT = new CompactOptions().setDecimalPlaces(0)
        .disableExponentialFormatting();
    private static final String THREAD_TEXT = "gtnhadjust.machine.extreme_greenhouse.threads.";
    private static final int ROWS_PER_PAGE = 6;
    private static final int[] COLUMN_WIDTHS = { 47, 110, 75, 65, 43 };
    private static final int TERMINAL_WIDTH = 355;
    private static final int TERMINAL_HEIGHT = 116;
    private static final int TERMINAL_TEXT_WIDTH = TERMINAL_WIDTH - 4;
    private static final int TERMINAL_TEXT_HEIGHT = TERMINAL_HEIGHT - 8;
    private static final int INVENTORY_WIDTH = 162;
    private static final int INVENTORY_HEIGHT = 72;
    private static final int SLOT_SIZE = 18;
    private static final int SLOTS_PER_ROW = INVENTORY_WIDTH / SLOT_SIZE;
    private static final int VIEW_BUTTON_WIDTH = 54;
    private static final int VIEW_BUTTON_HEIGHT = 18;

    private int threadPage;
    private DynamicSyncHandler cropInventoryWidgetSyncer;
    private GenericListSyncHandler<CropSlot> cropSlotSyncer;
    private IntSyncValue usedSeedCountSyncer;
    private IntSyncValue cropClickSyncer;
    private IntSyncValue blockClickSyncer;
    private PanelSyncManager mainSyncManager;

    public ExtremeGreenhouseGui(ExtremeGreenhouse multiblock) {
        super(multiblock);
    }

    @Override
    public ModularPanel build(PosGuiData guiData, PanelSyncManager syncManager, UISettings uiSettings) {
        uiSettings.customContainer(
            () -> new GreenHouseModularContainer(
                multiblock,
                VIEW_MODE_SYNC_KEY,
                CROP_SLOT_LIST_SYNC_KEY,
                CROP_SLOT_WIDGET_SYNC_KEY,
                USED_SEED_COUNT_SYNC_KEY,
                true,
                false));
        return super.build(guiData, syncManager, uiSettings);
    }

    @Override
    protected void registerSyncValues(PanelSyncManager syncManager) {
        mainSyncManager = syncManager;
        super.registerSyncValues(syncManager);
        registerThreadSync(syncManager);

        IntSyncValue viewModeSyncer = new IntSyncValue(
            () -> multiblock.getGreenHouseViewMode()
                .ordinal(),
            value -> multiblock.setGreenHouseViewMode(GreenHouseViewMode.fromOrdinal(value))).allowC2S();
        syncManager.syncValue(VIEW_MODE_SYNC_KEY, viewModeSyncer);
        syncManager.syncValue(MAX_SEED_TYPES_SYNC_KEY, new IntSyncValue(multiblock::getMaxSeedTypes));
        usedSeedCountSyncer = new IntSyncValue(multiblock::getTotalStoredCropCount);
        syncManager.syncValue(USED_SEED_COUNT_SYNC_KEY, usedSeedCountSyncer);
        cropClickSyncer = new IntSyncValue(() -> 0, this::handleCropSlotClick).allowC2S();
        syncManager.syncValue(CROP_SLOT_CLICK_SYNC_KEY, cropClickSyncer);
        blockClickSyncer = new IntSyncValue(() -> 0, this::handleBlockSlotClick).allowC2S();
        syncManager.syncValue(BLOCK_SLOT_CLICK_SYNC_KEY, blockClickSyncer);

        cropSlotSyncer = GenericListSyncHandler.<CropSlot>builder()
            .getter(this::createCropSlots)
            .setter(value -> {})
            .serializer(CropSlot::write)
            .deserializer(CropSlot::read)
            .equals(ExtremeGreenhouseGui::areCropSlotsEqual)
            .immutableCopy()
            .build();
        syncManager.syncValue(CROP_SLOT_LIST_SYNC_KEY, cropSlotSyncer);
        cropInventoryWidgetSyncer = new DynamicSyncHandler().widgetProvider((panelSyncManager, packet) -> {
            if (packet == null) return new EmptyWidget();
            return createCropInventoryWidgetFromPacket(panelSyncManager, packet);
        });
        syncManager.syncValue(CROP_SLOT_WIDGET_SYNC_KEY, cropInventoryWidgetSyncer);
        if (!syncManager.isClient()) {
            viewModeSyncer.setChangeListener(this::notifyCropInventoryUpdate);
            syncManager.findSyncHandler(MAX_SEED_TYPES_SYNC_KEY, IntSyncValue.class)
                .setChangeListener(this::notifyCropInventoryUpdate);
            notifyCropInventoryUpdate();
        }
    }

    @Override
    protected ParentWidget<?> createTerminalParentWidget(ModularPanel panel, PanelSyncManager syncManager) {
        IntSyncValue viewModeSyncer = syncManager.findSyncHandler(VIEW_MODE_SYNC_KEY, IntSyncValue.class);
        DynamicSyncedWidget<?> cropInventoryWidget = createDynamicCropInventoryWidget(syncManager);
        cropInventoryWidget.pos((TERMINAL_WIDTH - INVENTORY_WIDTH) / 2, 12)
            .setEnabledIf(
                widget -> GreenHouseViewMode.fromOrdinal(viewModeSyncer.getIntValue()) != GreenHouseViewMode.STATUS);
        ParentWidget<?> statusParent = new ParentWidget<>().size(getTerminalWidgetWidth(), TERMINAL_HEIGHT)
            .paddingTop(4)
            .paddingBottom(4)
            .paddingLeft(4)
            .paddingRight(0)
            .widgetTheme(GTWidgetThemes.BACKGROUND_TERMINAL)
            .child(
                createTerminalTextWidget(syncManager, panel).size(TERMINAL_TEXT_WIDTH, TERMINAL_TEXT_HEIGHT)
                    .collapseDisabledChild())
            .childIf(
                multiblock.supportsTerminalRightCornerColumn(),
                () -> createTerminalRightCornerColumn(panel, syncManager))
            .childIf(
                multiblock.supportsTerminalLeftCornerColumn(),
                () -> createTerminalLeftCornerColumn(panel, syncManager))
            .setEnabledIf(
                widget -> GreenHouseViewMode.fromOrdinal(viewModeSyncer.getIntValue()) == GreenHouseViewMode.STATUS);

        return new ParentWidget<>().size(getTerminalWidgetWidth(), TERMINAL_HEIGHT)
            .child(statusParent)
            .child(cropInventoryWidget);
    }

    @Override
    protected int getTerminalRowHeight() {
        return TERMINAL_HEIGHT;
    }

    @Override
    protected int getTerminalWidgetHeight() {
        return TERMINAL_HEIGHT;
    }

    @Override
    protected Flow createPanelGap(ModularPanel parent, PanelSyncManager syncManager) {
        return Flow.row()
            .fullWidth()
            .paddingRight(2)
            .paddingLeft(4)
            .height(getTextBoxToInventoryGap())
            .child(createMachineModeRow(syncManager));
    }

    @Override
    protected int getBasePanelWidth() {
        return getTerminalRowWidth() + 8;
    }

    @Override
    protected int getTerminalRowWidth() {
        return TERMINAL_WIDTH;
    }

    /** Registers only the visible thread page and suppresses GTNR’s full output stack sync. */
    private void registerThreadSync(PanelSyncManager sync) {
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
            "greenhouseThreadPage",
            new IntSyncValue(() -> threadPage, value -> threadPage = Math.max(0, value)).allowC2S());
        sync.syncValue("greenhouseThreadPageCount", new IntSyncValue(this::pageCount));
        sync.syncValue(
            "greenhouseThreads",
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
                    ByteBufUtils.writeUTF8String(buffer, row.seed());
                    buffer.writeInt(row.remaining());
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
        int current = Math.min(threadPage, Math.max(0, (tasks.size() - 1) / ROWS_PER_PAGE));
        return tasks.stream()
            .sorted(Comparator.comparingInt(RecipeThreadTask::getThread))
            .skip((long) current * ROWS_PER_PAGE)
            .limit(ROWS_PER_PAGE)
            .map(
                task -> new ThreadRow(
                    task.getThread(),
                    seedName(task.getStation()),
                    task.getDuration() - task.getProgress(),
                    task.getDuration(),
                    task.getEUt(),
                    task.getParallels()))
            .collect(Collectors.toList());
    }

    @Override
    protected ListWidget<IWidget, ?> createTerminalTextWidget(PanelSyncManager sync, ModularPanel parent) {
        IntSyncValue pageValue = sync.findSyncHandler("greenhouseThreadPage", IntSyncValue.class);
        IntSyncValue pageCount = sync.findSyncHandler("greenhouseThreadPageCount", IntSyncValue.class);
        @SuppressWarnings("unchecked")
        GenericListSyncHandler<ThreadRow> rows = sync
            .findSyncHandler("greenhouseThreads", GenericListSyncHandler.class);
        var terminal = super.createTerminalTextWidget(sync, parent);
        terminal.child(
            Flow.row()
                .fullWidth()
                .height(14)
                .child(pageButton("<", -1, pageValue, pageCount))
                .child(
                    IKey.dynamic(
                        () -> StatCollector.translateToLocalFormatted(
                            THREAD_TEXT + "page",
                            currentPage(pageValue, pageCount) + 1,
                            Math.max(1, pageCount.getIntValue())))
                        .asWidget()
                        .textAlign(Alignment.Center)
                        .size(63, 14))
                .child(pageButton(">", 1, pageValue, pageCount)));
        Flow header = Flow.row()
            .fullWidth()
            .height(13);
        String[] columns = { "number", "seed", "time", "power", "parallel" };
        for (int column = 0; column < columns.length; column++) {
            String label = THREAD_TEXT + columns[column];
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

    /** The saved station is the crop index; setup threads have no crop. */
    private String seedName(int station) {
        var crops = multiblock.getStoredCrops();
        return station >= 0 && station < crops.size() ? crops.get(station)
            .getSeedStack()
            .getDisplayName() : "—";
    }

    @Desugar
    private record ThreadRow(int thread, String seed, int remaining, int duration, long eut, int parallels) {

        private String label(int column) {
            return switch (column) {
                case 0 -> StatCollector.translateToLocalFormatted(THREAD_TEXT + "row", thread);
                case 1 -> seed;
                case 2 -> seconds(remaining) + "/" + seconds(duration);
                case 3 -> eut + " EU/t";
                case 4 -> parallels + "x";
                default -> "";
            };
        }
    }

    private Flow createMachineModeRow(PanelSyncManager syncManager) {
        return Flow.row()
            .coverChildrenWidth()
            .fullHeight()
            .childIf(!machineModeIcons.isEmpty(), () -> createModeSwitchButton(syncManager))
            .child(createViewModeToggle(syncManager));
    }

    private IWidget createViewModeToggle(PanelSyncManager syncManager) {
        IntSyncValue viewModeSyncer = syncManager.findSyncHandler(VIEW_MODE_SYNC_KEY, IntSyncValue.class);
        return new ButtonWidget<>().size(VIEW_BUTTON_WIDTH, VIEW_BUTTON_HEIGHT)
            .background(GTGuiTextures.BUTTON_STANDARD)
            .overlay(
                new DynamicDrawable(
                    () -> IKey.lang(getViewModeLangKey(viewModeSyncer.getIntValue()))
                        .asIcon()
                        .size(VIEW_BUTTON_WIDTH, VIEW_BUTTON_HEIGHT)))
            .onMousePressed(mouseButton -> {
                GreenHouseViewMode current = GreenHouseViewMode.fromOrdinal(viewModeSyncer.getIntValue());
                GreenHouseViewMode target = mouseButton == 1 ? current.previous() : current.next();
                viewModeSyncer.setIntValue(target.ordinal(), true, true);
                return true;
            })
            .tooltipShowUpTimer(TOOLTIP_DELAY)
            .marginTop(-1)
            .marginRight(-1);
    }

    private String getViewModeLangKey(int mode) {
        return switch (GreenHouseViewMode.fromOrdinal(mode)) {
            case STATUS -> "gtnl.machine.eden_garden.view.status";
            case BLOCKS -> "gtnl.machine.eden_garden.view.blocks";
            case SEEDS -> "gtnl.machine.eden_garden.view.seeds";
        };
    }

    private DynamicSyncedWidget<?> createDynamicCropInventoryWidget(PanelSyncManager syncManager) {
        DynamicSyncHandler syncer = syncManager.findSyncHandler(CROP_SLOT_WIDGET_SYNC_KEY, DynamicSyncHandler.class);
        return new DynamicSyncedWidget<>().syncHandler(syncer)
            .initialChild(
                createCropInventoryWidget(
                    syncManager,
                    GreenHouseViewMode.fromOrdinal(
                        syncManager.findSyncHandler(VIEW_MODE_SYNC_KEY, IntSyncValue.class)
                            .getIntValue()),
                    getCropSlotSyncer(syncManager).getValue(),
                    1))
            .size(INVENTORY_WIDTH, INVENTORY_HEIGHT);
    }

    private IWidget createCropInventoryWidget(PanelSyncManager syncManager, GreenHouseViewMode viewMode,
        List<CropSlot> cropSlots, int maxSeedTypes) {
        List<IWidget> buttons = new ArrayList<>();
        int storedSeedCount = 0;
        for (CropSlot cropSlot : cropSlots) {
            storedSeedCount += cropSlot.seedStack().stackSize;
            ItemStack stack = switch (viewMode) {
                case BLOCKS -> cropSlot.blockUnderStack();
                case SEEDS -> cropSlot.seedStack();
                case STATUS -> null;
            };
            if (CropsNHUtils.isStackInvalid(stack)) continue;
            buttons.add(createCropSlotButton(cropSlot.index(), stack, viewMode, syncManager));
        }
        if (viewMode == GreenHouseViewMode.SEEDS && maxSeedTypes > 0 && storedSeedCount < Integer.MAX_VALUE) {
            buttons.add(createInsertionSlotButton(syncManager));
        }
        if (viewMode == GreenHouseViewMode.BLOCKS) {
            buttons.add(createBlockInsertionSlotButton(syncManager));
        }

        ListWidget<IWidget, ?> column = new ListWidget<>().size(INVENTORY_WIDTH, INVENTORY_HEIGHT);
        for (int i = 0; i < buttons.size(); i += SLOTS_PER_ROW) {
            Flow row = Flow.row()
                .height(SLOT_SIZE);
            for (int j = 0; j < SLOTS_PER_ROW && i + j < buttons.size(); j++) {
                row.child(buttons.get(i + j));
            }
            column.child(row);
        }
        return column;
    }

    private IWidget createCropSlotButton(int cropIndex, ItemStack stack, GreenHouseViewMode viewMode,
        PanelSyncManager syncManager) {
        SlotLikeButtonWidget button = createStackSlotWidget(() -> stack, () -> stack.stackSize);
        if (viewMode == GreenHouseViewMode.BLOCKS) {
            button.background(GTGuiTextures.SLOT_ITEM_DARK, GTGuiTextures.OVERLAY_SLOT_BLOCK_STANDARD);
        } else {
            button.background(GTGuiTextures.SLOT_ITEM_DARK);
        }
        return button.onMousePressed(mouseButton -> {
            if (viewMode == GreenHouseViewMode.SEEDS) {
                if (cropClickSyncer != null) {
                    cropClickSyncer.setIntValue(encodeCropSlotClick(cropIndex, mouseButton), true, true);
                }
                return true;
            }
            if (viewMode == GreenHouseViewMode.BLOCKS && blockClickSyncer != null) {
                blockClickSyncer.setIntValue(encodeBlockSlotClick(cropIndex, mouseButton), true, true);
            }
            return true;
        })
            .tooltipBuilder(tooltip -> addStackTooltip(tooltip, stack, syncManager))
            .tooltipShowUpTimer(TOOLTIP_DELAY);
    }

    private SlotLikeButtonWidget createStackSlotWidget(Supplier<ItemStack> stackSupplier, IntSupplier countSupplier) {
        return new SlotLikeButtonWidget(() -> createRenderStack(stackSupplier.get())) {

            @Override
            public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetThemeEntry) {
                super.draw(context, widgetThemeEntry);
                GuiDraw.drawScaledAlignedTextInBox(
                    formatCount(countSupplier.getAsInt()),
                    0,
                    0,
                    SLOT_SIZE,
                    SLOT_SIZE,
                    Alignment.BottomRight);
                if (!multiblock.isGreenHouseStorageEditable()) {
                    GuiDraw.drawRect(0, 0, SLOT_SIZE, SLOT_SIZE, ColorUtils.guiOverlayBlack.getColor());
                }
            }
        }.size(SLOT_SIZE, SLOT_SIZE);
    }

    private ItemStack createRenderStack(ItemStack stack) {
        if (CropsNHUtils.isStackInvalid(stack)) return null;
        ItemStack renderStack = stack.copy();
        renderStack.stackSize = 1;
        return renderStack;
    }

    private IWidget createInsertionSlotButton(PanelSyncManager syncManager) {
        IntSyncValue maxSeedTypesSyncer = syncManager.findSyncHandler(MAX_SEED_TYPES_SYNC_KEY, IntSyncValue.class);
        return createStackSlotWidget(
            () -> null,
            () -> Math.max(
                0,
                maxSeedTypesSyncer.getIntValue() - getCropSlotSyncer(syncManager).getValue()
                    .size())).background(GTGuiTextures.SLOT_ITEM_DARK)
                        .onMousePressed(mouseButton -> {
                            if (cropClickSyncer == null) return true;
                            cropClickSyncer.setIntValue(encodeCropInsertionClick(mouseButton), true, true);
                            return true;
                        })
                        .tooltipBuilder(
                            tooltip -> tooltip.addLine(
                                IKey.lang(
                                    "gtnhadjust.machine.extreme_greenhouse.seed_types",
                                    getCropSlotSyncer(syncManager).getValue()
                                        .size(),
                                    maxSeedTypesSyncer.getIntValue())))
                        .tooltipShowUpTimer(TOOLTIP_DELAY);
    }

    private IWidget createBlockInsertionSlotButton(PanelSyncManager syncManager) {
        return createStackSlotWidget(() -> null, () -> getMissingBlockUnderCount(syncManager))
            .background(GTGuiTextures.SLOT_ITEM_DARK, GTGuiTextures.OVERLAY_SLOT_BLOCK_STANDARD)
            .onMousePressed(mouseButton -> {
                if (blockClickSyncer == null) return true;
                blockClickSyncer.setIntValue(encodeBlockInsertionClick(mouseButton), true, true);
                return true;
            })
            .tooltipBuilder(tooltip -> {
                tooltip.setAutoUpdate(true);
                tooltip.addLine(
                    IKey.str(
                        EnumChatFormatting.DARK_GREEN + "Missing block-under capacity: "
                            + getMissingBlockUnderCount(syncManager)));
            })
            .tooltipShowUpTimer(TOOLTIP_DELAY);
    }

    private int encodeCropSlotClick(int cropIndex, int mouseButton) {
        return ((cropIndex + 1) << 3) | ((mouseButton & 0x3) << 1) | (Interactable.hasShiftDown() ? 1 : 0);
    }

    private int encodeCropInsertionClick(int mouseButton) {
        return CROP_INSERTION_CLICK_FLAG | ((mouseButton & 0x3) << 1) | (Interactable.hasShiftDown() ? 1 : 0);
    }

    private int encodeBlockInsertionClick(int mouseButton) {
        return BLOCK_INSERTION_CLICK_FLAG | ((mouseButton & 0x3) << 1) | (Interactable.hasShiftDown() ? 1 : 0);
    }

    private int encodeBlockSlotClick(int cropIndex, int mouseButton) {
        return ((cropIndex + 1) << 3) | ((mouseButton & 0x3) << 1) | (Interactable.hasShiftDown() ? 1 : 0);
    }

    private void handleCropSlotClick(int encoded) {
        if (encoded == 0 || mainSyncManager == null || mainSyncManager.isClient()) return;
        if (!multiblock.isGreenHouseStorageEditable()) return;
        if (multiblock.getGreenHouseViewMode() != GreenHouseViewMode.SEEDS) return;

        int mouseButton = (encoded >>> 1) & 0x3;
        boolean shift = (encoded & 1) != 0;
        if ((encoded & CROP_INSERTION_CLICK_FLAG) != 0) {
            handleInsertionSlotClick(mouseButton, mainSyncManager);
            return;
        }

        int cropIndex = (encoded >>> 3) - 1;
        if (cropIndex < 0 || cropIndex >= multiblock.getStoredCrops()
            .size()) return;
        GreenHouseStoredCrop crop = multiblock.getStoredCrops()
            .get(cropIndex);
        if (crop == null || CropsNHUtils.isStackInvalid(crop.getSeedStack())) return;
        if (mouseButton == 2) {
            handleCreativeSeedCopy(crop.getSeedStack(), mainSyncManager);
            return;
        }
        if (shift) {
            extractSeedToInventory(cropIndex, mainSyncManager);
            return;
        }
        ItemStack cursorStack = mainSyncManager.getCursorItem();
        if (cursorStack != null) {
            insertCursorSeed(cursorStack, mouseButton == 1, mainSyncManager);
            return;
        }
        extractSeedToCursor(cropIndex, mainSyncManager);
    }

    private void handleBlockSlotClick(int encoded) {
        if (encoded == 0 || mainSyncManager == null || mainSyncManager.isClient()) return;
        if (!multiblock.isGreenHouseStorageEditable()) return;

        int mouseButton = (encoded >>> 1) & 0x3;
        boolean shift = (encoded & 1) != 0;
        if ((encoded & BLOCK_INSERTION_CLICK_FLAG) == 0) {
            int cropIndex = (encoded >>> 3) - 1;
            if (mouseButton == 2) {
                GreenHouseStoredCrop crop = getStoredCrop(cropIndex);
                if (crop != null) handleCreativeBlockCopy(crop.getBlockUnderStack(), mainSyncManager);
                return;
            }
            ItemStack cursorStack = mainSyncManager.getCursorItem();
            if (cursorStack != null) {
                insertCursorBlock(cursorStack, mouseButton == 1, mainSyncManager);
                return;
            }
            if (shift) {
                extractBlockToInventory(cropIndex, mainSyncManager);
            } else {
                extractBlockToCursor(cropIndex, mainSyncManager);
            }
            return;
        }

        ItemStack cursorStack = mainSyncManager.getCursorItem();
        if (cursorStack == null) return;
        insertCursorBlock(cursorStack, mouseButton == 1, mainSyncManager);
    }

    private void handleInsertionSlotClick(int mouseButton, PanelSyncManager syncManager) {
        ItemStack cursorStack = syncManager.getCursorItem();
        if (cursorStack != null) {
            insertCursorSeed(cursorStack, mouseButton == 1, syncManager);
        }
    }

    private void handleCreativeSeedCopy(ItemStack stack, PanelSyncManager syncManager) {
        if (stack == null || !syncManager.getPlayer().capabilities.isCreativeMode
            || syncManager.getCursorItem() != null) return;
        ItemStack copy = stack.copy();
        copy.stackSize = copy.getMaxStackSize();
        syncManager.setCursorItem(copy);
        updateHeldItem(syncManager);
    }

    private void handleCreativeBlockCopy(ItemStack stack, PanelSyncManager syncManager) {
        handleCreativeSeedCopy(stack, syncManager);
    }

    private void extractSeedToInventory(int cropIndex, PanelSyncManager syncManager) {
        ItemStack removed = removeSeedStack(cropIndex);
        if (removed == null) return;
        if (syncManager.getPlayer().inventory.addItemStackToInventory(removed)) {
            syncManager.getPlayer().inventoryContainer.detectAndSendChanges();
        } else {
            syncManager.getPlayer()
                .entityDropItem(removed, 0.0f);
        }
        notifyCropSlotsChanged();
    }

    private void extractSeedToCursor(int cropIndex, PanelSyncManager syncManager) {
        ItemStack removed = removeSeedStack(cropIndex);
        if (removed == null) return;
        syncManager.setCursorItem(removed);
        updateHeldItem(syncManager);
        notifyCropSlotsChanged();
    }

    private void extractBlockToInventory(int cropIndex, PanelSyncManager syncManager) {
        ItemStack removed = removeBlockStack(cropIndex);
        if (removed == null) return;
        if (syncManager.getPlayer().inventory.addItemStackToInventory(removed)) {
            syncManager.getPlayer().inventoryContainer.detectAndSendChanges();
        } else {
            syncManager.getPlayer()
                .entityDropItem(removed, 0.0f);
        }
        notifyCropSlotsChanged();
    }

    private void extractBlockToCursor(int cropIndex, PanelSyncManager syncManager) {
        ItemStack removed = removeBlockStack(cropIndex);
        if (removed == null) return;
        syncManager.setCursorItem(removed);
        updateHeldItem(syncManager);
        notifyCropSlotsChanged();
    }

    private GreenHouseStoredCrop getStoredCrop(int cropIndex) {
        if (cropIndex < 0 || cropIndex >= multiblock.getStoredCrops()
            .size()) return null;
        return multiblock.getStoredCrops()
            .get(cropIndex);
    }

    private ItemStack removeSeedStack(int cropIndex) {
        if (cropIndex < 0 || cropIndex >= multiblock.getStoredCrops()
            .size()) return null;
        GreenHouseStoredCrop crop = multiblock.getStoredCrops()
            .get(cropIndex);
        int removable = getRemovableSeedCount(crop);
        if (removable <= 0) return null;
        ItemStack removed = crop.removeSeeds(removable);
        if (crop.getSeedCount() <= 0) {
            multiblock.getStoredCrops()
                .remove(cropIndex);
        }
        return removed;
    }

    private int getRemovableSeedCount(GreenHouseStoredCrop crop) {
        if (crop == null || CropsNHUtils.isStackInvalid(crop.getSeedStack())) return 0;
        int removable = crop.getSeedStack()
            .getMaxStackSize();
        if (CropsNHUtils.isStackInvalid(crop.getBlockUnderStack())) return removable;
        int pairedSeedCount = Math.min(crop.getSeedCount(), crop.getBlockUnderStack().stackSize);
        removable = Math.min(removable, crop.getSeedCount() - pairedSeedCount);
        return Math.max(0, removable);
    }

    private ItemStack removeBlockStack(int cropIndex) {
        GreenHouseStoredCrop crop = getStoredCrop(cropIndex);
        if (crop == null || CropsNHUtils.isStackInvalid(crop.getBlockUnderStack())) return null;
        ItemStack removed = crop.removeBlockUnders(
            crop.getBlockUnderStack()
                .getMaxStackSize());
        if (CropsNHUtils.isStackInvalid(crop.getBlockUnderStack())) {
            crop.setBlockUnderStack(null);
        }
        return removed;
    }

    private void insertCursorSeed(ItemStack cursorStack, boolean singleItem, PanelSyncManager syncManager) {
        ItemStack stackToInsert = singleItem ? cursorStack.copy() : cursorStack;
        if (singleItem) stackToInsert.stackSize = 1;
        int before = stackToInsert.stackSize;
        multiblock.tryAddCropStack(stackToInsert, false);
        int inserted = before - stackToInsert.stackSize;
        if (inserted <= 0) return;
        if (singleItem) {
            cursorStack.stackSize--;
        }
        if (cursorStack.stackSize <= 0) {
            syncManager.setCursorItem(null);
        }
        updateHeldItem(syncManager);
        notifyCropSlotsChanged();
    }

    private void insertCursorBlock(ItemStack cursorStack, boolean singleItem, PanelSyncManager syncManager) {
        ItemStack stackToInsert = singleItem ? cursorStack.copy() : cursorStack;
        if (singleItem) stackToInsert.stackSize = 1;
        int before = stackToInsert.stackSize;
        multiblock.tryAddBlockUnderStack(stackToInsert, false);
        int inserted = before - stackToInsert.stackSize;
        if (inserted <= 0) return;
        if (singleItem) {
            cursorStack.stackSize--;
        }
        if (cursorStack.stackSize <= 0) {
            syncManager.setCursorItem(null);
        }
        updateHeldItem(syncManager);
        notifyCropSlotsChanged();
    }

    private void updateHeldItem(PanelSyncManager syncManager) {
        if (syncManager.getPlayer() instanceof EntityPlayerMP playerMP) {
            playerMP.isChangingQuantityOnly = false;
            playerMP.updateHeldItem();
        }
    }

    private void addStackTooltip(RichTooltip tooltip, ItemStack stack, PanelSyncManager syncManager) {
        if (stack == null) return;
        List<String> lines = stack.getTooltip(syncManager.getPlayer(), false);
        if (!lines.isEmpty() && lines.get(0) != null) {
            lines.set(0, stack.stackSize + " x " + lines.get(0));
        }
        for (String line : lines) {
            tooltip.addLine(IKey.str(line));
        }
    }

    private void notifyCropInventoryUpdate() {
        if (cropInventoryWidgetSyncer != null) {
            cropInventoryWidgetSyncer.notifyUpdate(this::writeCropInventoryWidgetState);
        }
    }

    private void notifyCropSlotsChanged() {
        multiblock.markDirty();
        if (usedSeedCountSyncer != null) {
            usedSeedCountSyncer.notifyUpdate();
        }
        if (cropSlotSyncer != null) {
            cropSlotSyncer.notifyUpdate();
        }
        notifyCropInventoryUpdate();
    }

    private int getMissingBlockUnderCount(PanelSyncManager syncManager) {
        return getCropSlotSyncer(syncManager).getValue()
            .stream()
            .mapToInt(CropSlot::missingBlockUnderCount)
            .sum();
    }

    private void writeCropInventoryWidgetState(PacketBuffer buffer) throws IOException {
        GreenHouseViewMode viewMode = multiblock.getGreenHouseViewMode();
        List<CropSlot> cropSlots = createCropSlots();
        buffer.writeVarIntToBuffer(viewMode.ordinal());
        buffer.writeVarIntToBuffer(multiblock.getMaxSeedTypes());
        buffer.writeVarIntToBuffer(cropSlots.size());
        for (CropSlot cropSlot : cropSlots) {
            CropSlot.write(buffer, cropSlot);
        }
    }

    private IWidget createCropInventoryWidgetFromPacket(PanelSyncManager syncManager, PacketBuffer buffer) {
        if (!buffer.isReadable()) {
            return createCropInventoryWidget(
                syncManager,
                GreenHouseViewMode.fromOrdinal(
                    syncManager.findSyncHandler(VIEW_MODE_SYNC_KEY, IntSyncValue.class)
                        .getIntValue()),
                getCropSlotSyncer(syncManager).getValue(),
                syncManager.findSyncHandler(MAX_SEED_TYPES_SYNC_KEY, IntSyncValue.class)
                    .getIntValue());
        }
        try {
            GreenHouseViewMode viewMode = GreenHouseViewMode.fromOrdinal(buffer.readVarIntFromBuffer());
            int maxSeedTypes = buffer.readVarIntFromBuffer();
            int size = buffer.readVarIntFromBuffer();
            List<CropSlot> slots = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                slots.add(CropSlot.read(buffer));
            }
            return createCropInventoryWidget(syncManager, viewMode, slots, maxSeedTypes);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private String formatCount(int count) {
        return NumberFormatUtil.formatNumberCompact(Math.max(0, count), COUNT_FORMAT)
            .toLowerCase(Locale.ROOT);
    }

    private List<CropSlot> createCropSlots() {
        List<CropSlot> slots = new ArrayList<>();
        for (int i = 0; i < multiblock.getStoredCrops()
            .size(); i++) {
            GreenHouseStoredCrop crop = multiblock.getStoredCrops()
                .get(i);
            if (crop == null || CropsNHUtils.isStackInvalid(crop.getSeedStack())) continue;
            ItemStack seed = crop.getSeedStack()
                .copy();
            boolean needsBlockUnder = false;
            var seedData = CropsNHUtils.getSeedData(crop.getSeedStack(), false, true);
            if (seedData != null) {
                needsBlockUnder = multiblock.needsBlockUnder(seedData);
            }
            ItemStack blockUnder = CropsNHUtils.isStackValid(crop.getBlockUnderStack()) ? crop.getBlockUnderStack()
                .copy() : null;
            slots.add(new CropSlot(i, seed, blockUnder, needsBlockUnder));
        }
        return slots;
    }

    @SuppressWarnings("unchecked")
    private GenericListSyncHandler<CropSlot> getCropSlotSyncer(PanelSyncManager syncManager) {
        return syncManager.findSyncHandler(CROP_SLOT_LIST_SYNC_KEY, GenericListSyncHandler.class);
    }

    private static boolean areCropSlotsEqual(CropSlot first, CropSlot second) {
        if (first == null || second == null) return first == second;
        return first.index() == second.index() && ItemStack.areItemStacksEqual(first.seedStack(), second.seedStack())
            && ItemStack.areItemStacksEqual(first.blockUnderStack(), second.blockUnderStack())
            && first.needsBlockUnder() == second.needsBlockUnder();
    }

    @Desugar
    public record CropSlot(int index, ItemStack seedStack, ItemStack blockUnderStack, boolean needsBlockUnder) {

        public int missingBlockUnderCount() {
            if (!needsBlockUnder) return 0;
            int blockCount = CropsNHUtils.isStackValid(blockUnderStack) ? blockUnderStack.stackSize : 0;
            return Math.max(0, seedStack.stackSize - blockCount);
        }

        public static void write(PacketBuffer buffer, CropSlot cropSlot) throws IOException {
            buffer.writeVarIntToBuffer(cropSlot.index());
            buffer.writeItemStackToBuffer(cropSlot.seedStack());
            buffer.writeItemStackToBuffer(cropSlot.blockUnderStack());
            buffer.writeBoolean(cropSlot.needsBlockUnder());
        }

        public static CropSlot read(PacketBuffer buffer) throws IOException {
            return new CropSlot(
                buffer.readVarIntFromBuffer(),
                buffer.readItemStackFromBuffer(),
                buffer.readItemStackFromBuffer(),
                buffer.readBoolean());
        }
    }

}
