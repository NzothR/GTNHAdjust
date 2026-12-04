// SPDX-License-Identifier: GPL-3.0-only
package com.gtnhadjust.machine;

import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofBlock;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.ofChain;
import static com.gtnewhorizon.structurelib.structure.StructureUtility.transpose;
import static gregtech.api.enums.HatchElement.Maintenance;
import static gregtech.api.interfaces.tileentity.IGregTechDeviceInformation.encode;
import static gregtech.api.util.GTStructureUtility.buildHatchAdder;
import static gregtech.api.util.GTUtility.validMTEList;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import org.apache.commons.lang3.StringUtils;

import com.gtnewhorizon.structurelib.alignment.constructable.ISurvivalConstructable;
import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.ISurvivalBuildEnvironment;
import com.gtnhadjust.GTNHAdjust;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEHatchDynamo;
import gregtech.api.recipe.check.CheckRecipeResult;
import gregtech.api.recipe.check.CheckRecipeResultRegistry;
import gregtech.api.structure.error.StructureError;
import gregtech.api.structure.error.StructureErrors;
import gregtech.api.util.GTUtility;
import gregtech.common.misc.WirelessNetworkManager;
import tectech.thing.metaTileEntity.multi.base.TTMultiblockBase;

/** Shared structure and energy output for the two EyeOfHarmonyBuffer generators. */
public abstract class RenewableGenerator extends TTMultiblockBase implements ISurvivalConstructable {

    protected static final String MAIN = "main";
    protected static final String LANG = "gtnhadjust.generator.";
    protected static final CheckRecipeResult RUNNING = CheckRecipeResultRegistry.GENERATING;

    private final int horizontalOffset;
    private final int verticalOffset;
    private final int depthOffset;
    private long generatedEUt;

    protected RenewableGenerator(int id, String name, String fallbackName, int x, int y, int z) {
        super(id, name, fallbackName);
        horizontalOffset = x;
        verticalOffset = y;
        depthOffset = z;
    }

    protected RenewableGenerator(String name, int x, int y, int z) {
        super(name);
        horizontalOffset = x;
        verticalOffset = y;
        depthOffset = z;
    }

    /** Reads the upstream layers, restoring trailing spaces removed from the resource. */
    protected static String[][] shape(String name, int width) {
        String path = "/assets/gtnhadjust/structures/" + name + ".txt";
        List<String[]> layers = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        try (var reader = new BufferedReader(
            new InputStreamReader(RenewableGenerator.class.getResourceAsStream(path), StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.equals("---")) {
                    layers.add(rows.toArray(new String[0]));
                    rows.clear();
                } else {
                    rows.add(StringUtils.rightPad(line, width));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(path, e);
        }
        layers.add(rows.toArray(new String[0]));
        return transpose(layers.toArray(new String[0][]));
    }

    /** Accepts maintenance and normal, multi-amp, laser and wireless dynamos in the casing positions. */
    protected static <T extends RenewableGenerator> IStructureElement<T> serviceCasing(Class<T> type, Block casing,
        int meta, int texture) {
        return ofChain(
            buildHatchAdder(type)
                .atLeast(Maintenance, HatchElement.DynamoMulti.or(gregtech.api.enums.HatchElement.Dynamo))
                .casingIndex(texture)
                .hint(1)
                .build(),
            ofBlock(casing, meta));
    }

    @Override
    public final void construct(ItemStack stack, boolean hintsOnly) {
        buildPiece(MAIN, stack, hintsOnly, horizontalOffset, verticalOffset, depthOffset);
    }

    @Override
    public final int survivalConstruct(ItemStack stack, int budget, ISurvivalBuildEnvironment env) {
        if (mMachine) return -1;
        return survivalBuildPiece(MAIN, stack, horizontalOffset, verticalOffset, depthOffset, budget, env, false, true);
    }

    /** Re-evaluates the mode before applying the dynamo requirement. */
    @Override
    public final void checkMachine(IGregTechTileEntity tile, ItemStack stack, List<StructureError> errors) {
        updateOutputMode();
        if (!checkPiece(MAIN, horizontalOffset, verticalOffset, depthOffset, errors)) return;
        if (mMaintenanceHatches.size() != 1) errors.add(StructureErrors.of(LANG + "maintenance"));
        if (!wireless() && mDynamoHatches.size() + eDynamoMulti.size() != 1) {
            errors.add(StructureErrors.of(LANG + "dynamo"));
        }
    }

    protected void updateOutputMode() {}

    protected abstract boolean wireless();

    /** Delivers this tick's EU to the owner network or the single dynamo's available storage. */
    protected final void generate(long output) {
        IGregTechTileEntity tile = getBaseMetaTileEntity();
        generatedEUt = 0;
        if (wireless()) {
            if (WirelessNetworkManager.addEUToGlobalEnergyMap(tile.getOwnerUuid(), output)) {
                generatedEUt = output;
            } else if (GTNHAdjust.debug && mProgresstime == 0) {
                GTNHAdjust.LOG.debug("{} could not credit wireless EU to {}", mName, tile.getOwnerUuid());
            }
            return;
        }

        for (MTEHatchDynamo hatch : validMTEList(mDynamoHatches)) {
            generatedEUt = fillDynamo(hatch, output);
        }
        for (MTEHatchDynamo hatch : validMTEList(eDynamoMulti)) {
            generatedEUt = fillDynamo(hatch, output);
        }
    }

    /** Respects the dynamo's per-tick rating so large wireless buffers fill at a steady rate. */
    private static long fillDynamo(MTEHatchDynamo hatch, long output) {
        long stored = hatch.getEUVar();
        long throughput = hatch.maxEUOutput() * hatch.maxAmperesOut();
        long accepted = Math.min(Math.min(output, throughput), Math.max(0, hatch.maxEUStore() - stored));
        if (accepted > 0) hatch.setEUVar(stored + accepted);
        return accepted;
    }

    @Override
    public String[] getInfoData() {
        boolean active = getBaseMetaTileEntity().isActive();
        return new String[] { mName, encode(LANG + "output", GTUtility.formatShortenedLong(active ? generatedEUt : 0)),
            LANG + (wireless() ? "wireless" : "wired"),
            encode(LANG + "problems", getIdealStatus() - getRepairStatus()) };
    }

    @Override
    public final int getMaxEfficiency(ItemStack stack) {
        return 10000;
    }

    @Override
    public final int getPollutionPerTick(ItemStack stack) {
        return 0;
    }

    @Override
    public final int getDamageToComponent(ItemStack stack) {
        return 0;
    }

    @Override
    public final boolean isCorrectMachinePart(ItemStack stack) {
        return true;
    }

    @Override
    public final boolean isPowerPassButtonEnabled() {
        return false;
    }
}
