package com.gtnhadjust.machine.jointwireless;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.InteractionSyncHandler;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.machine.jointwireless.JointWirelessWorldData.Controller;

import gregtech.api.enums.GTValues;
import gregtech.api.enums.Textures;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchEnergy;
import gregtech.api.modularui2.GTGuiTextures;
import gregtech.api.render.TextureFactory;
import gregtech.api.util.GTUtility;
import gregtech.common.misc.WirelessNetworkManager;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;

/** A wireless energy input with per-hatch settings and a persisted backup buffer. */
public class JointEnergyHatch extends MTEHatchEnergy {

    private static final String WAILA_TAG = "gtnhadjust.JointEnergy";
    private static final ITexture FRONT = TextureFactory
        .of(Textures.BlockIcons.custom("gtnhadjust", "machines/linked_wireless_energy"));

    private static final long MAX_BUFFER = 9_220_000_000_000_000_000L;

    private boolean manualVoltage;
    private boolean manualAmperage;
    private long voltageLimit = Long.MAX_VALUE;
    private long amperageLimit = Long.MAX_VALUE;

    private WirelessPowerProfile cachedProfile = WirelessPowerProfile.DISABLED;
    private UUID bufferOwner;
    private long buffer;
    private long budgetTick = Long.MIN_VALUE;
    private long spent;
    private UUID controllerId;
    private WirelessPowerProfile lastProfile = WirelessPowerProfile.DISABLED;

    public JointEnergyHatch(int id, String name, String regionalName) {
        super(id, name, regionalName, 0);
    }

    private JointEnergyHatch(String name, String[] description, ITexture[][][] textures) {
        super(name, 0, description, textures);
    }

    @Override
    public JointEnergyHatch newMetaEntity(IGregTechTileEntity tile) {
        return new JointEnergyHatch(mName, mDescriptionArray, mTextures);
    }

    public void bindController(UUID id) {
        controllerId = id;
        markDirty();
        refreshProfile();
    }

    public UUID getControllerId() {
        return controllerId;
    }

