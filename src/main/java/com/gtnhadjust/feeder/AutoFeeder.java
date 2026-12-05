package com.gtnhadjust.feeder;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;

import com.gtnhadjust.GTNHAdjust;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.config.SecurityPermissions;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.ISecurityGrid;
import appeng.api.networking.security.PlayerSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.data.IAEItemStack;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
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
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (!(player instanceof EntityPlayerMP server) || !player.isSneaking()) return false;
        TileEntity tile = world.getTileEntity(x, y, z);
        IGridNode node = null;
        if (tile instanceof IPartHost host) {
            IPart part = host.selectPart(Vec3.createVectorHelper(hitX, hitY, hitZ)).part;
            if (part != null) node = part.getGridNode();
        }
        if (node == null && tile instanceof IGridHost host) {
            node = host.getGridNode(ForgeDirection.getOrientation(side));
        }
        if (node == null) return false;
        if (canExtract(server, node.getGrid(), node)) {
            FeedingJob current = jobs.get(server);
            if (current == null || current.grid != node.getGrid() || current.feeder != stack) {
                start(server, stack, tile, node);
            }
        } else {
            server.addChatMessage(new ChatComponentTranslation("gtnhadjust.auto_feeder.unavailable"));
        }
        return true;
    }

    private void start(EntityPlayerMP player, ItemStack feeder, TileEntity tile, IGridNode node) {
        IGrid grid = node.getGrid();
        IStorageGrid storage = grid.getCache(IStorageGrid.class);
        IMEMonitor<IAEItemStack> inventory = storage.getItemInventory();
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
        jobs.put(player, new FeedingJob(feeder, tile, node, grid, inventory, foods));
    }

    private static boolean isFood(ItemStack stack) {
        EnumAction action = stack.getItemUseAction();
        return (action == EnumAction.eat || action == EnumAction.drink) && FoodHelper.isValidFood(stack)
            && FoodHelper.isDirectlyEdible(stack);
    }

    private static boolean canExtract(EntityPlayerMP player, IGrid grid, IGridNode node) {
        if (grid == null || !node.isActive() || node.getGrid() != grid) return false;
        ISecurityGrid security = grid.getCache(ISecurityGrid.class);
        return security.hasPermission(player, SecurityPermissions.EXTRACT);
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        ItemStack held = player.getHeldItem();
        boolean holdingFeeder = player.isEntityAlive() && held != null && held.getItem() == this;
        FeedingJob job = jobs.get(player);
        if (holdingFeeder) clearHunger(player);
        if (job == null) return;
        if (!holdingFeeder || held != job.feeder || !job.canContinue(player)) {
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
        player.getFoodStats()
            .setFoodLevel(0);
        player.getFoodStats()
            .setFoodSaturationLevel(0);
    }

    private static void eatNext(EntityPlayerMP player, FeedingJob job) {
        FoodHistory history = FoodHistory.get(player);
        IActionHost host = job.node.getMachine() instanceof IActionHost actionHost ? actionHost : null;
        PlayerSource source = new PlayerSource(player, host);
        for (int i = 0; i < MAX_ATTEMPTS_PER_TICK && !job.foods.isEmpty(); i++) {
            IAEItemStack request = job.foods.remove();
            ItemStack sample = request.getItemStack();
            if (history.hasEverEaten(sample) || ForgeEventFactory.onItemUseStart(player, sample, EAT_TICKS) <= 0) {
                continue;
            }
            IAEItemStack extracted = job.inventory.extractItems(request, Actionable.MODULATE, source);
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

    private static final class FeedingJob {

        final ItemStack feeder;
        final TileEntity tile;
        final IGridNode node;
        final IGrid grid;
        final IMEMonitor<IAEItemStack> inventory;
        final Queue<IAEItemStack> foods;
        int eaten;
        int delay = EAT_TICKS;

        FeedingJob(ItemStack feeder, TileEntity tile, IGridNode node, IGrid grid, IMEMonitor<IAEItemStack> inventory,
            Queue<IAEItemStack> foods) {
            this.feeder = feeder;
            this.tile = tile;
            this.node = node;
            this.grid = grid;
            this.inventory = inventory;
            this.foods = foods;
        }

        boolean canContinue(EntityPlayerMP player) {
            return player.worldObj == tile.getWorldObj() && !tile.isInvalid()
                && player.getDistanceSq(tile.xCoord + 0.5, tile.yCoord + 0.5, tile.zCoord + 0.5) <= 36
                && canExtract(player, grid, node);
        }
    }
}
