// SPDX-License-Identifier: GPL-3.0-only
package com.gtnhadjust.machine.windturbine;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static gregtech.api.enums.Textures.BlockIcons.BLOCK_PLASCRETE;
import static gregtech.api.enums.Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT;
import static gregtech.api.enums.Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE;
import static gregtech.api.enums.Textures.BlockIcons.NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE_GLOW;
import static gregtech.api.interfaces.tileentity.IGregTechDeviceInformation.encode;
import static gregtech.api.util.GTStructureUtility.ofFrame;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.alignment.IAlignmentLimits;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.StructureDefinition;
import com.gtnhadjust.machine.RenewableGenerator;

import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.GregTechAPI;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.Mods;
import gregtech.api.enums.TierEU;
import gregtech.api.interfaces.ITexture;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.render.TextureFactory;
import gregtech.api.util.MultiblockTooltipBuilder;
import gregtech.common.render.IMTERenderer;
import gtPlusPlus.xmod.gregtech.api.enums.GregtechItemList;
import tectech.thing.casing.TTCasingsContainer;

public final class WindTurbine extends RenewableGenerator implements IMTERenderer {

    private static final String NAME = LANG + "wind";
    private static final long BASE_POWER = 2_097_152L;
    private static final int HUB_HEIGHT = 56;
    private static final int HUB_DEPTH = 7;
    private static final Map<Item, Integer> ROTORS = new HashMap<>();
    private static IStructureDefinition<WindTurbine> structure;

    private boolean wireless;
    private double windFactor = 1;
    private long windRefreshTick = Long.MIN_VALUE;

    public WindTurbine() {
        super(31001, NAME, "Large Wind Turbine", 11, 59, 0);
    }

    private WindTurbine(String name) {
        super(name, 11, 59, 0);
    }

    /** Resolves the IC2 and GregTech kinetic rotors after both mods register their items. */
    public void registerRecipe() {
        ROTORS.put(GameRegistry.findItem(Mods.IndustrialCraft2.ID, "itemwoodrotor"), 1);
        ROTORS.put(GameRegistry.findItem(Mods.IndustrialCraft2.ID, "itemironrotor"), 4);
        ROTORS.put(GameRegistry.findItem(Mods.IndustrialCraft2.ID, "itemsteelrotor"), 8);
        ROTORS.put(GameRegistry.findItem(Mods.IndustrialCraft2.ID, "itemwcarbonrotor"), 16);
        ROTORS.put(
            GregtechItemList.EnergeticAlloyRotor.get(1)
                .getItem(),
            32);
        ROTORS.put(
            GregtechItemList.TungstenSteelRotor.get(1)
                .getItem(),
            64);
        ROTORS.put(
            GregtechItemList.VibrantAlloyRotor.get(1)
                .getItem(),
            128);
        ROTORS.put(
            GregtechItemList.IridiumRotor.get(1)
                .getItem(),
            256);

        GTValues.RA.stdBuilder()
            .itemInputs(
                ItemList.Block_Plascrete.get(64),
                ItemList.Electric_Motor_HV.get(64),
                GameRegistry.findItemStack("dreamcraft", "CircuitHV", 1))
            .itemOutputs(getStackForm(1))
            .eut(TierEU.RECIPE_HV)
            .duration(400)
            .addTo(RecipeMaps.assemblerRecipes);
    }

    @Override
    public IStructureDefinition<WindTurbine> getStructure_EM() {
        if (structure == null) {
            structure = StructureDefinition.<WindTurbine>builder()
                .addShape(MAIN, shape("windturbine", 23))
                .addElement('A', ofBlock(GregTechAPI.sBlockCasings3, 11))
                .addElement('B', ofBlock(TTCasingsContainer.sBlockCasingsBA0, 7))
                .addElement('C', ofFrame(Materials.Steel))
                .addElement('D', serviceCasing(WindTurbine.class, GregTechAPI.sBlockReinforced, 2, 210))
                .build();
        }
        return structure;
    }

    @Override
    public IMetaTileEntity newMetaEntity(IGregTechTileEntity tile) {
        return new WindTurbine(mName);
    }

    @Override
    public String getLocalName() {
        return StatCollector.translateToLocal(NAME);
    }

    @Override
    protected IAlignmentLimits getInitialAlignmentLimits() {
        return (direction, rotation, flip) -> direction.offsetY == 0 && rotation.isNotRotated() && flip.isNotFlipped();
    }

    private int rotorMultiplier() {
        ItemStack rotor = getControllerSlot();
        return rotor == null ? 0 : ROTORS.getOrDefault(rotor.getItem(), 0);
    }

