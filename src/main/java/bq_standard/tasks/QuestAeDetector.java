package bq_standard.tasks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.gtnhadjust.quest.QuestAeNetwork;
import com.gtnhadjust.quest.QuestFluidAmounts;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.FuzzyMode;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.networking.security.BaseActionSource;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import baubles.api.BaublesApi;
import betterquesting.api.utils.BigItemStack;
import betterquesting.api2.utils.ParticipantInfo;
import betterquesting.api2.utils.Tuple2;
import cpw.mods.fml.common.Loader;
import gregtech.api.util.GTUtility;

/** Bridges BetterQuesting's package-private detector without changing its matching or party rules. */
public final class QuestAeDetector {

    private static final Logger LOG = LogManager.getLogger("GTNHAdjust");

    private QuestAeDetector() {}

    public static final class Result {

        public final boolean updated;
        public final List<Tuple2<UUID, int[]>> progress;

        Result(TaskRetrieval.Detector detector) {
            updated = detector.updated;
            progress = detector.progress;
        }
    }

    public static Result detect(TaskRetrieval task, ParticipantInfo info) {
        TaskRetrieval.Detector detector = new TaskRetrieval.Detector(task, info.ALL_UUIDS);
        List<EntityPlayer> players = task.consume ? Collections.singletonList(info.PLAYER) : info.ACTIVE_PLAYERS;
        for (EntityPlayer player : players) {
            InventoryPlayer inventory = player.inventory;
            for (int i = 0; i < inventory.getSizeInventory(); i++) {
                final int slot = i;
                detector.run(inventory.getStackInSlot(i), amount -> inventory.decrStackSize(slot, amount), info.UUID);
            }
        }
        EntityPlayerMP player = QuestAeNetwork.current();
        try {
            Access access = findAccess(player);
            if (access == null) {
                if (QuestAeNetwork.isDebugEnabled())
                    LOG.info("Quest AE retrieval: no wireless access for {}", player.getCommandSenderName());
                QuestAeNetwork.unavailable(player);
                return new Result(detector);
            }
            if (QuestAeNetwork.isDebugEnabled()) LOG.info(
                "Quest AE retrieval: player={} consume={} requirements={}",
                player.getCommandSenderName(),
                task.consume,
                task.requiredItems.size());
            if (access.host.extractAEPower(1, Actionable.MODULATE, PowerMultiplier.CONFIG) < 0.99)
                return new Result(detector);
            runNetwork(task, info, detector, access);
        } catch (RuntimeException failure) {
            LOG.warn("Quest AE retrieval failed for {}", player.getCommandSenderName(), failure);
            player.addChatMessage(new ChatComponentTranslation("gtnhadjust.quest.ae_error"));
        }
        return new Result(detector);
    }

    private static void runNetwork(TaskRetrieval task, ParticipantInfo info, TaskRetrieval.Detector detector,
        Access a) {
        for (IAEItemStack found : findNetworkItems(task, a.items.getStorageList())) {
            IAEItemStack simulated = a.items.extractItems(
                found.copy()
                    .setStackSize(Integer.MAX_VALUE),
                Actionable.SIMULATE,
                a.source);
            if (simulated == null || simulated.getStackSize() <= 0) continue;
            ItemStack stack = simulated.getItemStack();
            if (stack == null) continue;
            stack.stackSize = (int) Math.min(Integer.MAX_VALUE, simulated.getStackSize());
            detector.run(stack, amount -> {
                IAEItemStack extracted = a.items.extractItems(
                    found.copy()
                        .setStackSize(Math.min(amount, stack.stackSize)),
                    Actionable.MODULATE,
                    a.source);
                ItemStack result = stack.copy();
                result.stackSize = extracted == null ? 0 : (int) Math.min(Integer.MAX_VALUE, extracted.getStackSize());
                stack.stackSize -= result.stackSize;
                return result;
            }, info.UUID);
        }
        Map<IAEFluidStack, Long> remaining = new HashMap<>();
        for (BigItemStack required : task.requiredItems) {
            ItemStack prototype = required.getBaseStack()
                .copy();
            prototype.stackSize = 1;
            FluidStack fluid = GTUtility.getFluidForFilledItem(prototype, true);
            if (fluid == null || fluid.amount <= 0) continue;
            IAEFluidStack key = AEFluidStack.create(fluid);
            if (key == null || a.fluids == null) continue;
            long available = remaining.computeIfAbsent(key, ignored -> {
                IAEFluidStack found = a.fluids.extractItems(
                    key.copy()
                        .setStackSize(Long.MAX_VALUE),
                    Actionable.SIMULATE,
                    a.source);
                return found == null ? 0L : found.getStackSize();
            });
            int units = QuestFluidAmounts.containers(available, fluid.amount);
            if (units <= 0) continue;
            int[][] before = detector.progress.stream()
                .map(
                    pair -> pair.getSecond()
                        .clone())
                .toArray(int[][]::new);
            prototype.stackSize = units;
            detector.run(prototype, amount -> {
                int wanted = Math.min(amount, prototype.stackSize);
                IAEFluidStack extracted = a.fluids.extractItems(
                    key.copy()
                        .setStackSize((long) wanted * fluid.amount),
                    Actionable.MODULATE,
                    a.source);
                long got = extracted == null ? 0 : extracted.getStackSize();
                int delivered = (int) (got / fluid.amount);
                if (got % fluid.amount != 0) {
                    IAEFluidStack refund = extracted.copy()
                        .setStackSize(got % fluid.amount);
                    IAEFluidStack notReturned = a.fluids.injectItems(refund, Actionable.MODULATE, a.source);
                    if (notReturned != null) LOG.error(
                        "Could not return {} mB after partial quest fluid extraction",
                        notReturned.getStackSize());
                }
                ItemStack result = prototype.copy();
                result.stackSize = delivered;
                prototype.stackSize -= delivered;
                return result;
            }, info.UUID);
            long used = 0;
            for (int n = 0; n < before.length; n++) {
                long person = 0;
                int[] after = detector.progress.get(n)
                    .getSecond();
                for (int i = 0; i < after.length; i++) person += Math.max(0, after[i] - before[n][i]);
                used = Math.max(used, person);
            }
            remaining.put(key, Math.max(0, available - used * fluid.amount));
        }
    }

