package com.gtnhadjust.cover;

import java.util.List;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;

import com.gtnhadjust.cover.MachineUpgradeCover.Upgrade;
import com.xyp.gtneverreset.common.machine.hatch.ParameterModuleHatch;
import com.xyp.gtneverreset.utils.enums.GTNRItemList;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import gregtech.api.GregTechAPI;
import gregtech.api.covers.CoverPlacer;
import gregtech.api.covers.CoverRegistry;
import gregtech.api.enums.Textures;
import gregtech.api.interfaces.ITexture;
import gregtech.api.render.TextureFactory;

public final class MachineUpgradeCovers {

    private static final int POWER_FIRST = 3;
    private static final int SPEED_FIRST = 11;
    private static final int COMBINED_FIRST = 19;
    private static final int VARIANTS = 27;
    private static final Upgrade[] UPGRADES = new Upgrade[VARIANTS];
    private static final Item ITEM = new UpgradeItem();
    private static boolean enabled;

    private MachineUpgradeCovers() {}

    public static void registerItem() {
        GameRegistry.registerItem(ITEM, "machine_upgrade_cover");
    }

    public static void registerCoversAndRecipes(boolean featureEnabled) {
        enabled = featureEnabled;
        ITexture overclockTexture = TextureFactory.of(Textures.BlockIcons.OVERLAY_CONTROLLER);
        ITexture energyTexture = TextureFactory.of(Textures.BlockIcons.OVERLAY_WIRELESS_CONTROLLER);
        ITexture speedTexture = TextureFactory.of(Textures.BlockIcons.OVERLAY_CONVEYOR);
        ITexture combinedTexture = TextureFactory.of(Textures.BlockIcons.OVERLAY_ADVANCED_WIRELESS_CONTROLLER);

        for (int index = 0; index < POWER_FIRST; index++) {
            ItemStack ingredient = GTNRItemList.OVERCLOCK[index].get(1);
            ParameterModuleHatch module = moduleFor(ingredient);
            register(
                index,
                new Upgrade(module.getTimeReduction(), module.getPowerIncrease(), 1, 1),
                overclockTexture,
                ingredient);
        }

        Upgrade singularity = UPGRADES[POWER_FIRST - 1];
        for (int index = 0; index < SPEED_FIRST - POWER_FIRST; index++) {
            ItemStack powerModule = GTNRItemList.POWER[index].get(1);
            ItemStack speedModule = GTNRItemList.STATIC_SPEED[index].get(1);
            double energyMultiplier = moduleFor(powerModule).getPowerMultiplier();
            int speedMultiplier = moduleFor(speedModule).getParameter();
            register(POWER_FIRST + index, new Upgrade(0, 0, energyMultiplier, 1), energyTexture, powerModule);
            register(SPEED_FIRST + index, new Upgrade(0, 0, 1, speedMultiplier), speedTexture, speedModule);
            register(
                COMBINED_FIRST + index,
                new Upgrade(
                    singularity.timeReduction(),
                    singularity.powerIncrease(),
                    energyMultiplier,
                    speedMultiplier),
                combinedTexture,
                stack(POWER_FIRST - 1),
                stack(POWER_FIRST + index),
                stack(SPEED_FIRST + index));
        }
    }

    private static ParameterModuleHatch moduleFor(ItemStack stack) {
        return (ParameterModuleHatch) GregTechAPI.METATILEENTITIES[stack.getItemDamage()];
    }

    private static ItemStack stack(int variant) {
        return new ItemStack(ITEM, 1, variant);
    }

    private static void register(int variant, Upgrade upgrade, ITexture texture, Object... ingredients) {
        UPGRADES[variant] = upgrade;
        CoverRegistry.registerCover(
            stack(variant),
            texture,
            context -> new MachineUpgradeCover(context, upgrade),
            CoverPlacer.builder()
                .onlyPlaceIf((side, item, tile) -> enabled && MachineUpgradeCover.canPlace(tile, upgrade))
                .build());
        if (enabled) GameRegistry.addShapelessRecipe(stack(variant), ingredients);
    }

    private static final class UpgradeItem extends Item {

        @SideOnly(Side.CLIENT)
        private IIcon[] icons;

        private UpgradeItem() {
            setUnlocalizedName("gtnhadjust.machine_upgrade_cover");
            setHasSubtypes(true);
            setCreativeTab(CreativeTabs.tabRedstone);
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return getUnlocalizedName() + "." + stack.getItemDamage();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void registerIcons(IIconRegister register) {
            icons = new IIcon[4];
            icons[0] = register.registerIcon("gtnhadjust:machine_upgrade_overclock");
            icons[1] = register.registerIcon("gtnhadjust:machine_upgrade_energy");
            icons[2] = register.registerIcon("gtnhadjust:machine_upgrade_speed");
            icons[3] = register.registerIcon("gtnhadjust:machine_upgrade_combined");
        }

        @Override
        @SideOnly(Side.CLIENT)
        public IIcon getIconFromDamage(int variant) {
            if (variant < POWER_FIRST) return icons[0];
            if (variant < SPEED_FIRST) return icons[1];
            if (variant < COMBINED_FIRST) return icons[2];
            return icons[3];
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public void getSubItems(Item item, CreativeTabs tab, List items) {
            if (!enabled) return;
            for (int variant = 0; variant < VARIANTS; variant++) items.add(stack(variant));
        }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings({ "rawtypes", "unchecked" })
        public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
            int variant = stack.getItemDamage();
            if (variant < 0 || variant >= VARIANTS) return;
            Upgrade upgrade = UPGRADES[variant];
            if (upgrade == null) return;
            String key = "item.gtnhadjust.machine_upgrade_cover.";
            if (upgrade.hasOverclock()) {
                lines.add(
                    StatCollector.translateToLocalFormatted(
                        key + "overclock",
                        upgrade.timeReduction(),
                        upgrade.powerIncrease()));
            }
            if (upgrade.energyMultiplier() < 1) {
                lines.add(
                    StatCollector
                        .translateToLocalFormatted(key + "energy", Math.round(upgrade.energyMultiplier() * 100)));
            }
            if (upgrade.speedMultiplier() > 1) {
                lines.add(StatCollector.translateToLocalFormatted(key + "speed", upgrade.speedMultiplier()));
            }
            if (upgrade.hasOverclock() || upgrade.speedMultiplier() > 1) {
                lines.add(StatCollector.translateToLocal(key + "batch"));
            }
        }
    }
}
