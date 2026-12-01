package com.gtnhadjust.bracelet;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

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
    private String query, favorite = "", editing, deleting;

    BraceletScreen(boolean recording) {
        this.recording = recording;
    }

    @Override
    public void initGui() {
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
        }
    }

    private void refresh(ItemStack held, String search) {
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
            default -> Comparator.comparing(
                point -> !point.id()
                    .equals(favorite));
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
        for (int i = 0; i < rows && i + scroll < filtered.size(); i++) {
            Waypoint point = filtered.get(i + scroll);
            int x = left + 14, y = rowY(i), right = left + panelWidth - 15;
            boolean hovered = inside(mouseX, mouseY, x, y, panelWidth - 29, ROW - 2);
            drawRect(x, y, right, y + ROW - 2, hovered ? 0xff233455 : 0xff14213b);
            drawRect(
                x,
                y,
                x + 2,
                y + ROW - 2,
                point.id()
                    .equals(favorite) ? ACCENT : 0xff654fa0);
            int free = Math.max(1, panelWidth - 116);
            fontRendererObj.drawString(fontRendererObj.trimStringToWidth(point.name(), free), x + 9, y + 3, TEXT);
            fontRendererObj
                .drawString(fontRendererObj.trimStringToWidth(coordinates(point), free), x + 9, y + 14, MUTED);
            button(
                right - 72,
                y + 2,
                22,
                point.id()
                    .equals(favorite) ? "*" : "+",
                mouseX,
                mouseY);
            button(right - 48, y + 2, 22, "~", mouseX, mouseY);
            button(right - 24, y + 2, 22, "×", mouseX, mouseY);
            if (hovered && editing == null) {
                if (mouseX >= right - 24) hoverText = Collections.singletonList(t("delete"));
                else if (mouseX >= right - 48) hoverText = Collections.singletonList(t("rename"));
                else if (mouseX >= right - 72) hoverText = Collections.singletonList(
                    t(
                        point.id()
                            .equals(favorite) ? "unfavorite" : "favorite"));
                else if (fontRendererObj.getStringWidth(point.name()) > free) {
                    hoverText = Arrays.asList(point.name(), coordinates(point));
                }
            }
        }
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
            order = (order + 1) % 3;
            scroll = 0;
            refresh(mc.thePlayer.getHeldItem(), field.getText());
            return;
        }
        for (int i = 0; i < rows && i + scroll < filtered.size(); i++) {
            if (!inside(x, y, left + 14, rowY(i), panelWidth - 29, ROW - 2)) continue;
            Waypoint point = filtered.get(i + scroll);
            int right = left + panelWidth - 15;
            if (x >= right - 24) {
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
