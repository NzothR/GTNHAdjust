package com.gtnhadjust.mixins.libertas;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.common.misc.WirelessNetworkManager;
import neuvillette.libertas.machines.MTEHatchLinkedWirelessEnergy;
import neuvillette.libertas.wireless.WirelessControlWorldData;
import neuvillette.libertas.wireless.WirelessControlWorldData.Controller;
import neuvillette.libertas.wireless.WirelessPowerProfile;

@Mixin(value = MTEHatchLinkedWirelessEnergy.class, remap = false)
public abstract class LinkedWirelessHatchBufferMixin extends MTEHatchEnergy {

    @Unique
    private static final long MAX_BUFFER = 9_220_000_000_000_000_000L;

    @Unique
    private WirelessPowerProfile gtnhadjust$cachedProfile = WirelessPowerProfile.DISABLED;
    @Unique
    private UUID gtnhadjust$bufferOwner;
    @Unique
    private long gtnhadjust$buffer;
    @Unique
    private long gtnhadjust$budgetTick = Long.MIN_VALUE;
    @Unique
    private long gtnhadjust$spent;

    protected LinkedWirelessHatchBufferMixin(String name) {
        super(name, 0, null, null);
    }

    @Shadow
    private Controller controller() {
        throw new AssertionError();
    }

    @Shadow
    private WirelessPowerProfile profile() {
        throw new AssertionError();
    }

    /** Treat an empty template slot like a lost link until a powered profile is published again. */
    @Inject(method = "profile", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$useCachedProfile(CallbackInfoReturnable<WirelessPowerProfile> cir) {
        if (!cir.getReturnValue()
            .isEnabled() && gtnhadjust$buffer > 0) cir.setReturnValue(gtnhadjust$cachedProfile);
    }

    @Inject(method = "maxEUStore", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$storageCapacity(CallbackInfoReturnable<Long> cir) {
        WirelessPowerProfile live = profile();
        cir.setReturnValue(gtnhadjust$capacity(live.isEnabled() ? live : gtnhadjust$cachedProfile));
    }

    @Inject(method = "getEUVar", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$availableEnergy(CallbackInfoReturnable<Long> cir) {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null || base.isClientSide()) {
            cir.setReturnValue(0L);
            return;
        }
        Controller center = controller();
        long remaining = gtnhadjust$availableThisTick(base, profile());
        long wireless = gtnhadjust$wirelessAvailable(center, remaining);
        cir.setReturnValue(wireless + Math.min(remaining - wireless, gtnhadjust$usableBuffer(center)));
    }

    @Inject(method = "setEUVar", at = @At("HEAD"), cancellable = true, require = 1)
    private void gtnhadjust$spendEnergy(long newValue, CallbackInfo ci) {
        ci.cancel();
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null || base.isClientSide()) return;
        Controller center = controller();
        long remaining = gtnhadjust$availableThisTick(base, profile());
        long wireless = gtnhadjust$wirelessAvailable(center, remaining);
        long buffered = Math.min(remaining - wireless, gtnhadjust$usableBuffer(center));
        long cost = wireless + buffered - Math.max(0, newValue);
        if (cost <= 0) return;
        long fromWireless = Math.min(cost, wireless);
        if (fromWireless > 0 && !WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, -fromWireless)) return;
        long fromBuffer = cost - fromWireless;
        if (fromBuffer > 0) {
            gtnhadjust$buffer -= fromBuffer;
            markDirty();
        }
        gtnhadjust$spent += cost;
    }

    @Unique
    private long gtnhadjust$availableThisTick(IGregTechTileEntity base, WirelessPowerProfile power) {
        long tick = base.getWorld()
            .getTotalWorldTime();
        if (gtnhadjust$budgetTick != tick) {
            gtnhadjust$budgetTick = tick;
            gtnhadjust$spent = 0;
        }
        return Math.max(0, power.maxEuPerTick() - gtnhadjust$spent);
    }

    @Unique
    private static long gtnhadjust$wirelessAvailable(Controller center, long maximum) {
        if (maximum <= 0 || center == null || !center.profile.isEnabled()) return 0;
        return WirelessNetworkManager.getUserEU(center.owner)
            .min(BigInteger.valueOf(maximum))
            .longValue();
    }

    @Unique
    private long gtnhadjust$usableBuffer(Controller center) {
        return center == null || center.owner.equals(gtnhadjust$bufferOwner) ? gtnhadjust$buffer : 0;
    }

