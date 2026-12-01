package com.gtnhadjust.machine.mineralintegrator;

import java.util.List;

import net.minecraft.util.StatCollector;

import com.gtnewhorizons.modularui.api.math.Pos2d;

import gregtech.api.recipe.BasicUIPropertiesBuilder;
import gregtech.api.recipe.NEIRecipePropertiesBuilder;
import gregtech.api.recipe.RecipeMapFrontend;
import gregtech.common.gui.modularui.UIHelper;
import gregtech.nei.RecipeDisplayInfo;
import gtneioreplugin.util.DimensionHelper;

/** Lays out the output grid and labels the recipe pages. */
final class MineralRecipeFrontend extends RecipeMapFrontend {

    MineralRecipeFrontend(BasicUIPropertiesBuilder ui, NEIRecipePropertiesBuilder nei) {
        super(ui, nei);
    }

    @Override
    public List<Pos2d> getItemInputPositions(int count) {
        return UIHelper.getGridPositions(count, 11, 8, 2, 1);
    }

    @Override
    public List<Pos2d> getItemOutputPositions(int count) {
        return UIHelper.getGridPositions(count, 11, 30, MineralRecipes.COLUMNS, MineralRecipes.ROWS);
    }

    @Override
    public List<Pos2d> getFluidOutputPositions(int count) {
        return getItemOutputPositions(count);
    }

    @Override
    public void drawDescription(RecipeDisplayInfo info) {
        super.drawDescription(info);
        if (!(info.recipe.mSpecialItems instanceof MineralRecipes.Page page)) return;
        if (page.count() > 1) {
            info.drawText(
                StatCollector.translateToLocalFormatted(
                    "gtnhadjust.machine.mineral_integrator.nei.page",
                    page.number(),
                    page.count()));
        }
        if (page.dimension() != null) {
            info.drawText(
                StatCollector.translateToLocalFormatted(
                    "gtnhadjust.machine.mineral_integrator.nei.dimension",
                    DimensionHelper.getDimLocalizedName(page.dimension())));
        }
    }
}
