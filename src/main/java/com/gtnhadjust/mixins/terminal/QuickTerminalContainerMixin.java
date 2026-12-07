package com.gtnhadjust.mixins.terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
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
import com.gtnhadjust.terminal.Reflection;
import com.gtnhadjust.terminal.TerminalNotifications;
import com.gtnhadjust.terminal.TransferMetadata;
import com.xyp.gtneverreset.common.gui.container.QuickEncodingTerminalContainer;
import com.xyp.gtneverreset.common.me.PatternRecipeMap;
import com.xyp.gtneverreset.common.me.routing.ae2.Patterns;
import com.xyp.gtneverreset.common.packet.InterfacePatternTarget;
import com.xyp.gtneverreset.common.packet.RecipeTransferPayload;

import appeng.api.implementations.ICraftingPatternItem;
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
        EntityPlayer player = ((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player;
        Outputs outputs = gtnhadjust$singleOutput(pattern, player.worldObj);
        if (outputs == null) return;
        try {
            Map<?, ?> tracked = (Map<?, ?>) Reflection.field(interfaceDelegate, "trackedById");
            List<Long> ids = new ArrayList<>();
            for (long id : clientTargets) if (tracked.containsKey(id) && !ids.contains(id)) ids.add(id);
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
            if (ids.isEmpty()) {
                gtnhadjust$report("未自动上传：没有找到匹配接口（" + query + "），请等待接口列表同步。");
                return;
            }
            if (player.inventory.getItemStack() != null) {
                gtnhadjust$report("未自动上传：鼠标上正持有物品，请先放下；样板已保留。");
                return;
            }
            NBTTagCompound output = outputs.kinds()
                .iterator()
                .next();
            InterfacePatternTarget existing = null;
            IInventory source = null;
            for (Map.Entry<?, ?> entry : tracked.entrySet()) {
                Object tracker = entry.getValue();
                if (!gtnhadjust$isAvailable(tracker)) continue;
                IInventory inventory = (IInventory) Reflection.field(tracker, "patterns");
                World world = (World) Reflection.field(tracker, "world");
                int slots = gtnhadjust$slotCount(tracker, inventory);
                for (int slot = 0; slot < slots; slot++) {
                    ItemStack stored = inventory.getStackInSlot(slot);
                    if (stored == null || !(stored.getItem() instanceof ICraftingPatternItem)) continue;
                    if (Patterns.sameEncodedPattern(pattern, stored) || Platform.isSameItemPrecise(pattern, stored)) {
                        gtnhadjust$report("未自动上传：网络中已有相同样板；新样板已保留。");
                        return;
                    }
                    // AE decoding can mark invalid patterns, so inspect a copy of each stored stack.
                    Outputs storedOutputs = PatternDuplicates.outputs(stored.copy(), world);
                    if (storedOutputs == null || !storedOutputs.kinds()
                        .contains(output)) continue;
                    if (storedOutputs.slots() > 1) {
                        gtnhadjust$report("未自动上传：已有多产物样板包含该产物；新旧样板已保留。");
                        return;
                    }
                    if (existing != null) {
                        if (source == inventory && existing.getSlot() == slot) continue;
                        gtnhadjust$report("未自动上传：有多个同产物的旧样板；新旧样板已保留。");
                        return;
                    }
                    existing = new InterfacePatternTarget(((Number) entry.getKey()).longValue(), slot);
                    source = inventory;
                }
            }
            if (existing != null && ids.remove(existing.getEntryId())) ids.add(0, existing.getEntryId());
            int rejected = 0, available = 0;
            for (long id : ids) {
                Object tracker = tracked.get(id);
                if (!gtnhadjust$isAvailable(tracker)) continue;
                IInventory inventory = (IInventory) Reflection.field(tracker, "patterns");
                available++;
                int slots = gtnhadjust$slotCount(tracker, inventory);
                int preferred = source == inventory ? existing.getSlot() : -1;
                // Reuse the old slot first if the interface also matches the upload search.
                for (int offset = 0; offset < slots; offset++) {
                    int slot = (Math.max(0, preferred) + offset) % slots;
                    if (slot != preferred && inventory.getStackInSlot(slot) != null) continue;
                    if (!inventory.isItemValidForSlot(slot, pattern)) {
                        rejected++;
                        continue;
                    }
                    Object rawName = Reflection.field(tracker, "name");
                    InterfacePatternTarget target = new InterfacePatternTarget(id, slot);
                    if (gtnhadjust$placeOrUpdate(player, target, inventory, pattern, existing, source)) {
                        pendingRecipeUpload = null;
                        TerminalNotifications
                            .reportUpload(player, id, rawName instanceof String ? (String) rawName : "", slot + 1);
                        return;
                    }
                }
            }
            if (rejected > 0) gtnhadjust$report("未自动上传：接口拒绝接收样板（" + rejected + " 个槽位）；样板已保留。");
            else if (available == 0) gtnhadjust$report("未自动上传：匹配的接口离线、隐藏或已失效；样板已保留。");
            else gtnhadjust$report("未自动上传：匹配接口没有空样板槽，或写入失败；样板已保留。");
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

    /** Hold the old stack until native placement commits, so a rejected write can restore the original slot. */
    @Unique
    private boolean gtnhadjust$placeOrUpdate(EntityPlayer player, InterfacePatternTarget target, IInventory destination,
        ItemStack pattern, InterfacePatternTarget existing, IInventory source) {
        if (existing == null) return placeEncodedPattern(target, pattern);
        int slot = existing.getSlot();
        ItemStack previous = source.getStackInSlot(slot);
        try {
            source.setInventorySlotContents(slot, null);
            return source.getStackInSlot(slot) == null && placeEncodedPattern(target, pattern);
        } finally {
            ItemStack placed = destination.getStackInSlot(target.getSlot());
            if (Platform.isSameItemPrecise(pattern, placed)) {
                pendingRecipeUpload = null;
                if (!player.inventory.addItemStackToInventory(previous) && previous.stackSize > 0)
                    player.dropPlayerItemWithRandomChoice(previous, false);
                if (source != destination || slot != target.getSlot()) syncRecipePoolSlot(null, source, slot);
                if (source != destination) refreshCraftingAvailability(existing);
            } else if (source.getStackInSlot(slot) == null) {
                source.setInventorySlotContents(slot, previous);
                syncRecipePoolSlot(null, source, slot);
                refreshCraftingAvailability(existing);
            }
        }
    }

    /** Also checks GTNR's direct encode-and-upload and legacy queued upload paths. */
    @Inject(
        method = "placeEncodedPattern(Lcom/xyp/gtneverreset/common/packet/InterfacePatternTarget;Lnet/minecraft/item/ItemStack;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private void gtnhadjust$checkNativeUpload(InterfacePatternTarget target, ItemStack pattern,
        CallbackInfoReturnable<Boolean> cir) {
        if (pattern != null && encodedPatternSlot.getStack() == pattern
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
