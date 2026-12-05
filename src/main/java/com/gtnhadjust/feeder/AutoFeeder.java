package com.gtnhadjust.feeder;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;

import com.gtnhadjust.GTNHAdjust;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.SecurityPermissions;
import appeng.api.features.IWirelessTermHandler;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import appeng.helpers.WirelessTerminalGuiObject;
import appeng.util.Platform;
import baubles.api.BaublesApi;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import squeek.applecore.api.AppleCoreAPI;
import squeek.spiceoflife.foodtracker.FoodHistory;
import squeek.spiceoflife.helpers.FoodHelper;

public final class AutoFeeder extends Item {

    private static final int EAT_TICKS = 2;
    private static final int MAX_ATTEMPTS_PER_TICK = 32;

    private final Map<EntityPlayerMP, FeedingJob> jobs = new HashMap<>();

    public AutoFeeder() {
        setUnlocalizedName("gtnhadjust.auto_feeder");
        setTextureName("gtnhadjust:auto_feeder");
        setCreativeTab(CreativeTabs.tabTools);
        setMaxStackSize(1);
        GameRegistry.registerItem(this, "auto_feeder");
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    public void registerRecipes() {
        Item ring = GameRegistry.findItem("NHUtilities", "GluttonyRing");
        if (ring == null) return;
        ItemStack terminal = AEApi.instance()
            .definitions()
            .parts()
            .terminal()
            .maybeStack(1)
            .orNull();
        if (terminal != null) GameRegistry.addShapelessRecipe(new ItemStack(this), ring, terminal);
        Item dualTerminal = GameRegistry.findItem("gtneverreset", "wireless_dual_interface_terminal");
        if (dualTerminal != null) {
            GameRegistry.addShapelessRecipe(new ItemStack(this), ring, dualTerminal);
        }
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (player instanceof EntityPlayerMP server && player.isSneaking() && !jobs.containsKey(server)) {
            TerminalAccess access = findTerminal(server, server.inventory);
            if (access == null && Loader.isModLoaded("Baubles")) {
                IInventory baubles = BaublesApi.getBaubles(server);
                if (baubles != null) access = findTerminal(server, baubles);
            }
            if (access != null) {
                start(server, stack, access);
            } else {
                server.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.unavailable"));
            }
        }
        return stack;
    }

    private static TerminalAccess findTerminal(EntityPlayerMP player, IInventory inventory) {
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack terminal = inventory.getStackInSlot(slot);
            if (terminal == null) continue;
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
            TerminalAccess access = new TerminalAccess(inventory, slot, terminal, host);
            if (access.canExtract(player) && host.getItemInventory() != null) return access;
        }
        return null;
    }

    private void start(EntityPlayerMP player, ItemStack feeder, TerminalAccess access) {
        IMEMonitor<IAEItemStack> inventory = access.host.getItemInventory();
        FoodHistory history = FoodHistory.get(player);
        Queue<IAEItemStack> foods = new ArrayDeque<>();
        for (IAEItemStack stack : inventory.getStorageList()) {
            if (stack.getStackSize() <= 0) continue;
            ItemStack sample = stack.getItemStack();
            sample.stackSize = 1;
            if (isFood(sample) && !history.hasEverEaten(sample)) {
                foods.add(
                    stack.copy()
                        .setStackSize(1));
            }
        }
        if (GTNHAdjust.debug) {
            GTNHAdjust.LOG.debug(
                "Automatic feeder queued {} ME food entries for {}",
                foods.size(),
                player.getCommandSenderName());
        }
        jobs.put(player, new FeedingJob(feeder, access, inventory, foods));
    }

    private static boolean isFood(ItemStack stack) {
        EnumAction action = stack.getItemUseAction();
        return (action == EnumAction.eat || action == EnumAction.drink) && FoodHelper.isValidFood(stack)
            && FoodHelper.isDirectlyEdible(stack);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        ItemStack held = player.getHeldItem();
        boolean holdingFeeder = player.isEntityAlive() && held != null && held.getItem() == this;
        FeedingJob job = jobs.get(player);
        if (holdingFeeder) clearHunger(player);
        if (job == null) return;
        if (!holdingFeeder || held != job.feeder || !job.access.canExtract(player)) {
            jobs.remove(player);
            return;
        }
        if (--job.delay > 0) return;
        eatNext(player, job);
        clearHunger(player);
        if (job.foods.isEmpty()) {
            jobs.remove(player);
            player.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.finished", job.eaten));
        }
    }

    private static void clearHunger(EntityPlayer player) {
        AppleCoreAPI.mutator.setHunger(player, 0);
        AppleCoreAPI.mutator.setSaturation(player, 0);
    }

    private static void eatNext(EntityPlayerMP player, FeedingJob job) {
        FoodHistory history = FoodHistory.get(player);
        WirelessTerminalGuiObject host = job.access.host;
        PlayerSource source = new PlayerSource(player, host);
        for (int i = 0; i < MAX_ATTEMPTS_PER_TICK && !job.foods.isEmpty(); i++) {
            IAEItemStack request = job.foods.remove();
            ItemStack sample = request.getItemStack();
            if (history.hasEverEaten(sample) || ForgeEventFactory.onItemUseStart(player, sample, EAT_TICKS) <= 0) {
                continue;
            }
            IAEItemStack extracted = Platform.poweredExtraction(host, job.inventory, request, source);
            if (extracted == null) continue;
            ItemStack food = extracted.getItemStack();
            ItemStack result = food.onFoodEaten(player.worldObj, player);
            result = ForgeEventFactory.onItemUseFinish(player, food, 0, result);
            if (result != null && result.stackSize > 0 && !player.inventory.addItemStackToInventory(result)) {
                player.dropPlayerItemWithRandomChoice(result, false);
            }
            job.eaten++;
            job.delay = EAT_TICKS;
            return;
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerLoggedOutEvent event) {
        jobs.remove(event.player);
    }

    public void stop() {
        jobs.clear();
    }

    private static final class TerminalAccess {

        final IInventory inventory;
        final int slot;
        final ItemStack terminal;
        final WirelessTerminalGuiObject host;

        TerminalAccess(IInventory inventory, int slot, ItemStack terminal, WirelessTerminalGuiObject host) {
            this.inventory = inventory;
            this.slot = slot;
            this.terminal = terminal;
            this.host = host;
        }

        boolean canExtract(EntityPlayerMP player) {
            IGrid grid = host.getGrid();
            if (inventory.getStackInSlot(slot) != terminal || grid == null || !host.rangeCheck()) return false;
            ISecurityGrid security = grid.getCache(ISecurityGrid.class);
            return security.hasPermission(player, SecurityPermissions.EXTRACT)
                && host.extractAEPower(1, Actionable.SIMULATE, PowerMultiplier.CONFIG) >= 1;
        }
    }

    private static final class FeedingJob {

        final ItemStack feeder;
        final TerminalAccess access;
        final IMEMonitor<IAEItemStack> inventory;
        final Queue<IAEItemStack> foods;
        int eaten;
        int delay = EAT_TICKS;

        FeedingJob(ItemStack feeder, TerminalAccess access, IMEMonitor<IAEItemStack> inventory,
            Queue<IAEItemStack> foods) {
            this.feeder = feeder;
            this.access = access;
            this.inventory = inventory;
            this.foods = foods;
        }
    }
}
