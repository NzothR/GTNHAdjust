package com.gtnhadjust.mixins.terminal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.terminal.InterfaceNames;
import com.gtnhadjust.terminal.PatternDuplicates;
import com.gtnhadjust.terminal.PatternDuplicates.Outputs;
import com.gtnhadjust.terminal.PatternUploadIndex;
import com.gtnhadjust.terminal.PatternUploadIndex.Matches;
import com.gtnhadjust.terminal.PatternUploadIndex.StoredPattern;
import com.gtnhadjust.terminal.Reflection;
import com.gtnhadjust.terminal.TerminalNotifications;
import com.gtnhadjust.terminal.TransferMetadata;
import com.xyp.gtneverreset.common.gui.container.QuickEncodingTerminalContainer;
import com.xyp.gtneverreset.common.me.PatternRecipeMap;
import com.xyp.gtneverreset.common.me.routing.ae2.GridAccess;
import com.xyp.gtneverreset.common.me.routing.ae2.ProviderCompat;
import com.xyp.gtneverreset.common.packet.InterfacePatternTarget;
import com.xyp.gtneverreset.common.packet.RecipeTransferPayload;

import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.util.IInterfaceViewable;
import appeng.container.implementations.ContainerInterfaceTerminal;
import appeng.container.slot.SlotRestrictedInput;
import appeng.util.Platform;
import gregtech.api.recipe.RecipeMap;

@Mixin(value = QuickEncodingTerminalContainer.class, remap = false)
public abstract class QuickTerminalContainerMixin {

    @Shadow
    @Final
    private ContainerInterfaceTerminal interfaceDelegate;
    @Shadow
    @Final
    private SlotRestrictedInput encodedPatternSlot;

    @Shadow
    private boolean placeEncodedPattern(InterfacePatternTarget target, ItemStack pattern) {
        throw new AssertionError();
    }

    @Shadow
    private void syncRecipePoolSlot(IInterfaceViewable provider, IInventory inventory, int slot) {
        throw new AssertionError();
    }

    @Shadow
    private void refreshCraftingAvailability(InterfacePatternTarget target) {
        throw new AssertionError();
    }

    @Shadow
    private ItemStack pendingRecipeUpload;

