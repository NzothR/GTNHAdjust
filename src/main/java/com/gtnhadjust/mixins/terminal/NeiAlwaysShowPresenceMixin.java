package com.gtnhadjust.mixins.terminal;

import java.util.List;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gtnhadjust.terminal.NeiPatternBadge;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xyp.gtneverreset.client.gui.QuickEncodingTerminalGui;

import codechicken.nei.NEIClientUtils;
import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.GuiOverlayButton;
import codechicken.nei.recipe.GuiOverlayButton.ItemOverlayFormat;
import codechicken.nei.recipe.GuiOverlayButton.ItemOverlayState;
import codechicken.nei.recipe.GuiRecipe;
import codechicken.nei.recipe.GuiRecipeButton;
import codechicken.nei.recipe.widget.RecipeWidget;

/** Keep the GTNR terminal's ingredient availability visible in NEI. */
@Mixin(value = RecipeWidget.class, remap = false)
public abstract class NeiAlwaysShowPresenceMixin {

    @Shadow
    public abstract List<GuiRecipeButton> getRecipeButtons();

    @Unique
    private static QuickEncodingTerminalGui gtnhadjust$terminal() {
        if (Minecraft.getMinecraft().currentScreen instanceof GuiRecipe<?>recipe
            && recipe.firstGui instanceof QuickEncodingTerminalGui terminal) return terminal;
        return null;
    }

    @WrapOperation(
        method = "draw",
        at = @At(
            value = "INVOKE",
            target = "Lcodechicken/nei/recipe/widget/RecipeWidget;drawItem(Lcodechicken/nei/PositionedStack;IIIZ)V"),
        require = 1)
    private void gtnhadjust$positionIngredientBadge(RecipeWidget widget, PositionedStack slot, int mouseX, int mouseY,
        int yShift, boolean ingredient, Operation<Void> original) {
        if (!ingredient || gtnhadjust$terminal() == null) {
            original.call(widget, slot, mouseX, mouseY, yShift, ingredient);
            return;
        }
        NeiPatternBadge.drawIngredient(() -> original.call(widget, slot, mouseX, mouseY, yShift, ingredient));
    }

    @Redirect(
        method = "draw",
        at = @At(
            value = "INVOKE",
            target = "Lcodechicken/nei/NEIClientUtils;gl2DRenderContext(Ljava/lang/Runnable;)V",
            ordinal = 0),
        remap = false)
    private void gtnhadjust$skipHoveredOverlay(Runnable draw) {
        if (gtnhadjust$terminal() == null) NEIClientUtils.gl2DRenderContext(draw);
    }

    @Inject(
        method = "draw",
        at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glTranslatef(FFF)V", ordinal = 1),
        remap = false)
    private void gtnhadjust$drawPresence(int mouseX, int mouseY, CallbackInfo ci) {
        QuickEncodingTerminalGui terminal = gtnhadjust$terminal();
        if (terminal == null) return;
        for (GuiRecipeButton button : getRecipeButtons()) {
            if (!(button instanceof GuiOverlayButton overlay) || overlay.firstGui != terminal) continue;
            List<ItemOverlayState> states = ((NeiOverlayButtonAccessor) overlay).gtnhadjust$ingredientsOverlay();
            NEIClientUtils.gl2DRenderContext(() -> {
                for (ItemOverlayState state : states) {
                    // NEI and NEE anchor 8px status icons at bottom-right; move them above the quantity line.
                    GL11.glPushMatrix();
                    try {
                        GL11.glTranslatef(0.0F, -8.0F, 0.0F);
                        state.draw(ItemOverlayFormat.ICON);
                    } finally {
                        GL11.glPopMatrix();
                    }
                }
            });
            break;
        }
    }
}
