package com.gtnhadjust.projector;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.BlockGlass;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.IChunkLoader;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.world.BlockEvent;

import com.gtnewhorizon.structurelib.alignment.constructable.IConstructable;
import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnhadjust.GTNHAdjust;

import appeng.me.helpers.IGridProxyable;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEMultiBlockBase;

public final class ProjectorCut {

    static final String MODE = "projectorCut";
    static final String VIEW = "projectorCutView";
    private static final int SCAN = 1, MARKED = 2, PINNED = 3, MOVE = 4, CANCEL = 5, FAILED = 6, MARKING = 7,
        FINISH = 8, CANCEL_FINISH = 9;
    private static final int SOURCE = 0, HELD = 1, PLACED = 2, DEPLOYED = 3;
    private static final Block PLACEHOLDER = new BlockGlass(Material.glass, false) {

        @Override
        public int getRenderColor(int meta) {
            return 0xff6969;
        }

        @Override
        public int colorMultiplier(net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return getRenderColor(0);
        }
    }.setBlockName("gtnhadjust.projector_cut_placeholder")
        .setBlockTextureName("minecraft:glass")
        .setBlockUnbreakable()
        .setResistance(6000000);

    private static final java.util.Map<EntityPlayerMP, String> SENT_GEOMETRY = new java.util.WeakHashMap<>();
    private static final java.util.Map<EntityPlayerMP, Integer> NEXT_BATCH = new java.util.WeakHashMap<>();
    private static BlockEvent permissionProbe;
    private static WorldServer session;
    private static NBTTagCompound journal;

    public static void registerBlock() {
        GameRegistry.registerBlock(PLACEHOLDER, null, "projector_cut_placeholder");
    }

    public static void stop() {
        SENT_GEOMETRY.clear();
        NEXT_BATCH.clear();
        session = null;
        journal = null;
    }

    static boolean enabled(ItemStack stack) {
        return ProjectorItem.mode(stack, MODE);
    }

    static NBTTagCompound view(ItemStack stack) {
        return stack.hasTagCompound() ? stack.getTagCompound()
            .getCompoundTag(VIEW) : new NBTTagCompound();
    }

    /** All dimension pairs share the overworld save directory; task data never travels in inventory packets. */
    private static NBTTagCompound journal() {
        WorldServer world = DimensionManager.getWorld(0);
        if (world == session && journal != null) return journal;
        session = world;
        journal = null;
        File file = file();
        if (!file.exists()) {
            journal = new NBTTagCompound();
        } else {
            try {
                journal = CompressedStreamTools.readCompressed(new FileInputStream(file));
            } catch (IOException error) {
                throw new IllegalStateException("Could not read projector cut journal", error);
            }
        }
        return journal;
    }

    private static File file() {
        return new File(
            session.getSaveHandler()
                .getWorldDirectory(),
            "gtnhadjust-projector-cut.dat");
    }

    private static void save() {
        File file = file();
        File temporary = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            // The NBT compressor closes its stream. Flush the completed file before replacing the previous journal.
            CompressedStreamTools.writeCompressed(journal, output);
            try (java.io.RandomAccessFile written = new java.io.RandomAccessFile(temporary, "rw")) {
                written.getFD()
                    .sync();
            }
            Files.move(
                temporary.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException error) {
            journal = null;
            throw new IllegalStateException("Could not save projector cut journal", error);
        }
    }

    private static String key(EntityPlayerMP player) {
        return player.getUniqueID()
            .toString();
    }

    private static NBTTagCompound job(EntityPlayerMP player) {
        return journal().getCompoundTag(key(player));
    }

    private static boolean belongs(ItemStack stack, NBTTagCompound job) {
        return job.hasKey("token") && job.getString("token")
            .equals(
                ProjectorItem.data(stack)
                    .getString("cutToken"));
    }

