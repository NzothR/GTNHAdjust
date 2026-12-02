package com.gtnhadjust.mixins.gtnr;

import net.minecraft.nbt.NBTTagCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.gtnhadjust.compat.JointFactoryPlacer;
import com.xyp.gtneverreset.common.machine.multiMachineBase.CrossRecipeMultiblockBase;
import com.xyp.gtneverreset.common.machine.multiblock.UniversalJointFactory;

@Mixin(value = UniversalJointFactory.class, remap = false)
public abstract class JointFactoryPlacerDataMixin extends CrossRecipeMultiblockBase<UniversalJointFactory>
    implements JointFactoryPlacer {

    @Unique
    private static final String GTNHADJUST_PLACER_TAG = "gtnhadjust.factoryPlacer";

    @Unique
    private String gtnhadjust$placer = "";

    protected JointFactoryPlacerDataMixin(String name) {
        super(name);
    }

    /** Persists the placer with the controller in world saves. */
    @Override
    public void saveNBTData(NBTTagCompound tag) {
        super.saveNBTData(tag);
        if (!gtnhadjust$placer.isEmpty()) tag.setString(GTNHADJUST_PLACER_TAG, gtnhadjust$placer);
    }

    /** Reads the persisted placer. Older controllers use their GregTech owner. */
    @Override
    public void loadNBTData(NBTTagCompound tag) {
        super.loadNBTData(tag);
        gtnhadjust$placer = tag.getString(GTNHADJUST_PLACER_TAG);
    }

    @Override
    public String gtnhadjust$getPlacer() {
        return gtnhadjust$placer;
    }

    @Override
    public void gtnhadjust$setPlacer(String placer) {
        gtnhadjust$placer = placer;
    }
}
