package com.gtnhadjust.mixins.omniocular;

import java.lang.reflect.Field;
import java.util.List;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import cpw.mods.fml.relauncher.ReflectionHelper;

@Pseudo
@Mixin(targets = "me.exz.omniocular.waila.JSEngine", remap = false)
public abstract class TooltipCacheKeyMixin {

    // OmniOcular's access transformer exposes this field to its JSON serializer as well.
    @Unique
    private static final Field GTNHADJUST_TAG_LIST = ReflectionHelper
        .findField(NBTTagList.class, "tagList", "field_74747_a");

    /** Preserve the text hashed by OmniOcular while avoiding repeated copies of the growing NBT string. */
    @Redirect(
        method = "getBody",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/NBTTagCompound;toString()Ljava/lang/String;"),
        require = 1)
    private static String gtnhadjust$formatCacheKey(NBTTagCompound tag) {
        StringBuilder text = new StringBuilder();
        gtnhadjust$appendTag(text, tag);
        return text.toString();
    }

    @Unique
    private static void gtnhadjust$appendTag(StringBuilder text, NBTBase tag) {
        if (tag instanceof NBTTagCompound compound) {
            text.append('{');
            for (String key : compound.func_150296_c()) {
                text.append(key)
                    .append(':');
                gtnhadjust$appendTag(text, compound.getTag(key));
                text.append(',');
            }
            text.append('}');
        } else if (tag instanceof NBTTagList list) {
            text.append('[');
            int index = 0;
            for (NBTBase entry : gtnhadjust$getTags(list)) {
                text.append(index++)
                    .append(':');
                gtnhadjust$appendTag(text, entry);
                text.append(',');
            }
            text.append(']');
        } else if (tag instanceof NBTTagIntArray array) {
            text.append('[');
            for (int value : array.func_150302_c()) {
                text.append(value)
                    .append(',');
            }
            text.append(']');
        } else {
            text.append(tag);
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private static List<NBTBase> gtnhadjust$getTags(NBTTagList tag) {
        try {
            return (List<NBTBase>) GTNHADJUST_TAG_LIST.get(tag);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Cannot read the NBT list for OmniOcular's tooltip cache", e);
        }
    }
}
