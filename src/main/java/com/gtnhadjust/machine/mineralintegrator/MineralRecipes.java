package com.gtnhadjust.machine.mineralintegrator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;
import com.xyp.gtneverreset.common.recipe.GTNRRecipeMaps;
import com.xyp.gtneverreset.common.recipe.gtneverreset.FragmentWorldCollectorRecipes;
import com.xyp.gtneverreset.utils.enums.ModsItemlist;

import galacticgreg.api.enums.DimensionDef.DimNames;
import gregtech.api.enums.OrePrefixes;
import gregtech.api.recipe.RecipeMap;
import gregtech.api.recipe.RecipeMapBackend;
import gregtech.api.recipe.RecipeMapBuilder;
import gregtech.api.util.GTOreDictUnificator;
import gregtech.api.util.GTRecipe;
import gregtech.api.util.GTUtility;
import gtneioreplugin.plugin.block.ModBlocks;
import gtneioreplugin.util.DimensionHelper;

/** Builds the runtime recipes and their paginated NEI views from the loaded GTNR maps. */
public final class MineralRecipes {

    static final int DURATION = 200;
    static final int COLUMNS = 8;
    static final int ROWS = 11;
    private static final int PAGE_SIZE = COLUMNS * ROWS;
    static final List<RecipeMap<?>> MAPS = Collections
        .unmodifiableList(Arrays.asList(map("dimension", false), map("void", true)));

    private static final Map<String, DimensionRecipes> DIMENSIONS = new HashMap<>();
    private static final List<String> STATION_DIMENSIONS = new ArrayList<>();
    private static final Map<StackKey, DimensionRecipes> MARKERS = new HashMap<>();

    private MineralRecipes() {}

    static void initializeMaps() {
        // Class initialization registers both maps before NEI builds its handler index.
    }

    private static RecipeMap<?> map(String mode, boolean voidMode) {
        return RecipeMapBuilder
            .of("recipe.gtnhadjust.mineral_integrator." + mode, properties -> new RecipeMapBackend(properties) {

                @Override
                public boolean containsInput(ItemStack item) {
                    return super.containsInput(item) || (voidMode && forMarker(item) != null);
                }
            })
            .maxIO(2, PAGE_SIZE, 0, PAGE_SIZE)
            .neiRecipeComparator((a, b) -> 0)
            .neiRecipeBackgroundSize(166, 235)
            .logoPos(139, 8)
            .progressBarPos(67, 8)
            .frontend(MineralRecipeFrontend::new)
            .neiHandlerInfo(
                info -> info.setDisplayStack(MineralIntegrator.controllerStack())
                    .setHeight(295)
                    .setMaxRecipesPerPage(1))
            .build();
    }

    static DimensionRecipes forDimension(String dimension) {
        return DIMENSIONS.get(dimension);
    }

    public static DimensionRecipes forMarker(ItemStack marker) {
        return MARKERS.get(new StackKey(marker));
    }

    static String stationDimension(int station) {
        int index = station / 5;
        return station >= 0 && index < STATION_DIMENSIONS.size() ? STATION_DIMENSIONS.get(index) : null;
    }