    @Inject(
        method = "onPostTick",
        at = @At(
            value = "INVOKE",
            target = "Lneuvillette/libertas/machines/MTEHatchLinkedWirelessEnergy;refreshProfile()V"),
        require = 1)
    private void gtnhadjust$updateBuffer(IGregTechTileEntity base, long tick, CallbackInfo ci) {
        Controller center = controller();
        if (center == null) return;
        boolean changed = false;
        if (gtnhadjust$bufferOwner != null && !center.owner.equals(gtnhadjust$bufferOwner)) {
            if (gtnhadjust$buffer > 0
                && !WirelessNetworkManager.addEUToGlobalEnergyMap(gtnhadjust$bufferOwner, gtnhadjust$buffer)) return;
            gtnhadjust$buffer = 0;
            gtnhadjust$cachedProfile = WirelessPowerProfile.DISABLED;
            gtnhadjust$bufferOwner = null;
            changed = true;
        }
        if (center.profile.isEnabled()) {
            WirelessPowerProfile live = profile();
            long capacity = gtnhadjust$capacity(live);
            if (gtnhadjust$buffer > capacity) {
                long excess = gtnhadjust$buffer - capacity;
                if (!WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, excess)) return;
                gtnhadjust$buffer = capacity;
                changed = true;
            }
            if (!center.owner.equals(gtnhadjust$bufferOwner) || live.voltage != gtnhadjust$cachedProfile.voltage
                || live.amperage != gtnhadjust$cachedProfile.amperage) {
                gtnhadjust$cachedProfile = live;
                gtnhadjust$bufferOwner = center.owner;
                changed = true;
            }
            if ((changed || tick % 20 == 0) && gtnhadjust$buffer < capacity) {
                long charge = gtnhadjust$wirelessAvailable(center, capacity - gtnhadjust$buffer);
                if (charge > 0 && WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, -charge)) {
                    gtnhadjust$buffer += charge;
                    changed = true;
                }
            }
        }
        if (changed) markDirty();
    }

    @Unique
    private static long gtnhadjust$capacity(WirelessPowerProfile power) {
        if (!power.isEnabled()) return 0;
        long ticksPerAmp = power.amperage > 1 ? 4000L : 8000L;
        if (power.voltage > MAX_BUFFER / ticksPerAmp) return MAX_BUFFER;
        long unit = power.voltage * ticksPerAmp;
        return power.amperage > MAX_BUFFER / unit ? MAX_BUFFER : power.amperage * unit;
    }

    @Inject(method = "saveNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$saveBuffer(NBTTagCompound tag, CallbackInfo ci) {
        if (gtnhadjust$bufferOwner == null) {
            tag.removeTag("GTNHAdjustLinkedBuffer");
            return;
        }
        NBTTagCompound buffer = new NBTTagCompound();
        buffer.setString("Owner", gtnhadjust$bufferOwner.toString());
        buffer.setLong("Voltage", gtnhadjust$cachedProfile.voltage);
        buffer.setLong("Amperage", gtnhadjust$cachedProfile.amperage);
        buffer.setLong("Energy", gtnhadjust$buffer);
        tag.setTag("GTNHAdjustLinkedBuffer", buffer);
    }

    @Inject(method = "loadNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$loadBuffer(NBTTagCompound tag, CallbackInfo ci) {
        NBTTagCompound buffer = tag.getCompoundTag("GTNHAdjustLinkedBuffer");
        gtnhadjust$bufferOwner = WirelessControlWorldData.readUuid(buffer, "Owner");
        gtnhadjust$cachedProfile = gtnhadjust$bufferOwner == null ? WirelessPowerProfile.DISABLED
            : new WirelessPowerProfile(buffer.getLong("Voltage"), buffer.getLong("Amperage"));
        gtnhadjust$buffer = Math
            .max(0, Math.min(buffer.getLong("Energy"), gtnhadjust$capacity(gtnhadjust$cachedProfile)));
        gtnhadjust$budgetTick = Long.MIN_VALUE;
        gtnhadjust$spent = 0;
    }

    @Inject(method = "getWailaNBTData", at = @At("TAIL"), require = 1)
    private void gtnhadjust$collectBufferInfo(EntityPlayerMP player, TileEntity tile, NBTTagCompound tag, World world,
        int x, int y, int z, CallbackInfo ci) {
        WirelessPowerProfile output = profile();
        NBTTagCompound info = tag.getCompoundTag("libertas.LinkedWirelessEnergy");
        info.setLong("Voltage", output.voltage);
        info.setLong("Amperage", output.amperage);
    }

    @Inject(method = "getInfoData", at = @At("RETURN"), cancellable = true, require = 1)
    private void gtnhadjust$appendBufferInfo(CallbackInfoReturnable<String[]> cir) {
        long capacity = gtnhadjust$capacity(gtnhadjust$cachedProfile);
        if (capacity <= 0) return;
        Controller center = controller();
        boolean backup = gtnhadjust$buffer > 0 && (center == null || !center.profile.isEnabled());
        String[] lines = cir.getReturnValue();
        String[] withBuffer = Arrays.copyOf(lines, lines.length + 1);
        withBuffer[lines.length] = StatCollector.translateToLocalFormatted(
            backup ? "gtnhadjust.libertas.buffer.backup" : "gtnhadjust.libertas.buffer.stored",
            gtnhadjust$buffer,
            capacity);
        cir.setReturnValue(withBuffer);
    }
}
