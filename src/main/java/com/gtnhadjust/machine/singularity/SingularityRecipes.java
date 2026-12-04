package com.gtnhadjust.machine.singularity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import net.minecraft.init.Items;
import net.minecraft.item.ItemFishFood;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.machine.mineralintegrator.MineralMEHatch;

import appeng.api.storage.StorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.storage.data.IItemList;
import appeng.util.item.AEItemStack;
import cpw.mods.fml.common.registry.GameData;
import gregtech.api.enums.ItemList;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMapBuilder;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility.ItemId;
import gtPlusPlus.xmod.gregtech.api.enums.GregtechItemList;

final class SingularityRecipes {

    static final String NAME = "recipe.gtnhadjust.singularity.ecosystem";
    private static final int PAGE_SIZE = 48;
    final RecipeMap<?> map;
    private final Map<ItemId, Pool> pools = new HashMap<>();

    SingularityRecipes(ItemStack controller) {
        map = RecipeMapBuilder.of(NAME)
            .maxIO(1, PAGE_SIZE, 0, 0)
            .neiRecipeComparator((a, b) -> 0)
            .neiRecipeBackgroundSize(166, 165)
            .logoPos(139, 8)
            .progressBarPos(67, 8)
            .frontend(SingularityRecipeFrontend::new)
            .neiHandlerInfo(
                info -> info.setDisplayStack(controller)
                    .setHeight(231)
                    .setMaxRecipesPerPage(1))
            .build();
    }

    void load() {
        ItemStack legacyAlgaeFarm = GregtechItemList.AlgaeFarm_Controller.hasBeenSet()
            ? GregtechItemList.AlgaeFarm_Controller.get(1)
            : null;
        register(ItemList.AlgaeFarm.get(1), add -> readOutputs(RecipeMaps.algaePondRecipes, add), legacyAlgaeFarm);
        register(ItemList.Machine_IndustrialApiary.get(1), SingularityRecipes::collectCombs);
        register(ItemList.Machine_LV_Microwave.get(1), SingularityRecipes::collectFood);
        register(ItemList.TreeGrowSimulator.get(1), add -> readOutputs(RecipeMaps.treeGrowthSimulatorFakeRecipes, add));
    }

    Pool products(ItemStack selector) {
        if (selector == null || selector.stackSize <= 0) return null;
        return pools.get(ItemId.createWithoutNBT(selector));
    }