    static void load() {
        FragmentWorldCollectorRecipes.loadRecipes();
        var backend = GTNRRecipeMaps.FRAGMENT_WORLD_COLLECTION_RECIPES.getBackend();
        Map<StackKey, List<Product<ItemStack>>> processed = new HashMap<>();
        for (var dimension : DimensionHelper.getAllDim()) {
            int dimensionStation = STATION_DIMENSIONS.size() * 5;
            STATION_DIMENSIONS.add(dimension.fullName());
            var block = ModBlocks.getBlock(dimension.abbr());
            if (block == null) continue;
            ItemStack marker = new ItemStack(block);
            ItemStack alternate = alternateMarker(dimension.internalName());
            List<GTRecipe> sources = new ArrayList<>(backend.getDimensionRecipes(marker));
            if (alternate != null) {
                var primarySignatures = sources.stream()
                    .map(recipe -> signature(recipe, marker))
                    .collect(Collectors.toSet());
                for (GTRecipe recipe : backend.getDimensionRecipes(alternate)) {
                    if (!primarySignatures.contains(signature(recipe, marker))) sources.add(recipe);
                }
            }
            if (sources.isEmpty()) continue;

            var items = new LinkedHashMap<StackKey, Product<ItemStack>>();
            var fluids = new LinkedHashMap<FluidStack, Product<FluidStack>>();
            var drillRecipes = new LinkedHashMap<StackKey, GTRecipe>();
            var selected = new ArrayList<GTRecipe>();
            for (GTRecipe recipe : sources) {
                int wear = recipe.getMetadataOrDefault(FragmentWorldCollectorRecipes.DRILL_CONSUMPTION_CHANCE, 0);
                if (wear == 0) {
                    selected.add(recipe);
                } else {
                    drillRecipes.merge(
                        new StackKey(recipe.mInputs[2]),
                        recipe,
                        (a, b) -> a.getMetadataOrDefault(FragmentWorldCollectorRecipes.DRILL_CONSUMPTION_CHANCE, 0)
                            >= wear ? a : b);
                }
            }
            selected.addAll(drillRecipes.values());
            int itemEUt = 0;
            int liquidEUt = 0;
            for (GTRecipe recipe : selected) {
                for (int i = 0; i < recipe.mOutputs.length; i++) {
                    ItemStack output = recipe.mOutputs[i];
                    if (output == null || recipe.getOutputChance(i) <= 0) continue;
                    for (var product : processed.computeIfAbsent(new StackKey(output), key -> processOre(output))) {
                        addItem(
                            items,
                            product.stack(),
                            Math.multiplyExact(output.stackSize, product.amount()),
                            Math.max(1, (recipe.getOutputChance(i) * product.chance() + 5000) / 10000));
                    }
                }
                addSourceFluids(fluids, recipe);
                if (recipe.mOutputs.length > 0) itemEUt += recipe.mEUt;
                liquidEUt += recipe.mEUt;
            }
            var powders = new ArrayList<Product<ItemStack>>();
            var other = new ArrayList<Product<ItemStack>>();
            var gems = new ArrayList<Product<ItemStack>>();
            var ingots = new LinkedHashMap<StackKey, Product<ItemStack>>();
            for (var product : items.values()) {
                var ore = GTOreDictUnificator.getAssociation(product.stack());
                if (ore == null || ore.mMaterial == null
                    || (ore.mPrefix != OrePrefixes.dust && ore.mPrefix != OrePrefixes.dustSmall
                        && ore.mPrefix != OrePrefixes.dustTiny)) {
                    (ore != null && ore.mPrefix != null
                        && ore.mPrefix.name()
                            .startsWith("gem") ? gems : other).add(product);
                    continue;
                }
                powders.add(product);
                int amount = ore.mPrefix == OrePrefixes.dustSmall ? 36 : ore.mPrefix == OrePrefixes.dustTiny ? 16 : 144;
                int units = Math.multiplyExact(product.amount(), amount);
                var material = ore.mMaterial.mMaterial;
                FluidStack molten = material.getMolten(units);
                if (molten != null) addFluid(fluids, molten, product.chance());
                ItemStack ingot = GTOreDictUnificator.get(OrePrefixes.ingot, material, 1);
                if (ingot != null) addItem(ingots, ingot, units, product.chance());
            }
            var bars = ingots.values()
                .stream()
                .filter(product -> product.amount() >= 144)
                .map(product -> new Product<>(product.stack(), product.amount() / 144, product.chance()))
                .collect(Collectors.toList());
            var liquid = new ArrayList<>(fluids.values());
            var pair = new DimensionRecipes(
                dimensionStation,
                new GTRecipe[] { runtime(powders, Collections.emptyList(), itemEUt),
                    runtime(other, Collections.emptyList(), itemEUt),
                    runtime(Collections.emptyList(), liquid, liquidEUt),
                    runtime(bars, Collections.emptyList(), itemEUt), runtime(gems, Collections.emptyList(), itemEUt) });
            DIMENSIONS.put(dimension.internalName(), pair);
            MARKERS.put(new StackKey(marker), pair);
            if (alternate != null) MARKERS.put(new StackKey(alternate), pair);
            for (int mode = 0; mode < MAPS.size(); mode++) {
                RecipeMap<?> map = MAPS.get(mode);
                addPages(
                    map,
                    powders,
                    Collections.emptyList(),
                    itemEUt,
                    marker,
                    alternate,
                    1,
                    mode == 1,
                    dimension.fullName());
                addPages(
                    map,
                    other,
                    Collections.emptyList(),
                    itemEUt,
                    marker,
                    alternate,
                    2,
                    mode == 1,
                    dimension.fullName());
                addPages(
                    map,
                    Collections.emptyList(),
                    liquid,
                    liquidEUt,
                    marker,
                    alternate,
                    3,
                    mode == 1,
                    dimension.fullName());
                addPages(
                    map,
                    bars,
                    Collections.emptyList(),
                    itemEUt,
                    marker,
                    alternate,
                    4,
                    mode == 1,
                    dimension.fullName());
                addPages(
                    map,
                    gems,
                    Collections.emptyList(),
                    itemEUt,
                    marker,
                    alternate,
                    5,
                    mode == 1,
                    dimension.fullName());
            }
        }
        if (GTNHAdjust.debug) {
            GTNHAdjust.LOG.info("Mineral Integrator generated recipes for {} dimensions", DIMENSIONS.size());
        }
    }

