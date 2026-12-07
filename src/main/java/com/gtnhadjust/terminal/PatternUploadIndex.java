package com.gtnhadjust.terminal;

import java.io.DataOutputStream;
import java.io.IOException;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;
import net.minecraftforge.common.DimensionManager;

import com.github.bsideup.jabel.Desugar;
import com.google.common.collect.MapMaker;
import com.google.common.io.ByteStreams;
import com.gtnhadjust.Tags;
import com.gtnhadjust.terminal.PatternDuplicates.Outputs;
import com.xyp.gtneverreset.common.packet.InterfacePatternTarget;

import appeng.api.implementations.ICraftingPatternItem;
import appeng.api.networking.IGrid;
import appeng.items.misc.ItemEncodedPattern;
import appeng.items.misc.ItemEncodedUltimatePattern;
import appeng.util.Platform;
import cpw.mods.fml.common.Loader;

/** Server-side index owned by the terminal. Live inventory contents always determine which entries can be used. */
public final class PatternUploadIndex extends WorldSavedData {

    private static final String NAME = "gtnhadjust_terminal_patterns";
    private static final int MAX_SAVED_SLOTS = 65536;

    private final Map<IGrid, Map<IInventory, Provider>> grids = new MapMaker().weakKeys()
        .makeMap();
    private final Map<Address, Saved> saved = new LinkedHashMap<>(16, 0.75f, true);

    public PatternUploadIndex(String name) {
        super(name);
    }

    public static PatternUploadIndex get() {
        MapStorage storage = DimensionManager.getWorld(0).mapStorage;
        PatternUploadIndex index = (PatternUploadIndex) storage.loadData(PatternUploadIndex.class, NAME);
        if (index == null) {
            index = new PatternUploadIndex(NAME);
            storage.setData(NAME, index);
        }
        return index;
    }

    @Desugar
    public record StoredPattern(InterfacePatternTarget target, IInventory inventory, ItemStack stack) {}

    @Desugar
    public record Matches(boolean identical, boolean multiOutput, List<StoredPattern> singles) {}

    @Desugar
    private record Address(String provider, int slot) {}

    @Desugar
    private record Saved(byte[] fingerprint, Outputs outputs) {}

    @Desugar
    private record Entry(ItemStack snapshot, NBTTagCompound key, Outputs outputs) {}

    /** Prepare the same identity GTNR uses for encoded-pattern deduplication. */
    public static NBTTagCompound patternKey(ItemStack stack) {
        NBTTagCompound key = stack.writeToNBT(new NBTTagCompound());
        key.removeTag("Count");
        if (stack.getItem() instanceof ItemEncodedPattern && key.hasKey("tag", 10)) {
            NBTTagCompound tag = (NBTTagCompound) key.getCompoundTag("tag")
                .copy();
            tag.removeTag("author");
            tag.removeTag("encodedAt");
            key.setTag("tag", tag);
        } else if (key.hasKey("tag", 10)) {
            key.setTag(
                "tag",
                key.getCompoundTag("tag")
                    .copy());
        }
        return key;
    }

    /** Reconcile cheap slot snapshots since other mods and physical interfaces can write outside this terminal. */
    public Matches match(IGrid grid, String location, long id, IInventory inventory, int size, World world,
        NBTTagCompound pattern, NBTTagCompound output) {
        Provider provider = grids.computeIfAbsent(
            grid,
            ignored -> new MapMaker().weakKeys()
                .makeMap())
            .computeIfAbsent(inventory, ignored -> new Provider());
        provider.reconcile(inventory, size, world, location);
        boolean identical = provider.patternSlots.containsKey(pattern);
        boolean multiOutput = false;
        List<StoredPattern> singles = new ArrayList<>();
        for (int slot : provider.outputSlots.getOrDefault(output, Collections.emptySet())) {
            if (provider.entries.get(slot)
                .outputs()
                .slots() > 1) {
                multiOutput = true;
            } else {
                singles.add(
                    new StoredPattern(
                        new InterfacePatternTarget(id, slot),
                        inventory,
                        inventory.getStackInSlot(slot)
                            .copy()));
            }
        }
        return new Matches(identical, multiOutput, singles);
    }

    /** Publish the actual post-transaction stack when this terminal writes a slot. */
    public void updateSlot(IGrid grid, String location, IInventory inventory, int slot, World world) {
        Map<IInventory, Provider> providers = grids.get(grid);
        if (providers == null) return;
        Provider provider = providers.get(inventory);
        if (provider != null) provider.reconcileSlot(inventory, slot, world, location, true);
    }

    private final class Provider {

        private final Map<Integer, Entry> entries = new HashMap<>();
        private final Map<NBTTagCompound, Set<Integer>> outputSlots = new HashMap<>();
        private final Map<NBTTagCompound, Set<Integer>> patternSlots = new HashMap<>();
        private int previousSize;

        private void reconcile(IInventory inventory, int size, World world, String location) {
            for (int slot = size; slot < previousSize; slot++) remove(slot);
            boolean firstScan = previousSize == 0;
            previousSize = size;
            for (int slot = 0; slot < size; slot++) {
                reconcileSlot(inventory, slot, world, location, firstScan);
            }
        }

