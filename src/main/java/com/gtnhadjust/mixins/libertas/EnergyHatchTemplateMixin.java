package com.gtnhadjust.mixins.libertas;

import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.util.ExoticEnergyInputHelper;
import neuvillette.libertas.wireless.EnergyHatchTemplate;
import neuvillette.libertas.wireless.WirelessPowerProfile;

@Mixin(value = EnergyHatchTemplate.class, remap = false)
public class EnergyHatchTemplateMixin {

    @Redirect(
        method = "read",
        at = @At(
            value = "INVOKE",
            target = "Lgregtech/api/util/ExoticEnergyInputHelper;isExoticEnergyInput(Lgregtech/api/interfaces/metatileentity/IMetaTileEntity;)Z"),
        require = 1)
    private static boolean gtnhadjust$isTemplateEnergyInput(IMetaTileEntity hatch) {
        // Both add-ons use TecTech's registered multi-amp base class for their wired hatches.
        // Check wireless implementations by name so the add-ons remain optional.
        String hatchClass = hatch.getClass()
            .getName();
        return !hatchClass.equals("com.science.gtnl.common.machine.hatch.WirelessMultiEnergyHatch")
            && !hatchClass.equals("com.xir.NHUtilities.common.machine.hatch.MTEWirelessHatchEnergyMulti")
            && ExoticEnergyInputHelper.isExoticEnergyInput(hatch);
    }

    @Inject(method = "activeProfile", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gtnhadjust$stackTemplateAmperage(ItemStack stack,
        CallbackInfoReturnable<WirelessPowerProfile> cir) {
        if (stack == null || stack.stackSize < 1 || stack.stackSize > EnergyHatchTemplate.REQUIRED_COUNT) {
            cir.setReturnValue(WirelessPowerProfile.DISABLED);
            return;
        }

        WirelessPowerProfile template = EnergyHatchTemplate.read(stack);
        if (template == null) {
            cir.setReturnValue(WirelessPowerProfile.DISABLED);
            return;
        }

        int count = stack.stackSize;
        long amperage = template.amperage > Long.MAX_VALUE / count ? Long.MAX_VALUE : template.amperage * count;
        cir.setReturnValue(new WirelessPowerProfile(template.voltage, amperage));
    }
}
