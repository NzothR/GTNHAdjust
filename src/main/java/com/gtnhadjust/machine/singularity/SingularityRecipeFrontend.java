package com.gtnhadjust.machine.singularity;

import java.util.List;

import net.minecraft.util.StatCollector;

import com.gtnewhorizons.modularui.api.math.Pos2d;

import gregtech.api.recipe.BasicUIPropertiesBuilder;
import gregtech.api.recipe.NEIRecipePropertiesBuilder;
import gregtech.api.recipe.RecipeMapFrontend;
import gregtech.common.gui.modularui.UIHelper;
import gregtech.nei.RecipeDisplayInfo;

final class SingularityRecipeFrontend extends RecipeMapFrontend {

    SingularityRecipeFrontend(BasicUIPropertiesBuilder ui, NEIRecipePropertiesBuilder nei) {
        super(ui, nei);
    }

    @Override
    public List<Pos2d> getItemInputPositions(int count) {
        return UIHelper.getGridPositions(count, 11, 8, 1, 1);
    }

    @Override
    public List<Pos2d> getItemOutputPositions(int count) {
        return UIHelper.getGridPositions(count, 11, 31, 8, 6);
    }

    @Override
    public void drawDescription(RecipeDisplayInfo info) {
        info.drawText(StatCollector.translateToLocal(SingularityRecipes.NAME + ".description"));
        info.drawText(StatCollector.translateToLocal(SingularityRecipes.NAME + ".selector"));
        if (!(info.recipe.mSpecialItems instanceof SingularityRecipes.Page page)) return;
        info.drawText(
            StatCollector.translateToLocalFormatted(SingularityRecipes.NAME + ".maximum", page.productKinds()));
        info.drawText(Singularity.voltageText(Singularity.euPerTick(page.productKinds(), 1)));
        if (page.count() > 1) {
            info.drawText(
                StatCollector
                    .translateToLocalFormatted(SingularityRecipes.NAME + ".page", page.number(), page.count()));
        }
    }
}
