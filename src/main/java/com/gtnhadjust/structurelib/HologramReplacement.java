package com.gtnhadjust.structurelib;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.util.ChatComponentText;
import net.minecraft.world.World;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.world.BlockEvent;

import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IItemSource;
import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.IStructureElement.BlocksToPlace;
import com.gtnewhorizon.structurelib.structure.IStructureElement.PlaceResult;
import com.gtnewhorizon.structurelib.structure.IStructureElementChain;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.projector.ProjectorBlueprint;
import com.gtnhadjust.projector.ProjectorItem;

/** Conservative channel-aware replacement; unknown or stateful block types are never removed. */
public final class HologramReplacement {

    private HologramReplacement() {}

    public static <T> PlaceResult tryReplace(IStructureElement<T> element, T controller, World world, int x, int y,
        int z, ItemStack trigger, AutoPlaceEnvironment env) {
        HologramReplacementContext state = HologramReplacementContext.current();
        if (state == null) return null;
        ItemStack target = replacementTarget(element, controller, world, x, y, z, trigger, env);
        if (target == null) return null;
        Block old = world.getBlock(x, y, z);
        int oldMeta = world.getBlockMetadata(x, y, z);
        ArrayList<ItemStack> drops = old.getDrops(world, x, y, z, oldMeta, 0);
        if (!(env.getActor() instanceof EntityPlayerMP player)) return PlaceResult.SKIP;
        IItemSource source = env.getSource();
        if (!source.takeOne(target, true)) {
            player.addChatMessage(new ChatComponentText("[全息投影仪] 缺少目标等级方块：" + target.getDisplayName()));
            return PlaceResult.REJECT;
        }
        if (!world.canMineBlock(player, x, y, z) || !player.canPlayerEdit(x, y, z, ForgeDirection.UP.ordinal(), target))
            return PlaceResult.REJECT;
        BlockEvent.BreakEvent event = ForgeHooks
            .onBlockBreakEvent(world, player.theItemInWorldManager.getGameType(), player, x, y, z);
        if (event == null || event.isCanceled()
            || world.getBlock(x, y, z) != old
            || world.getBlockMetadata(x, y, z) != oldMeta
            || world.getTileEntity(x, y, z) != null) {
            player.playerNetServerHandler.sendPacket(new S23PacketBlockChange(x, y, z, world));
            return PlaceResult.REJECT;
        }
        if (!source.takeOne(target, false)) {
            player.playerNetServerHandler.sendPacket(new S23PacketBlockChange(x, y, z, world));
            return PlaceResult.REJECT;
        }
        boolean success = ReplacementTransaction.execute(new ReplacementTransaction.Steps() {

            @Override
            public boolean remove() {
                return old.removedByPlayer(world, player, x, y, z, false);
            }

            @Override
            public boolean isEmpty() {
                return world.isAirBlock(x, y, z);
            }

            @Override
            public boolean place() {
                ItemStack placed = target.copy();
                if (!placed.tryPlaceItemIntoWorld(player, world, x, y, z, ForgeDirection.UP.ordinal(), .5f, .5f, .5f))
                    return false;
                return world.getBlock(x, y, z) == Block.getBlockFromItem(target.getItem())
                    && element.couldBeValid(controller, world, x, y, z, trigger);
            }

            @Override
            public boolean isOriginal() {
                return world.getBlock(x, y, z) == old && world.getBlockMetadata(x, y, z) == oldMeta;
            }

            @Override
            public boolean restore() {
                return world.setBlock(x, y, z, old, oldMeta, 3);
            }

            @Override
            public void returnOriginal() {
                giveBack(player, drops.get(0));
            }

            @Override
            public void refundReplacement() {
                giveBack(player, target);
            }

            @Override
            public void markChanged() {
                state.changed = true;
            }
        });
        if (success && GTNHAdjust.debug) GTNHAdjust.LOG
            .info("[hologram] replaced {}:{} -> {} at {},{},{} channel={}", old, oldMeta, target, x, y, z, "selected");
        return success ? PlaceResult.ACCEPT : PlaceResult.REJECT;
    }

    public static <T> boolean canReplace(IStructureElement<T> element, T controller, World world, int x, int y, int z,
        ItemStack trigger, AutoPlaceEnvironment env) {
        return replacementTarget(element, controller, world, x, y, z, trigger, env) != null;
    }