        private void reconcileSlot(IInventory inventory, int slot, World world, String location, boolean inspectSaved) {
            ItemStack live = inventory.getStackInSlot(slot);
            Entry old = entries.get(slot);
            if (live == null || !(live.getItem() instanceof ICraftingPatternItem)) {
                if (old != null) remove(slot);
                if ((old != null || inspectSaved) && saved.remove(new Address(location, slot)) != null) markDirty();
                return;
            }
            boolean standard = live.getItem()
                .getClass() == ItemEncodedPattern.class
                || live.getItem()
                    .getClass() == ItemEncodedUltimatePattern.class;
            if (standard && old != null && old.outputs() != null && Platform.isSameItemPrecise(live, old.snapshot()))
                return;

            remove(slot);
            ItemStack snapshot = live.copy();
            NBTTagCompound key = patternKey(snapshot);
            boolean persist = standard && snapshot.hasTagCompound()
                && !snapshot.getTagCompound()
                    .getBoolean("crafting");
            Outputs outputs = decode(snapshot, key, new Address(location, slot), world, persist);
            entries.put(slot, new Entry(snapshot, key, outputs));
            patternSlots.computeIfAbsent(key, ignored -> new HashSet<>())
                .add(slot);
            if (outputs != null) {
                for (NBTTagCompound output : outputs.kinds())
                    outputSlots.computeIfAbsent(output, ignored -> new HashSet<>())
                        .add(slot);
            }
        }

        private void remove(int slot) {
            Entry old = entries.remove(slot);
            if (old == null) return;
            removeSlot(patternSlots, old.key(), slot);
            if (old.outputs() != null) for (NBTTagCompound kind : old.outputs()
                .kinds()) removeSlot(outputSlots, kind, slot);
        }
    }

    private static void removeSlot(Map<NBTTagCompound, Set<Integer>> index, NBTTagCompound key, int slot) {
        Set<Integer> slots = index.get(key);
        slots.remove(slot);
        if (slots.isEmpty()) index.remove(key);
    }

    private Outputs decode(ItemStack snapshot, NBTTagCompound key, Address address, World world, boolean persist) {
        if (!persist) {
            if (saved.remove(address) != null) markDirty();
            return PatternDuplicates.outputs(snapshot.copy(), world);
        }
        byte[] fingerprint = fingerprint(key);
        Saved cached = saved.get(address);
        if (cached != null && Arrays.equals(fingerprint, cached.fingerprint())) return cached.outputs();
        Outputs outputs = PatternDuplicates.outputs(snapshot.copy(), world);
        if (outputs != null) {
            saved.put(address, new Saved(fingerprint, outputs));
            if (saved.size() > MAX_SAVED_SLOTS) saved.remove(
                saved.keySet()
                    .iterator()
                    .next());
            markDirty();
        } else if (saved.remove(address) != null) {
            markDirty();
        }
        return outputs;
    }

    private static byte[] fingerprint(NBTTagCompound key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            CompressedStreamTools
                .write(key, new DataOutputStream(new DigestOutputStream(ByteStreams.nullOutputStream(), digest)));
            return digest.digest();
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String formatVersion() {
        return Tags.VERSION + "/"
            + Loader.instance()
                .getIndexedModList()
                .get("appliedenergistics2")
                .getVersion();
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        saved.clear();
        if (!formatVersion().equals(tag.getString("Version"))) return;
        NBTTagList rows = tag.getTagList("Slots", 10);
        for (int i = 0; i < rows.tagCount() && saved.size() < MAX_SAVED_SLOTS; i++) {
            NBTTagCompound row = rows.getCompoundTagAt(i);
            byte[] digest = row.getByteArray("Fingerprint");
            if (digest.length != 32) continue;
            NBTTagList keys = row.getTagList("Outputs", 10);
            Set<NBTTagCompound> kinds = new HashSet<>();
            for (int j = 0; j < keys.tagCount(); j++) kinds.add(keys.getCompoundTagAt(j));
            int count = row.getInteger("Count");
            if (count < kinds.size() || count > 0 && kinds.isEmpty()) continue;
            saved.put(
                new Address(row.getString("Provider"), row.getInteger("Slot")),
                new Saved(digest, new Outputs(count, kinds)));
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        tag.setString("Version", formatVersion());
        NBTTagList rows = new NBTTagList();
        saved.forEach((address, entry) -> {
            NBTTagCompound row = new NBTTagCompound();
            row.setString("Provider", address.provider());
            row.setInteger("Slot", address.slot());
            row.setByteArray("Fingerprint", entry.fingerprint());
            row.setInteger(
                "Count",
                entry.outputs()
                    .slots());
            NBTTagList keys = new NBTTagList();
            for (NBTTagCompound key : entry.outputs()
                .kinds()) keys.appendTag(key);
            row.setTag("Outputs", keys);
            rows.appendTag(row);
        });
        tag.setTag("Slots", rows);
    }
}
