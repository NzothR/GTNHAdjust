package com.gtnhadjust.mixins.gtnr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.GTNHAdjust;
import com.xyp.gtneverreset.common.me.MoldDataManager;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Mods;
import gregtech.api.recipe.RecipeCategories;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTModHandler;
import gregtech.api.util.GTUtility;

/** Extend the one shared GTNR catalog without renumbering existing saved mold selections. */
@Mixin(value = MoldDataManager.class, remap = false)
public abstract class VirtualToolCatalogMixin {

    /** Append shape families and PH toolkit modes before CRIB_MOLDS and pattern caches are initialized. */
    @Inject(method = "buildMoldArray", at = @At("RETURN"), cancellable = true, remap = false)
    private static void gtnhadjust$extendCatalog(CallbackInfoReturnable<ItemStack[]> result) {
        ItemStack[] original = result.getReturnValue();
        List<ItemStack> tools = new ArrayList<>(Arrays.asList(original));
        for (ItemList item : ItemList.values()) {
            String name = item.name();
            if (!(name.startsWith("Shape_Mold_") || name.startsWith("Shape_Slicer_")
                || name.startsWith("Shape_Extruder_")
                || name.startsWith("White_Dwarf_Shape_Extruder_")) || !item.hasBeenSet()) continue;
            ItemStack tool = item.get(1);
            if (tools.stream()
                .noneMatch(existing -> GTUtility.areStacksEqual(existing, tool, false))) tools.add(tool);
        }
        // TST registers its white-dwarf ingot mold independently of the GT ItemList shape families.
        if (Loader.isModLoaded("TwistSpaceTechnology")) {
            ItemStack mold = GTModHandler.getModItem("TwistSpaceTechnology", "MetaItem01", 1, 36);
            if (mold != null && tools.stream()
                .noneMatch(existing -> GTUtility.areStacksEqual(existing, mold, false))) tools.add(mold);
        }
        // PH provider recipes accept the programming toolkit in any mode as a zero-count catalyst.
        // Keep concrete modes in the catalog so its UI never has to render a wildcard metadata item.
        if (Loader.isModLoaded("programmablehatches")) {
            for (int mode = 0; mode < 3; mode++) {
                ItemStack toolkit = GTModHandler.getModItem("programmablehatches", "prog_toolkit", 1, mode);
                if (toolkit != null && tools.stream()
                    .noneMatch(existing -> GTUtility.areStacksEqual(existing, toolkit, false))) tools.add(toolkit);
            }
        }
        int beforeCasts = tools.size();
        gtnhadjust$appendTinkersCasts(tools);
        result.setReturnValue(tools.toArray(new ItemStack[0]));
        if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
            "[gtnr-virtual-tools] catalog: original={}, extended={}, tinkersExtrusionCasts={}",
            original.length,
            tools.size(),
            tools.size() - beforeCasts);
    }

    /** Append only the metal casts used as reusable tools in registered part extrusion recipes. */
    @Unique
    private static void gtnhadjust$appendTinkersCasts(List<ItemStack> tools) {
        if (!Mods.TinkerConstruct.isModLoaded()) return;
        var metalCast = GameRegistry.findItem(Mods.TinkerConstruct.ID, "metalPattern");
        var weaponCast = GameRegistry.findItem(Mods.TinkerConstruct.ID, "Cast");
        Map<Integer, ItemStack> metalCasts = new TreeMap<>();
        Map<Integer, ItemStack> weaponCasts = new TreeMap<>();
        for (var recipe : RecipeMaps.extruderRecipes.getAllRecipes()) {
            if (recipe.getRecipeCategory() != RecipeCategories.ticPartExtruding) continue;
            for (ItemStack input : recipe.mInputs) {
                if (input == null || input.stackSize != 0) continue;
                if (input.getItem() == metalCast) metalCasts.putIfAbsent(input.getItemDamage(), input);
                else if (input.getItem() == weaponCast) weaponCasts.putIfAbsent(input.getItemDamage(), input);
            }
        }
        for (var casts : Arrays.asList(metalCasts, weaponCasts)) {
            for (ItemStack cast : casts.values()) if (tools.stream()
                .noneMatch(existing -> GTUtility.areStacksEqual(existing, cast, false)))
                tools.add(GTUtility.copyAmount(1, cast));
        }
    }
}