    @Inject(method = "applyRecipeTransfer", at = @At("RETURN"), remap = false)
    private void gtnhadjust$upload(RecipeTransferPayload payload, CallbackInfo ci) {
        if (!Platform.isServer() || !payload.shouldEncode()) return;
        TransferMetadata meta = (TransferMetadata) (Object) payload;
        String query = InterfaceNames.normalize(meta.gtnhadjust$getSearch());
        long[] clientTargets = meta.gtnhadjust$getTargets();
        if (query.isEmpty() && clientTargets.length == 0) return;
        ItemStack pattern = pendingRecipeUpload;
        if (pattern == null || encodedPatternSlot.getStack() != pattern) {
            gtnhadjust$report("编码失败：未生成新样板，请检查空白样板、配方和能源；原样板已保留。");
            return;
        }
        QuickEncodingTerminalContainer terminal = (QuickEncodingTerminalContainer) (Object) this;
        EntityPlayerMP player = (EntityPlayerMP) terminal.getPlayerInv().player;
        Outputs outputs = gtnhadjust$singleOutput(pattern, player.worldObj);
        if (outputs == null) return;
        try {
            Map<?, ?> tracked = (Map<?, ?>) Reflection.field(interfaceDelegate, "trackedById");
            Set<Long> ids = new LinkedHashSet<>();
            for (long id : clientTargets) if (tracked.containsKey(id)) ids.add(id);
            if (!query.isEmpty()) {
                RecipeMap<?> recipeMap = PatternRecipeMap.resolve(payload.getRecipeMapName());
                String recipeNameKey = recipeMap == null ? null : recipeMap.getDefaultRecipeCategory().unlocalizedName;
                for (Map.Entry<?, ?> entry : tracked.entrySet()) {
                    long id = ((Number) entry.getKey()).longValue();
                    if (ids.contains(id)) continue;
                    String rawName = (String) Reflection.field(entry.getValue(), "name");
                    if (rawName == null) continue;
                    // Default provider names may be translation keys on a dedicated server.
                    if (rawName.equals(recipeNameKey) || InterfaceNames.normalize(rawName)
                        .contains(query)
                        || InterfaceNames.normalize(StatCollector.translateToLocal(rawName))
                            .contains(query))
                        ids.add(id);
                }
            }
            if (player.inventory.getItemStack() != null) {
                gtnhadjust$report("未自动上传：鼠标上正持有物品，请先放下；样板已保留。");
                return;
            }
            IGrid grid = GridAccess.gridOf(terminal);
            if (!terminal.isValidContainer() || grid != Reflection.field(interfaceDelegate, "grid")
                || !GridAccess.canBuild(grid, player)) {
                gtnhadjust$report("未自动上传：终端未连接可用的 ME 网络；样板已保留。");
                return;
            }
            long started = GTNHAdjust.terminalDebug ? System.nanoTime() : 0;
            PatternUploadIndex index = PatternUploadIndex.get();
            NBTTagCompound key = PatternUploadIndex.patternKey(pattern);
            NBTTagCompound output = outputs.kinds()
                .iterator()
                .next();
            List<StoredPattern> singles = new ArrayList<>();
            Map<IInventory, Integer> indexedSlots = new IdentityHashMap<>();
            Map<Long, Object> eligible = new HashMap<>();
            Set<IGrid> reachable = Collections.newSetFromMap(new IdentityHashMap<>());
            for (IGrid network : GridAccess.linkedGrids(grid))
                if (GridAccess.canBuild(network, player)) reachable.add(network);
            Map<?, ?> providers = (Map<?, ?>) Reflection.field(interfaceDelegate, "tracked");
            boolean identical = false;
            boolean multiOutput = false;
            for (Map.Entry<?, ?> entry : providers.entrySet()) {
                Object tracker = entry.getValue();
                if (!gtnhadjust$isAvailable(tracker)) continue;
                IInterfaceViewable provider = (IInterfaceViewable) entry.getKey();
                IGridNode providerNode = ProviderCompat.node(provider);
                if (providerNode == null || !providerNode.isActive()
                    || !reachable.contains(providerNode.getGrid())
                    || !ProviderCompat.isLoaded(provider)) continue;
                long id = ((Number) Reflection.field(tracker, "id")).longValue();
                eligible.put(id, tracker);
                IInventory inventory = (IInventory) Reflection.field(tracker, "patterns");
                int slots = gtnhadjust$slotCount(tracker, inventory);
                if (indexedSlots.putIfAbsent(inventory, slots) != null) continue;
                World world = (World) Reflection.field(tracker, "world");
                Matches matches = index
                    .match(grid, gtnhadjust$location(tracker, world), id, inventory, slots, world, key, output);
                identical |= matches.identical();
                multiOutput |= matches.multiOutput();
                singles.addAll(matches.singles());
            }
            long indexedAt = started == 0 ? 0 : System.nanoTime();
            if (started != 0) GTNHAdjust.LOG.info(
                "Quick terminal: pattern lookup across {} inventories took {} µs",
                indexedSlots.size(),
                (indexedAt - started) / 1000);
            if (!multiOutput && identical) {
                gtnhadjust$report("未自动上传：网络中已有相同样板；新样板已保留。");
                return;
            }
            if (!multiOutput && ids.isEmpty()) {
                gtnhadjust$report("未自动上传：没有找到匹配接口（" + query + "），请等待接口列表同步。");
                return;
            }
            try {
                gtnhadjust$updatePatterns(
                    player,
                    pattern,
                    eligible,
                    ids,
                    singles,
                    multiOutput,
                    indexedSlots,
                    index,
                    grid);
            } finally {
                if (started != 0) GTNHAdjust.LOG.info(
                    "Quick terminal: pattern write and native refresh took {} µs",
                    (System.nanoTime() - indexedAt) / 1000);
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            GTNHAdjust.LOG.info("Quick terminal: upload failed", failure);
            gtnhadjust$report(
                "自动上传异常：" + failure.getClass()
                    .getSimpleName() + "，详情见日志；请检查样板槽。");
        }
    }

    @Unique
    private static boolean gtnhadjust$isAvailable(Object tracker) throws ReflectiveOperationException {
        return tracker != null && Boolean.TRUE.equals(Reflection.field(tracker, "online"))
            && Boolean.TRUE.equals(Reflection.field(tracker, "shouldDisplay"));
    }

    @Unique
    private static int gtnhadjust$slotCount(Object tracker, IInventory inventory) throws ReflectiveOperationException {
        return Math.min(((Number) Reflection.field(tracker, "numSlots")).intValue(), inventory.getSizeInventory());
    }

    /** Terminal entry IDs are per session. The durable cache uses the provider's dimension, position and face. */
    @Unique
    private static String gtnhadjust$location(Object tracker, World world) throws ReflectiveOperationException {
        return world.provider.dimensionId + "/"
            + Reflection.field(tracker, "x")
            + "/"
            + Reflection.field(tracker, "y")
            + "/"
            + Reflection.field(tracker, "z")
            + "/"
            + Reflection.field(tracker, "side");
    }

    /** Stage removals together and restore them if native placement never commits. */
    @Unique
    private void gtnhadjust$updatePatterns(EntityPlayer player, ItemStack pattern, Map<?, ?> tracked, Set<Long> ids,
        List<StoredPattern> singles, boolean multiOutput, Map<IInventory, Integer> indexedSlots,
        PatternUploadIndex index, IGrid grid) throws ReflectiveOperationException {
        Map<IInventory, Integer> preferred = new IdentityHashMap<>();
        List<StoredPattern> removed = new ArrayList<>(singles.size());
        for (StoredPattern old : singles) {
            if (!ItemStack.areItemStacksEqual(
                old.stack(),
                old.inventory()
                    .getStackInSlot(
                        old.target()
                            .getSlot()))) {
                gtnhadjust$report("未自动上传：接口样板已变更；请重新上传。");
                return;
            }
            preferred.merge(
                old.inventory(),
                old.target()
                    .getSlot(),
                Math::min);
        }

        InterfacePatternTarget attempted = null;
        IInventory destination = null;
        boolean committed = false;
        try {
            for (StoredPattern old : singles) {
                int slot = old.target()
                    .getSlot();
                if (!ItemStack.areItemStacksEqual(
                    old.stack(),
                    old.inventory()
                        .getStackInSlot(slot))) {
                    gtnhadjust$report("未自动上传：接口样板已变更；请重新上传。");
                    return;
                }
                boolean cleared;
                try {
                    old.inventory()
                        .setInventorySlotContents(slot, null);
                } finally {
                    cleared = old.inventory()
                        .getStackInSlot(slot) == null;
                    if (cleared) removed.add(old);
                }
                if (!cleared) {
                    gtnhadjust$report("未自动上传：接口拒绝取出旧样板；样板已保留。");
                    return;
                }
            }
            if (multiOutput) {
                committed = true;
                gtnhadjust$report("未自动上传：已有多产物样板包含该产物，已取出 " + removed.size() + " 张同产物的单产物样板。");
                return;
            }
            Set<Long> ordered = new LinkedHashSet<>();
            for (StoredPattern old : singles) if (ids.contains(
                old.target()
                    .getEntryId()))
                ordered.add(
                    old.target()
                        .getEntryId());
            ordered.addAll(ids);
            placement: for (long id : ordered) {
                Object tracker = tracked.get(id);
                if (!gtnhadjust$isAvailable(tracker)) continue;
                IInventory inventory = (IInventory) Reflection.field(tracker, "patterns");
                int slots = gtnhadjust$slotCount(tracker, inventory);
                int first = preferred.getOrDefault(inventory, 0);
                for (int offset = 0; offset < slots; offset++) {
                    int slot = (first + offset) % slots;
                    if (inventory.getStackInSlot(slot) != null || !inventory.isItemValidForSlot(slot, pattern))
                        continue;
                    destination = inventory;
                    attempted = new InterfacePatternTarget(id, slot);
                    boolean indexed = indexedSlots.getOrDefault(inventory, 0) == inventory.getSizeInventory();
                    if (indexed) PatternDuplicates.beginCheckedUpload(pattern);
                    try {
                        committed = placeEncodedPattern(attempted, pattern);
                    } finally {
                        if (indexed) PatternDuplicates.endCheckedUpload();
                    }
                    if (committed) {
                        pendingRecipeUpload = null;
                        break placement;
                    }
                }
            }
            if (!committed) gtnhadjust$report("未自动上传：匹配接口没有可写样板槽；新样板已保留。");
        } finally {
            // Native placement can throw while refreshing the GUI after the real inventory write.
            if (attempted != null
                && Platform.isSameItemPrecise(pattern, destination.getStackInSlot(attempted.getSlot()))) {
                committed = true;
                pendingRecipeUpload = null;
            }
            Set<IInventory> refresh = Collections.newSetFromMap(new IdentityHashMap<>());
            for (StoredPattern old : removed) {
                IInventory source = old.inventory();
                int slot = old.target()
                    .getSlot();
                ItemStack stack = old.stack();
                if (!committed) {
                    ItemStack current = source.getStackInSlot(slot);
                    if (current == null) {
                        source.setInventorySlotContents(slot, stack);
                        if (source.getStackInSlot(slot) != null) continue;
                    } else if (ItemStack.areItemStacksEqual(current, stack)) {
                        continue;
                    }
                }
                if (!player.inventory.addItemStackToInventory(stack) && stack.stackSize > 0)
                    player.dropPlayerItemWithRandomChoice(stack, false);
            }
            for (StoredPattern old : removed) {
                IInventory source = old.inventory();
                int slot = old.target()
                    .getSlot();
                if (!committed || source != destination || slot != attempted.getSlot())
                    syncRecipePoolSlot(null, source, slot);
                if ((!committed || source != destination) && refresh.add(source))
                    refreshCraftingAvailability(old.target());
                if (committed && (source != destination || slot != attempted.getSlot()))
                    gtnhadjust$updateIndexSlot(index, grid, tracked, old.target(), source);
            }
            if (committed && attempted != null)
                gtnhadjust$updateIndexSlot(index, grid, tracked, attempted, destination);
        }
        if (committed && attempted != null) {
            long id = attempted.getEntryId();
            String name = (String) Reflection.field(tracked.get(id), "name");
            TerminalNotifications.reportUpload(player, id, name, attempted.getSlot() + 1, removed.size());
        }
    }

    @Unique
    private static void gtnhadjust$updateIndexSlot(PatternUploadIndex index, IGrid grid, Map<?, ?> tracked,
        InterfacePatternTarget target, IInventory inventory) throws ReflectiveOperationException {
        Object tracker = tracked.get(target.getEntryId());
        World world = (World) Reflection.field(tracker, "world");
        index.updateSlot(grid, gtnhadjust$location(tracker, world), inventory, target.getSlot(), world);
    }

    /** Also checks GTNR's direct encode-and-upload and legacy queued upload paths. */
    @Inject(
        method = "placeEncodedPattern(Lcom/xyp/gtneverreset/common/packet/InterfacePatternTarget;Lnet/minecraft/item/ItemStack;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private void gtnhadjust$checkNativeUpload(InterfacePatternTarget target, ItemStack pattern,
        CallbackInfoReturnable<Boolean> cir) {
        if (pattern != null && !PatternDuplicates.isCheckedUpload(pattern)
            && encodedPatternSlot.getStack() == pattern
            && gtnhadjust$singleOutput(
                pattern,
                ((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player.worldObj) == null) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private Outputs gtnhadjust$singleOutput(ItemStack pattern, World world) {
        Outputs outputs = PatternDuplicates.outputs(pattern, world);
        if (outputs == null) {
            gtnhadjust$report("未自动上传：无法解析编码后的样板；样板已保留。");
            return null;
        }
        if (outputs.slots() == 1) return outputs;
        gtnhadjust$report("未自动上传：样板有 " + outputs.slots() + " 个产出槽，需要恰好一个；样板已保留。");
        return null;
    }

    @Unique
    private void gtnhadjust$report(String message) {
        TerminalNotifications.report(((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player, message);
    }
}
