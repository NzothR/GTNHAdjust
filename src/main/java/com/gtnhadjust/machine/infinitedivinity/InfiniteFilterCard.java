package com.gtnhadjust.machine.infinitedivinity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizons.modularui.api.UIInfos;
import com.gtnewhorizons.modularui.api.drawable.Text;
import com.gtnewhorizons.modularui.api.drawable.UITexture;
import com.gtnewhorizons.modularui.api.forge.ItemStackHandler;
import com.gtnewhorizons.modularui.api.screen.IItemWithModularUI;
import com.gtnewhorizons.modularui.api.screen.ModularWindow;
import com.gtnewhorizons.modularui.api.screen.UIBuildContext;
import com.gtnewhorizons.modularui.common.internal.network.NetworkUtils;
import com.gtnewhorizons.modularui.common.internal.wrapper.BaseSlot;
import com.gtnewhorizons.modularui.common.widget.CycleButtonWidget;
import com.gtnewhorizons.modularui.common.widget.DrawableWidget;
import com.gtnewhorizons.modularui.common.widget.SlotWidget;
import com.gtnewhorizons.modularui.common.widget.TextWidget;
import com.gtnewhorizons.modularui.common.widget.textfield.TextFieldWidget;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;

import appeng.api.AEApi;
import appeng.util.item.AEItemStack;
import appeng.util.prioitylist.OreFilteredList;
import codechicken.nei.recipe.StackInfo;
import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.gui.modularui.GTUITextures;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;
import gregtech.api.util.GTUtility.ItemId;

public final class InfiniteFilterCard extends Item implements IItemWithModularUI {

    public static final int HATCH_SLOTS = 81;
    private static final int MARKS = 63;
    private static final String NAME = "gtnhadjust.infinite_filter_card";
    private static final String WORKBENCH = "appliedenergistics2:textures/guis/cellworkbench.png";
    private static final UITexture WORKBENCH_BACKGROUND = UITexture.partly(WORKBENCH, 256, 256, 0, 0, 177, 251);
    private static final UITexture WORKBENCH_SLOTS = UITexture.partly(WORKBENCH, 256, 256, 7, 28, 169, 46);
    private static final UITexture WORKBENCH_BLANK = UITexture.partly(WORKBENCH, 256, 256, 7, 46, 169, 64);
    private static InfiniteFilterCard item;

    public static void register() {
        if (item != null) return;
        item = new InfiniteFilterCard();
        item.setUnlocalizedName(NAME)
            .setTextureName("gtnhadjust:infinite_filter_card")
            .setMaxStackSize(1)
            .setCreativeTab(CreativeTabs.tabMisc);
        GameRegistry.registerItem(item, "infinite_filter_card");
    }

    public static void registerRecipe() {
        var housing = AEApi.instance()
            .definitions()
            .materials()
            .emptyStorageCell()
            .maybeStack(1);
        if (housing.isPresent()) GTModHandler
            .addShapelessCraftingRecipe(new ItemStack(item), new Object[] { MineralMEHatch.stack(), housing.get() });
    }

