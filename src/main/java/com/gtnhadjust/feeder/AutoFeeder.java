package com.gtnhadjust.feeder;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.FoodStats;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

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
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import squeek.spiceoflife.foodtracker.FoodHistory;
import squeek.spiceoflife.helpers.FoodHelper;

public final class AutoFeeder extends Item {

    private static final int EAT_TICKS = 2;
    private static final int MAX_ATTEMPTS_PER_TICK = 32;

    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("gtnha_feeder");
    private static final Queue<EntityPlayerMP> START_REQUESTS = new ConcurrentLinkedQueue<>();

    private final Map<EntityPlayerMP, FeedingJob> jobs = new HashMap<>();

    public AutoFeeder() {
        setUnlocalizedName("gtnhadjust.auto_feeder");
        setTextureName("gtnhadjust:auto_feeder");
        setCreativeTab(CreativeTabs.tabTools);
        setMaxStackSize(1);
        GameRegistry.registerItem(this, "auto_feeder");
        CHANNEL.registerMessage(StartHandler.class, StartFeeding.class, 0, Side.SERVER);
        MinecraftForge.EVENT_BUS.register(this);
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

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void onAirClick(PlayerInteractEvent event) {
        EntityPlayer player = event.entityPlayer;
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR && player.worldObj.isRemote
            && player.isSneaking()
            && isHoldingFeeder(player)) {
            CHANNEL.sendToServer(new StartFeeding());
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        for (EntityPlayerMP player; (player = START_REQUESTS.poll()) != null;) {
            if (player.playerNetServerHandler.netManager.isChannelOpen() && player.isSneaking()
                && isHoldingFeeder(player)
                && !jobs.containsKey(player)) {
                startFromTerminal(player);
            }
        }
    }

    private boolean isHoldingFeeder(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        return player.isEntityAlive() && held != null && held.getItem() == this;
    }

    private void startFromTerminal(EntityPlayerMP player) {
        TerminalAccess access = findTerminal(player, player.inventory);
        if (access == null && Loader.isModLoaded("Baubles")) {
            IInventory baubles = BaublesApi.getBaubles(player);
            if (baubles != null) access = findTerminal(player, baubles);
        }
        if (access == null) {
            player.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.unavailable"));
            return;
        }
        start(player, access);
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

    private void start(EntityPlayerMP player, TerminalAccess access) {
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
        if (foods.isEmpty()) {
            player.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.empty"));
            return;
        }
        jobs.put(player, new FeedingJob(player.inventory.currentItem, access, inventory, foods));
        player.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.started", foods.size()));
    }

    private static boolean isFood(ItemStack stack) {
        EnumAction action = stack.getItemUseAction();
        return (action == EnumAction.eat || action == EnumAction.drink) && FoodHelper.isValidFood(stack)
            && FoodHelper.isDirectlyEdible(stack);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        FeedingJob job = jobs.get(player);
        if (job == null) return;
        if (!isHoldingFeeder(player) || player.inventory.currentItem != job.feederSlot) {
            jobs.remove(player);
            return;
        }
        if (!job.access.canExtract(player)) {
            jobs.remove(player);
            player.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.unavailable"));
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

    @Override
    public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (selected && entity instanceof EntityPlayer player && isHoldingFeeder(player)) clearHunger(player);
    }

    private static void clearHunger(EntityPlayer player) {
        FoodStats food = player.getFoodStats();
        if (food.getFoodLevel() > 0 || food.getSaturationLevel() > 0) {
            food.addStats(-food.getFoodLevel(), 0);
        }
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
        START_REQUESTS.clear();
        jobs.clear();
    }

    public static final class StartFeeding implements IMessage {

        @Override
        public void fromBytes(ByteBuf buf) {}

        @Override
        public void toBytes(ByteBuf buf) {}
    }

    public static final class StartHandler implements IMessageHandler<StartFeeding, IMessage> {

        @Override
        public IMessage onMessage(StartFeeding message, MessageContext context) {
            START_REQUESTS.add(context.getServerHandler().playerEntity);
            return null;
        }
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

        final int feederSlot;
        final TerminalAccess access;
        final IMEMonitor<IAEItemStack> inventory;
        final Queue<IAEItemStack> foods;
        int eaten;
        int delay = EAT_TICKS;

        FeedingJob(int feederSlot, TerminalAccess access, IMEMonitor<IAEItemStack> inventory,
            Queue<IAEItemStack> foods) {
            this.feederSlot = feederSlot;
            this.access = access;
            this.inventory = inventory;
            this.foods = foods;
        }
    }
}
