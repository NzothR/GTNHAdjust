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

    /** Draws world-space rifts with a collapsed seam, nested vortex filaments, and ejecting sparks. */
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

    private static void draw(Visual visual, float now) {
        float age = now - visual.start;
        float left = visual.end - now;
        float aperture = Math.min(Math.min(1, age / 6), Math.min(1, left / 8));
        if (aperture <= 0) return;
        GL11.glScaled(aperture, Math.min(1, 0.42 + aperture), 1);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glBegin(GL11.GL_TRIANGLE_FAN);
        GL11.glColor4f(0.018F, 0.014F, 0.09F, 0.98F);
        GL11.glVertex3d(0, 0, 0);
        for (int i = 0; i <= 64; i++) {
            GL11.glColor4f(0.15F, 0.045F, 0.36F, 0.88F);
            vertex(i * Math.PI / 32, 1, age, 0);
        }
        GL11.glEnd();
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        for (int ring = 0; ring < 9; ring++) {
            double radius = 0.23 + ring * 0.105;
            GL11.glLineWidth(ring == 7 ? 2.5F : 1F);
            GL11.glBegin(GL11.GL_LINE_LOOP);
            for (int i = 0; i < 64; i++) {
                double angle = i * Math.PI / 32;
                float highlight = (float) (0.5 + 0.5 * Math.sin(angle * 3 - age * 0.28 + ring));
                GL11.glColor4f(
                    0.35F + highlight * 0.5F,
                    0.18F + highlight * 0.75F,
                    1F,
                    aperture * (ring >= 7 ? 0.23F + highlight * 0.68F : 0.08F + highlight * 0.29F));
                vertex(angle, radius, age + ring * 3, 0.03 * Math.sin(angle * 2 + ring));
            }
            GL11.glEnd();
        }
        GL11.glBegin(GL11.GL_LINES);
        for (int i = 0; i < 20; i++) {
            double angle = i * 2.39996 + age * 0.025;
            double radius = 1 + (age * 0.047 + i * 0.37) % 0.48;
            GL11.glColor4f(0.48F, 0.94F, 1F, 0.9F * aperture);
            vertex(angle, radius, age, 0.18 * Math.sin(i));
            GL11.glColor4f(0.62F, 0.27F, 1F, 0);
            vertex(angle + 0.045, radius + 0.16, age, 0.18 * Math.sin(i));
        }
        GL11.glEnd();
    }

    private static void vertex(double angle, double radius, float age, double depth) {
        double noise = 1 + 0.075 * Math.sin(angle * 7 + age * 0.26) + 0.035 * Math.sin(angle * 17 - age * 0.5);
        double edge = radius * noise;
        GL11.glVertex3d(
            (0.70 * Math.cos(angle) + 0.13 * Math.sin(angle * 2)) * edge,
            1.24 * Math.sin(angle) * edge,
            depth);
    }

    @Desugar
    private record Delivery(Effect effect, NetHandlerPlayClient connection) {}

    @Desugar
    private record Visual(Effect effect, int start, int end, int expires, int phase) {}
}
