package com.gtnhadjust.machine.jointwireless;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;

import com.gtnhadjust.machine.jointwireless.client.JsonBlockRenderer;
import com.gtnhadjust.machine.jointwireless.client.JsonItemRenderer;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.enums.GTValues;
import gregtech.api.enums.ItemList;
import gregtech.api.recipe.RecipeMaps;
import gregtech.api.util.GTModHandler;

public final class JointWirelessGrid {

    private static final String MOD_ID = "gtnhadjust";
    private static final int HATCH_ID = 31010;
    static int renderId;
    private static JointWirelessControlCenterBlock center;
    private static JointWirelessConfigurator configurator;
    private static ItemStack hatch;

    private JointWirelessGrid() {}

    public static void register() {
        center = new JointWirelessControlCenterBlock();
        configurator = new JointWirelessConfigurator();
        GameRegistry.registerBlock(center, "jointWirelessControlCenter");
        GameRegistry.registerTileEntity(JointWirelessControlCenterTile.class, "gtnhadjust.jointWirelessControlCenter");
        GameRegistry.registerItem(configurator, "jointWirelessConfigurator");
        hatch = new JointEnergyHatch(HATCH_ID, "hatch.jointenergy", "Joint Energy Hatch").getStackForm(1);
        WirelessCardDisplay.register();
        MinecraftForge.EVENT_BUS.register(new JointHatchPlacement());
        if (FMLCommonHandler.instance()
            .getSide()
            .isClient()) registerRenderers();
    }

    @SideOnly(Side.CLIENT)
    private static void registerRenderers() {
        String centerModel = "block/wirelessControlCenter";
        JsonBlockRenderer renderer = new JsonBlockRenderer(MOD_ID, centerModel, true);
        renderId = renderer.getRenderId();
        RenderingRegistry.registerBlockHandler(renderId, renderer);
        MinecraftForgeClient.registerItemRenderer(
            Item.getItemFromBlock(center),
            new JsonItemRenderer(MOD_ID, centerModel, 1.0f, 0.0f, true));
        MinecraftForgeClient.registerItemRenderer(
            configurator,
            new JsonItemRenderer(MOD_ID, "item/wirelessConfigurationCard", 1.0f, 0.0f, true));
    }

    public static void registerRecipes() {
        GTValues.RA.stdBuilder()
            .itemInputs(ItemList.Hull_LV.get(1), ItemList.Emitter_LV.get(1))
            .itemOutputs(new ItemStack(center))
            .eut(32)
            .duration(100)
            .addTo(RecipeMaps.assemblerRecipes);
        GTValues.RA.stdBuilder()
            .itemInputs(ItemList.Hull_LV.get(1), ItemList.Sensor_LV.get(1))
            .itemOutputs(hatch.copy())
            .eut(32)
            .duration(100)
            .addTo(RecipeMaps.assemblerRecipes);
        GTModHandler.addShapelessCraftingRecipe(
            new ItemStack(configurator),
            new Object[] { new ItemStack(Items.stick), ItemList.Emitter_LV.get(1), ItemList.Sensor_LV.get(1) });
    }
}
