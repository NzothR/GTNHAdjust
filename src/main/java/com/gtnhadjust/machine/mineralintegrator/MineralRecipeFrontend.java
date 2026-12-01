package com.gtnhadjust.machine.mineralintegrator;

import java.util.List;

import net.minecraft.util.StatCollector;

import com.gtnewhorizons.modularui.api.math.Pos2d;

import gregtech.api.recipe.BasicUIPropertiesBuilder;
import gregtech.api.recipe.NEIRecipePropertiesBuilder;
import gregtech.api.recipe.RecipeMapFrontend;
import gregtech.common.gui.modularui.UIHelper;
import gregtech.nei.RecipeDisplayInfo;

/** Places up to 48 products on each page and labels the dimension and page number. */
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
        return UIHelper.getGridPositions(count, 11, 30, 8, 6);
    }

    @Override
    public List<Pos2d> getFluidOutputPositions(int count) {
        return getItemOutputPositions(count);
    }

    @Override
    public void drawDescription(RecipeDisplayInfo info) {
        if (info.recipe.mSpecialItems instanceof MineralRecipes.Page page) {
            info.drawText(
                StatCollector.translateToLocalFormatted(
                    "gtnhadjust.machine.mineral_integrator.nei.page",
                    page.marker()
                        .getDisplayName(),
                    page.number(),
                    page.count()));
        }
        super.drawDescription(info);
    }
}
