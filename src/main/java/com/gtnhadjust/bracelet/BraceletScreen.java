package com.gtnhadjust.bracelet;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.bracelet.Bracelet.Waypoint;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class BraceletScreen extends GuiScreen {

    private static final int ROW = 26;
    private static final int TEXT = 0xffe4f3ff, MUTED = 0xff9db1cc, ACCENT = 0xff8df5ef, PURPLE = 0xffaa8cff;
    private static final Method PINYIN = findPinyin();

    private final boolean recording;
    private int left, top, panelWidth, panelHeight, rows, scroll, order, slot;
    private GuiTextField field;
    private List<Waypoint> filtered = Collections.emptyList();
    private NBTTagCompound snapshot;
    private final Map<String, Float> rowOffsets = new HashMap<>();
    private int dragFrom = -1, dragTo, dragGrab, dragMouseY, scrollDelay;
    private long frameTime;
    private String query, favorite = "", editing, deleting;

    BraceletScreen(boolean recording) {
        this.recording = recording;
    }

    @Override
    public void initGui() {
        cancelDrag();
        Keyboard.enableRepeatEvents(true);
        slot = mc.thePlayer.inventory.currentItem;
        panelWidth = Math.min(width - 20, 382);
        rows = Math.max(1, Math.min(7, (height - 110) / ROW));
        panelHeight = recording ? 113 : 100 + rows * ROW;
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        String previous = field == null ? "" : field.getText();
        field = new GuiTextField(fontRendererObj, left + 14, top + 38, panelWidth - (recording ? 28 : 120), 19);
        field.setMaxStringLength(recording ? 40 : 64);
        field.setText(previous);
        field.setFocused(true);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        field.updateCursorCounter();
        ItemStack held = mc.thePlayer.getHeldItem();
        if (slot != mc.thePlayer.inventory.currentItem || held == null || !(held.getItem() instanceof Bracelet)) {
            mc.displayGuiScreen(null);
        } else if (!recording) {
            NBTTagCompound data = Bracelet.data(held);
            String search = editing == null ? field.getText() : query;
            if (!data.equals(snapshot) || !search.equals(query)) refresh(held, search);
            if (dragFrom >= 0) {
                int direction = dragMouseY < rowY(0) + 6 ? -1 : dragMouseY >= rowY(rows) - 6 ? 1 : 0;
                if (direction == 0) scrollDelay = 0;
                else if (++scrollDelay >= 3) {
                    scrollDelay = 0;
                    scroll += direction;
                    clampScroll();
                    updateDrop(dragMouseY);
                }
            }
        }
    }

    private void refresh(ItemStack held, String search) {
        cancelDrag();
        snapshot = (NBTTagCompound) Bracelet.data(held)
            .copy();
        if (!search.equals(query)) scroll = 0;
        query = search;
        favorite = snapshot.getString("Favorite");
        String term = query.trim()
            .toLowerCase(Locale.ROOT);
        Comparator<Waypoint> name = Comparator.comparing(Waypoint::name, String.CASE_INSENSITIVE_ORDER);
        Comparator<Waypoint> comparator = switch (order) {
            case 1 -> name;
            case 2 -> Comparator.comparingInt(Waypoint::dimension)
                .thenComparing(name);
            case 3 -> Comparator.comparing(
                point -> !point.id()
                    .equals(favorite));
            default -> (a, b) -> 0;
        };
        filtered = Bracelet.points(held)
            .stream()
            .filter(point -> matches(point, term))
            .sorted(comparator)
            .collect(Collectors.toList());
        clampScroll();
    }

    private static boolean matches(Waypoint point, String term) {
        return point.name()
            .toLowerCase(Locale.ROOT)
            .contains(term)
            || (!term.isEmpty() && (coordinates(point).toLowerCase(Locale.ROOT)
                .contains(term) || pinyin(point.name(), term)));
    }

    private static Method findPinyin() {
        try {
            return Class.forName("com.hfstudio.neiguess.client.PinyinBridge")
                .getMethod("contains", String.class, String.class);
        } catch (ClassNotFoundException ignored) {
            return null;
        } catch (ReflectiveOperationException | LinkageError error) {
            GTNHAdjust.LOG.warn("Could not link NEI-Guess waypoint search", error);
            return null;
        }
    }

    private static boolean pinyin(String name, String term) {
        if (PINYIN == null) return false;
        try {
            return (boolean) PINYIN.invoke(null, name, term);
        } catch (ReflectiveOperationException | LinkageError error) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG.debug("NEI-Guess could not match waypoint", error);
            return false;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        drawGradientRect(0, 0, width, height, 0x88100b22, 0xd0060b16);
        drawRect(left, top, left + panelWidth, top + panelHeight, 0xff263960);
        drawGradientRect(left + 1, top + 1, left + panelWidth - 1, top + panelHeight - 1, 0xff131e35, 0xff080e1d);
        drawRect(left + 1, top + 1, left + 66, top + 3, ACCENT);
        drawRect(left + 66, top + 1, left + panelWidth - 1, top + 2, 0xff694bb4);
        fontRendererObj.drawStringWithShadow(t(recording ? "record" : "title"), left + 14, top + 15, ACCENT);
        field.drawTextBox();
        if (field.getText()
            .isEmpty())
            fontRendererObj.drawString(t(recording || editing != null ? "name" : "search"), left + 19, top + 44, MUTED);
        if (recording || editing != null) {
            button(left + panelWidth - 84, top + (recording ? 78 : 37), 70, t("save"), mouseX, mouseY);
            if (recording) return;
        } else {
            button(left + panelWidth - 100, top + 37, 86, t("sort." + order), mouseX, mouseY);
        }
        List<String> hoverText = null;
        long now = System.nanoTime();
        float ease = 1 - (float) Math.exp(-Math.min(0.06, (now - frameTime) / 1e9) * 23);
        frameTime = now;
        if (dragFrom >= 0) updateDrop(mouseY);
        int listTop = rowY(0), listBottom = rowY(rows);
        GL11.glPushAttrib(GL11.GL_SCISSOR_BIT);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        int scale = new net.minecraft.client.gui.ScaledResolution(mc, mc.displayWidth, mc.displayHeight)
            .getScaleFactor();
        GL11.glScissor(
            0,
            Math.max(0, mc.displayHeight - listBottom * scale),
            mc.displayWidth,
            (listBottom - listTop) * scale);
        for (int index = Math.max(0, scroll - 1); index < scroll + rows + 1 && index < filtered.size(); index++) {
            if (index == dragFrom) continue;
            Waypoint point = filtered.get(index);
            int shift = 0;
            if (dragFrom >= 0) {
                if (index > dragFrom && index <= dragTo) shift = -ROW;
                if (index < dragFrom && index >= dragTo) shift = ROW;
            }
            float offset = rowOffsets.getOrDefault(point.id(), 0F);
            offset += (shift - offset) * ease;
            rowOffsets.put(point.id(), offset);
            int y = rowY(index - scroll) + Math.round(offset);
            drawRow(point, y, mouseX, mouseY, false);
            int right = left + panelWidth - 15;
            if (dragFrom < 0 && editing == null && inside(mouseX, mouseY, left + 14, y, panelWidth - 29, ROW - 2)) {
                if (mouseX < left + 26) hoverText = Collections.singletonList(t("drag"));
                else if (mouseX >= right - 24) hoverText = Collections.singletonList(t("delete"));
                else if (mouseX >= right - 48) hoverText = Collections.singletonList(t("rename"));
                else if (mouseX >= right - 72) hoverText = Collections.singletonList(
                    t(
                        point.id()
                            .equals(favorite) ? "unfavorite" : "favorite"));
                else if (fontRendererObj.getStringWidth(point.name()) > panelWidth - 122) {
                    hoverText = Arrays.asList(point.name(), coordinates(point));
                }
            }
        }
        if (dragFrom >= 0) {
            int dropY = rowY(dragTo - scroll);
            int x = left + 14, right = left + panelWidth - 15;
            drawRect(x, dropY + 1, right, dropY + ROW - 2, 0x273bcac9);
            drawRect(x, dropY + 1, right, dropY + 2, ACCENT);
            int y = MathHelper.clamp_int(mouseY - dragGrab, listTop, listBottom - ROW);
            drawRect(x + 3, y + 4, right + 3, y + ROW + 2, 0x90020611);
            drawRow(filtered.get(dragFrom), y, mouseX, mouseY, true);
        }
        GL11.glPopAttrib();
        if (filtered.size() > rows) {
            int track = rows * ROW - 2;
            int thumb = Math.max(8, track * rows / filtered.size());
            int thumbY = rowY(0) + (track - thumb) * scroll / (filtered.size() - rows);
            int x = left + panelWidth - 10;
            drawRect(x, rowY(0), x + 2, rowY(0) + track, 0xff263960);
            drawRect(x, thumbY, x + 2, thumbY + thumb, PURPLE);
        }
        if (filtered.isEmpty()) fontRendererObj.drawString(t("empty"), left + 14, top + 69, MUTED);
        String footer = deleting != null ? t("confirm_delete") : t("footer", filtered.size());
        fontRendererObj.drawString(
            fontRendererObj.trimStringToWidth(footer, panelWidth - 28),
            left + 14,
            top + panelHeight - 19,
            deleting == null ? PURPLE : 0xffffa6b3);
        if (hoverText != null) drawHoveringText(hoverText, mouseX, mouseY, fontRendererObj);
    }

    /** Draws the handle, item label and controls of a waypoint card. */
    private void drawRow(Waypoint point, int y, int mouseX, int mouseY, boolean lifted) {
        int x = left + 14, right = left + panelWidth - 15;
        boolean hovered = dragFrom < 0 && inside(mouseX, mouseY, x, y, right - x, ROW - 2);
        boolean handle = hovered && mouseX < x + 12;
        boolean starred = point.id()
            .equals(favorite);
        drawRect(x, y, right, y + ROW - 2, lifted ? 0xff2a4863 : hovered ? 0xff233455 : 0xff14213b);
        drawRect(x, y, x + 2, y + ROW - 2, lifted || starred ? ACCENT : 0xff654fa0);
        if (lifted || handle) drawRect(x + 2, y, x + 12, y + ROW - 2, 0x404daec0);
        for (int dot = 0; dot < 3; dot++) {
            int dotY = y + 7 + dot * 4;
            drawRect(x + 6, dotY, x + 8, dotY + 2, lifted || handle ? ACCENT : MUTED);
        }
        int free = Math.max(1, panelWidth - 122);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(point.name(), free), x + 15, y + 3, TEXT);
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(coordinates(point), free), x + 15, y + 14, MUTED);
        int activeX = dragFrom < 0 ? mouseX : -1;
        button(right - 72, y + 2, 22, starred ? "*" : "+", activeX, mouseY);
        button(right - 48, y + 2, 22, "~", activeX, mouseY);
        button(right - 24, y + 2, 22, "×", activeX, mouseY);
    }

    private void updateDrop(int y) {
        dragMouseY = y;
        dragTo = MathHelper
            .clamp_int(scroll + Math.floorDiv(y - dragGrab + ROW / 2 - rowY(0), ROW), 0, filtered.size() - 1);
    }

    private void cancelDrag() {
        dragFrom = -1;
        scrollDelay = 0;
        rowOffsets.clear();
    }

    @Override
    protected void mouseMovedOrUp(int x, int y, int button) {
        super.mouseMovedOrUp(x, y, button);
        if (button != 0 || dragFrom < 0) return;
        updateDrop(y);
        if (dragFrom != dragTo) {
            BraceletClient.send(
                dragTo > dragFrom ? BraceletNetwork.MOVE_AFTER : BraceletNetwork.MOVE_BEFORE,
                filtered.get(dragFrom)
                    .id(),
                filtered.get(dragTo)
                    .id());
            order = 0;
            refresh(mc.thePlayer.getHeldItem(), field.getText());
        } else cancelDrag();
    }

    private void button(int x, int y, int w, String label, int mx, int my) {
        drawRect(x, y, x + w, y + 20, inside(mx, my, x, y, w, 20) ? 0xff45718e : 0xff2b3e62);
        drawRect(x, y + 19, x + w, y + 20, 0xff54779b);
        drawCenteredString(fontRendererObj, label, x + w / 2, y + 6, TEXT);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        field.mouseClicked(x, y, button);
        if (button != 0) return;
        if (recording || editing != null) {
            if (inside(x, y, left + panelWidth - 84, top + (recording ? 78 : 37), 70, 20)) save();
            return;
        }
        if (inside(x, y, left + panelWidth - 100, top + 37, 86, 20)) {
            order = (order + 1) % 4;
            scroll = 0;
            refresh(mc.thePlayer.getHeldItem(), field.getText());
            return;
        }
        for (int i = 0; i < rows && i + scroll < filtered.size(); i++) {
            if (!inside(x, y, left + 14, rowY(i), panelWidth - 29, ROW - 2)) continue;
            Waypoint point = filtered.get(i + scroll);
            int right = left + panelWidth - 15;
            if (x < left + 26) {
                if (filtered.size() > 1) {
                    dragFrom = dragTo = i + scroll;
                    dragGrab = y - rowY(i);
                    dragMouseY = y;
                    deleting = null;
                }
            } else if (x >= right - 24) {
                if (point.id()
                    .equals(deleting)) {
                    BraceletClient.send(BraceletNetwork.DELETE, point.id(), "");
                    deleting = null;
                } else deleting = point.id();
            } else if (x >= right - 48) {
                editing = point.id();
                deleting = null;
                field.setMaxStringLength(40);
                field.setText(point.name());
                field.setFocused(true);
            } else if (x >= right - 72) {
                BraceletClient.send(BraceletNetwork.FAVORITE, point.id(), "");
                deleting = null;
            } else {
                BraceletClient.send(BraceletNetwork.OPEN, point.id(), "");
                mc.displayGuiScreen(null);
            }
            return;
        }
        deleting = null;
    }

    @Override
    protected void keyTyped(char character, int key) {
        if (dragFrom >= 0) {
            if (key == Keyboard.KEY_ESCAPE) cancelDrag();
            return;
        }
        if (key == Keyboard.KEY_ESCAPE && editing != null) {
            finishRename();
        } else if ((key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) && (recording || editing != null)) {
            save();
        } else if (key == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
        } else {
            field.textboxKeyTyped(character, key);
        }
    }

    private void save() {
        String name = field.getText()
            .trim();
        if (name.isEmpty()) {
            field.setFocused(true);
            return;
        }
        if (recording) {
            BraceletClient.send(BraceletNetwork.SAVE, "", name);
            mc.displayGuiScreen(null);
        } else {
            BraceletClient.send(BraceletNetwork.RENAME, editing, name);
            finishRename();
        }
    }

    private void finishRename() {
        editing = null;
        field.setMaxStringLength(64);
        field.setText(query);
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        if (recording || editing != null) return;
        scroll -= Integer.signum(Mouse.getEventDWheel());
        clampScroll();
        if (dragFrom >= 0) updateDrop(dragMouseY);
    }

    private void clampScroll() {
        scroll = MathHelper.clamp_int(scroll, 0, Math.max(0, filtered.size() - rows));
    }

    private int rowY(int row) {
        return top + 63 + row * ROW;
    }

    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && y >= top && x < left + width && y < top + height;
    }

    private static String coordinates(Waypoint point) {
        return t(
            "coordinates",
            point.dimension(),
            MathHelper.floor_double(point.x()),
            MathHelper.floor_double(point.y()),
            MathHelper.floor_double(point.z()));
    }

    private static String t(String key, Object... args) {
        return I18n.format("gtnhadjust.rift." + key, args);
    }
}
