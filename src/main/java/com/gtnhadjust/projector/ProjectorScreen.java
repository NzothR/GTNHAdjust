package com.gtnhadjust.projector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.gui.EmptyContainer;
import com.gtnewhorizon.structurelib.gui.GuiScreenConfigureChannels;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.mixins.projector.ProjectorChannelFields;

import codechicken.nei.api.INEIGuiHandler;
import cpw.mods.fml.common.Optional;

@Optional.Interface(modid = "NotEnoughItems", iface = "codechicken.nei.api.INEIGuiHandler")
final class ProjectorScreen extends GuiScreenConfigureChannels implements INEIGuiHandler {

    private static final int ROW = 17;
    private static final int MODE_COUNT = 4, MODE_WIDTH = 67, MODE_STEP = 68, MODE_HEIGHT = 17;
    private final EntityPlayer player;
    private final ItemStack projector;
    private final int slot;
    private final List<ItemStack> controllers = new ArrayList<>();
    private List<ProjectorBlueprint.Channel> channels = java.util.Collections.emptyList();
    private ItemStack channelTrigger;
    private int selected = -1, machineScroll, channelScroll, sideWidth;
    private long inventorySignature;

    ProjectorScreen(EntityPlayer player, ItemStack projector) {
        this(player, new EmptyContainer(player), projector.copy());
    }

    // Inventory synchronization can replace the held stack while the channel editor is open.
    private ProjectorScreen(EntityPlayer player, EmptyContainer container, ItemStack projector) {
        super(container, projector);
        this.player = player;
        this.slot = player.inventory.currentItem;
        this.projector = projector;
        if (ProjectorItem.hasSelection(projector)) selected = ProjectorItem.data(projector)
            .getInteger("projectorController");
    }

    @Override
    public void initGui() {
        super.initGui();
        sideWidth = Math.min(132, Math.max(39, getGuiLeft() - 6));
        for (int i = 0; i < MODE_COUNT; i++) {
            addButton(
                new GuiButton(
                    100 + i,
                    modeLeft() + ((i + 2) % MODE_COUNT) * MODE_STEP,
                    modeTop(),
                    MODE_WIDTH,
                    MODE_HEIGHT,
                    label(i)));
        }
        rebuildControllers();
        rebuildChannels();
    }

    /** NEI uses the same screen-space exclusion callback for the item and bookmark grids. */
    @Override
    public boolean hideItemPanelSlot(GuiContainer gui, int x, int y, int w, int h) {
        if (gui != this) return false;
        return overlaps(x, y, w, h, left(), getGuiTop(), sideWidth, getYSize())
            || overlaps(x, y, w, h, right(), getGuiTop(), sideWidth, getYSize())
            || overlaps(x, y, w, h, modeLeft(), modeTop(), (MODE_COUNT - 1) * MODE_STEP + MODE_WIDTH, MODE_HEIGHT);
    }

    private static boolean overlaps(int x, int y, int w, int h, int left, int top, int width, int height) {
        return x < left + width && x + w > left && y < top + height && y + h > top;
    }

    private int modeLeft() {
        return Math.max(2, getGuiLeft() + getXSize() - MODE_COUNT * MODE_STEP);
    }

    private int modeTop() {
        return Math.max(0, getGuiTop() - MODE_HEIGHT - 2);
    }

    private static String text(String key) {
        return I18n.format("gtnhadjust.projector." + key);
    }

