package com.gtnhadjust.mixins.thaumcraft;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import thaumcraft.api.aspects.Aspect;
import thaumcraft.common.Thaumcraft;
import thaumcraft.common.items.ItemResource;
import thaumcraft.common.lib.network.PacketHandler;
import thaumcraft.common.lib.network.playerdata.PacketAspectPool;
import thaumcraft.common.lib.research.PlayerKnowledge;
import thaumcraft.common.lib.research.ResearchManager;

@Mixin(ItemResource.class)
public abstract class KnowledgeFragmentBatchMixin {

    private static final int KNOWLEDGE_FRAGMENT_META = 9;

    /** Roll the original reward per fragment and synchronize one total per primal aspect. */
    @Inject(method = "onItemRightClick", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$useFragmentStack(ItemStack stack, World world, EntityPlayer player,
        CallbackInfoReturnable<ItemStack> cir) {
        if (!player.isSneaking() || stack.getItemDamage() != KNOWLEDGE_FRAGMENT_META || stack.stackSize <= 1) return;
        int count = Math.min(stack.stackSize, 64);
        if (!player.capabilities.isCreativeMode) stack.stackSize -= count;

        if (player instanceof EntityPlayerMP server && !world.isRemote) {
            String name = player.getCommandSenderName();
            PlayerKnowledge knowledge = Thaumcraft.proxy.getPlayerKnowledge();
            for (Aspect aspect : Aspect.getPrimalAspects()) {
                int points = count;
                for (int i = 0; i < count; i++) points += world.rand.nextInt(2);
                short gain = (short) points;
                knowledge.addAspectPool(name, aspect, gain);
                PacketHandler.INSTANCE.sendTo(
                    new PacketAspectPool(aspect.getTag(), gain, knowledge.getAspectPoolFor(name, aspect)),
                    server);
            }
            ResearchManager.scheduleSave(player);
        }

        cir.setReturnValue(stack);
    }
}
