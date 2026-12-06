package com.gtnhadjust.machine.infinitedivinity;

import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class BlackHoleRenderer {

    private static final float TAU = (float) (Math.PI * 2);
    private static final float HORIZON = 1.25F;
    private static final int AMBER = 0xFFB166;
    private static final int GOLD = 0xFFF0BD;
    private static final int CYAN = 0x58E9FF;
    private static final int BLUE = 0x436DFF;
    private static final int VIOLET = 0xAA5BFF;

    private BlackHoleRenderer() {}

    static void render(double x, double y, double z, long worldTime, float partialTicks) {
        boolean near = x * x + y * y + z * z < 32 * 32;
        float phase = TAU * ((worldTime % 4800 + partialTicks) / 4800);
        int segments = near ? 64 : 32;

        GL11.glPushMatrix();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            GL11.glTranslated(x, y, z);
            OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDepthMask(true);
            horizon(segments / 2);

            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            Tessellator tess = Tessellator.instance;
            tess.startDrawingQuads();
            corona(tess, segments, phase);
            tess.draw();

            GL11.glRotatef(24, 0, 0, 1);
            GL11.glRotatef(-17, 1, 0, 0);
            tess.startDrawingQuads();
            accretionDisk(tess, segments, phase);
            polarStorm(tess, segments / 2, phase);
            storm(tess, near, phase);
            tess.draw();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private static void horizon(int segments) {
        Tessellator tess = Tessellator.instance;
        int bands = segments / 2;
        tess.startDrawingQuads();
        for (int band = 0; band < bands; band++) {
            float lower = -TAU / 4 + (TAU / 2) * band / bands;
            float upper = lower + (TAU / 2) / bands;
            for (int i = 0; i < segments; i++) {
                float angle = TAU * i / segments;
                float next = angle + TAU / segments;
                sphereVertex(tess, lower, angle);
                sphereVertex(tess, upper, angle);
                sphereVertex(tess, upper, next);
                sphereVertex(tess, lower, next);
            }
        }
        tess.draw();
    }

    private static void sphereVertex(Tessellator tess, float latitude, float angle) {
        color(tess, 0x020109, 1);
        polar(tess, HORIZON * MathHelper.cos(latitude), HORIZON * MathHelper.sin(latitude), angle);
    }

    private static void corona(Tessellator tess, int segments, float phase) {
        for (int i = 0; i < segments; i++) {
            float angle = TAU * i / segments;
            float next = angle + TAU / segments;
            coronaStrip(tess, angle, next, 1.24F, 1.31F, GOLD, 0, 0.9F);
            coronaStrip(tess, angle, next, 1.31F, 1.43F, AMBER, 0.9F, 0.24F);
            float glow = 0.24F + 0.08F * MathHelper.sin(3 * angle + 9 * phase);
            coronaStrip(tess, angle, next, 1.43F, 1.86F, VIOLET, glow, 0);
        }
    }

    private static void coronaStrip(Tessellator tess, float angle, float next, float inner, float outer, int rgb,
        float innerGlow, float outerGlow) {
        float x = MathHelper.cos(angle);
        float y = MathHelper.sin(angle);
        float nextX = MathHelper.cos(next);
        float nextY = MathHelper.sin(next);
        color(tess, rgb, innerGlow);
        billboardVertex(tess, x * inner, y * inner);
        billboardVertex(tess, nextX * inner, nextY * inner);
        color(tess, rgb, outerGlow);
        billboardVertex(tess, nextX * outer, nextY * outer);
        billboardVertex(tess, x * outer, y * outer);
    }

    private static void billboardVertex(Tessellator tess, float x, float y) {
        tess.addVertex(
            x * ActiveRenderInfo.rotationX + y * ActiveRenderInfo.rotationXY,
            y * ActiveRenderInfo.rotationXZ,
            x * ActiveRenderInfo.rotationZ + y * ActiveRenderInfo.rotationYZ);
    }

    private static void accretionDisk(Tessellator tess, int segments, float phase) {
        for (int i = 0; i < segments; i++) {
            float angle = TAU * i / segments;
            float next = angle + TAU / segments;
            diskBand(tess, angle, next, phase, 1.31F, 1.65F, GOLD, 0, 0.78F);
            diskBand(tess, angle, next, phase, 1.65F, 2.18F, AMBER, 0.76F, 0.36F);
            diskBand(tess, angle, next, phase, 2.18F, 3.25F, VIOLET, 0.42F, 0.04F);
            diskBand(tess, angle, next, -phase, 3.27F, 3.65F, CYAN, 0.01F, 0.28F);
            diskBand(tess, angle, next, -phase, 3.65F, 4.62F, BLUE, 0.28F, 0);
        }
        for (int arm = 0; arm < 4; arm++) {
            float start = arm * TAU / 4 + phase * 7;
            for (int segment = 0; segment < segments / 2; segment++) {
                float progress = 2F * segment / segments;
                float next = progress + 2F / segments;
                streak(tess, start, progress, next, arm % 2 == 0 ? CYAN : VIOLET);
            }
        }
    }

    private static void diskBand(Tessellator tess, float angle, float next, float phase, float inner, float outer,
        int rgb, float innerGlow, float outerGlow) {
        diskVertex(tess, inner, angle, phase, rgb, innerGlow);
        diskVertex(tess, outer, angle, phase, rgb, outerGlow);
        diskVertex(tess, outer, next, phase, rgb, outerGlow);
        diskVertex(tess, inner, next, phase, rgb, innerGlow);
    }

    private static void diskVertex(Tessellator tess, float radius, float angle, float phase, int rgb, float glow) {
        float wave = angle * 3 - radius * 1.8F + phase * 11;
        float height = 0.12F * MathHelper.sin(wave);
        color(tess, rgb, glow * (0.65F + 0.35F * MathHelper.cos(wave)));
        polar(tess, radius, height, angle);
    }

    private static void streak(Tessellator tess, float start, float progress, float next, int rgb) {
        streakVertex(tess, start, progress, -0.15F, rgb, 0);
        streakVertex(tess, start, next, -0.15F, rgb, 0);
        streakVertex(tess, start, next, 0, rgb, 0.56F * MathHelper.sin(next * TAU / 2));
        streakVertex(tess, start, progress, 0, rgb, 0.56F * MathHelper.sin(progress * TAU / 2));
    }

    private static void streakVertex(Tessellator tess, float start, float progress, float offset, int rgb, float glow) {
        color(tess, rgb, glow);
        polar(tess, 1.6F + 3.4F * progress + offset, 0.18F, start + 2.9F * progress);
    }

    private static void polarStorm(Tessellator tess, int segments, float phase) {
        for (int pole = -1; pole <= 1; pole += 2) {
            for (int strand = 0; strand < 2; strand++) {
                float start = strand * TAU / 2 + 10 * pole * phase;
                int rgb = strand == 0 ? CYAN : VIOLET;
                for (int i = 0; i < segments; i++) {
                    float progress = (float) i / segments;
                    float next = (float) (i + 1) / segments;
                    jetVertex(tess, pole, start, progress, -0.15F, rgb, 0);
                    jetVertex(tess, pole, start, next, -0.15F, rgb, 0);
                    jetVertex(tess, pole, start, next, 0, rgb, 0.48F * MathHelper.sin(next * TAU / 2));
                    jetVertex(tess, pole, start, progress, 0, rgb, 0.48F * MathHelper.sin(progress * TAU / 2));
                }
            }
        }
    }

    private static void jetVertex(Tessellator tess, int pole, float start, float progress, float offset, int rgb,
        float glow) {
        color(tess, rgb, glow);
        polar(
            tess,
            0.3F + 0.95F * progress + offset,
            pole * (1.05F + 4.1F * progress),
            start + pole * progress * 2 * TAU);
    }

    private static void storm(Tessellator tess, boolean near, float phase) {
        int particles = near ? 144 : 48;
        for (int i = 0; i < particles; i++) {
            float orbit = TAU * fraction(i * 0.618034F);
            float progress = fraction(i * 0.381966F + phase / TAU * (3 + i % 4));
            boolean jet = i % 3 == 0;
            float direction = i % 2 == 0 ? 1 : -1;
            float radius = jet ? 0.25F + 0.83F * progress : 1.75F + 3.35F * (1 - progress);
            float height = jet ? direction * (1.15F + progress * 3.9F) : 0.52F * MathHelper.sin(orbit + progress * TAU);
            float angle = orbit + (jet ? 9 : -5) * progress + phase * 13;
            float size = 0.035F + (i % 7) * 0.012F;
            float glow = MathHelper.sin(progress * TAU / 2) * 0.85F;
            int rgb = jet ? (direction > 0 ? CYAN : VIOLET) : (i % 5 == 0 ? GOLD : BLUE);
            color(tess, rgb, 0);
            polar(tess, radius + size, height - (jet ? direction * 0.31F : 0), angle - 0.16F);
            polar(tess, radius - size, height - (jet ? direction * 0.31F : 0), angle - 0.16F);
            color(tess, rgb, glow);
            polar(tess, radius - size, height + size, angle);
            polar(tess, radius + size, height - size, angle);
        }
    }

    private static float fraction(float number) {
        return number - MathHelper.floor_float(number);
    }

    private static void polar(Tessellator tess, float radius, float height, float angle) {
        tess.addVertex(radius * MathHelper.cos(angle), height, radius * MathHelper.sin(angle));
    }

    private static void color(Tessellator tess, int rgb, float alpha) {
        tess.setColorRGBA(rgb >> 16, rgb >> 8 & 255, rgb & 255, (int) (alpha * 255));
    }
}
