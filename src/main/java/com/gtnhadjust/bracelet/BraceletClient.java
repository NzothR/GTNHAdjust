package com.gtnhadjust.bracelet;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.bracelet.BraceletNetwork.Effect;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class BraceletClient {

    private static final Minecraft MC = Minecraft.getMinecraft();
    private static final KeyBinding QUICK = new KeyBinding(
        "gtnhadjust.rift.key",
        Keyboard.KEY_X,
        "gtnhadjust.rift.category");
    private static final ConcurrentLinkedQueue<Delivery> INBOX = new ConcurrentLinkedQueue<>();
    private final Map<Long, Visual> visuals = new HashMap<>();
    private NetHandlerPlayClient connection;
    private int tick;

    static void register() {
        BraceletClient client = new BraceletClient();
        ClientRegistry.registerKeyBinding(QUICK);
        FMLCommonHandler.instance()
            .bus()
            .register(client);
        MinecraftForge.EVENT_BUS.register(client);
    }

    static void open(boolean recording) {
        MC.displayGuiScreen(new BraceletScreen(recording));
    }

    static void send(int action, String id, String name) {
        BraceletNetwork.CHANNEL
            .sendToServer(new BraceletNetwork.Request(action, MC.thePlayer.inventory.currentItem, id, name));
    }

    static void receive(Effect effect, NetHandlerPlayClient connection) {
        INBOX.add(new Delivery(effect, connection));
    }

    /** Consumes effects on the client thread and drops visuals belonging to a previous connection. */
    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        tick++;
        if (connection != MC.getNetHandler()) {
            visuals.clear();
            connection = MC.getNetHandler();
        }
        for (Delivery delivery; (delivery = INBOX.poll()) != null;) {
            if (delivery.connection != connection) continue;
            Effect effect = delivery.effect;
            Visual old = visuals.get(effect.id);
            int start = old == null ? tick : old.start;
            int end = tick + effect.ticks;
            if (effect.kind == RiftPortals.CLOSE && old == null) continue;
            if (effect.kind == RiftPortals.CLOSE) {
                visuals.put(effect.id, new Visual(effect, start, end, end, 2));
                sound(effect, "close");
            } else {
                visuals.put(
                    effect.id,
                    new Visual(
                        effect,
                        start,
                        end,
                        Math.min(end, tick + RiftPortals.VISUAL_REFRESH + 12),
                        effect.kind == RiftPortals.ARRIVAL ? 1 : 0));
                if (effect.kind == RiftPortals.ARRIVAL || effect.kind == RiftPortals.ACTIVE) sound(effect, "open");
            }
        }
        visuals.replaceAll((id, visual) -> {
            if (visual.phase != 1 || visual.end - tick != 8) return visual;
            sound(visual.effect, "close");
            return new Visual(visual.effect, visual.start, visual.end, visual.expires, 2);
        });
        visuals.values()
            .removeIf(visual -> visual.expires <= tick);
        while (QUICK.isPressed()) {
            if (MC.thePlayer == null || MC.currentScreen != null) continue;
            ItemStack held = MC.thePlayer.getHeldItem();
            if (held != null && held.getItem() instanceof Bracelet) send(BraceletNetwork.QUICK, "", "");
        }
    }

    private static void sound(Effect effect, String name) {
        if (MC.theWorld == null || MC.theWorld.provider.dimensionId != effect.dimension) return;
        MC.getSoundHandler()
            .playSound(
                new PositionedSoundRecord(
                    new ResourceLocation("gtnhadjust", "rift." + name),
                    0.85F,
                    1F,
                    (float) effect.x,
                    (float) effect.y + 1,
                    (float) effect.z));
    }

    /** Draws world-space rifts with angular fracture edges, a dark interior, and drifting shards. */
    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        EntityLivingBase camera = MC.renderViewEntity;
        if (camera == null || visuals.isEmpty()) return;
        float partial = event.partialTicks;
        double x = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
        double y = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
        double z = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDepthMask(false);
        for (Visual visual : visuals.values()) {
            Effect effect = visual.effect;
            if (MC.theWorld.provider.dimensionId != effect.dimension) continue;
            GL11.glPushMatrix();
            GL11.glTranslated(effect.x - x, effect.y + 1.27 - y, effect.z - z);
            GL11.glRotatef(-effect.yaw, 0, 1, 0);
            draw(visual, tick + partial);
            GL11.glPopMatrix();
        }
        GL11.glPopAttrib();
    }

    // Both sides of the tear share the same vertical breakpoints.
    private static final double[] HEIGHTS = { -1.28, -1.05, -0.78, -0.49, -0.19, 0.12, 0.43, 0.73, 1.02, 1.30 };
    private static final double[] SEAM = { -0.13, 0.02, -0.15, 0.03, -0.06, 0.08, 0.01, 0.13, 0.03, 0.17 };
    private static final double[] LEFT = { 0, 0.24, 0.55, 0.50, 0.72, 0.65, 0.76, 0.56, 0.27, 0 };
    private static final double[] RIGHT = { 0, 0.32, 0.46, 0.67, 0.61, 0.68, 0.53, 0.46, 0.21, 0 };

    /** Pulls two angular fracture edges apart, then collapses them back into a single seam. */
    private static void draw(Visual visual, float now) {
        float age = now - visual.start;
        float left = visual.end - now;
        float opening = Math.min(1, age / 7);
        float closing = Math.min(1, left / 8);
        float visible = Math.min(opening, closing);
        if (visible <= 0) return;
        double aperture = opening * (2 - opening) * closing * closing;
        float light = Math.min(1, visible * 3);

        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        for (int i = 0; i < HEIGHTS.length; i++) {
            GL11.glColor4f(0.018F, 0.029F, 0.073F, 0.97F);
            GL11.glVertex3d(SEAM[i] - LEFT[i] * aperture, HEIGHTS[i], 0);
            GL11.glColor4f(0.045F, 0.076F, 0.16F, 0.97F);
            GL11.glVertex3d(SEAM[i] + RIGHT[i] * aperture, HEIGHTS[i], 0);
        }
        GL11.glEnd();

        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        for (int side = -1; side <= 1; side += 2) {
            double[] edge = side < 0 ? LEFT : RIGHT;
            GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
            for (int i = 0; i < HEIGHTS.length; i++) {
                double x = SEAM[i] + side * edge[i] * aperture;
                GL11.glColor4f(0.19F, 0.49F, 1F, 0.47F * light);
                GL11.glVertex3d(x, HEIGHTS[i], 0);
                GL11.glColor4f(0.14F, 0.34F, 0.90F, 0);
                GL11.glVertex3d(x + side * edge[i] * 0.15, HEIGHTS[i], 0);
            }
            GL11.glEnd();

            GL11.glLineWidth(1.5F);
            GL11.glColor4f(0.70F, 0.89F, 1F, 0.95F * light);
            GL11.glBegin(GL11.GL_LINE_STRIP);
            for (int i = 0; i < HEIGHTS.length; i++) {
                GL11.glVertex3d(SEAM[i] + side * edge[i] * aperture, HEIGHTS[i], 0);
            }
            GL11.glEnd();

            for (int i = side < 0 ? 2 : 3; i <= 8; i += 3) {
                double x = SEAM[i] + side * edge[i] * aperture;
                double y = HEIGHTS[i];
                double tilt = (i % 2 == 0 ? -1 : 1) * 0.12;
                GL11.glLineWidth(1F);
                GL11.glBegin(GL11.GL_LINE_STRIP);
                GL11.glColor4f(0.62F, 0.83F, 1F, 0.85F * visible);
                GL11.glVertex3d(x, y, 0);
                GL11.glColor4f(0.38F, 0.65F, 1F, 0.52F * visible);
                GL11.glVertex3d(x + side * 0.13 * aperture, y + tilt, 0);
                GL11.glColor4f(0.30F, 0.49F, 1F, 0);
                GL11.glVertex3d(x + side * 0.33 * aperture, y + tilt * 0.65, 0);
                GL11.glEnd();

                double shardX = x + side * (0.16 + 0.07 * Math.sin(age * 0.12 + i)) * aperture;
                double shardY = y + tilt * 1.65;
                double depth = 0.10 * Math.sin(age * 0.10 + i);
                GL11.glBegin(GL11.GL_TRIANGLES);
                GL11.glColor4f(0.73F, 0.92F, 1F, 0.73F * visible);
                GL11.glVertex3d(shardX, shardY + 0.095 * aperture, depth);
                GL11.glColor4f(0.23F, 0.51F, 0.94F, 0.41F * visible);
                GL11.glVertex3d(shardX + side * 0.105 * aperture, shardY - 0.055 * aperture, depth + 0.035);
                GL11.glColor4f(0.34F, 0.63F, 1F, 0.15F * visible);
                GL11.glVertex3d(shardX - side * 0.022 * aperture, shardY - 0.09 * aperture, depth);
                GL11.glEnd();
            }
        }
    }

    @Desugar
    private record Delivery(Effect effect, NetHandlerPlayClient connection) {}

    @Desugar
    private record Visual(Effect effect, int start, int end, int expires, int phase) {}
}