    /** Finds the selected tier block only when the existing block belongs to a different supported tier. */
    public static <T> ItemStack replacementTarget(IStructureElement<T> element, T controller, World world, int x, int y,
        int z, ItemStack trigger, AutoPlaceEnvironment env) {
        if (!ProjectorItem.replaceTiers(trigger) || !ChannelDataAccessor.hasSubChannel(trigger)
            || !world.blockExists(x, y, z)
            || world.isAirBlock(x, y, z)
            || world.getTileEntity(x, y, z) != null) return null;
        Block old = world.getBlock(x, y, z);
        if (old.getBlockHardness(world, x, y, z) < 0) return null;
        ItemStack oldStack = placedStack(old, world.getBlockMetadata(x, y, z));
        if (oldStack == null) return null;

        String master = ProjectorItem.BUILD_SIZE;
        Collection<String> declared = channels(element);
        Set<String> selected = new LinkedHashSet<>();
        ChannelDataAccessor.iterateChannelData(trigger)
            .forEach(entry -> {
                String name = entry.getKey();
                if (name.equals(master) || declared.isEmpty() || declared.contains(name)) selected.add(name);
            });
        if (selected.isEmpty()) return null;

        ItemStack target = tierStack(element, controller, world, x, y, z, trigger, env);
        if (target == null || sameItem(oldStack, target)) return null;

        int oldMeta = world.getBlockMetadata(x, y, z);
        ArrayList<ItemStack> drops = old.getDrops(world, x, y, z, oldMeta, 0);
        if (drops == null || drops.size() != 1 || drops.get(0).stackSize != 1 || !sameItem(drops.get(0), oldStack))
            return null;

        boolean matchesSelected = element.couldBeValid(controller, world, x, y, z, trigger);
        for (String channel : selected) {
            ItemStack alternate = trigger.copy();
            int current = ChannelDataAccessor.getChannelData(trigger, channel);
            for (int tier = 1; tier <= 64; tier++) {
                if (tier == current) continue;
                ChannelDataAccessor.setChannelData(alternate, channel, tier);
                if (channel.equals(master)) alternate.stackSize = tier;
                ItemStack other = tierStack(element, controller, world, x, y, z, alternate, env);
                if (other == null || sameItem(target, other)) continue;
                if (sameItem(oldStack, other)
                    || !matchesSelected && element.couldBeValid(controller, world, x, y, z, alternate)) return target;
            }
        }
        return null;
    }

    /** A tiered position can offer other materials too. Its hint identifies the channel's canonical block. */
    private static <T> ItemStack tierStack(IStructureElement<T> element, T controller, World world, int x, int y, int z,
        ItemStack trigger, AutoPlaceEnvironment env) {
        BlocksToPlace choices = element.getBlocksToPlace(controller, world, x, y, z, trigger, env);
        if (choices == null) return null;
        ItemStack target = onlyStack(choices);
        if (target == null) {
            var hint = ProjectorBlueprint.hint(element, controller, world, x, y, z, trigger);
            if (hint.block == null || hint.block == Blocks.air
                || Item.getItemFromBlock(hint.block) == null
                || choices.getPredicate() == null) return null;
            target = BlocksToPlace.create(hint.block, hint.meta)
                .getStacks()
                .iterator()
                .next();
            if (!choices.getPredicate()
                .test(target)) return null;
        }
        return target.getItem() instanceof ItemBlock && !target.hasTagCompound() ? target : null;
    }

    private static ItemStack placedStack(Block block, int meta) {
        Item item = Item.getItemFromBlock(block);
        return item == null ? null : new ItemStack(item, 1, block.damageDropped(meta));
    }

    /** Already installed target blocks remain valid while the controller is between tiers. */
    public static <T> boolean matchesPlacement(IStructureElement<T> element, T controller, World world, int x, int y,
        int z, ItemStack trigger, AutoPlaceEnvironment env) {
        if (!ProjectorItem.replaceTiers(trigger) || !ChannelDataAccessor.hasSubChannel(trigger)
            || world.isAirBlock(x, y, z)
            || world.getTileEntity(x, y, z) != null
            || !element.couldBeValid(controller, world, x, y, z, trigger)) return false;
        ItemStack old = placedStack(world.getBlock(x, y, z), world.getBlockMetadata(x, y, z));
        return sameItem(old, tierStack(element, controller, world, x, y, z, trigger, env));
    }

    public static Collection<String> channels(IStructureElement<?> element) {
        Set<String> result = new LinkedHashSet<>();
        Set<IStructureElement<?>> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        collectChannels(element, result, visited, 0);
        return result;
    }

    private static void collectChannels(IStructureElement<?> element, Set<String> result,
        Set<IStructureElement<?>> visited, int depth) {
        if (element == null || depth > 8 || !visited.add(element)) return;
        result.addAll(element.getChannels());
        if (element instanceof IStructureElementChain<?>chain) {
            for (IStructureElement<?> fallback : chain.fallbacks())
                collectChannels(fallback, result, visited, depth + 1);
        }
        // GT's trigger-transform wrapper delegates placement but omits getChannels().
        for (Class<?> type = element.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                    || !IStructureElement.class.isAssignableFrom(field.getType())) continue;
                try {
                    field.setAccessible(true);
                    collectChannels((IStructureElement<?>) field.get(element), result, visited, depth + 1);
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    if (GTNHAdjust.debug) GTNHAdjust.LOG.debug("[hologram] cannot inspect structure wrapper", failure);
                }
            }
        }
    }

    private static ItemStack onlyStack(BlocksToPlace blocks) {
        if (blocks == null || blocks.getStacks() == null) return null;
        ItemStack only = null;
        for (ItemStack candidate : blocks.getStacks()) {
            if (candidate == null || candidate.getItem() == null) return null;
            if (only != null && !sameItem(only, candidate)) return null;
            only = candidate.copy();
            only.stackSize = 1;
        }
        return only;
    }

    private static boolean sameItem(ItemStack a, ItemStack b) {
        return a != null && b != null && a.isItemEqual(b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static void giveBack(EntityPlayerMP player, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return;
        ItemStack remaining = stack.copy();
        if (player.inventory.addItemStackToInventory(remaining)) return;
        if (cpw.mods.fml.common.Loader.isModLoaded("appliedenergistics2"))
            remaining = AeAutoPlaceItemSource.returnToNetwork(player, remaining);
        if (remaining != null && remaining.stackSize > 0) player.dropPlayerItemWithRandomChoice(remaining, false);
    }
}
