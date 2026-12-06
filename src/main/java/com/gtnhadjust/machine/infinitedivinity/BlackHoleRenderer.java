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
    private static final float HORIZON = 2.05F;
    // Keep the outer storm clear of the innermost corners of the stepped glass shell.
    private static final float SHELL_SCALE = 0.92F;
    private static final int AMBER = 0xFFB166;
    private static final int GOLD = 0xFFF0BD;
    private static final int CYAN = 0x58E9FF;
    private static final int BLUE = 0x436DFF;
    private static final int VIOLET = 0xAA5BFF;
    private static final int WHITE = 0xE6F8FF;

    private BlackHoleRenderer() {}

    static void render(double x, double y, double z, long worldTime, float partialTicks) {
        boolean near = x * x + y * y + z * z < 32 * 32;
        float phase = TAU * ((worldTime % 1200 + partialTicks) / 1200);
        int segments = near ? 80 : 40;

        GL11.glPushMatrix();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            GL11.glTranslated(x, y, z);
            GL11.glScalef(SHELL_SCALE, SHELL_SCALE, SHELL_SCALE);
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
            lightning(tess, near, phase);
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
            coronaStrip(tess, angle, next, 2.01F, 2.13F, GOLD, 0, 0.9F);
            coronaStrip(tess, angle, next, 2.13F, 2.36F, AMBER, 0.9F, 0.24F);
            float glow = 0.28F + 0.13F * MathHelper.sin(3 * angle + 9 * phase);
            coronaStrip(tess, angle, next, 2.36F, 2.95F, VIOLET, glow, 0);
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
            diskBand(tess, angle, next, phase, 2.13F, 2.64F, GOLD, 0, 0.95F);
            diskBand(tess, angle, next, phase, 2.64F, 3.30F, AMBER, 0.9F, 0.46F);
            diskBand(tess, angle, next, phase, 3.30F, 4.55F, VIOLET, 0.56F, 0.06F);
            diskBand(tess, angle, next, -phase, 4.45F, 5.32F, CYAN, 0.02F, 0.53F);
            diskBand(tess, angle, next, -phase, 5.32F, 6.26F, BLUE, 0.48F, 0);
        }
        for (int arm = 0; arm < 6; arm++) {
            float start = arm * TAU / 6 + phase * (arm % 2 == 0 ? 11 : -7);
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
        float height = 0.27F * MathHelper.sin(wave) + 0.12F * MathHelper.sin(7 * angle - 18 * phase);
        color(tess, rgb, glow * (0.56F + 0.44F * MathHelper.cos(wave)));
        polar(tess, radius, height, angle);
    }

    private static void streak(Tessellator tess, float start, float progress, float next, int rgb) {
        streakVertex(tess, start, progress, -0.28F, rgb, 0);
        streakVertex(tess, start, next, -0.28F, rgb, 0);
        streakVertex(tess, start, next, 0, rgb, 0.82F * MathHelper.sin(next * TAU / 2));
        streakVertex(tess, start, progress, 0, rgb, 0.82F * MathHelper.sin(progress * TAU / 2));
    }

    private static void streakVertex(Tessellator tess, float start, float progress, float offset, int rgb, float glow) {
        color(tess, rgb, glow);
        polar(
            tess,
            2.45F + 3.79F * progress + offset,
            0.68F * MathHelper.sin(start + progress * 8),
            start + 4.4F * progress);
    }

    private static void polarStorm(Tessellator tess, int segments, float phase) {
        for (int pole = -1; pole <= 1; pole += 2) {
            for (int strand = 0; strand < 4; strand++) {
                float start = strand * TAU / 4 + 13 * pole * phase;
                int rgb = strand % 2 == 0 ? CYAN : VIOLET;
                for (int i = 0; i < segments; i++) {
                    float progress = (float) i / segments;
                    float next = (float) (i + 1) / segments;
                    jetVertex(tess, pole, start, progress, -0.28F, rgb, 0);
                    jetVertex(tess, pole, start, next, -0.28F, rgb, 0);
                    jetVertex(tess, pole, start, next, 0, rgb, 0.68F * MathHelper.sin(next * TAU / 2));
                    jetVertex(tess, pole, start, progress, 0, rgb, 0.68F * MathHelper.sin(progress * TAU / 2));
                }
            }
        }
    }

    private static void jetVertex(Tessellator tess, int pole, float start, float progress, float offset, int rgb,
        float glow) {
        color(tess, rgb, glow);
        polar(
            tess,
            0.59F + 1.32F * progress + 0.85F * MathHelper.sin(progress * TAU / 2) + offset,
            pole * (1.7F + 4.17F * progress),
            start + pole * progress * 2.7F * TAU);
    }

    private static void storm(Tessellator tess, boolean near, float phase) {
        int particles = near ? 264 : 84;
        for (int i = 0; i < particles; i++) {
            float orbit = TAU * fraction(i * 0.618034F);
            float progress = fraction(i * 0.381966F + phase / TAU * (5 + i % 7));
            boolean jet = i % 3 == 0;
            float direction = i % 2 == 0 ? 1 : -1;
            float radius = jet ? 0.63F + 1.38F * progress : 2.25F + 3.84F * (1 - progress);
            float height = jet ? direction * (1.7F + progress * 4.12F) : 0.85F * MathHelper.sin(orbit + progress * TAU);
            float angle = orbit + (jet ? 14 : -8) * progress + phase * 13;
            float size = 0.045F + (i % 7) * 0.015F;
            float glow = MathHelper.sin(progress * TAU / 2) * 0.85F;
            int rgb = jet ? (direction > 0 ? CYAN : VIOLET) : (i % 5 == 0 ? GOLD : BLUE);
            color(tess, rgb, 0);
            polar(tess, radius + size, height - (jet ? direction * 0.62F : 0), angle - 0.36F);
            polar(tess, radius - size, height - (jet ? direction * 0.62F : 0), angle - 0.36F);
            color(tess, rgb, glow);
            polar(tess, radius - size, height + size, angle);
            polar(tess, radius + size, height - size, angle);
        }
    }

    private static void lightning(Tessellator tess, boolean near, float phase) {
        int bolts = near ? 10 : 5;
        int segments = near ? 14 : 8;
        for (int bolt = 0; bolt < bolts; bolt++) {
            float age = fraction(phase / TAU * (21 + bolt % 6) + bolt * 0.618034F);
            if (age >= 0.38F) continue;
            float flash = MathHelper.sin(age / 0.38F * TAU / 2);
            float start = bolt * TAU / bolts + phase * (bolt % 2 == 0 ? -9 : 12);
            for (int i = 0; i < segments; i++) {
                float p = (float) i / segments;
                float next = (float) (i + 1) / segments;
                boltVertex(tess, start, p, -0.22F, flash * 0.05F, CYAN);
                boltVertex(tess, start, next, -0.22F, flash * 0.05F, CYAN);
                boltVertex(tess, start, next, 0, flash, WHITE);
                boltVertex(tess, start, p, 0, flash, WHITE);
            }
        }
    }

    private static void boltVertex(Tessellator tess, float start, float progress, float offset, float flash, int rgb) {
        float angle = start + progress * 0.98F;
        float envelope = MathHelper.sin(progress * TAU / 2);
        float radius = 5.55F + 0.42F * MathHelper.sin(progress * 52 + start) * envelope;
        float height = 0.7F * MathHelper.sin(progress * 15 + start);
        color(tess, rgb, flash * envelope);
        polar(tess, radius + offset, height, angle);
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
