package com.gtnhadjust.mixins.gtnr;

import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gtnhadjust.machine.gtnr.OfflinePatternProcessing.TaskRecipe;
import com.xyp.gtneverreset.common.machine.multiMachineBase.processing.RecipeThreadTask;

@Mixin(value = RecipeThreadTask.class, remap = false)
public abstract class OfflinePatternTaskMixin implements TaskRecipe {

    @Unique
    private String gtnhadjust$offlineRecipe;

    @Override
    public String offlineRecipe() {
        return gtnhadjust$offlineRecipe;
    }

    @Override
    public void setOfflineRecipe(String recipe) {
        gtnhadjust$offlineRecipe = recipe;
    }

    /** Store the offline recipe together with its GTNR task. */
    @Inject(method = "save", at = @At("RETURN"))
    private void gtnhadjust$saveRecipe(CallbackInfoReturnable<NBTTagCompound> cir) {
        if (gtnhadjust$offlineRecipe != null) {
            cir.getReturnValue()
                .setString("gtnhadjustOfflineRecipe", gtnhadjust$offlineRecipe);
        }
    }

    /** Older tasks have no offline recipe marker. */
    @Inject(method = "load", at = @At("RETURN"))
    private static void gtnhadjust$loadRecipe(NBTTagCompound tag, CallbackInfoReturnable<RecipeThreadTask> cir) {
        if (tag.hasKey("gtnhadjustOfflineRecipe", 8)) {
            ((TaskRecipe) (Object) cir.getReturnValue()).setOfflineRecipe(tag.getString("gtnhadjustOfflineRecipe"));
        }
    }
}
