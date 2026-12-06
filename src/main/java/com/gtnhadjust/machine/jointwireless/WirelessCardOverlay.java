package com.gtnhadjust.machine.jointwireless;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

public final class WirelessCardOverlay {

    static void register() {
        MinecraftForge.EVENT_BUS.register(new WirelessCardOverlay());
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world.isRemote) WirelessCardDisplay.latest = null;
    }

    @SubscribeEvent
    public void onScroll(MouseEvent event) {
        if (event.dwheel == 0) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null || mc.thePlayer == null || !mc.thePlayer.isSneaking()) return;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (held == null || !(held.getItem() instanceof JointWirelessConfigurator)) return;
        event.setCanceled(true);
        WirelessCardDisplay.requestToggle(mc.thePlayer.inventory.currentItem);
    }

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        var snapshot = WirelessCardDisplay.latest;
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase camera = mc.renderViewEntity;
        if (snapshot == null || mc.thePlayer == null
            || camera == null
            || mc.thePlayer.dimension != snapshot.dimension
            || System.nanoTime() - snapshot.received > 2_000_000_000L) return;
        ItemStack card = mc.thePlayer.getHeldItem();
        if (!WirelessCardDisplay.showsNodes(card)
            || !snapshot.network.equals(JointWirelessConfigurator.getControllerId(card))) return;

        double x = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * event.partialTicks;
        double y = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * event.partialTicks;
        double z = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * event.partialTicks;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glLineWidth(1.5F);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glColor4f(0.2F, 0.85F, 1F, 0.92F);
            for (ChunkCoordinates node : snapshot.nodes) outline(node, x, y, z);
            if (snapshot.center != null) {
                GL11.glColor4f(1F, 0.85F, 0.22F, 0.92F);
                outline(snapshot.center, x, y, z);
            }
            GL11.glEnd();

            GL11.glPointSize(7F);
            GL11.glBegin(GL11.GL_POINTS);
            GL11.glColor4f(0.2F, 0.85F, 1F, 0.95F);
            for (ChunkCoordinates node : snapshot.nodes) vertex(node, x, y, z);
            if (snapshot.center != null) {
                GL11.glColor4f(1F, 0.85F, 0.22F, 0.95F);
                vertex(snapshot.center, x, y, z);
            }
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void vertex(ChunkCoordinates point, double x, double y, double z) {
        GL11.glVertex3d(point.posX + 0.5 - x, point.posY + 0.5 - y, point.posZ + 0.5 - z);
    }

    private static void outline(ChunkCoordinates point, double x, double y, double z) {
        double left = point.posX - x - 0.01, right = left + 1.02;
        double bottom = point.posY - y - 0.01, top = bottom + 1.02;
        double near = point.posZ - z - 0.01, far = near + 1.02;
        for (int face = 0; face < 2; face++) {
            double level = face == 0 ? bottom : top;
            GL11.glVertex3d(left, level, near);
            GL11.glVertex3d(right, level, near);
            GL11.glVertex3d(right, level, near);
            GL11.glVertex3d(right, level, far);
            GL11.glVertex3d(right, level, far);
            GL11.glVertex3d(left, level, far);
            GL11.glVertex3d(left, level, far);
            GL11.glVertex3d(left, level, near);
        }
        GL11.glVertex3d(left, bottom, near);
        GL11.glVertex3d(left, top, near);
        GL11.glVertex3d(right, bottom, near);
        GL11.glVertex3d(right, top, near);
        GL11.glVertex3d(right, bottom, far);
        GL11.glVertex3d(right, top, far);
        GL11.glVertex3d(left, bottom, far);
        GL11.glVertex3d(left, top, far);
    }
}
