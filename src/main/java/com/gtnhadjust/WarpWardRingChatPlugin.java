package com.gtnhadjust;

import java.util.List;
import java.util.Set;

import net.minecraft.util.EnumChatFormatting;

import org.spongepowered.asm.lib.Opcodes;
import org.spongepowered.asm.lib.tree.AbstractInsnNode;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.lib.tree.FieldInsnNode;
import org.spongepowered.asm.lib.tree.LdcInsnNode;
import org.spongepowered.asm.lib.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class WarpWardRingChatPlugin implements IMixinConfigPlugin {

    private static final String FORMAT_CODES = "shukaro/warptheory/util/FormatCodes";

    /** Replaces each legacy enum lookup and code field read with its vanilla chat code. */
    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!mixinClassName.equals("com.gtnhadjust.mixins.fix.WarpWardRingChatMixin")) return;
        for (MethodNode method : targetClass.methods) {
            if (!method.name.equals("onWarpWardRingPlacingGTBlocks")
                || !method.desc.equals("(Lnet/minecraftforge/event/world/BlockEvent$PlaceEvent;)V")) continue;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof FieldInsnNode format) || format.getOpcode() != Opcodes.GETSTATIC
                    || !format.owner.equals(FORMAT_CODES)
                    || !format.desc.equals("L" + FORMAT_CODES + ";")) continue;
                EnumChatFormatting replacement = switch (format.name) {
                    case "Purple" -> EnumChatFormatting.DARK_PURPLE;
                    case "Italic" -> EnumChatFormatting.ITALIC;
                    default -> null;
                };
                if (replacement == null) continue;

                AbstractInsnNode next = format.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (!(next instanceof FieldInsnNode code) || code.getOpcode() != Opcodes.GETFIELD
                    || !code.owner.equals(FORMAT_CODES)
                    || !code.name.equals("code")
                    || !code.desc.equals("Ljava/lang/String;")) continue;

                method.instructions.set(format, new LdcInsnNode(replacement.toString()));
                method.instructions.remove(code);
            }
        }
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
