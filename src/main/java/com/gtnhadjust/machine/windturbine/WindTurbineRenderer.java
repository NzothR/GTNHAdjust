// SPDX-License-Identifier: GPL-3.0-only
package com.gtnhadjust.machine.windturbine;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import gregtech.api.interfaces.tileentity.IGregTechTileEntity;

final class WindTurbineRenderer {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        "gtnhadjust",
        "textures/models/wind_turbine.png");
    private static final WindTurbineModel MODEL = new WindTurbineModel();

    private WindTurbineRenderer() {}

    /** Draws the upstream rotor at the hub at one degree per client tick. */
    static void render(IGregTechTileEntity tile, double x, double y, double z, float partialTicks) {
        float lightX = OpenGlHelper.lastBrightnessX;
        float lightY = OpenGlHelper.lastBrightnessY;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glTranslated(x, y, z);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            Minecraft.getMinecraft()
                .getTextureManager()
                .bindTexture(TEXTURE);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glScalef(12, 12, 12);
            float yaw = switch (tile.getFrontFacing()) {
                case SOUTH -> 180;
                case WEST -> 90;
                case EAST -> 270;
                default -> 0;
            };
            GL11.glRotatef(yaw, 0, 1, 0);
            GL11.glRotatef(
                tile.getWorld()
                    .getTotalWorldTime() % 360 + partialTicks,
                0,
                0,
                1);
            MODEL.render(null, 0, 0, 0, 0, 0, 0.0625F);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }
}
