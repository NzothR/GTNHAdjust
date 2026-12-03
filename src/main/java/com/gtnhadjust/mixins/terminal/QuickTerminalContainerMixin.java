package com.gtnhadjust.mixins.terminal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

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
import com.gtnhadjust.terminal.Reflection;
import com.gtnhadjust.terminal.TerminalNotifications;
import com.gtnhadjust.terminal.TransferMetadata;
import com.xyp.gtneverreset.common.gui.container.QuickEncodingTerminalContainer;
import com.xyp.gtneverreset.common.me.PatternRecipeMap;
import com.xyp.gtneverreset.common.packet.InterfacePatternTarget;
import com.xyp.gtneverreset.common.packet.RecipeTransferPayload;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.crafting.ICraftingPatternDetails;
import appeng.api.storage.data.IAEStack;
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
        if (!gtnhadjust$hasSingleOutput(pattern)) return;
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
            if (((QuickEncodingTerminalContainer) (Object) this).getPlayerInv()
                .getItemStack() != null) {
                gtnhadjust$report("未自动上传：鼠标上正持有物品，请先放下；样板已保留。");
                return;
            }
            int rejected = 0, available = 0;
            for (long id : ids) {
                Object tracker = tracked.get(id);
                if (tracker == null || !Boolean.TRUE.equals(Reflection.field(tracker, "online"))
                    || !Boolean.TRUE.equals(Reflection.field(tracker, "shouldDisplay"))) continue;
                IInventory inventory = (IInventory) Reflection.field(tracker, "patterns");
                available++;
                if (GTNHAdjust.patternDeduplication && PatternDuplicates.contains(
                    inventory,
                    -1,
                    pattern,
                    ((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player.worldObj)) {
                    gtnhadjust$report("未自动上传：目标接口已有产物种类和 NBT 完全相同的样板；样板已保留。");
                    return;
                }
                int slots = Math
                    .min(((Number) Reflection.field(tracker, "numSlots")).intValue(), inventory.getSizeInventory());
                for (int slot = 0; slot < slots; slot++) {
                    if (inventory.getStackInSlot(slot) != null) continue;
                    if (!inventory.isItemValidForSlot(slot, pattern)) {
                        rejected++;
                        continue;
                    }
                    Object rawName = Reflection.field(tracker, "name");
                    if (placeEncodedPattern(new InterfacePatternTarget(id, slot), pattern)) {
                        pendingRecipeUpload = null;
                        TerminalNotifications.reportUpload(
                            ((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player,
                            id,
                            rawName instanceof String ? (String) rawName : "",
                            slot + 1);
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

    /** Also checks GTNR's direct encode-and-upload and legacy queued upload paths. */
    @Inject(
        method = "placeEncodedPattern(Lcom/xyp/gtneverreset/common/packet/InterfacePatternTarget;Lnet/minecraft/item/ItemStack;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 1)
    private void gtnhadjust$checkNativeUpload(InterfacePatternTarget target, ItemStack pattern,
        CallbackInfoReturnable<Boolean> cir) {
        if (pattern != null && encodedPatternSlot.getStack() == pattern && !gtnhadjust$hasSingleOutput(pattern)) {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private boolean gtnhadjust$hasSingleOutput(ItemStack pattern) {
        try {
            if (pattern.getItem() instanceof ICraftingPatternItem item) {
                ICraftingPatternDetails details = item.getPatternForItem(
                    pattern,
                    ((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player.worldObj);
                if (details != null && details.getAEOutputs() != null) {
                    int count = 0;
                    for (IAEStack<?> output : details.getAEOutputs()) {
                        if (output != null && output.getStackSize() > 0) count++;
                    }
                    if (count == 1) return true;
                    gtnhadjust$report("未自动上传：样板有 " + count + " 个产出槽，需要恰好一个；样板已保留。");
                    return false;
                }
            }
        } catch (RuntimeException failure) {
            if (GTNHAdjust.terminalDebug)
                GTNHAdjust.LOG.info("Quick terminal: could not decode upload outputs", failure);
        }
        gtnhadjust$report("未自动上传：无法解析编码后的样板；样板已保留。");
        return false;
    }

    @Unique
    private void gtnhadjust$report(String message) {
        TerminalNotifications.report(((QuickEncodingTerminalContainer) (Object) this).getPlayerInv().player, message);
    }
}