    public static boolean isCard(ItemStack stack) {
        return item != null && stack != null && stack.getItem() == item;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) UIInfos.PLAYER_HELD_ITEM_UI.open(player);
        return stack;
    }

    @Override
    public ModularWindow createWindow(UIBuildContext context, ItemStack stack) {
        var player = context.getPlayer();
        var data = stack.hasTagCompound() ? (NBTTagCompound) stack.getTagCompound()
            .copy() : new NBTTagCompound();
        int heldSlot = player.inventory.currentItem;
        Runnable save = () -> {
            if (player.worldObj.isRemote || player.inventory.currentItem != heldSlot) return;
            // The held-item container locks this hotbar slot; vanilla may replace its stack with a copy.
            ItemStack current = player.inventory.getStackInSlot(heldSlot);
            if (!isCard(current)) return;
            current.setTagCompound((NBTTagCompound) data.copy());
            player.inventory.markDirty();
        };
        var marks = new ItemStackHandler(MARKS + 1) {

            @Override
            protected void onContentsChanged(int slot) {
                data.setTag("marks", serializeNBT());
                save.run();
            }
        };
        if (data.hasKey("marks", 10)) marks.deserializeNBT(data.getCompoundTag("marks"));
        var builder = ModularWindow.builder(177, 251)
            .setBackground(WORKBENCH_BACKGROUND)
            .bindPlayerInventory(player)
            .addPlayerInventoryLabel(8, 158);
        for (int row = 0; row < MARKS / 9; row++) {
            builder.widget(
                new DrawableWidget().setDrawable(() -> data.getBoolean("ore") ? WORKBENCH_BLANK : WORKBENCH_SLOTS)
                    .setPos(7, 28 + row * 18)
                    .setSize(162, 18));
        }
        builder.widget(
            TextWidget.localised("item." + NAME + ".name")
                .setPos(8, 9));
        builder.widget(
            marker(marks, 0).setPos(152, 7)
                .addTooltip(Text.localised(NAME + ".source")));
        toggle(builder, data, save, "blacklist", "W", "B", 28);
        toggle(builder, data, save, "fuzzy", "=", "~", 48);
        toggle(builder, data, save, "ore", "§8#", "§3#", 68);
        for (int i = 0; i < MARKS; i++) {
            builder.widget(
                marker(marks, i + 1).setPos(7 + i % 9 * 18, 28 + i / 9 * 18)
                    .setEnabled(widget -> !data.getBoolean("ore")));
        }
        builder.widget(
            TextWidget.localised(NAME + ".expression")
                .setPos(8, 32)
                .setEnabled(widget -> data.getBoolean("ore")));
        builder.widget(new TextFieldWidget() {

            @Override
            public boolean onKeyPressed(char character, int key) {
                String previous = getText();
                boolean handled = super.onKeyPressed(character, key);
                String next = getText();
                if (!previous.equals(next)) {
                    // Send edits while focused as well as when the field loses focus.
                    syncToServer(1, buffer -> NetworkUtils.writeStringSafe(buffer, next));
                }
                return handled;
            }
        }.setMaxLength(512)
            .setGetter(() -> data.getString("expression"))
            .setSetter(value -> {
                data.setString("expression", value.substring(0, Math.min(value.length(), 512)));
                save.run();
            })
            .setBackground(GTUITextures.BACKGROUND_TEXT_FIELD)
            .setPos(8, 46)
            .setSize(160, 18)
            .setEnabled(widget -> data.getBoolean("ore")));
        return builder.build();
    }

    private static SlotWidget marker(ItemStackHandler inventory, int index) {
        var widget = new SlotWidget(BaseSlot.phantom(inventory, index)) {

            @Override
            protected void phantomClick(ClickData click, ItemStack held) {
                if (!isEnabled()) return;
                inventory.setStackInSlot(index, held == null || click.mouseButton != 0 ? null : single(held));
            }

            @Override
            protected void handleDragAndDropServer(ClickData click, ItemStack dragged) {
                if (dragged != null && isEnabled()) inventory.setStackInSlot(index, single(dragged));
            }
        };
        widget.setBackground();
        return widget.setControlsAmount(false)
            .setRenderStackSize(false);
    }

    private static ItemStack single(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.stackSize = 1;
        return copy;
    }

    private static void toggle(ModularWindow.Builder builder, NBTTagCompound data, Runnable save, String key,
        String off, String on, int y) {
        builder.widget(new CycleButtonWidget().setToggle(() -> data.getBoolean(key), value -> {
            data.setBoolean(key, value);
            save.run();
        })
            .setTextureGetter(state -> new Text(state == 0 ? off : on))
            .addTooltip(0, Text.localised(NAME + "." + key + ".off"))
            .addTooltip(1, Text.localised(NAME + "." + key + ".on"))
            .setBackground(GTUITextures.BACKGROUND_TEXT_FIELD)
            .setPos(-20, y)
            .setSize(18, 18));
    }

    public static List<Rule> rules(List<ItemStack> cards) {
        List<Rule> rules = new ArrayList<>();
        for (ItemStack card : cards) rules.add(new Rule(card));
        return Collections.unmodifiableList(rules);
    }

    public static final class Rule {

        private final Object source;
        private final boolean blacklist;
        private final boolean fuzzy;
        private final OreFilteredList ore;
        private final boolean enabled;
        private final Set<ItemId> items = new HashSet<>();
        private final List<FluidStack> fluids = new ArrayList<>();

        Rule(ItemStack card) {
            var tag = card.getTagCompound();
            var marks = new ItemStackHandler(MARKS + 1);
            if (tag != null && tag.hasKey("marks", 10)) marks.deserializeNBT(tag.getCompoundTag("marks"));
            source = InfiniteProducts.sourceKey(marks.getStackInSlot(0));
            blacklist = tag != null && tag.getBoolean("blacklist");
            fuzzy = tag != null && tag.getBoolean("fuzzy");
            boolean oreMode = tag != null && tag.getBoolean("ore");
            String expression = oreMode ? tag.getString("expression")
                .trim() : "";
            ore = expression.isEmpty() ? null : new OreFilteredList(expression);
            if (!oreMode) {
                for (int i = 1; i < marks.getSlots(); i++) {
                    var stack = marks.getStackInSlot(i);
                    if (stack == null) continue;
                    FluidStack fluid = StackInfo.isFluidDisplayItem(stack) ? StackInfo.getFluid(stack) : null;
                    if (fluid == null) fluid = GTUtility.getFluidFromDisplayStack(stack);
                    if (fluid == null) items.add(fuzzy ? ItemId.createWithoutNBT(stack) : ItemId.create(stack));
                    else fluids.add(fluid);
                }
            }
            enabled = ore != null && !ore.isEmpty() || !items.isEmpty() || !fluids.isEmpty();
        }

        public static Rule select(List<Rule> rules, Object source) {
            Rule general = null;
            for (int i = rules.size() - 1; i >= 0; i--) {
                Rule rule = rules.get(i);
                if (!rule.enabled) continue;
                if (rule.source == null) {
                    if (general == null) general = rule;
                } else if (rule.source.equals(source)) return rule;
            }
            return general;
        }

        public boolean allows(ItemStack stack) {
            if (stack == null) return false;
            boolean match = ore == null ? items.contains(fuzzy ? ItemId.createWithoutNBT(stack) : ItemId.create(stack))
                : ore.isListed(AEItemStack.create(stack));
            return match != blacklist;
        }

        public boolean allows(FluidStack stack) {
            if (stack == null) return false;
            for (var mark : fluids) {
                if (mark.getFluid() == stack.getFluid() && (fuzzy || mark.isFluidEqual(stack))) return !blacklist;
            }
            return blacklist;
        }
    }
}