    private static ItemStack tool(EntityPlayerMP player, NBTTagCompound job) {
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItem() instanceof ProjectorItem && belongs(stack, job)) return stack;
        }
        return null;
    }

    /** Updates only the compact source and target preview metadata on the item. */
    private static void sync(EntityPlayerMP player, ItemStack stack, NBTTagCompound job) {
        if (stack == null) return;
        NBTTagCompound data = ProjectorItem.data(stack);
        if (!belongs(stack, job) || job.getInteger("phase") == FAILED) {
            data.removeTag(VIEW);
            ProjectorItem.selectController(stack, -1);
            if (job.getInteger("phase") == FAILED) {
                data.removeTag("cutToken");
                data.setBoolean(MODE, false);
            }
        } else {
            NBTTagCompound view = new NBTTagCompound();
            for (String key : new String[] { "source", "target", "trigger" }) {
                if (job.hasKey(key)) view.setTag(
                    key,
                    job.getTag(key)
                        .copy());
            }
            view.setInteger("id", job.getInteger("id"));
            view.setInteger("phase", job.getInteger("phase"));
            String token = job.getString("token");
            view.setString("token", token);
            if (!token.equals(SENT_GEOMETRY.get(player))) {
                ProjectorRegistration.syncCut(player, token, geometry(job));
                SENT_GEOMETRY.put(player, token);
            }
            if (view.equals(data.getCompoundTag(VIEW))) return;
            data.setTag(VIEW, view);
        }
        ProjectorBuild.sync(player);
    }

    static void toggle(EntityPlayerMP player, ItemStack stack) {
        guard(player, () -> {
            NBTTagCompound data = ProjectorItem.data(stack);
            if (enabled(stack)) {
                NBTTagCompound job = job(player);
                if (belongs(stack, job) && job.getInteger("phase") != FAILED) {
                    if (job.getInteger("phase") != MARKED) {
                        ProjectorBuild.message(player, "cut_locked");
                        return;
                    }
                    if (!available(job)) {
                        ProjectorBuild.message(player, "cut_unloaded");
                        return;
                    }
                    verify(job);
                    phase(job, CANCEL);
                    advance(player, stack, job);
                    return;
                }
                data.setBoolean(MODE, false);
            } else {
                if (ProjectorBuild.busy(player)) {
                    data.setBoolean("cutPending", true);
                    ProjectorBuild.message(player, "cut_wait");
                } else enter(player, stack);
            }
            ProjectorBuild.sync(player);
        });
    }

    private static void enter(EntityPlayerMP player, ItemStack stack) {
        NBTTagCompound data = ProjectorItem.data(stack);
        data.removeTag("cutPending");
        data.setBoolean(MODE, true);
        data.setBoolean("projectorDismantle", false);
        com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor.unsetChannelData(stack, "dismantle");
        ProjectorItem.selectController(stack, -1);
        NBTTagList pins = ProjectorBuild.pins(player);
        while (pins.tagCount() > 0) pins.removeTag(pins.tagCount() - 1);
        ProjectorRegistration.syncPins(player);
        ProjectorBuild.sync(player);
    }

    /** Freezes the channel-selected geometry and escrows every non-controller tile before removing it. */
    static void scan(EntityPlayerMP player, ItemStack stack, IConstructable target, int x, int y, int z) {
        guard(player, () -> {
            NBTTagCompound previous = job(player);
            if (failedOnOrdinaryBlock(previous)) {
                resumeOrdinaryBlockFailure(player, stack, previous, new ChunkCoordinates(x, y, z));
                return;
            }
            if (previous.hasKey("token") && previous.getInteger("phase") != FAILED) {
                ProjectorBuild.message(player, "cut_locked");
                return;
            }
            if (!(target instanceof MTEEnhancedMultiBlockBase<?>machine)) {
                ProjectorBuild.message(player, "unsupported");
                return;
            }
            if (machine.getBaseMetaTileEntity()
                .isActive() || machine.getMaxProgresstime() > 0) {
                ProjectorBuild.message(player, "active");
                return;
            }
            WorldServer world = (WorldServer) player.worldObj;
            ItemStack trigger = ProjectorItem.trigger(stack);
            NBTTagCompound triggerData = ProjectorItem.data(trigger);
            triggerData.removeTag(VIEW);
            triggerData.removeTag("cutToken");
            triggerData.removeTag(MODE);
            ProjectorBlueprint blueprint = ProjectorBlueprint.readPlaced(machine, trigger);
            if (blueprint == null) {
                ProjectorBuild.message(player, "unsupported");
                return;
            }
            ExtendedFacing facing = machine.getExtendedFacing();
            NBTTagCompound job = new NBTTagCompound();
            String token = UUID.randomUUID()
                .toString();
            job.setString("token", token);
            job.setInteger("phase", SCAN);
            job.setBoolean(
                "working",
                machine.getBaseMetaTileEntity()
                    .isAllowedToWork());
            job.setInteger(
                "id",
                machine.getStackForm(1)
                    .getItemDamage());
            job.setTag("trigger", triggerData);
            job.setTag("source", location(player.dimension, new ChunkCoordinates(x, y, z), facing));
            Set<ChunkCoordinates> checked = ProjectorBlueprint.checkedCutCells(machine);
            NBTTagList entries = new NBTTagList();
            Set<ChunkCoordinates> visited = new HashSet<>();
            for (ProjectorBlueprint.Cell cell : blueprint.cutCells(x, y, z, facing)) {
                ChunkCoordinates p = cell.offset();
                if (!visited.add(p)) continue;
                require(world.blockExists(p.posX, p.posY, p.posZ), p, "cut_source_unloaded");
                boolean nativeCheck = !checked.isEmpty() && cell.element() != null;
                if (nativeCheck && !checked.contains(p)) continue;
                require(!reserved(player.dimension, p), p, "cut_reserved");
                Block block = block(world, p);
                if (!nativeCheck && block == Blocks.air
                    && cell.element() != null
                    && blueprint.acceptsCut(cell, world, trigger, facing)) continue;
                require(
                    block != Blocks.air && (nativeCheck || blueprint.acceptsCut(cell, world, trigger, facing)),
                    p,
                    "cut_source_shape");
                permission(player, stack, world, p, true);
                NBTTagCompound entry = new NBTTagCompound();
                int[] local = new int[3];
                facing.getOffsetABC(new int[] { p.posX - x, p.posY - y, p.posZ - z }, local);
                entry.setIntArray("p", local);
                entry.setString("block", Block.blockRegistry.getNameForObject(block));
                entry.setInteger("meta", world.getBlockMetadata(p.posX, p.posY, p.posZ));
                if (ProjectorFluids.of(block) != null) entry.setBoolean("fluid", true);
                TileEntity tile = world.getTileEntity(p.posX, p.posY, p.posZ);
                if (tile != null) {
                    // Powered ME hatches use active for their connection LED, even with no craft in flight.
                    require(
                        tile instanceof IGregTechTileEntity gt
                            && (!(gt.getMetaTileEntity() instanceof MTEMultiBlockBase)
                                || p.equals(point(job.getCompoundTag("source")))),
                        p);
                    NBTTagCompound tag = new NBTTagCompound();
                    tile.writeToNBT(tag);
                    if (pendingRequests(tag)) {
                        ProjectorBuild.message(player, "cut_pending_patterns");
                        return;
                    }
                    require(tag.hasKey("id") && tag.hasKey("mID"), p);
                    entry.setTag("tile", tag);
                } else require(!block.hasTileEntity(entry.getInteger("meta")), p);
                entries.appendTag(entry);
            }
            job.setTag("entries", entries);
            require(
                entries(job).stream()
                    .anyMatch(entry -> controller(entry) && entry.hasKey("tile")),
                new ChunkCoordinates(x, y, z));
            if (previous.getInteger("phase") == FAILED)
                journal().setTag("failed-" + previous.getString("token"), previous);
            journal().setTag(key(player), job);
            save();
            ProjectorItem.data(stack)
                .setString("cutToken", token);
            sync(player, stack, job);
            advance(player, stack, job);
        });
    }

    static void pin(EntityPlayerMP player, ItemStack stack, ChunkCoordinates anchor) {
        guard(player, () -> {
            NBTTagCompound job = job(player);
            if (!belongs(stack, job) || job.getInteger("phase") != MARKED) return;
            ProjectorBlueprint blueprint = ProjectorBlueprint
                .read(ProjectorItem.selected(stack, player), trigger(stack));
            if (blueprint == null) return;
            int viewer = ProjectorItem.facingPlayer(player, anchor);
            int rotation = (viewer + ProjectorItem.yaw(stack)) & 3;
            int corner = ProjectorItem.mode(stack, "projectorRight") ? 1 : 0;
            boolean mirror = ProjectorItem.mode(stack, "projectorMirror");
            int roll = ProjectorItem.roll(stack);
            var layout = blueprint
                .layout(anchor.posX, anchor.posY, anchor.posZ, rotation, mirror, corner, viewer, roll, true);
            NBTTagCompound target = location(player.dimension, layout.controller(), layout.facing());
            target.setIntArray("anchor", xyz(anchor));
            target.setInteger("viewer", viewer);
            target.setInteger("rotation", rotation);
            target.setInteger("corner", corner);
            target.setBoolean("mirror", mirror);
            target.setInteger("roll", roll);
            WorldServer world = (WorldServer) player.worldObj;
            for (NBTTagCompound entry : entries(job)) {
                ChunkCoordinates p = position(target, entry);
                require(world.blockExists(p.posX, p.posY, p.posZ), p, "cut_target_unloaded");
                require(block(world, p) == Blocks.air, p, "cut_target_block");
                require(!reserved(player.dimension, p), p, "cut_reserved");
                permission(player, stack, world, p, false);
                require(empty(world, p), p, "cut_entity");
            }
            job.setTag("target", target);
            phase(job, PINNED);
            sync(player, stack, job);
        });
    }

    static void clear(EntityPlayerMP player, ItemStack stack) {
        guard(player, () -> {
            NBTTagCompound job = job(player);
            if (!belongs(stack, job) || job.getInteger("phase") != PINNED) return;
            job.removeTag("target");
            phase(job, MARKED);
            sync(player, stack, job);
        });
    }

    static void start(EntityPlayerMP player, ItemStack stack) {
        guard(player, () -> {
            NBTTagCompound job = job(player);
            if (!belongs(stack, job) || job.getInteger("phase") != PINNED
                || job.getCompoundTag("target")
                    .getInteger("dim") != player.dimension)
                return;
            if (!available(job)) {
                ProjectorBuild.message(player, "cut_unloaded");
                return;
            }
            verify(job);
            NBTTagCompound source = job.getCompoundTag("source"), target = job.getCompoundTag("target");
            for (NBTTagCompound entry : entries(job)) {
                if (!hatch(entry)) permission(player, stack, world(source), position(source, entry), true);
                permission(player, stack, world(target), position(target, entry), false);
            }
            job.setInteger("interval", moveInterval(stack));
            NEXT_BATCH.remove(player);
            phase(job, MOVE);
            sync(player, stack, job);
        });
    }

    /** The interval controls timing only; the scanned geometry remains fixed. */
    private static int moveInterval(ItemStack stack) {
        return ProjectorItem.setting(stack, ProjectorItem.INTERVAL, GTNHAdjust.projectorInterval, 1200);
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        ItemStack held = player.getHeldItem();
        if (held != null && held.getItem() instanceof ProjectorItem
            && ProjectorItem.mode(held, "cutPending")
            && !ProjectorBuild.busy(player)) enter(player, held);
        guard(player, () -> {
            NBTTagCompound job = job(player);
            boolean moving = job.getInteger("phase") == MOVE;
            if (moving ? player.ticksExisted < NEXT_BATCH.getOrDefault(player, 0) : player.ticksExisted % 10 != 0)
                return;
            ItemStack stack = tool(player, job);
            if (held != null && held.getItem() instanceof ProjectorItem
                && held != stack
                && ProjectorItem.data(held)
                    .hasKey(VIEW))
                sync(player, held, job);
            if (job.getInteger("phase") == FAILED) {
                recoverCompletedCancellation(player, stack, job);
                return;
            }
            if (stack == null) {
                // A crash can save the journal before the projector's inventory slot.
                if (held != null && held.getItem() instanceof ProjectorItem
                    && enabled(held)
                    && !ProjectorItem.data(held)
                        .hasKey("cutToken")
                    && job.hasKey("token")) {
                    ProjectorItem.data(held)
                        .setString("cutToken", job.getString("token"));
                    stack = held;
                } else if (job.getInteger("phase") < MOVE) return;
            }
            sync(player, stack, job);
            int phase = job.getInteger("phase");
            if (phase != SCAN && phase != MARKING
                && phase != MOVE
                && phase != CANCEL
                && phase != FINISH
                && phase != CANCEL_FINISH || !available(job)) return;
            try {
                if (phase == MOVE) {
                    int interval = stack != null ? moveInterval(stack)
                        : job.hasKey("interval") ? job.getInteger("interval") : GTNHAdjust.projectorInterval;
                    NEXT_BATCH.put(player, player.ticksExisted + interval);
                }
                advance(player, stack, job);
            } catch (RuntimeException conflict) {
                if (journal == null) throw new IllegalStateException("Could not persist the relocation", conflict);
                job.setString("error", describe(conflict));
                GTNHAdjust.LOG.warn(
                    "Projector relocation {} interrupted: {}",
                    job.getString("token"),
                    job.getString("error"),
                    conflict);
                phase(job, FAILED);
                sync(player, stack, job);
                throw new IllegalStateException(job.getString("error"), conflict);
            }
        });
    }

    /** 0.3.12 could fail while clearing a singleton set after the cancellation had already saved. */
    private static void recoverCompletedCancellation(EntityPlayerMP player, ItemStack stack, NBTTagCompound job) {
        if (job.hasKey("target") || !"null".equals(job.getString("error"))) return;
        List<NBTTagCompound> cells = entries(job);
        if (cells.stream()
            .noneMatch(ProjectorCut::hatch)
            || cells.stream()
                .anyMatch(
                    entry -> entry.hasKey("pending") || entry.getInteger("state") != (hatch(entry) ? DEPLOYED : SOURCE))
            || !available(job)) return;

        NBTTagCompound source = job.getCompoundTag("source");
        WorldServer world = world(source);
        for (NBTTagCompound entry : cells) {
            try {
                verifyBlock(world, position(source, entry), entry);
            } catch (IllegalStateException changed) {
                return;
            }
        }

        // The chunks were already saved. A restored machine may have resumed normal work in the meantime.
        journal().removeTag(key(player));
        save();
        if (stack != null) {
            ProjectorItem.data(stack)
                .setBoolean(MODE, false);
            ProjectorItem.data(stack)
                .removeTag("cutToken");
            sync(player, stack, new NBTTagCompound());
        }
        ProjectorBuild.message(player, "cut_cancelled");
    }

    /** Recognizes the old casing deployment failure without reopening unrelated or archived jobs. */
    private static boolean failedOnOrdinaryBlock(NBTTagCompound job) {
        if (job.getInteger("phase") != FAILED || !job.hasKey("target")) return false;
        NBTTagCompound target = job.getCompoundTag("target");
        for (NBTTagCompound entry : entries(job)) {
            if (entry.hasKey("tile") || entry.getInteger("pending") != PLACED) continue;
            if (coordinateText(position(target, entry)).equals(job.getString("error"))) return true;
        }
        return false;
    }

    /** Reconciles the interrupted batch on a copy before reattaching the player's only current record. */
    private static void resumeOrdinaryBlockFailure(EntityPlayerMP player, ItemStack stack, NBTTagCompound failed,
        ChunkCoordinates clicked) {
        NBTTagCompound source = failed.getCompoundTag("source");
        ChunkCoordinates origin = point(source);
        if (source.getInteger("dim") != player.dimension || !origin.equals(clicked)) {
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation(
                    "gtnhadjust.projector.cut_resume_source",
                    coordinateText(origin),
                    source.getInteger("dim")));
            return;
        }
        if (!available(failed)) {
            ProjectorBuild.message(player, "cut_unloaded");
            return;
        }
        NBTTagCompound job = (NBTTagCompound) failed.copy();
        NBTTagCompound target = job.getCompoundTag("target");
        for (NBTTagCompound entry : entries(job)) {
            require(
                !reserved(source.getInteger("dim"), position(source, entry)),
                position(source, entry),
                "cut_reserved");
            require(
                !reserved(target.getInteger("dim"), position(target, entry)),
                position(target, entry),
                "cut_reserved");
        }
        recoverBatch(job, entries(job), world(source), world(target));
        job.setInteger("phase", MOVE);
        job.setInteger("interval", moveInterval(stack));
        verify(job);
        job.removeTag("error");
        journal().setTag(key(player), job);
        save();
        NEXT_BATCH.remove(player);
        ProjectorItem.data(stack)
            .setString("cutToken", job.getString("token"));
        sync(player, stack, job);
        ProjectorBuild.message(player, "cut_resumed");
    }

    /** Commits each world batch before advancing the persisted cursor. A split save is treated as a conflict. */
    private static void advance(EntityPlayerMP player, ItemStack stack, NBTTagCompound job) {
        var source = job.getCompoundTag("source");
        var target = job.getCompoundTag("target");
        WorldServer from = world(source);
        WorldServer to = job.hasKey("target") ? world(target) : null;
        List<NBTTagCompound> cells = entries(job);
        Set<Chunk> sourceChunks = new HashSet<>();
        Set<Chunk> targetChunks = new HashSet<>();
        if (recoverBatch(job, cells, from, to)) save();
        verify(job);
        switch (job.getInteger("phase")) {
            case SCAN, MARKING -> {
                var origin = point(source);
                List<NBTTagCompound> batch = new ArrayList<>();
                for (NBTTagCompound entry : cells)
                    if (hatch(entry) && entry.getInteger("state") == SOURCE) batch.add(entry);
                if (job.getInteger("phase") == SCAN) phase(job, MARKING);
                beginBatch(batch, HELD);
                controllerTile(from, origin).disableWorking();
                touch(from, origin, sourceChunks);
                for (NBTTagCompound entry : batch)
                    replace(from, position(source, entry), PLACEHOLDER, 0, null, sourceChunks);
                flush(from, sourceChunks);
                completeBatch(batch);
                phase(job, MARKED);
            }
            case CANCEL -> {
                List<NBTTagCompound> batch = new ArrayList<>();
                for (NBTTagCompound entry : cells) {
                    if (!hatch(entry) || entry.getInteger("state") == DEPLOYED) continue;
                    ChunkCoordinates p = position(source, entry);
                    require(empty(from, p), p);
                    batch.add(entry);
                }
                beginBatch(batch, DEPLOYED);
                for (NBTTagCompound entry : batch) {
                    ChunkCoordinates p = position(source, entry);
                    replace(
                        from,
                        p,
                        registered(entry),
                        entry.getInteger("meta"),
                        payload(job, entry, false),
                        sourceChunks);
                }
                flush(from, sourceChunks);
                completeBatch(batch);
                phase(job, CANCEL_FINISH);
                advance(player, stack, job);
                return;
            }
            case MOVE -> {
                cells.sort(Comparator.comparingInt(entry -> position(target, entry).posY));
                int layer = Integer.MIN_VALUE;
                int remaining = GTNHAdjust.projectorLayers;
                int maximum = GTNHAdjust.projectorBlocks;
                List<NBTTagCompound> batch = new ArrayList<>();
                boolean ordinaryRemain = false;
                for (NBTTagCompound entry : cells) {
                    if (entry.hasKey("tile") || entry.getBoolean("fluid") || entry.getInteger("state") == PLACED)
                        continue;
                    ordinaryRemain = true;
                    ChunkCoordinates b = position(target, entry);
                    if (b.posY != layer) {
                        if (remaining-- == 0) break;
                        layer = b.posY;
                    }
                    if (maximum-- == 0 || !empty(to, b)) break;
                    batch.add(entry);
                }
                if (!ordinaryRemain) {
                    for (NBTTagCompound entry : cells) if (entry.getInteger("state") != PLACED) {
                        if (!empty(to, position(target, entry))) return;
                        batch.add(entry);
                    }
                    batch.sort(Comparator.comparingInt(entry -> controller(entry) ? 2 : hatch(entry) ? 1 : 0));
                }
                if (batch.isEmpty() && ordinaryRemain) return;
                for (NBTTagCompound entry : batch) if (controller(entry)) {
                    NBTTagCompound snapshot = snapshotController(from, point(source), job);
                    entry.setTag("tile", snapshot);
                }
                beginBatch(batch, PLACED);
                for (NBTTagCompound entry : batch) deploy(job, entry, from, to, sourceChunks, targetChunks);
                flush(from, sourceChunks);
                flush(to, targetChunks);
                completeBatch(batch);
                if (!ordinaryRemain) {
                    phase(job, FINISH);
                    advance(player, stack, job);
                    return;
                }
            }
            case FINISH, CANCEL_FINISH -> {
                boolean moved = job.getInteger("phase") == FINISH;
                WorldServer world = moved ? to : from;
                ChunkCoordinates p = point(moved ? target : source);
                IGregTechTileEntity machine = controllerTile(world, p);
                if (!moved && wasWorking(job) && !machine.isAllowedToWork()) {
                    machine = (IGregTechTileEntity) restoreTile(world, p, snapshotController(world, p, job));
                }
                machine.onMachineBlockUpdate();
                Chunk destination = world.getChunkFromBlockCoords(p.posX, p.posZ);
                flush(world, java.util.Collections.singleton(destination));
                journal().removeTag(key(player));
                save();
                if (stack != null) {
                    ProjectorItem.data(stack)
                        .removeTag("cutToken");
                    if (!moved) ProjectorItem.data(stack)
                        .setBoolean(MODE, false);
                }
                sync(player, stack, new NBTTagCompound());
                ProjectorBuild.message(player, moved ? "cut_done" : "cut_cancelled");
            }
            default -> throw new IllegalStateException("Invalid projector cut phase");
        }
        sync(player, stack, job(player));
    }

    /** Writes the intent before touching either dimension so a reload can classify each pair. */
    private static void beginBatch(List<NBTTagCompound> batch, int result) {
        if (batch.isEmpty()) return;
        for (NBTTagCompound entry : batch) entry.setInteger("pending", result);
        save();
    }

    private static void completeBatch(List<NBTTagCompound> batch) {
        if (batch.isEmpty()) return;
        for (NBTTagCompound entry : batch) {
            entry.setInteger("state", entry.getInteger("pending"));
            entry.removeTag("pending");
        }
        save();
    }

    /** Accepts only one exact before/after location for each interrupted operation. */
    private static boolean recoverBatch(NBTTagCompound job, List<NBTTagCompound> cells, WorldServer from,
        WorldServer to) {
        NBTTagCompound source = job.getCompoundTag("source"), target = job.getCompoundTag("target");
        boolean changed = false;
        for (NBTTagCompound entry : cells) {
            if (!entry.hasKey("pending")) continue;
            int pending = entry.getInteger("pending");
            ChunkCoordinates a = position(source, entry);
            Block old = block(from, a);
            boolean before;
            boolean after;
            if (pending == HELD) {
                before = matches(from, a, entry, entry.getCompoundTag("tile"));
                after = old == PLACEHOLDER;
            } else if (pending == DEPLOYED) {
                before = old == PLACEHOLDER;
                after = matches(from, a, entry, payload(job, entry, false));
            } else {
                ChunkCoordinates b = position(target, entry);
                before = (hatch(entry) ? old == PLACEHOLDER : matches(from, a, entry, null))
                    && block(to, b) == Blocks.air;
                after = old == Blocks.air
                    && matches(to, b, entry, entry.hasKey("tile") ? payload(job, entry, true) : null);
            }
            require(before != after, a);
            if (after) entry.setInteger("state", pending);
            entry.removeTag("pending");
            changed = true;
        }
        return changed;
    }

    private static void deploy(NBTTagCompound job, NBTTagCompound entry, WorldServer from, WorldServer to,
        Set<Chunk> sourceChunks, Set<Chunk> targetChunks) {
        ChunkCoordinates a = position(job.getCompoundTag("source"), entry);
        ChunkCoordinates b = position(job.getCompoundTag("target"), entry);
        replace(from, a, Blocks.air, 0, null, sourceChunks);
        replace(to, b, registered(entry), entry.getInteger("meta"), payload(job, entry, true), targetChunks);
    }

    private static boolean available(NBTTagCompound job) {
        NBTTagCompound source = job.getCompoundTag("source"), target = job.getCompoundTag("target");
        WorldServer from = world(source), to = job.hasKey("target") ? world(target) : null;
        for (NBTTagCompound entry : entries(job)) {
            if (!loaded(from, position(source, entry)) || job.hasKey("target") && !loaded(to, position(target, entry)))
                return false;
        }
        return true;
    }

    private static boolean loaded(WorldServer world, ChunkCoordinates p) {
        return world != null && world.blockExists(p.posX, p.posY, p.posZ);
    }

    private static void verify(NBTTagCompound job) {
        NBTTagCompound source = job.getCompoundTag("source"), target = job.getCompoundTag("target");
        WorldServer from = world(source), to = job.hasKey("target") ? world(target) : null;
        int phase = job.getInteger("phase");
        for (NBTTagCompound entry : entries(job)) {
            ChunkCoordinates a = position(source, entry);
            int state = entry.getInteger("state");
            Block sourceBlock = block(from, a);
            if (state == HELD) {
                require(sourceBlock == PLACEHOLDER && from.getTileEntity(a.posX, a.posY, a.posZ) == null, a);
            } else if (state == PLACED) {
                require(sourceBlock == Blocks.air, a);
            } else {
                verifyBlock(from, a, entry);
                if (entry.hasKey("tile")) {
                    IGregTechTileEntity tile = controllerTile(from, a);
                    require(
                        (!controller(entry) || !tile.isActive()) && (phase == SCAN || !controller(entry)
                            || phase == CANCEL_FINISH
                            || !tile.isAllowedToWork()),
                        a);
                }
            }
            if (to != null) {
                ChunkCoordinates b = position(target, entry);
                if (state == PLACED) {
                    verifyBlock(to, b, entry);
                    if (entry.hasKey("tile")) require(matches(to, b, entry, payload(job, entry, true)), b);
                } else require(block(to, b) == Blocks.air, b);
            }
        }
    }

    /** Verifies all serialized payload keys, accepting additional defaults written by the restored tile. */
    private static boolean matches(World world, ChunkCoordinates p, NBTTagCompound entry, NBTTagCompound expected) {
        if (block(world, p) != registered(entry)
            || world.getBlockMetadata(p.posX, p.posY, p.posZ) != entry.getInteger("meta")) return false;
        if (expected == null) return true;
        TileEntity tile = world.getTileEntity(p.posX, p.posY, p.posZ);
        if (tile == null) return false;
        NBTTagCompound actual = new NBTTagCompound();
        tile.writeToNBT(actual);
        return samePayload(expected, actual);
    }

    private static boolean samePayload(NBTTagCompound expected, NBTTagCompound actual) {
        for (Object key : expected.func_150296_c()) {
            String name = (String) key;
            if ("mActive".equals(name) && expected.hasKey("proxy", 10)) continue;
            if ("proxy".equals(name) && expected.hasKey(name, 10)
                && expected.getCompoundTag(name)
                    .hasKey("p", 3)) {
                // Grid caches can change as a detached hatch registers at its new position. Keep its owner identity.
                if (!actual.hasKey(name, 10) || expected.getCompoundTag(name)
                    .getInteger("p")
                    != actual.getCompoundTag(name)
                        .getInteger("p"))
                    return false;
            } else if (!expected.getTag(name)
                .equals(actual.getTag(name))) return false;
        }
        return true;
    }

    private static void verifyBlock(World world, ChunkCoordinates p, NBTTagCompound entry) {
        require(
            block(world, p) == registered(entry)
                && world.getBlockMetadata(p.posX, p.posY, p.posZ) == entry.getInteger("meta"),
            p);
        if (entry.hasKey("tile")) {
            TileEntity tile = world.getTileEntity(p.posX, p.posY, p.posZ);
            NBTTagCompound current = new NBTTagCompound();
            if (tile != null) tile.writeToNBT(current);
            NBTTagCompound expected = entry.getCompoundTag("tile");
            require(
                expected.getString("id")
                    .equals(current.getString("id")) && expected.getInteger("mID") == current.getInteger("mID"),
                p);
        }
    }

    private static boolean wasWorking(NBTTagCompound job) {
        if (job.hasKey("working")) return job.getBoolean("working");
        return entries(job).stream()
            .filter(ProjectorCut::controller)
            .findFirst()
            .map(
                entry -> !entry.getCompoundTag("tile")
                    .getBoolean("mWorks"))
            .orElse(false);
    }

    private static NBTTagCompound snapshotController(WorldServer world, ChunkCoordinates p, NBTTagCompound job) {
        TileEntity tile = world.getTileEntity(p.posX, p.posY, p.posZ);
        require(tile instanceof IGregTechTileEntity gt && !gt.isActive(), p);
        NBTTagCompound snapshot = new NBTTagCompound();
        tile.writeToNBT(snapshot);
        snapshot.setBoolean("mWorks", !wasWorking(job));
        return snapshot;
    }

    private static IGregTechTileEntity controllerTile(World world, ChunkCoordinates p) {
        TileEntity tile = world.getTileEntity(p.posX, p.posY, p.posZ);
        require(tile instanceof IGregTechTileEntity, p);
        return (IGregTechTileEntity) tile;
    }

    private static boolean empty(World world, ChunkCoordinates p) {
        return world.checkNoEntityCollision(
            AxisAlignedBB.getBoundingBox(p.posX, p.posY, p.posZ, p.posX + 1, p.posY + 1, p.posZ + 1));
    }

    /** Unregisters the old tile before block replacement, so ordinary GT harvest drops cannot run. */
    private static void replace(WorldServer world, ChunkCoordinates p, Block block, int meta, NBTTagCompound tag,
        Set<Chunk> touched) {

        int x = p.posX, y = p.posY, z = p.posZ;
        world.removeTileEntity(x, y, z);
        require(world.setBlock(x, y, z, block, meta, 2), p);
        if (tag != null) restoreTile(world, p, tag);
        touch(world, p, touched);
    }

    private static TileEntity restoreTile(WorldServer world, ChunkCoordinates p, NBTTagCompound tag) {
        TileEntity tile = TileEntity.createAndLoadEntity(tag);
        require(tile instanceof IGregTechTileEntity, p);
        world.removeTileEntity(p.posX, p.posY, p.posZ);
        world.setTileEntity(p.posX, p.posY, p.posZ, tile);
        require(world.getTileEntity(p.posX, p.posY, p.posZ) == tile, p);
        // AE writes its persisted node data only once the node exists. Complete its ordinary registration
        // before saving the restored chunk so the owner and security data survive an immediate restart.
        if (tag.hasKey("proxy", 10) && tile instanceof IGridProxyable network && network.getProxy() != null)
            network.getProxy()
                .onReady();
        NBTTagCompound actual = new NBTTagCompound();
        tile.writeToNBT(actual);
        require(samePayload(tag, actual), p);
        tile.markDirty();
        world.markBlockForUpdate(p.posX, p.posY, p.posZ);
        return tile;
    }

    private static int[] geometry(NBTTagCompound job) {
        List<NBTTagCompound> cells = entries(job);
        int[] blocks = new int[cells.size() * 4];
        int i = 0;
        for (NBTTagCompound entry : cells) {
            int[] local = entry.getIntArray("p");
            blocks[i++] = local[0];
            blocks[i++] = local[1];
            blocks[i++] = local[2];
            blocks[i++] = Block.getIdFromBlock(registered(entry)) << 4 | entry.getInteger("meta");
        }
        return blocks;
    }

    private static void touch(WorldServer world, ChunkCoordinates p, Set<Chunk> touched) {
        Chunk chunk = world.getChunkFromBlockCoords(p.posX, p.posZ);
        chunk.setChunkModified();
        touched.add(chunk);
    }

    private static void flush(WorldServer world, Set<Chunk> touched) {
        if (touched.isEmpty()) return;
        IChunkLoader loader = world.theChunkProviderServer.currentChunkLoader;
        if (loader == null) throw new IllegalStateException("No chunk loader for projector cut");
        try {
            for (Chunk chunk : touched) loader.saveChunk(world, chunk);
            loader.saveExtraData();
        } catch (Exception error) {
            throw new IllegalStateException("Could not save projector cut chunks", error);
        }
    }

    private static NBTTagCompound payload(NBTTagCompound job, NBTTagCompound entry, boolean moved) {
        // A casing or world fluid has block state only; an empty compound is not tile data.
        if (!entry.hasKey("tile")) return null;
        NBTTagCompound result = (NBTTagCompound) entry.getCompoundTag("tile")
            .copy();
        NBTTagCompound from = job.getCompoundTag("source"), to = moved ? job.getCompoundTag("target") : from;
        ChunkCoordinates p = position(to, entry);
        result.setInteger("x", p.posX);
        result.setInteger("y", p.posY);
        result.setInteger("z", p.posZ);
        if (!moved) return result;
        ExtendedFacing source = facing(from), target = facing(to);
        if (controller(entry)) {
            result.setShort(
                "mFacing",
                (short) target.getDirection()
                    .ordinal());
            result.setByte(
                "eRotation",
                (byte) target.getRotation()
                    .getIndex());
            result.setByte(
                "eFlip",
                (byte) target.getFlip()
                    .getIndex());
        } else result.setShort("mFacing", (short) side(result.getShort("mFacing"), source, target));
        NBTTagList covers = result.getTagList("gt.covers", 10);
        for (int i = 0; i < covers.tagCount(); i++) {
            NBTTagCompound cover = covers.getCompoundTagAt(i);
            cover.setByte("s", (byte) side(cover.getByte("s"), source, target));
        }
        byte[] redstone = result.getByteArray("mRedstoneSided");
        if (redstone.length == 6) {
            byte[] rotated = new byte[6];
            for (int i = 0; i < 6; i++) rotated[side(i, source, target)] = redstone[i];
            result.setByteArray("mRedstoneSided", rotated);
        }
        int strong = result.getByte("mStrongRedstone");
        if (strong != 0) {
            int rotated = 0;
            for (int i = 0; i < 6; i++) if ((strong & 1 << i) != 0) rotated |= 1 << side(i, source, target);
            result.setByte("mStrongRedstone", (byte) rotated);
        }
        if (result.hasKey("master", 10)) {
            NBTTagCompound master = result.getCompoundTag("master");
            boolean matched = false;
            for (NBTTagCompound candidate : entries(job)) {
                if (!hatch(candidate)) continue;
                ChunkCoordinates a = position(from, candidate);
                if (master.getInteger("x") != a.posX || master.getInteger("y") != a.posY
                    || master.getInteger("z") != a.posZ) continue;
                ChunkCoordinates b = position(to, candidate);
                master.setInteger("x", b.posX);
                master.setInteger("y", b.posY);
                master.setInteger("z", b.posZ);
                if (master.hasKey("dimension")) master.setInteger("dimension", to.getInteger("dim"));
                matched = true;
                break;
            }
            if (!matched && from.getInteger("dim") != to.getInteger("dim") && !master.hasKey("dimension"))
                result.removeTag("master");
        }
        return result;
    }

    private static int side(int index, ExtendedFacing source, ExtendedFacing target) {
        ForgeDirection direction = ForgeDirection.getOrientation(index);
        if (direction == ForgeDirection.UNKNOWN) return index;
        int[] local = new int[3], rotated = new int[3];
        source.getOffsetABC(new int[] { direction.offsetX, direction.offsetY, direction.offsetZ }, local);
        target.getWorldOffset(local, rotated);
        for (ForgeDirection side : ForgeDirection.VALID_DIRECTIONS) {
            if (side.offsetX == rotated[0] && side.offsetY == rotated[1] && side.offsetZ == rotated[2])
                return side.ordinal();
        }
        throw new IllegalStateException("Invalid projector cut direction");
    }

    private static void phase(NBTTagCompound job, int phase) {
        job.setInteger("phase", phase);
        save();
    }

    private static boolean hatch(NBTTagCompound entry) {
        return entry.hasKey("tile") && !controller(entry);
    }

    private static boolean controller(NBTTagCompound entry) {
        int[] local = entry.getIntArray("p");
        return local[0] == 0 && local[1] == 0 && local[2] == 0;
    }

    private static List<NBTTagCompound> entries(NBTTagCompound job) {
        NBTTagList tags = job.getTagList("entries", 10);
        List<NBTTagCompound> result = new ArrayList<>(tags.tagCount());
        for (int i = 0; i < tags.tagCount(); i++) result.add(tags.getCompoundTagAt(i));
        return result;
    }

    static ItemStack trigger(ItemStack tool) {
        ItemStack stack = tool.copy();
        stack.setTagCompound(
            (NBTTagCompound) view(tool).getCompoundTag("trigger")
                .copy());
        stack.stackSize = ProjectorItem.setting(stack, ProjectorItem.BUILD_SIZE, 1, 64);
        return stack;
    }

    private static NBTTagCompound location(int dimension, ChunkCoordinates p, ExtendedFacing facing) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("dim", dimension);
        tag.setIntArray("p", xyz(p));
        tag.setInteger("facing", facing.getIndex());
        return tag;
    }

    static ExtendedFacing facing(NBTTagCompound location) {
        return ExtendedFacing.byIndex(location.getInteger("facing"));
    }

    static ChunkCoordinates point(NBTTagCompound location) {
        return coordinates(location.getIntArray("p"));
    }

    static ChunkCoordinates coordinates(int[] p) {
        return new ChunkCoordinates(p[0], p[1], p[2]);
    }

    private static int[] xyz(ChunkCoordinates p) {
        return new int[] { p.posX, p.posY, p.posZ };
    }

    private static ChunkCoordinates position(NBTTagCompound location, NBTTagCompound entry) {
        int[] offset = new int[3];
        facing(location).getWorldOffset(entry.getIntArray("p"), offset);
        ChunkCoordinates center = point(location);
        return new ChunkCoordinates(center.posX + offset[0], center.posY + offset[1], center.posZ + offset[2]);
    }

    private static WorldServer world(NBTTagCompound location) {
        return DimensionManager.getWorld(location.getInteger("dim"));
    }

    private static Block block(World world, ChunkCoordinates p) {
        return world.getBlock(p.posX, p.posY, p.posZ);
    }

    private static Block registered(NBTTagCompound entry) {
        return (Block) Block.blockRegistry.getObject(entry.getString("block"));
    }

    private static String coordinateText(ChunkCoordinates p) {
        return p.posX + ", " + p.posY + ", " + p.posZ;
    }

    private static void require(boolean valid, ChunkCoordinates p) {
        if (!valid) throw new IllegalStateException(coordinateText(p));
    }

    private static void require(boolean valid, ChunkCoordinates p, String reason) {
        if (!valid) throw new CutConflict(reason, p);
    }

    private static String describe(RuntimeException error) {
        return error.getMessage() == null ? error.getClass()
            .getSimpleName() : error.getMessage();
    }

    private static final class CutConflict extends IllegalStateException {

        final String reason;

        CutConflict(String reason, ChunkCoordinates p) {
            super(p.posX + ", " + p.posY + ", " + p.posZ);
            this.reason = reason;
        }
    }

    private static void guard(EntityPlayerMP player, Runnable action) {
        try {
            action.run();
        } catch (CutConflict error) {
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation(
                    "gtnhadjust.projector." + error.reason,
                    error.getMessage()));
            if (GTNHAdjust.debug) GTNHAdjust.LOG.debug("Projector cut {}: {}", error.reason, error.getMessage());
        } catch (RuntimeException error) {
            player.addChatMessage(
                new net.minecraft.util.ChatComponentTranslation("gtnhadjust.projector.cut_conflict", describe(error)));
            if (GTNHAdjust.debug) GTNHAdjust.LOG.debug("Projector cut conflict", error);
        }
    }

    /** Recognizes queued pattern inputs and refunds stored by the GT and GTNR pattern providers. */
    private static boolean pendingRequests(NBTTagCompound tile) {
        NBTTagList patterns = tile.getTagList("internalInventory", 10);
        for (int i = 0; i < patterns.tagCount(); i++) {
            NBTTagCompound slot = patterns.getCompoundTagAt(i)
                .getCompoundTag("patternSlotNBT");
            if (slot.getTagList("inventory", 10)
                .tagCount() > 0
                || slot.getTagList("fluidInventory", 10)
                    .tagCount() > 0)
                return true;
        }
        return tile.getTagList("patternInputRefunds", 10)
            .tagCount() > 0;
    }

    /** Lets the server's claim and spawn protection handlers veto both endpoints before taking custody. */
    private static void permission(EntityPlayerMP player, ItemStack stack, WorldServer world, ChunkCoordinates p,
        boolean removing) {
        int x = p.posX, y = p.posY, z = p.posZ;
        require(world.canMineBlock(player, x, y, z) && player.canPlayerEdit(x, y, z, 1, stack), p, "cut_permission");
        BlockEvent event = removing
            ? new BlockEvent.BreakEvent(x, y, z, world, block(world, p), world.getBlockMetadata(x, y, z), player)
            : new BlockEvent.PlaceEvent(BlockSnapshot.getBlockSnapshot(world, x, y, z), Blocks.air, player);
        BlockEvent previous = permissionProbe;
        permissionProbe = event;
        try {
            require(!MinecraftForge.EVENT_BUS.post(event), p, "cut_permission");
        } finally {
            permissionProbe = previous;
        }
    }

    private static boolean reserved(int dim, ChunkCoordinates point) {
        NBTTagCompound data = journal();
        for (Object key : data.func_150296_c()) {
            NBTTagCompound job = data.getCompoundTag((String) key);
            if (job.getInteger("phase") == FAILED) continue;
            for (String end : new String[] { "source", "target" }) {
                if (!job.hasKey(end)) continue;
                NBTTagCompound location = job.getCompoundTag(end);
                if (location.getInteger("dim") != dim) continue;
                for (NBTTagCompound entry : entries(job)) if (point.equals(position(location, entry))) return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void breakBlock(BlockEvent.BreakEvent event) {
        // Our own permission probe tests external protection on a position this task has already reserved.
        if (event != permissionProbe && !event.world.isRemote
            && reserved(event.world.provider.dimensionId, new ChunkCoordinates(event.x, event.y, event.z)))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public void placeBlock(BlockEvent.PlaceEvent event) {
        if (event != permissionProbe && !event.world.isRemote
            && reserved(event.world.provider.dimensionId, new ChunkCoordinates(event.x, event.y, event.z)))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public void interact(PlayerInteractEvent event) {
        if (event.world.isRemote || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return;
        if (reserved(event.world.provider.dimensionId, new ChunkCoordinates(event.x, event.y, event.z)))
            event.useBlock = cpw.mods.fml.common.eventhandler.Event.Result.DENY;
    }
}