    private Controller controller() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        JointWirelessWorldData data = base == null ? null : JointWirelessWorldData.get(base.getWorld());
        return data == null ? null : data.find(controllerId);
    }

    public WirelessPowerProfile profile() {
        return profile(controller());
    }

    private WirelessPowerProfile profile(Controller controller) {
        WirelessPowerProfile live = effectiveProfile(controller);
        return !live.isEnabled() && usableBuffer(controller) > 0 ? cachedProfile : live;
    }

    private WirelessPowerProfile effectiveProfile(Controller controller) {
        WirelessPowerProfile maximum = controller == null ? WirelessPowerProfile.DISABLED : controller.profile;
        if ((!manualVoltage && !manualAmperage) || !maximum.isEnabled()) return maximum;
        return new WirelessPowerProfile(
            manualVoltage ? Math.min(voltageLimit, maximum.voltage) : maximum.voltage,
            manualAmperage ? Math.min(amperageLimit, maximum.amperage) : maximum.amperage);
    }

    @Override
    public long maxEUInput() {
        return profile().voltage;
    }

    @Override
    public long maxAmperesIn() {
        return profile().amperage;
    }

    @Override
    public long maxWorkingAmperesIn() {
        return maxAmperesIn();
    }

    @Override
    public long maxEUStore() {
        WirelessPowerProfile output = profile();
        return capacity(output.isEnabled() ? output : cachedProfile);
    }

    @Override
    public long getMinimumStoredEU() {
        return 0;
    }

    @Override
    public long getInputTier() {
        return GTUtility.getTier(maxEUInput());
    }

    @Override
    public byte getTierForStructure() {
        return (byte) getInputTier();
    }

    @Override
    public ConnectionType getConnectionType() {
        return ConnectionType.WIRELESS;
    }

    @Override
    public boolean isEnetInput() {
        return false;
    }

    @Override
    public boolean willExplodeInRain() {
        return false;
    }

    @Override
    public long getEUVar() {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null || base.isClientSide()) return 0;
        Controller center = controller();
        long remaining = availableThisTick(base, profile(center));
        long wireless = wirelessAvailable(center, remaining);
        return wireless + Math.min(remaining - wireless, usableBuffer(center));
    }

    @Override
    public void setEUVar(long newValue) {
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (base == null || base.isClientSide()) return;
        Controller center = controller();
        long remaining = availableThisTick(base, profile(center));
        long wireless = wirelessAvailable(center, remaining);
        long buffered = Math.min(remaining - wireless, usableBuffer(center));
        long cost = wireless + buffered - Math.max(0, newValue);
        if (cost <= 0) return;
        long fromWireless = Math.min(cost, wireless);
        if (fromWireless > 0 && !WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, -fromWireless)) return;
        long fromBuffer = cost - fromWireless;
        if (fromBuffer > 0) {
            buffer -= fromBuffer;
            markDirty();
        }
        spent += cost;
    }

    @Override
    public void onPostTick(IGregTechTileEntity base, long tick) {
        super.onPostTick(base, tick);
        if (base.isServerSide()) {
            updateBuffer(tick);
            refreshProfile();
        }
    }

    private long availableThisTick(IGregTechTileEntity base, WirelessPowerProfile power) {
        long tick = base.getWorld()
            .getTotalWorldTime();
        if (budgetTick != tick) {
            budgetTick = tick;
            spent = 0;
        }
        return Math.max(0, power.maxEuPerTick() - spent);
    }

    private static long wirelessAvailable(Controller center, long maximum) {
        if (maximum <= 0 || center == null || !center.profile.isEnabled()) return 0;
        return WirelessNetworkManager.getUserEU(center.owner)
            .min(BigInteger.valueOf(maximum))
            .longValue();
    }

    private long usableBuffer(Controller center) {
        return center == null || center.owner.equals(bufferOwner) ? buffer : 0;
    }

    private void updateBuffer(long tick) {
        Controller center = controller();
        if (center == null) return;
        boolean changed = false;
        if (bufferOwner != null && !center.owner.equals(bufferOwner)) {
            if (buffer > 0 && !WirelessNetworkManager.addEUToGlobalEnergyMap(bufferOwner, buffer)) return;
            buffer = 0;
            cachedProfile = WirelessPowerProfile.DISABLED;
            bufferOwner = null;
            changed = true;
        }
        if (center.profile.isEnabled()) {
            WirelessPowerProfile live = effectiveProfile(center);
            long capacity = capacity(live);
            if (buffer > capacity) {
                long excess = buffer - capacity;
                if (!WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, excess)) return;
                buffer = capacity;
                changed = true;
            }
            if (!center.owner.equals(bufferOwner) || live.voltage != cachedProfile.voltage
                || live.amperage != cachedProfile.amperage) {
                cachedProfile = live;
                bufferOwner = center.owner;
                changed = true;
            }
            if ((changed || tick % 20 == 0) && buffer < capacity) {
                long charge = wirelessAvailable(center, capacity - buffer);
                if (charge > 0 && WirelessNetworkManager.addEUToGlobalEnergyMap(center.owner, -charge)) {
                    buffer += charge;
                    changed = true;
                }
            }
        }
        if (changed) markDirty();
    }

    private static long capacity(WirelessPowerProfile power) {
        if (!power.isEnabled()) return 0;
        long ticksPerAmp = power.amperage > 1 ? 4000L : 8000L;
        if (power.voltage > MAX_BUFFER / ticksPerAmp) return MAX_BUFFER;
        long unit = power.voltage * ticksPerAmp;
        return power.amperage > MAX_BUFFER / unit ? MAX_BUFFER : power.amperage * unit;
    }

    private void refreshProfile() {
        WirelessPowerProfile profile = profile();
        if (profile.voltage == lastProfile.voltage && profile.amperage == lastProfile.amperage) return;
        lastProfile = profile;
        IGregTechTileEntity base = getBaseMetaTileEntity();
        if (GTNHAdjust.debug) {
            GTNHAdjust.LOG.info(
                "Joint Energy Hatch at {}, {}, {} updated to {} EU/packet at {} A (controller {})",
                base.getXCoord(),
                base.getYCoord(),
                base.getZCoord(),
                profile.voltage,
                profile.amperage,
                controllerId);
        }
        notifyWatchers();
        base.issueBlockUpdate();
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        if (controllerId != null) tag.setString("WirelessController", controllerId.toString());
        saveLimits(tag);
        saveBuffer(tag);
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        controllerId = JointWirelessWorldData.readUuid(tag, "WirelessController");
        loadLimits(tag);
        loadBuffer(tag);
    }

    private void saveLimits(NBTTagCompound tag) {
        if (!manualVoltage && !manualAmperage) {
            tag.removeTag("JointPower");
            return;
        }
        NBTTagCompound limits = new NBTTagCompound();
        limits.setBoolean("ManualVoltage", manualVoltage);
        limits.setBoolean("ManualAmperage", manualAmperage);
        limits.setLong("Voltage", voltageLimit);
        limits.setLong("Amperage", amperageLimit);
        tag.setTag("JointPower", limits);
    }

    private void loadLimits(NBTTagCompound tag) {
        NBTTagCompound limits = tag.getCompoundTag("JointPower");
        manualVoltage = limits.getBoolean("ManualVoltage");
        manualAmperage = limits.getBoolean("ManualAmperage");
        voltageLimit = manualVoltage ? Math.max(1, limits.getLong("Voltage")) : Long.MAX_VALUE;
        amperageLimit = manualAmperage ? Math.max(1, limits.getLong("Amperage")) : Long.MAX_VALUE;
    }

    private void saveBuffer(NBTTagCompound tag) {
        if (bufferOwner == null) {
            tag.removeTag("JointBuffer");
            return;
        }
        NBTTagCompound stored = new NBTTagCompound();
        stored.setString("Owner", bufferOwner.toString());
        stored.setLong("Voltage", cachedProfile.voltage);
        stored.setLong("Amperage", cachedProfile.amperage);
        stored.setLong("Energy", buffer);
        tag.setTag("JointBuffer", stored);
    }

    private void loadBuffer(NBTTagCompound tag) {
        NBTTagCompound stored = tag.getCompoundTag("JointBuffer");
        bufferOwner = JointWirelessWorldData.readUuid(stored, "Owner");
        cachedProfile = bufferOwner == null ? WirelessPowerProfile.DISABLED
            : new WirelessPowerProfile(stored.getLong("Voltage"), stored.getLong("Amperage"));
        buffer = Math.max(0, Math.min(stored.getLong("Energy"), capacity(cachedProfile)));
        budgetTick = Long.MIN_VALUE;
        spent = 0;
    }

    @Override
    public void setItemNBT(NBTTagCompound tag) {
        super.setItemNBT(tag);
        // Binding belongs to the placed hatch, not to its item drop.
        tag.removeTag("WirelessController");
    }

    @Override
    public String[] getDescription() {
        return new String[] { StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.hatch.bind"),
            StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.hatch.power"),
            StatCollector.translateToLocal("tooltip.gtnhadjust.jointwireless.hatch.update") };
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal("gt.blockmachines.hatch.jointenergy.name");
    }

    @Override
    public ITexture[] getTexturesActive(ITexture baseTexture) {
        return new ITexture[] { baseTexture, FRONT };
    }

    @Override
    public ITexture[] getTexturesInactive(ITexture baseTexture) {
        return getTexturesActive(baseTexture);
    }

    private String statusText() {
        JointWirelessWorldData.Controller controller = controller();
        if (controller == null) return StatCollector.translateToLocal("gtnhadjust.jointwireless.disconnected");
        WirelessPowerProfile power = profile(controller);
        return StatCollector.translateToLocal(
            power.isEnabled() ? "gtnhadjust.jointwireless.online" : "gtnhadjust.jointwireless.paused") + "\n"
            + StatCollector.translateToLocalFormatted("gtnhadjust.jointwireless.voltage", power.voltage)
            + "\n"
            + StatCollector.translateToLocalFormatted("gtnhadjust.jointwireless.amperage", power.amperage)
            + "\n"
            + StatCollector.translateToLocalFormatted(
                "gtnhadjust.jointwireless.location",
                GTUtility.getDimensionName(controller.dimension),
                controller.x,
                controller.y,
                controller.z);
    }

    @Override
    public boolean isGivingInformation() {
        return true;
    }

    @Override
    public String[] getInfoData() {
        String[] lines = statusText().split("\n");
        long capacity = capacity(cachedProfile);
        if (capacity <= 0) return lines;
        Controller center = controller();
        boolean backup = usableBuffer(center) > 0 && !effectiveProfile(center).isEnabled();
        String[] withBuffer = Arrays.copyOf(lines, lines.length + 1);
        withBuffer[lines.length] = StatCollector.translateToLocalFormatted(
            backup ? "gtnhadjust.jointwireless.buffer.backup" : "gtnhadjust.jointwireless.buffer.stored",
            buffer,
            capacity);
        return withBuffer;
    }

    @Override
    public void getWailaNBTData(EntityPlayerMP player, TileEntity tile, NBTTagCompound tag, World world, int x, int y,
        int z) {
        super.getWailaNBTData(player, tile, tag, world, x, y, z);
        JointWirelessWorldData.Controller controller = controller();
        WirelessPowerProfile power = profile(controller);
        NBTTagCompound info = new NBTTagCompound();
        info.setLong("Voltage", power.voltage);
        info.setLong("Amperage", power.amperage);
        info.setBoolean("Bound", controller != null);
        if (controller != null) {
            info.setInteger("Dimension", controller.dimension);
            info.setInteger("X", controller.x);
            info.setInteger("Y", controller.y);
            info.setInteger("Z", controller.z);
        }
        tag.setTag(WAILA_TAG, info);
    }

    @Override
    public void getWailaBody(ItemStack itemStack, List<String> currenttip, IWailaDataAccessor accessor,
        IWailaConfigHandler config) {
        super.getWailaBody(itemStack, currenttip, accessor, config);
        NBTTagCompound tag = accessor.getNBTData();
        if (!tag.hasKey(WAILA_TAG, 10)) return;
        NBTTagCompound info = tag.getCompoundTag(WAILA_TAG);
        currenttip.add(info.getLong("Voltage") + "EU / " + info.getLong("Amperage") + "A");
        currenttip
            .add(
                info.getBoolean("Bound")
                    ? StatCollector.translateToLocalFormatted(
                        "gtnhadjust.jointwireless.location",
                        GTUtility.getDimensionName(info.getInteger("Dimension")),
                        info.getInteger("X"),
                        info.getInteger("Y"),
                        info.getInteger("Z"))
                    : StatCollector.translateToLocal("gtnhadjust.jointwireless.disconnected"));
    }

    @Override
    public boolean onRightclick(IGregTechTileEntity base, EntityPlayer player) {
        if (base.isServerSide() && base.isUseableByPlayer(player)) openGui(player);
        return true;
    }

    @Override
    protected boolean forceUseMui2() {
        return true;
    }

    @Override
    public ModularPanel buildUI(PosGuiData data, PanelSyncManager syncManager, UISettings uiSettings) {
        BooleanSyncValue syncVoltage = new BooleanSyncValue(
            () -> !manualVoltage,
            value -> setAutomatic(data, value, true)).allowC2S();
        BooleanSyncValue syncAmperage = new BooleanSyncValue(
            () -> !manualAmperage,
            value -> setAutomatic(data, value, false)).allowC2S();
        BooleanSyncValue online = new BooleanSyncValue(() -> {
            Controller center = controller();
            return center != null && center.profile.isEnabled();
        });
        syncManager.syncValue("online", online);
        StringSyncValue voltage = new StringSyncValue(
            () -> Long.toString(profile().voltage),
            value -> setLimit(data, value, true)).allowC2S();
        StringSyncValue amperage = new StringSyncValue(
            () -> Long.toString(profile().amperage),
            value -> setLimit(data, value, false)).allowC2S();

        return ModularPanel.defaultPanel("gtnhadjust:joint_energy", 254, 106)
            .child(
                IKey.lang("gt.blockmachines.hatch.jointenergy.name")
                    .asWidget()
                    .pos(8, 7))
            .child(
                new ToggleButton().value(syncVoltage)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                    .pos(8, 22)
                    .size(14, 14))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.sync_voltage")
                    .asWidget()
                    .pos(27, 24))
            .child(
                new ToggleButton().value(syncAmperage)
                    .overlay(true, GTGuiTextures.OVERLAY_BUTTON_CHECKMARK)
                    .pos(8, 41)
                    .size(14, 14))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.sync_amperage")
                    .asWidget()
                    .pos(27, 43))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.voltage")
                    .asWidget()
                    .pos(8, 64))
            .child(
                IKey.lang("gtnhadjust.jointwireless.linked.amperage")
                    .asWidget()
                    .pos(8, 84))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(voltage)
                    .pos(106, 61)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()))
            .child(
                new TextFieldWidget().setMaxLength(24)
                    .value(amperage)
                    .pos(106, 81)
                    .size(92, 15)
                    .setEnabledIf(widget -> !syncAmperage.getBoolValue() && online.getBoolValue()))
            .child(
                IKey.dynamic(voltage::getValue)
                    .asWidget()
                    .pos(108, 64)
                    .setEnabledIf(widget -> syncVoltage.getBoolValue() || !online.getBoolValue()))
            .child(
                IKey.dynamic(amperage::getValue)
                    .asWidget()
                    .pos(108, 84)
                    .setEnabledIf(widget -> syncAmperage.getBoolValue() || !online.getBoolValue()))
            .child(
                voltageButton(data, false, 202)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()))
            .child(
                voltageButton(data, true, 225)
                    .setEnabledIf(widget -> !syncVoltage.getBoolValue() && online.getBoolValue()));
    }

    private ButtonWidget<?> voltageButton(PosGuiData data, boolean increase, int x) {
        return new ButtonWidget<>().overlay(IKey.str(increase ? "×4" : "÷4"))
            .pos(x, 61)
            .size(21, 15)
            .syncHandler(new InteractionSyncHandler().setOnMousePressed(click -> {
                if (!canEdit(data) || !manualVoltage) return;
                Controller center = controller();
                if (center == null || !center.profile.isEnabled()) return;
                long maximum = center.profile.voltage;
                long current = Math.min(voltageLimit, maximum);
                long next = increase ? (current > maximum / 4 ? maximum : current * 4) : Math.max(1, current / 4);
                storeLimit(next, true);
            }));
    }

    private boolean canEdit(PosGuiData data) {
        return !data.isClient() && getBaseMetaTileEntity().isUseableByPlayer(data.getPlayer());
    }

    private void setAutomatic(PosGuiData data, boolean automatic, boolean voltage) {
        if (!canEdit(data) || automatic != (voltage ? manualVoltage : manualAmperage)) return;
        WirelessPowerProfile current = profile();
        if (voltage) {
            manualVoltage = !automatic;
            voltageLimit = current.isEnabled() ? current.voltage : Long.MAX_VALUE;
        } else {
            manualAmperage = !automatic;
            amperageLimit = current.isEnabled() ? current.amperage : Long.MAX_VALUE;
        }
        markDirty();
        refreshProfile();
    }

    private void setLimit(PosGuiData data, String text, boolean voltage) {
        if (!canEdit(data) || !(voltage ? manualVoltage : manualAmperage)) return;
        Controller center = controller();
        if (center == null || !center.profile.isEnabled()) return;
        long maximum = voltage ? center.profile.voltage : center.profile.amperage;
        long limit = parseLimit(text.trim(), voltage, maximum);
        if (limit > 0) storeLimit(limit, voltage);
    }

    private void storeLimit(long limit, boolean voltage) {
        if (voltage) voltageLimit = limit;
        else amperageLimit = limit;
        markDirty();
        refreshProfile();
    }

    private static long parseLimit(String text, boolean voltage, long maximum) {
        if (voltage) {
            for (int tier = 0; tier < GTValues.VN.length && tier < GTValues.V.length; tier++) {
                if (GTValues.VN[tier].equalsIgnoreCase(text)) return Math.min(maximum, GTValues.V[tier]);
            }
        }
        if (!text.matches("[0-9]{1,24}")) return 0;
        try {
            return Math.min(maximum, Long.parseLong(text));
        } catch (NumberFormatException e) {
            return maximum;
        }
    }
}
