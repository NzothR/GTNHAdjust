package com.gtnhadjust.machine.infinitedivinity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fluids.FluidStack;

import com.github.bsideup.jabel.Desugar;
import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.farming.registries.CropRegistry;
import com.gtnewhorizon.cropsnh.utility.CropsNHUtils;
import com.gtnhadjust.machine.advancedspawner.AdvancedSpawner;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;
import com.gtnhadjust.machine.mineralintegrator.MineralRecipes;
import com.gtnhadjust.machine.singularity.Singularity;

import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEFluidStack;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.util.item.AEFluidStack;
import appeng.util.item.AEItemStack;
import cpw.mods.fml.common.Loader;
import crazypants.enderio.EnderIO;
import forestry.api.apiculture.BeeManager;
import forestry.api.apiculture.EnumBeeType;
import gregtech.api.util.GTUtility.ItemId;

@SuppressWarnings("unchecked")
final class InfiniteProducts {

    final IItemList<IAEItemStack> items = StorageChannel.ITEMS.createPrimitiveList();
    final IItemList<IAEFluidStack> fluids = StorageChannel.FLUIDS.createPrimitiveList();

    @Desugar
    record Plan(InfiniteProducts products, long water, long dna, List<String> sources) {}

    static Object sourceKey(ItemStack input) {
        if (input == null) return null;
        if (Loader.isModLoaded("gtneverreset")) {
            var dimension = MineralRecipes.forMarker(input);
            if (dimension != null) return dimension;
        }
        if (Loader.isModLoaded("cropsnh")) {
            var crop = CropRegistry.instance.get(input, false);
            if (crop != null) return crop;
        }
        String mob = Loader.isModLoaded("sciencenotleisure") && Loader.isModLoaded("gtneverreset")
            ? AdvancedSpawner.mobId(input)
            : null;
        if (mob != null && !mob.isEmpty()) return "mob:" + mob;
        if (!Loader.isModLoaded("Forestry")) return ItemId.createWithoutNBT(input);
        var root = BeeManager.beeRoot;
        if (root != null && root.getType(input) == EnumBeeType.QUEEN) {
            var queen = root.getMember(input);
            if (queen != null) return beeKey(queen.getGenome());
        }
        return ItemId.createWithoutNBT(input);
    }

    private static String beeKey(forestry.api.apiculture.IBeeGenome genome) {
        return "bee:" + genome.getPrimary()
            .getUID()
            + "/"
            + genome.getSecondary()
                .getUID();
    }

    static Plan collect(Map<ItemId, Long> inputs, Singularity singularity, List<InfiniteFilterCard.Rule> rules) {
        var products = new InfiniteProducts();
        Map<ICropCard, Long> crops = new LinkedHashMap<>();
        Set<String> mobs = new HashSet<>();
        Set<String> sources = new LinkedHashSet<>();
        var pool = new PoolCollector(products);
        long dna = 0;
        for (var entry : inputs.entrySet()) {
            ItemStack input = entry.getKey()
                .getItemStack();
            var dimension = MineralRecipes.forMarker(input);
            if (dimension != null) {
                pool.begin(rules, dimension);
                for (int circuit = 1; circuit <= 5; circuit++) {
                    var recipe = dimension.recipe(circuit);
                    if (recipe == null) continue;
                    for (int i = 0; i < recipe.mOutputs.length; i++) {
                        if (recipe.getOutputChance(i) > 0) pool.add(recipe.mOutputs[i]);
                    }
                    for (int i = 0; i < recipe.mFluidOutputs.length; i++) {
                        if (recipe.getFluidOutputChance(i) > 0) pool.add(recipe.mFluidOutputs[i]);
                    }
                }
                if (pool.accepted) sources.add("D" + dimension.dimensionName());
            }
            var ecosystem = singularity.products(input);
            if (!ecosystem.isEmpty()) {
                pool.begin(rules, ItemId.createWithoutNBT(input));
                ecosystem.forEach(pool::add);
                if (pool.accepted) sources.add("T" + input.getUnlocalizedName() + ".name");
            }
            var seed = CropsNHUtils.getSeedData(input, false, false);
            if (seed != null) {
                var stats = seed.getStats();
                if (stats.getGrowth() == 31 && stats.getGain() == 31 && stats.getResistance() == 31) {
                    crops.merge(seed.getCrop(), entry.getValue(), Long::sum);
                }
            }
            var root = BeeManager.beeRoot;
            if (root.getType(input) == EnumBeeType.QUEEN) {
                var queen = root.getMember(input);
                if (queen != null) {
                    var genome = queen.getGenome();
                    pool.begin(rules, beeKey(genome));
                    genome.getPrimary()
                        .getProductChances()
                        .keySet()
                        .forEach(pool::add);
                    genome.getSecondary()
                        .getProductChances()
                        .keySet()
                        .forEach(pool::add);
                    genome.getPrimary()
                        .getSpecialtyChances()
                        .keySet()
                        .forEach(pool::add);
                    if (pool.accepted) {
                        sources.add(
                            "B" + genome.getPrimary()
                                .getName());
                        dna += entry.getValue() * 1000L;
                    }
                }
            }
            String mob = AdvancedSpawner.mobId(input);
            if (mob != null && !mob.isEmpty()) mobs.add(mob);
        }
        long water = 0;
        for (var entry : crops.entrySet()) {
            if (entry.getValue() < 64) continue;
            pool.begin(rules, entry.getKey());
            entry.getKey()
                .getDropTable()
                .forEach((stack, chance) -> { if (chance > 0) pool.add(stack); });
            if (!pool.accepted) continue;
            sources.add(
                "T" + entry.getKey()
                    .getUnlocalizedName());
            water += entry.getValue() * 1000L;
        }
        if (!mobs.isEmpty()) {
            for (var recipe : AdvancedSpawner.dropRecipes()
                .getAllRecipes()) {
                String mob = AdvancedSpawner.recipeMob(recipe);
                if (!recipe.mEnabled || recipe.mFakeRecipe || !mobs.remove(mob)) continue;
                pool.begin(rules, "mob:" + mob);
                for (int i = 0; i < recipe.mOutputs.length; i++) {
                    ItemStack output = recipe.mOutputs[i];
                    if (output != null && recipe.getOutputChance(i) > 0 && !AdvancedSpawner.excludesDrop(output)) {
                        pool.add(output);
                    }
                }
                if (EnderIO.fluidXpJuice != null) pool.add(new FluidStack(EnderIO.fluidXpJuice, 1));
                if (pool.accepted) sources.add("E" + mob);
                if (mobs.isEmpty()) break;
            }
        }
        return new Plan(products, water, dna, new ArrayList<>(sources));
    }

