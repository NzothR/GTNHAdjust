package com.gtnhadjust.bracelet;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;

import com.github.bsideup.jabel.Desugar;

final class Bracelet extends Item {

    Bracelet() {
        setUnlocalizedName("gtnhadjust.rift_bracelet");
        setTextureName("gtnhadjust:rift_bracelet");
        setCreativeTab(CreativeTabs.tabTools);
        setMaxStackSize(1);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote) BraceletClient.open(player.isSneaking());
        return stack;
    }

    static NBTTagCompound data(ItemStack stack) {
        return stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
    }

    static List<Waypoint> points(ItemStack stack) {
        NBTTagList tags = data(stack).getTagList("Waypoints", 10);
        List<Waypoint> points = new ArrayList<>(tags.tagCount());
        for (int i = 0; i < tags.tagCount(); i++) {
            NBTTagCompound tag = tags.getCompoundTagAt(i);
            points.add(
                new Waypoint(
                    tag.getString("Id"),
                    tag.getString("Name"),
                    tag.getInteger("Dimension"),
                    tag.getDouble("X"),
                    tag.getDouble("Y"),
                    tag.getDouble("Z"),
                    tag.getFloat("Yaw")));
        }
        return points;
    }

    static void store(ItemStack stack, List<Waypoint> points, String favorite) {
        NBTTagList tags = new NBTTagList();
        for (Waypoint point : points) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("Id", point.id());
            tag.setString("Name", point.name());
            tag.setInteger("Dimension", point.dimension());
            tag.setDouble("X", point.x());
            tag.setDouble("Y", point.y());
            tag.setDouble("Z", point.z());
            tag.setFloat("Yaw", point.yaw());
            tags.appendTag(tag);
        }
        NBTTagCompound data = data(stack);
        data.setTag("Waypoints", tags);
        data.setString("Favorite", favorite);
        stack.setTagCompound(data);
    }

    @Desugar
    record Waypoint(String id, String name, int dimension, double x, double y, double z, float yaw) {}
}