    private static ItemStack alternateMarker(String dimension) {
        return switch (dimension) {
            case DimNames.DEEPDARK -> ModsItemlist.DarkPortal.get(1);
            case DimNames.EVERGLADES -> ModsItemlist.ContainmentFrame.get(1);
            case DimNames.ROSS128B -> ModsItemlist.HeavyDutyPlateTier3.get(1);
            case DimNames.ROSS128BA -> ModsItemlist.HeavyDutyPlateTier5.get(1);
            case DimNames.BARNARDC -> ModsItemlist.BarnardaCDirt.get(1);
            default -> null;
        };
    }

    /** Identifies recipes copied by GTNR between equivalent marker items. */
    private static List<Object> signature(GTRecipe recipe, ItemStack canonicalMarker) {
        List<Object> signature = new ArrayList<>();
        signature.add(recipe.mEUt);
        signature.add(recipe.mDuration);
        for (int i = 1; i < recipe.mInputs.length; i++) signature.add(new StackKey(recipe.mInputs[i]));
        for (int i = 0; i < recipe.mOutputs.length; i++) {
            ItemStack output = recipe.mOutputs[i];
            if (output == null) {
                signature.add(null);
                continue;
            }
            ItemStack item = GTUtility.areStacksEqual(output, recipe.mInputs[0]) ? canonicalMarker : output;
            signature.add(new Product<>(new StackKey(item), output.stackSize, recipe.getOutputChance(i)));
        }
        for (int i = 0; i < recipe.mFluidOutputs.length; i++) {
            FluidStack fluid = recipe.mFluidOutputs[i];
            signature.add(new Product<>(fluid, fluid.amount, recipe.getFluidOutputChance(i)));
        }
        return signature;
    }

    private static List<Product<ItemStack>> processOre(ItemStack input) {
        ItemStack unit = input.copy();
        unit.stackSize = 1;
        var recipe = GTNRRecipeMaps.ORE_PROCESSING_RECIPES.findRecipeQuery()
            .items(unit)
            .notUnificated(true)
            .find();
        if (recipe == null) return Collections.singletonList(new Product<>(unit, 1, 10000));
        List<Product<ItemStack>> products = new ArrayList<>();
        for (int i = 0; i < recipe.mOutputs.length; i++) {
            ItemStack output = recipe.mOutputs[i];
            if (output != null && recipe.getOutputChance(i) > 0) {
                products.add(new Product<>(output, output.stackSize, recipe.getOutputChance(i)));
            }
        }
        return products;
    }

    private static void addItem(Map<StackKey, Product<ItemStack>> outputs, ItemStack stack, int amount, int chance) {
        if (chance <= 0) return;
        ItemStack unified = GTOreDictUnificator.get(true, stack);
        outputs.merge(new StackKey(unified), new Product<>(unified, amount, chance), Product::merge);
    }

    private static void addSourceFluids(Map<FluidStack, Product<FluidStack>> outputs, GTRecipe source) {
        for (int i = 0; i < source.mFluidOutputs.length; i++) {
            addFluid(outputs, source.mFluidOutputs[i], source.getFluidOutputChance(i));
        }
    }