    private void register(ItemStack selector, Consumer<Consumer<ItemStack>> collect, ItemStack... alternates) {
        if (selector == null) return;

        Map<ItemId, ItemStack> products = new LinkedHashMap<>();
        collect.accept(stack -> {
            if (stack != null && stack.getItem() != null
                && stack.stackSize > 0
                && stack.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
                products.computeIfAbsent(ItemId.create(stack), ignored -> {
                    ItemStack copy = stack.copy();
                    copy.stackSize = 1;
                    return copy;
                });
            }
        });
        List<ItemStack> pool = products.values()
            .stream()
            .sorted(
                Comparator.comparing(
                    (ItemStack stack) -> GameData.getItemRegistry()
                        .getNameForObject(stack.getItem()))
                    .thenComparingInt(ItemStack::getItemDamage))
            .collect(Collectors.toList());
        GTNHAdjust.LOG.info(
            "Singularity ecosystem {}: {} products, maximum {}",
            selector.getUnlocalizedName(),
            pool.size(),
            Singularity.voltageText(Singularity.euPerTick(pool.size(), 1)));
        if (pool.isEmpty()) return;

        IItemList<IAEItemStack> stock = StorageChannel.ITEMS.createPrimitiveList();
        for (ItemStack stack : pool) {
            stock.add(
                AEItemStack.create(stack)
                    .setStackSize(MineralMEHatch.INFINITE_STOCK));
        }
        Pool supply = new Pool(pool.size(), stock);
        pools.put(ItemId.createWithoutNBT(selector), supply);
        var selectors = new ArrayList<ItemStack>();
        ItemStack reusable = selector.copy();
        reusable.stackSize = 0;
        selectors.add(reusable);
        for (ItemStack alternate : alternates) {
            if (alternate == null) continue;
            if (pools.putIfAbsent(ItemId.createWithoutNBT(alternate), supply) == null) {
                ItemStack alias = alternate.copy();
                alias.stackSize = 0;
                selectors.add(alias);
            }
        }
        ItemStack[][] inputOptions = { selectors.toArray(new ItemStack[0]) };

        int pages = (pool.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        for (int i = 0; i < pages; i++) {
            int start = i * PAGE_SIZE;
            ItemStack[] outputs = pool.subList(start, Math.min(start + PAGE_SIZE, pool.size()))
                .stream()
                .map(ItemStack::copy)
                .toArray(ItemStack[]::new);
            map.addFakeRecipe(
                false,
                new GTRecipe.GTRecipe_WithAlt(
                    false,
                    new ItemStack[] { reusable },
                    outputs,
                    new Page(i + 1, pages, supply.size()),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    Singularity.DURATION,
                    (int) Math.min(Integer.MAX_VALUE, Singularity.euPerTick(supply.size(), 1)),
                    0,
                    inputOptions,
                    null));
        }
    }

    private static void readOutputs(RecipeMap<?> source, Consumer<ItemStack> add) {
        for (GTRecipe recipe : source.getAllRecipes()) {
            for (int i = 0; i < recipe.mOutputs.length; i++) {
                if (recipe.getOutputChance(i) > 0) add.accept(recipe.mOutputs[i]);
            }
        }
    }

    private static void collectCombs(Consumer<ItemStack> add) {
        List<ItemStack> oreCombs = OreDictionary.getOres("beeComb");
        oreCombs.forEach(add);
        for (var source : Arrays.asList(RecipeMaps.centrifugeRecipes, RecipeMaps.centrifugeNonCellRecipes)) {
            for (GTRecipe recipe : source.getAllRecipes()) {
                for (ItemStack input : recipe.mInputs) {
                    if (isComb(input, oreCombs)) add.accept(input);
                }
            }
        }
    }

    private static boolean isComb(ItemStack stack, List<ItemStack> oreCombs) {
        if (stack == null || stack.getItem() == null) return false;
        return oreCombs.stream()
            .anyMatch(comb -> OreDictionary.itemMatches(comb, stack, false))
            || stack.getUnlocalizedName()
                .toLowerCase(Locale.ROOT)
                .contains("comb");
    }

    private static void collectFood(Consumer<ItemStack> add) {
        Consumer<ItemStack> addFood = stack -> {
            if (stack != null && stack.getItem() instanceof ItemFood) add.accept(stack);
        };
        for (Object entry : GameData.getItemRegistry()) {
            if (entry instanceof ItemFood food) add.accept(new ItemStack(food));
        }
        for (ItemFishFood.FishType fish : ItemFishFood.FishType.values()) {
            add.accept(new ItemStack(Items.fish, 1, fish.func_150976_a()));
        }
        for (Object entry : CraftingManager.getInstance()
            .getRecipeList()) {
            if (entry instanceof IRecipe recipe) addFood.accept(recipe.getRecipeOutput());
        }
        for (Object output : FurnaceRecipes.smelting()
            .getSmeltingList()
            .values()) {
            if (output instanceof ItemStack stack) addFood.accept(stack);
        }
        for (String name : OreDictionary.getOreNames()) {
            if (name.startsWith("food") || name.startsWith("crop") || name.startsWith("listAll")) {
                OreDictionary.getOres(name)
                    .forEach(addFood);
            }
        }
    }

    @Desugar
    record Pool(int size, IItemList<IAEItemStack> stock) {}

    @Desugar
    record Page(int number, int count, int productKinds) {}
}