    @Override
    public CheckRecipeResult checkProcessing_EM() {
        if (rotorMultiplier() == 0) return CheckRecipeResultRegistry.NO_RECIPE;
        mMaxProgresstime = 20;
        return RUNNING;
    }

    /** Refreshes the wind factor every 600 elapsed world ticks while generating. */
    @Override
    public boolean onRunningTick(ItemStack stack) {
        int multiplier = rotorMultiplier();
        if (multiplier > 0) {
            long tick = getBaseMetaTileEntity().getWorld()
                .getTotalWorldTime();
            if (tick >= windRefreshTick) {
                windFactor = 0.5 + getBaseMetaTileEntity().getWorld().rand.nextDouble();
                windRefreshTick = tick + 600;
            }
            generate((long) (BASE_POWER * multiplier * windFactor));
        }
        return true;
    }

    @Override
    protected boolean wireless() {
        return wireless;
    }

    @Override
    public boolean onWireCutterRightClick(ForgeDirection side, ForgeDirection wrenchingSide, EntityPlayer player,
        float x, float y, float z, ItemStack tool) {
        if (getBaseMetaTileEntity().isServerSide()) {
            wireless = !wireless;
            mUpdate = 1;
            player.addChatMessage(new ChatComponentTranslation(LANG + (wireless ? "wireless" : "wired")));
        }
        return true;
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        wireless = tag.getBoolean("wirelessOutput");
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        tag.setBoolean("wirelessOutput", wireless);
    }

    /** Adds the current wind coefficient to the scanner readout. */
    @Override
    public String[] getInfoData() {
        String[] info = super.getInfoData();
        String[] withWind = Arrays.copyOf(info, info.length + 1);
        withWind[info.length] = encode(NAME + ".factor", String.format(Locale.ROOT, "%.2f", windFactor));
        return withWind;
    }

    @Override
    protected MultiblockTooltipBuilder createTooltip() {
        return new MultiblockTooltipBuilder().addMachineType(getLocalName())
            .addInfo(StatCollector.translateToLocal(NAME + ".rotors"))
            .addInfo(StatCollector.translateToLocal(NAME + ".power"))
            .addInfo(StatCollector.translateToLocal(NAME + ".mode"))
            .beginStructureBlock(23, 60, 23, false)
            .addController(StatCollector.translateToLocal(LANG + "controller"))
            .addMaintenanceHatch(StatCollector.translateToLocal(LANG + "wind.casings"), 1)
            .addDynamoHatch(StatCollector.translateToLocal(LANG + "wind.casings"), 1)
            .toolTipFinisher("GTNH Adjust");
    }

    @Override
    public ITexture[] getTexture(IGregTechTileEntity tile, ForgeDirection side, ForgeDirection front, int color,
        boolean active, boolean redstone) {
        ITexture casing = TextureFactory.of(BLOCK_PLASCRETE);
        if (side != front) return new ITexture[] { casing };
        ITexture overlay = TextureFactory.builder()
            .addIcon(active ? NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE : NAQUADAH_REACTOR_SOLID_FRONT)
            .extFacing()
            .build();
        if (!active) return new ITexture[] { casing, overlay };
        return new ITexture[] { casing, overlay, TextureFactory.builder()
            .addIcon(NAQUADAH_REACTOR_SOLID_FRONT_ACTIVE_GLOW)
            .extFacing()
            .glow()
            .build() };
    }

    @Override
    public void renderTESR(double x, double y, double z, float partialTicks) {
        IGregTechTileEntity tile = getBaseMetaTileEntity();
        if (!tile.isActive()) return;
        ForgeDirection back = tile.getFrontFacing()
            .getOpposite();
        WindTurbineRenderer.render(
            tile,
            x + HUB_DEPTH * back.offsetX + 0.5,
            y + HUB_HEIGHT,
            z + HUB_DEPTH * back.offsetZ + 0.5,
            partialTicks);
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox(int x, int y, int z) {
        ForgeDirection back = getBaseMetaTileEntity().getFrontFacing()
            .getOpposite();
        int hubX = x + HUB_DEPTH * back.offsetX;
        int hubZ = z + HUB_DEPTH * back.offsetZ;
        return AxisAlignedBB
            .getBoundingBox(hubX - 25, y + HUB_HEIGHT - 25, hubZ - 25, hubX + 26, y + HUB_HEIGHT + 26, hubZ + 26);
    }

    @Override
    public double getMaxRenderDistanceSquared() {
        return 40_000;
    }
}
