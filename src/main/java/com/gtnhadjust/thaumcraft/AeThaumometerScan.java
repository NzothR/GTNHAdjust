package com.gtnhadjust.thaumcraft;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;

import com.gtnhadjust.mixins.thaumcraft.ThaumcraftScannedItemsAccessor;

import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.data.IAEItemStack;
import appeng.tile.misc.TileInterface;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import thaumcraft.api.research.ScanResult;
import thaumcraft.common.Thaumcraft;
import thaumcraft.common.lib.network.PacketHandler;
import thaumcraft.common.lib.network.playerdata.PacketSyncScannedItems;
import thaumcraft.common.lib.research.ScanManager;

public final class AeThaumometerScan {

    private static final String NORMAL_SCAN = "@";
    private static final int ITEMS_PER_TICK = 64;
    private static final Map<EntityPlayerMP, ScanJob> JOBS = new HashMap<>();

    private AeThaumometerScan() {}

    public static void register() {
        FMLCommonHandler.instance()
            .bus()
            .register(new AeThaumometerScan());
    }

    /** Snapshots item identities in the same storage monitor the ME terminal reads. */
    public static boolean start(EntityPlayerMP player, TileInterface target) {
        IGridNode node = target.getActionableNode();
        if (node == null || !node.isActive()) return false;
        IGrid grid = node.getGrid();
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        if (!security.hasPermission(player, SecurityPermissions.EXTRACT)) return false;
        if (JOBS.containsKey(player)) return true;

        Set<Long> seen = new HashSet<>();
        ScanJob job = new ScanJob(discoveredAspects(player));
        ItemStack self = target.getSelfRep();
        if (self != null) add(job.pending, seen, self.getItem(), self.getItemDamage());
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        for (IAEItemStack stack : storage.getItemInventory()
            .getStorageList()) {
            if (stack.getStackSize() > 0) add(job.pending, seen, stack.getItem(), stack.getItemDamage());
        }
        JOBS.put(player, job);
        return true;
    }

    private static void add(Queue<ScanResult> pending, Set<Long> seen, Item item, int meta) {
        int id = Item.getIdFromItem(item);
        if (id > 0 && seen.add(((long) id << 32) | (meta & 0xffffffffL))) {
            pending.add(new ScanResult((byte) 1, id, meta, null, ""));
        }
    }

    private static int discoveredAspects(EntityPlayerMP player) {
        return Thaumcraft.proxy.getPlayerKnowledge()
            .getAspectsDiscovered(player.getCommandSenderName())
            .size();
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        ScanJob job = JOBS.get(player);
        if (job == null) return;

        ArrayList<String> scanned = new ArrayList<>();
        for (int i = 0; i < ITEMS_PER_TICK && !job.pending.isEmpty(); i++) {
            ScanResult item = job.pending.remove();
            if (!ScanManager.isValidScanTarget(player, item, NORMAL_SCAN)) continue;
            if (ScanManager.completeScan(player, item, NORMAL_SCAN)) {
                scanned.add(NORMAL_SCAN + ScanManager.generateItemHash(Item.getItemById(item.id), item.meta));
            } else job.deferred.add(item);
        }
        if (!scanned.isEmpty()) {
            job.completed += scanned.size();
            PacketSyncScannedItems packet = new PacketSyncScannedItems();
            ((ThaumcraftScannedItemsAccessor) packet).gtnhadjust$setScans(scanned);
            PacketHandler.INSTANCE.sendTo(packet, player);
        }
        if (!job.pending.isEmpty()) return;

        // New aspect discoveries can unlock items that were earlier in the inventory snapshot.
        int known = discoveredAspects(player);
        if (!job.deferred.isEmpty() && known > job.knownAspects) {
            job.knownAspects = known;
            job.pending = job.deferred;
            job.deferred = new ArrayDeque<>();
            return;
        }
        JOBS.remove(player);
        player.addChatMessage(new ChatComponentTranslation("gtnhadjust.thaumometer.ae_result", job.completed));
    }

    @SubscribeEvent
    public void onLogout(PlayerLoggedOutEvent event) {
        JOBS.remove(event.player);
    }

    private static final class ScanJob {

        Queue<ScanResult> pending = new ArrayDeque<>();
        Queue<ScanResult> deferred = new ArrayDeque<>();
        int knownAspects;
        int completed;

        ScanJob(int knownAspects) {
            this.knownAspects = knownAspects;
        }
    }
}