    private static Set<IAEItemStack> findNetworkItems(TaskRetrieval task, IItemList<IAEItemStack> storage) {
        Set<IAEItemStack> matches = new LinkedHashSet<>();
        Set<Item> wildcardItems = new HashSet<>();
        for (BigItemStack required : task.requiredItems) {
            List<ItemStack> candidates = new ArrayList<>();
            candidates.add(required.getBaseStack());
            // BetterQuesting expands wildcard variants via the client-only creative inventory.
            if (!required.getOreDict()
                .isEmpty()) candidates.addAll(OreDictionary.getOres(required.getOreDict(), false));
            for (ItemStack candidate : candidates) {
                if (candidate.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    wildcardItems.add(candidate.getItem());
                    continue;
                }
                IAEItemStack key = AEItemStack.create(candidate);
                if (key == null) continue;
                for (IAEItemStack found : storage.findFuzzy(key, FuzzyMode.IGNORE_ALL)) {
                    if (found.getStackSize() > 0) matches.add(found.copy());
                }
            }
        }
        if (!wildcardItems.isEmpty()) {
            for (IAEItemStack found : storage) {
                if (found.getStackSize() > 0 && wildcardItems.contains(found.getItem())) matches.add(found.copy());
            }
        }
        return matches;
    }

    private static Access findAccess(EntityPlayerMP player) {
        List<ItemStack> terminals = new ArrayList<>();
        if (Loader.isModLoaded("Baubles")) {
            IInventory baubles = BaublesApi.getBaubles(player);
            if (baubles != null)
                for (int i = 0; i < baubles.getSizeInventory(); i++) terminals.add(baubles.getStackInSlot(i));
        }
        Collections.addAll(terminals, player.inventory.mainInventory);
        for (ItemStack terminal : terminals) {
            if (terminal == null) continue;
            try {
                IWirelessTermHandler handler = AEApi.instance()
                    .registries()
                    .wireless()
                    .getWirelessTerminalHandler(terminal);
                if (handler == null || !handler.hasPower(player, 1, terminal)) continue;
                WirelessTerminalGuiObject host = new WirelessTerminalGuiObject(
                    handler,
                    terminal,
                    player,
                    player.worldObj,
                    -1,
                    0,
                    0);
                if (!host.rangeCheck() || host.getGrid() == null) continue;
                ISecurityGrid security = host.getGrid()
                    .getCache(ISecurityGrid.class);
                if (security == null || !security.hasPermission(player, SecurityPermissions.EXTRACT)) continue;
                if (host.getItemInventory() == null
                    || host.extractAEPower(1, Actionable.SIMULATE, PowerMultiplier.CONFIG) < 0.99) continue;
                return new Access(host, new PlayerSource(player, host));
            } catch (RuntimeException failure) {
                if (QuestAeNetwork.isDebugEnabled()) LOG.warn("Quest AE terminal access failed", failure);
            }
        }
        return null;
    }

    private static final class Access {

        final WirelessTerminalGuiObject host;
        final IMEMonitor<IAEItemStack> items;
        final IMEMonitor<IAEFluidStack> fluids;
        final BaseActionSource source;

        Access(WirelessTerminalGuiObject host, BaseActionSource source) {
            this.host = host;
            this.items = host.getItemInventory();
            this.fluids = host.getFluidInventory();
            this.source = source;
        }
    }
}