    private String label(int mode) {
        boolean enabled = mode == 2 ? ProjectorItem.replaceTiers(projector)
            : ProjectorItem.mode(projector, ProjectorRegistration.MODES[mode]);
        String name = mode == 0 ? "dismantle" : mode == 1 ? "continuous" : mode == 2 ? "replace" : "cut";
        return (enabled ? "§a✓ " : "□ ") + text(name);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id < 100 || button.id > 103) {
            super.actionPerformed(button);
            if (button.id <= 2) ProjectorRegistration.sendChannels(slot, projector);
            return;
        }
        int mode = button.id - 100;
        if (mode == 3) {
            ProjectorRegistration.send(ProjectorRegistration.TOGGLE, mode);
            return;
        }
        if (ProjectorCut.enabled(projector)) return;
        String key = ProjectorRegistration.MODES[mode];
        var data = ProjectorItem.data(projector);
        data.setBoolean(key, mode == 2 ? !ProjectorItem.replaceTiers(projector) : !data.getBoolean(key));
        if (mode == 0) com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor
            .unsetChannelData(projector, "dismantle");
        button.displayString = label(mode);
        ProjectorRegistration.send(ProjectorRegistration.TOGGLE, mode);
    }

    @Override
    public void onGuiClosed() {
        inventorySlots.onContainerClosed(player);
        Keyboard.enableRepeatEvents(false);
        if (mc.thePlayer == player) ProjectorRegistration.sendChannels(slot, projector);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        ItemStack held = player.inventory.getStackInSlot(slot);
        if (held != null && held.getItem() instanceof ProjectorItem
            && ProjectorCut.enabled(held) != ProjectorCut.enabled(projector)) {
            ProjectorItem.data(projector)
                .setBoolean(ProjectorCut.MODE, ProjectorCut.enabled(held));
            if (ProjectorCut.enabled(held)) {
                ProjectorItem.selectController(projector, -1);
                selected = -1;
            }
            for (Object entry : buttonList) {
                GuiButton button = (GuiButton) entry;
                if (button.id >= 100 && button.id <= 103) button.displayString = label(button.id - 100);
            }
            rebuildChannels();
        }
        if (held != null && held.getItem() instanceof ProjectorItem
            && ProjectorCut.enabled(held)
            && !ProjectorCut.view(held)
                .equals(ProjectorCut.view(projector))) {
            ProjectorItem.data(projector)
                .setTag(
                    ProjectorCut.VIEW,
                    ProjectorCut.view(held)
                        .copy());
            rebuildChannels();
        }
        if (inventorySignature != signature()) {
            rebuildControllers();
            rebuildChannels();
        } else if (channelTrigger != null
            && !ItemStack.areItemStacksEqual(channelTrigger, ProjectorItem.trigger(projector))) {
                rebuildChannels();
            }
    }

    private long signature() {
        long value = 1;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (ProjectorBlueprint.isController(stack))
                value = 31 * value + stack.getItemDamage() * 67L + stack.stackSize;
        }
        return value;
    }

    private void rebuildControllers() {
        Map<Integer, ItemStack> unique = new LinkedHashMap<>();
        for (ItemStack stack : player.inventory.mainInventory)
            if (ProjectorBlueprint.isController(stack)) unique.putIfAbsent(stack.getItemDamage(), stack);
        controllers.clear();
        controllers.addAll(unique.values());
        controllers.sort(Comparator.comparing(ItemStack::getDisplayName));
        inventorySignature = signature();
        machineScroll = clamp(machineScroll, controllers.size());
    }

    private void rebuildChannels() {
        channelTrigger = ProjectorItem.trigger(projector);
        ItemStack controller = ProjectorCut.enabled(projector) ? ProjectorItem.selected(projector, player)
            : selected < 0 ? null : ProjectorItem.controller(player, selected);
        ProjectorBlueprint plan = ProjectorBlueprint.read(controller, channelTrigger);
        channels = new ArrayList<>();
        addSetting(ProjectorItem.INTERVAL, GTNHAdjust.projectorInterval, 1200);
        addSetting(ProjectorItem.LAYERS, GTNHAdjust.projectorLayers, 256);
        addSetting(ProjectorItem.BLOCKS, GTNHAdjust.projectorBlocks, 65536);
        addSetting(ProjectorItem.REACH, GTNHAdjust.projectorReach, 64);
        if (plan != null) {
            try {
                channels.addAll(plan.channels(player, projector));
            } catch (RuntimeException failure) {
                if (com.gtnhadjust.GTNHAdjust.debug)
                    com.gtnhadjust.GTNHAdjust.LOG.debug("Could not read projector channels", failure);
            }
        }
        channelScroll = clamp(channelScroll, channels.size());
    }

    private void addSetting(String name, int fallback, int maximum) {
        channels
            .add(new ProjectorBlueprint.Channel(name, null, ProjectorItem.setting(projector, name, fallback, maximum)));
    }

    private int left() {
        return getGuiLeft() - sideWidth - 3;
    }

    private int right() {
        return getGuiLeft() + getXSize() + 3;
    }

    private int top() {
        return getGuiTop() + 18;
    }

    private int rows() {
        return (getYSize() - 22) / ROW;
    }

    private int clamp(int value, int length) {
        return Math.max(0, Math.min(value, length - rows()));
    }

    private boolean over(int x, int y, int left) {
        return x >= left && x < left + sideWidth && y >= top() && y < top() + rows() * ROW;
    }

    @Override
    public void handleMouseInput() {
        int amount = Mouse.getEventDWheel();
        int x = Mouse.getEventX() * width / mc.displayWidth;
        int y = height - Mouse.getEventY() * height / mc.displayHeight - 1;
        if (amount != 0 && over(x, y, left())) {
            machineScroll = clamp(machineScroll - Integer.signum(amount), controllers.size());
            return;
        }
        if (amount != 0 && over(x, y, right())) {
            channelScroll = clamp(channelScroll - Integer.signum(amount), channels.size());
            return;
        }
        super.handleMouseInput();
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        if (button == 0 && over(x, y, left())) {
            if (ProjectorCut.enabled(projector)) return;
            int i = machineScroll + (y - top()) / ROW;
            if (i < controllers.size()) {
                int id = controllers.get(i)
                    .getItemDamage();
                selected = selected == id ? -1 : id;
                ProjectorItem.selectController(projector, selected);
                ProjectorRegistration.send(ProjectorRegistration.SELECT, selected);
                channelScroll = 0;
                rebuildChannels();
            }
            return;
        }
        if (button == 0 && over(x, y, right())) {
            int i = channelScroll + (y - top()) / ROW;
            if (i < channels.size()) {
                ProjectorBlueprint.Channel channel = channels.get(i);
                ProjectorChannelFields fields = (ProjectorChannelFields) (Object) this;
                fields.gtnhadjust$value()
                    .setText(
                        Integer.toString(
                            ChannelDataAccessor.hasSubChannel(projector, channel.name())
                                ? ChannelDataAccessor.getChannelData(projector, channel.name())
                                : channel.value()));
                fields.gtnhadjust$key()
                    .setText(channel.name());
            }
            return;
        }
        super.mouseClicked(x, y, button);
    }

    @Override
    public void drawGuiContainerBackgroundLayer(float partial, int mouseX, int mouseY) {
        super.drawGuiContainerBackgroundLayer(partial, mouseX, mouseY);
        panel(left(), text("controllers_title"));
        panel(right(), text("channels_title"));
        for (int row = 0; row < rows(); row++) {
            int y = top() + row * ROW;
            int machine = machineScroll + row;
            if (machine < controllers.size()) {
                ItemStack stack = controllers.get(machine);
                if (selected == stack.getItemDamage())
                    drawRect(left() + 2, y, left() + sideWidth - 2, y + ROW, 0xFF45667C);
                else if (mouseX >= left() && mouseX < left() + sideWidth && mouseY >= y && mouseY < y + ROW)
                    drawRect(left() + 2, y, left() + sideWidth - 2, y + ROW, 0xFF363D48);
                String name = fontRendererObj.trimStringToWidth(stack.getDisplayName(), sideWidth - 8);
                fontRendererObj.drawString(name, left() + 4, y + 4, 0xFFFFFF);
            }
            int channel = channelScroll + row;
            if (channel < channels.size()) {
                ProjectorBlueprint.Channel entry = channels.get(channel);
                String name = fontRendererObj.trimStringToWidth(entry.name(), sideWidth - 24);
                fontRendererObj.drawString(name, right() + 4, y + 4, 0xFFFFFF);
                if (entry.icon() != null) {
                    RenderHelper.enableGUIStandardItemLighting();
                    itemRender.renderItemAndEffectIntoGUI(
                        fontRendererObj,
                        mc.getTextureManager(),
                        entry.icon(),
                        right() + sideWidth - 18,
                        y);
                    RenderHelper.disableStandardItemLighting();
                }
            }
        }
    }

    private void panel(int x, String title) {
        drawRect(x, getGuiTop(), x + sideWidth, getGuiTop() + getYSize(), 0xFFCACAD0);
        drawRect(x + 2, top(), x + sideWidth - 2, getGuiTop() + getYSize() - 3, 0xFF1E1E22);
        fontRendererObj
            .drawString(fontRendererObj.trimStringToWidth(title, sideWidth - 8), x + 4, getGuiTop() + 6, 0x17171A);
    }
}