    private static void addFluid(Map<FluidStack, Product<FluidStack>> outputs, FluidStack fluid, int chance) {
        if (chance <= 0) return;
        outputs.merge(fluid, new Product<>(fluid, fluid.amount, chance), Product::merge);
    }

    private static void addPages(RecipeMap<?> map, List<Product<ItemStack>> items, List<Product<FluidStack>> fluids,
        int eut, ItemStack marker, ItemStack alternate, int circuit, boolean voidMode, String dimension) {
        int size = items.size() + fluids.size();
        int pages = (size + PAGE_SIZE - 1) / PAGE_SIZE;
        for (int page = 0; page < pages; page++) {
            int start = page * PAGE_SIZE;
            int end = Math.min(start + PAGE_SIZE, size);
            GTRecipe display = recipe(
                items.isEmpty() ? items : items.subList(start, end),
                fluids.isEmpty() ? fluids : fluids.subList(start, end),
                eut,
                marker,
                alternate,
                circuit,
                voidMode,
                new Page(voidMode ? null : dimension, page + 1, pages));
            map.addFakeRecipe(false, display);
        }
    }

    private static GTRecipe recipe(List<Product<ItemStack>> items, List<Product<FluidStack>> fluids, int eut,
        ItemStack marker, ItemStack alternate, int circuit, boolean voidMode, Page pageInfo) {
        var itemOutputs = new ItemStack[items.size()];
        var fluidOutputs = new FluidStack[fluids.size()];
        for (int i = 0; i < items.size(); i++) {
            var output = items.get(i);
            itemOutputs[i] = output.stack()
                .copy();
            itemOutputs[i].stackSize = output.amount();
        }
        for (int i = 0; i < fluids.size(); i++) {
            var output = fluids.get(i);
            fluidOutputs[i] = output.stack()
                .copy();
            fluidOutputs[i].amount = output.amount();
        }
        ItemStack[] inputs = null;
        if (marker != null) {
            ItemStack reusable = marker.copy();
            reusable.stackSize = 0;
            ItemStack selector = GTUtility.getIntegratedCircuit(circuit);
            selector.stackSize = 0;
            inputs = voidMode ? new ItemStack[] { reusable, selector } : new ItemStack[] { selector };
        }
        int[] itemChances = items.stream()
            .mapToInt(Product::chance)
            .toArray();
        int[] fluidChances = fluids.stream()
            .mapToInt(Product::chance)
            .toArray();
        if (voidMode && alternate != null) {
            ItemStack alias = alternate.copy();
            alias.stackSize = 0;
            ItemStack[][] options = { { inputs[0], alias } };
            return new GTRecipe.GTRecipe_WithAlt(
                false,
                inputs,
                itemOutputs,
                pageInfo,
                null,
                itemChances,
                null,
                fluidChances,
                null,
                fluidOutputs,
                DURATION,
                eut,
                0,
                options,
                null);
        }
        return new GTRecipe(
            false,
            inputs,
            itemOutputs,
            pageInfo,
            null,
            itemChances,
            null,
            fluidChances,
            null,
            fluidOutputs,
            DURATION,
            eut,
            0);
    }

    private static GTRecipe runtime(List<Product<ItemStack>> items, List<Product<FluidStack>> fluids, int eut) {
        return items.isEmpty() && fluids.isEmpty() ? null : recipe(items, fluids, eut, null, null, 0, false, null);
    }

    @Desugar
    record Page(String dimension, int number, int count) {}

    @Desugar
    public record DimensionRecipes(int stationBase, GTRecipe[] outputs) {

        int station(int circuit) {
            return stationBase + circuit - 1;
        }

        public String dimensionName() {
            return stationDimension(stationBase);
        }

        public GTRecipe recipe(int circuit) {
            return outputs[circuit - 1];
        }
    }

    @Desugar
    private record Product<T> (T stack, int amount, int chance) {

        Product<T> merge(Product<T> other) {
            return new Product<>(stack, Math.addExact(amount, other.amount), Math.max(chance, other.chance));
        }
    }

    @Desugar
    private record StackKey(net.minecraft.item.Item item, int meta, net.minecraft.nbt.NBTTagCompound tag) {

        StackKey(ItemStack stack) {
            this(stack.getItem(), stack.getItemDamage(), stack.getTagCompound());
        }
    }
}