    private static final class PoolCollector {

        private final InfiniteProducts products;
        private InfiniteFilterCard.Rule rule;
        private boolean accepted;

        PoolCollector(InfiniteProducts products) {
            this.products = products;
        }

        void begin(List<InfiniteFilterCard.Rule> rules, Object source) {
            rule = InfiniteFilterCard.Rule.select(rules, source);
            accepted = false;
        }

        void add(ItemStack stack) {
            if (stack == null || rule != null && !rule.allows(stack)) return;
            products.add(stack);
            accepted = true;
        }

        void add(FluidStack stack) {
            if (stack == null || rule != null && !rule.allows(stack)) return;
            products.add(stack);
            accepted = true;
        }
    }

    private void add(ItemStack stack) {
        var key = stack == null ? null : AEItemStack.create(stack);
        if (key != null && items.findPrecise(key) == null) {
            items.addStorage(key.setStackSize(MineralMEHatch.INFINITE_STOCK));
        }
    }

    private void add(FluidStack stack) {
        var key = stack == null ? null : AEFluidStack.create(stack);
        if (key != null && fluids.findPrecise(key) == null) {
            fluids.addStorage(key.setStackSize(MineralMEHatch.INFINITE_STOCK));
        }
    }

    int size() {
        return items.size() + fluids.size();
    }

    boolean sameAs(InfiniteProducts other) {
        if (other == null || items.size() != other.items.size() || fluids.size() != other.fluids.size()) return false;
        for (var item : items) if (other.items.findPrecise(item) == null) return false;
        for (var fluid : fluids) if (other.fluids.findPrecise(fluid) == null) return false;
        return true;
    }

    NBTTagCompound save() {
        var tag = new NBTTagCompound();
        var savedItems = new NBTTagList();
        for (var item : items) {
            var stack = item.getItemStack();
            stack.stackSize = 1;
            savedItems.appendTag(stack.writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("items", savedItems);
        var savedFluids = new NBTTagList();
        for (var fluid : fluids) {
            var stack = fluid.getFluidStack();
            stack.amount = 1;
            savedFluids.appendTag(stack.writeToNBT(new NBTTagCompound()));
        }
        tag.setTag("fluids", savedFluids);
        return tag;
    }

    static InfiniteProducts load(NBTTagCompound tag) {
        var products = new InfiniteProducts();
        var savedItems = tag.getTagList("items", 10);
        for (int i = 0; i < savedItems.tagCount(); i++) {
            products.add(ItemStack.loadItemStackFromNBT(savedItems.getCompoundTagAt(i)));
        }
        var savedFluids = tag.getTagList("fluids", 10);
        for (int i = 0; i < savedFluids.tagCount(); i++) {
            products.add(FluidStack.loadFluidStackFromNBT(savedFluids.getCompoundTagAt(i)));
        }
        return products;
    }
}
