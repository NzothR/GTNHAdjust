package com.gtnhadjust.projector;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;

import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnhadjust.GTNHAdjust;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ProjectorClient {

    private static final KeyBinding ROTATE = new KeyBinding(
        "gtnhadjust.projector.rotate",
        Keyboard.KEY_R,
        "item.gtnhadjust.betterProjector.name");
    private final Map<String, Preview> previews = new LinkedHashMap<>();
    private net.minecraft.world.World previewWorld;
    private static String cutToken = "";
    private static int[] cutGeometry = new int[0];
    private static long cutReceived;

    static void register() {
        ProjectorClient client = new ProjectorClient();
        MinecraftForge.EVENT_BUS.register(client);
        FMLCommonHandler.instance()
            .bus()
            .register(client);
        ClientRegistry.registerKeyBinding(ROTATE);
    }

    static void receivePins(NBTTagList pins) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> { if (mc.thePlayer != null) ProjectorBuild.replaceClientPins(mc.thePlayer, pins); });
    }

    static void receiveMissing(NBTTagCompound missing) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (mc.thePlayer == null) return;
            String name;
            if (missing.hasKey("item")) {
                ItemStack item = ItemStack.loadItemStackFromNBT(missing.getCompoundTag("item"));
                if (item == null) return;
                name = item.getDisplayName();
            } else if (missing.hasKey("fluid")) {
                String id = missing.getString("fluid");
                Fluid fluid = FluidRegistry.getFluid(id);
                name = (fluid == null ? id : fluid.getLocalizedName(new FluidStack(fluid, 1000))) + " (1000 mB)";
            } else {
                name = I18n.format(missing.getString("description"));
            }
            mc.thePlayer.addChatMessage(
                new ChatComponentTranslation("gtnhadjust.projector.missing", name, missing.getInteger("count")));
        });
    }

    static void receiveCut(String token, int[] geometry) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            cutToken = token;
            cutGeometry = geometry;
            cutReceived = System.nanoTime();
        });
    }

    static GuiScreen screen(EntityPlayer player, ItemStack stack) {
        return new ProjectorScreen(player, stack);
    }

    @SubscribeEvent
    public void onKey(InputEvent.KeyInputEvent event) {
        while (ROTATE.isPressed()) {
            Minecraft mc = Minecraft.getMinecraft();
            ItemStack stack = held(mc);
            if (stack != null && mc.currentScreen == null
                && !ProjectorItem.dismantling(stack)
                && ProjectorItem.selected(stack, mc.thePlayer) != null)
                ProjectorRegistration.send(
                    ProjectorRegistration.ROTATE,
                    (Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU)) ? 1
                        : GuiScreen.isCtrlKeyDown() ? 2 : GuiScreen.isShiftKeyDown() ? 3 : 0);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onMiddleClick(MouseEvent event) {
        if (event.button != 2 || !event.buttonstate) return;
        Minecraft mc = Minecraft.getMinecraft();
        ItemStack stack = held(mc);
        if (stack == null || mc.currentScreen != null) return;

        // Consume the click before StructureLib can pick or wipe channels.
        event.setCanceled(true);
        if (ProjectorCut.enabled(stack)) {
            ProjectorRegistration.send(ProjectorRegistration.CLEAR_PIN, 0);
            return;
        }
        if (!ProjectorItem.dismantling(stack) && ProjectorBuild.pins(mc.thePlayer)
            .tagCount() > 0) ProjectorRegistration.send(ProjectorRegistration.CLEAR_PIN, 0);
    }

    @SubscribeEvent
    public void onMouse(MouseEvent event) {
        if (!event.buttonstate || event.button != 1) return;
        Minecraft mc = Minecraft.getMinecraft();
        ItemStack stack = held(mc);
        if (stack == null || mc.currentScreen != null
            || mc.thePlayer.isSneaking()
            || ProjectorItem.dismantling(stack)
            || ProjectorItem.selected(stack, mc.thePlayer) == null) return;
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK)
            return;
        MovingObjectPosition hit = ProjectorItem.aim(mc.thePlayer, stack);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;
        ProjectorRegistration.send(ProjectorRegistration.PIN, 0);
        event.setCanceled(true);
    }

    private static ItemStack held(Minecraft mc) {
        if (mc.thePlayer == null) return null;
        ItemStack held = mc.thePlayer.getHeldItem();
        return held != null && held.getItem() instanceof ProjectorItem ? held : null;
    }

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        ItemStack stack = held(mc);
        if (stack == null || ProjectorItem.dismantling(stack)) {
            previews.clear();
            return;
        }
        if (previewWorld != mc.theWorld) {
            previews.clear();
            previewWorld = mc.theWorld;
        }
        try {
            renderPreviews(mc, stack, event.partialTicks);
        } catch (RuntimeException failure) {
            if (GTNHAdjust.debug) GTNHAdjust.LOG.debug("Projector preview unavailable", failure);
        }
    }

    private void renderPreviews(Minecraft mc, ItemStack stack, float partial) {
        EntityPlayer player = mc.thePlayer;
        Map<String, Preview> visible = new LinkedHashMap<>();
        NBTTagList pins = ProjectorBuild.pins(mc.thePlayer);
        for (int i = 0; i < pins.tagCount(); i++) {
            NBTTagCompound pin = pins.getCompoundTagAt(i);
            if (pin.getInteger("dim") != player.dimension) continue;
            ItemStack controller = ProjectorRegistration.controllerStack(pin.getInteger("id"));
            preview(
                visible,
                player,
                controller,
                ProjectorBuild.pinTrigger(stack, pin),
                new ChunkCoordinates(pin.getInteger("x"), pin.getInteger("y"), pin.getInteger("z")),
                pin.getInteger("rotation"),
                pin.getInteger("corner"),
                pin.getBoolean("mirror"),
                pin.hasKey("viewer") ? pin.getInteger("viewer") : pin.getInteger("rotation"),
                pin.getInteger("roll"),
                pin.hasKey("viewer"),
                true);
        }
        boolean cutting = ProjectorCut.enabled(stack);
        NBTTagCompound cut = ProjectorCut.view(stack);
        NBTTagCompound cutTarget = cut.getCompoundTag("target");
        ItemStack selected = ProjectorItem.selected(stack, player);
        if (cutting && selected != null && cut.hasKey("target") && cutTarget.getInteger("dim") == player.dimension) {
            preview(
                visible,
                player,
                selected,
                ProjectorCut.trigger(stack),
                ProjectorCut.coordinates(cutTarget.getIntArray("anchor")),
                cutTarget.getInteger("rotation"),
                cutTarget.getInteger("corner"),
                cutTarget.getBoolean("mirror"),
                cutTarget.getInteger("viewer"),
                cutTarget.getInteger("roll"),
                true,
                true);
        }
        MovingObjectPosition hit = selected == null
            || (cutting ? cut.hasKey("target") : !ProjectorBuild.hasPreviewCapacity(player, selected)) ? null
                : ProjectorItem.aim(player, stack);
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            ChunkCoordinates anchor = ProjectorItem.anchor(hit);
            int viewer = ProjectorItem.facingPlayer(player, anchor);
            preview(
                visible,
                player,
                selected,
                cutting ? ProjectorCut.trigger(stack) : ProjectorItem.trigger(stack),
                anchor,
                (viewer + ProjectorItem.yaw(stack)) & 3,
                ProjectorItem.mode(stack, "projectorRight") ? 1 : 0,
                ProjectorItem.mode(stack, "projectorMirror"),
                viewer,
                ProjectorItem.roll(stack),
                true,
                false);
        }
        previews.clear();
        previews.putAll(visible);
        NBTTagCompound source = cut.getCompoundTag("source");
        boolean showSource = cutting && selected != null
            && cut.hasKey("source")
            && source.getInteger("dim") == player.dimension;
        if (visible.isEmpty() && !showSource) return;
        net.minecraft.entity.Entity camera = mc.renderViewEntity;
        double x = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
        double y = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
        double z = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LINE_BIT
                | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(-x, -y, -z);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            mc.getTextureManager()
                .bindTexture(TextureMap.locationBlocksTexture);
            Tessellator tess = Tessellator.instance;
            tess.startDrawingQuads();
            for (Preview preview : visible.values()) {
                tess.setColorRGBA_F(preview.fixed ? 0.68F : 1F, 1F, 1F, preview.fixed ? 0.34F : 0.48F);
                for (Ghost ghost : preview.blocks) ghost.draw(tess, x, y, z);
            }
            tess.draw();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glLineWidth(2F);
            for (Preview preview : visible.values()) {
                GL11.glColor4f(0.28F, 0.9F, 1F, preview.fixed ? 0.65F : 1F);
                var min = preview.layout.min();
                var max = preview.layout.max();
                RenderGlobal.drawOutlinedBoundingBox(
                    AxisAlignedBB
                        .getBoundingBox(min.posX, min.posY, min.posZ, max.posX + 1, max.posY + 1, max.posZ + 1),
                    -1);
            }
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1F, 0.1F, 0.1F, 0.95F);
            if (showSource) {
                var origin = ProjectorCut.point(source);
                if (cutToken.equals(cut.getString("token"))) {
                    var blocks = cutGhosts(ProjectorCut.facing(source), origin);
                    int highest = blocks.stream()
                        .mapToInt(ghost -> ghost.p.posY)
                        .max()
                        .orElse(origin.posY);
                    int scanned = (int) ((System.nanoTime() - cutReceived) / 55_000_000L);
                    for (Ghost ghost : blocks) {
                        ChunkCoordinates p = ghost.p;
                        if (p.posY < highest - scanned || !player.worldObj.blockExists(p.posX, p.posY, p.posZ)
                            || player.worldObj.isAirBlock(p.posX, p.posY, p.posZ)) continue;
                        RenderGlobal.drawOutlinedBoundingBox(
                            AxisAlignedBB.getBoundingBox(p.posX, p.posY, p.posZ, p.posX + 1, p.posY + 1, p.posZ + 1)
                                .expand(0.003, 0.003, 0.003),
                            -1);
                    }
                }
            }
            for (Preview preview : visible.values()) {
                for (ChunkCoordinates p : preview.obstructions(player)) {
                    RenderGlobal.drawOutlinedBoundingBox(
                        AxisAlignedBB.getBoundingBox(p.posX, p.posY, p.posZ, p.posX + 1, p.posY + 1, p.posZ + 1)
                            .expand(0.003, 0.003, 0.003),
                        -1);
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void preview(Map<String, Preview> visible, EntityPlayer player, ItemStack controller, ItemStack trigger,
        ChunkCoordinates anchor, int rotation, int corner, boolean mirror, int viewer, int roll, boolean gridCorner,
        boolean fixed) {
        if (controller == null) return;
        ItemStack held = player.getHeldItem();
        String token = held != null && ProjectorCut.enabled(held) ? ProjectorCut.view(held)
            .getString("token") : "";
        boolean cut = !token.isEmpty();
        if (cut && !token.equals(cutToken)) return;
        String key = token + ":"
            + controller.getItemDamage()
            + ":"
            + trigger.getTagCompound()
            + ":"
            + anchor
            + ":"
            + rotation
            + ":"
            + corner
            + ":"
            + mirror
            + ":"
            + viewer
            + ":"
            + roll
            + ":"
            + gridCorner
            + ":"
            + fixed;
        Preview preview = previews.get(key);
        if (preview == null) {
            ProjectorBlueprint blueprint = ProjectorBlueprint.read(controller, trigger);
            if (blueprint == null) return;
            var layout = blueprint
                .layout(anchor.posX, anchor.posY, anchor.posZ, rotation, mirror, corner, viewer, roll, gridCorner);
            List<Ghost> blocks = cut ? cutGhosts(layout.facing(), layout.controller()) : new ArrayList<>();
            AutoPlaceEnvironment env = AutoPlaceEnvironment
                .fromLegacy((p, simulate, count) -> java.util.Collections.emptyMap(), player, c -> {});
            if (!cut) for (var cell : layout.cells()) {
                ItemStack choice = ProjectorBlueprint.first(blueprint.choices(cell, player.worldObj, trigger, env));
                if (choice == null) {
                    if (cell.element() != null) {
                        var hint = blueprint.hint(cell, player.worldObj, trigger);
                        if (hint.block != null
                            && hint.block != com.gtnewhorizon.structurelib.StructureLibAPI.getBlockHint())
                            blocks.add(new Ghost(cell.offset(), hint.block, hint.meta));
                    }
                } else {
                    Block block = Block.getBlockFromItem(choice.getItem());
                    if (block != net.minecraft.init.Blocks.air) blocks.add(
                        new Ghost(
                            cell.offset(),
                            block,
                            choice.getItem()
                                .getMetadata(choice.getItemDamage())));
                }
            }
            var occupied = new java.util.HashSet<ChunkCoordinates>();
            for (Ghost ghost : blocks) occupied.add(ghost.p);
            for (Ghost ghost : blocks) ghost.expose(occupied);
            preview = new Preview(blueprint, layout, blocks, fixed, trigger, env);
        }
        visible.put(key, preview);
    }

    /** Uses the captured blocks rather than the material choices from the ordinary projection. */
    private static List<Ghost> cutGhosts(com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing facing,
        ChunkCoordinates origin) {
        List<Ghost> blocks = new ArrayList<>(cutGeometry.length / 4);
        int[] offset = new int[3], local = new int[3];
        for (int i = 0; i < cutGeometry.length; i += 4) {
            System.arraycopy(cutGeometry, i, local, 0, 3);
            facing.getWorldOffset(local, offset);
            int block = cutGeometry[i + 3];
            blocks.add(
                new Ghost(
                    new ChunkCoordinates(origin.posX + offset[0], origin.posY + offset[1], origin.posZ + offset[2]),
                    Block.getBlockById(block >>> 4),
                    block & 15));
        }
        return blocks;
    }

    private static final class Preview {

        final ProjectorBlueprint blueprint;
        final ItemStack trigger;
        final AutoPlaceEnvironment environment;
        final List<ChunkCoordinates> blocked = new ArrayList<>();
        int nextCheck;
        final ProjectorBlueprint.Layout layout;
        final List<Ghost> blocks;
        final boolean fixed;

        Preview(ProjectorBlueprint blueprint, ProjectorBlueprint.Layout layout, List<Ghost> blocks, boolean fixed,
            ItemStack trigger, AutoPlaceEnvironment environment) {
            this.blueprint = blueprint;
            this.trigger = trigger;
            this.environment = environment;
            this.layout = layout;
            this.blocks = blocks;
            this.fixed = fixed;
        }

        List<ChunkCoordinates> obstructions(EntityPlayer player) {
            if (player.ticksExisted >= nextCheck) {
                nextCheck = player.ticksExisted + 5;
                blocked.clear();
                for (var cell : layout.cells()) {
                    if (ProjectorBuild.obstructed(blueprint, cell, layout.facing(), player, trigger, environment))
                        blocked.add(cell.offset());
                }
            }
            return blocked;
        }
    }

    private static final class Ghost {

        final ChunkCoordinates p;
        final Block block;
        final int meta;

        Ghost(ChunkCoordinates p, Block block, int meta) {
            this.p = p;
            this.block = block;
            this.meta = meta;
        }

        private int faces;

        void expose(java.util.Set<ChunkCoordinates> occupied) {
            for (int face = 0; face < 6; face++) {
                var direction = net.minecraftforge.common.util.ForgeDirection.getOrientation(face);
                if (!occupied.contains(
                    new ChunkCoordinates(
                        p.posX + direction.offsetX,
                        p.posY + direction.offsetY,
                        p.posZ + direction.offsetZ)))
                    faces |= 1 << face;
            }
        }

        void draw(Tessellator t, double eyeX, double eyeY, double eyeZ) {
            double x = p.posX + .002, y = p.posY + .002, z = p.posZ + .002;
            double a = x + .996, b = y + .996, c = z + .996;
            if ((faces & (1 << 0)) != 0 && eyeY < y) face(t, 0, x, y, c, x, y, z, a, y, z, a, y, c);
            if ((faces & (1 << 1)) != 0 && eyeY > b) face(t, 1, x, b, z, x, b, c, a, b, c, a, b, z);
            if ((faces & (1 << 2)) != 0 && eyeZ < z) face(t, 2, a, y, z, x, y, z, x, b, z, a, b, z);
            if ((faces & (1 << 3)) != 0 && eyeZ > c) face(t, 3, x, y, c, a, y, c, a, b, c, x, b, c);
            if ((faces & (1 << 4)) != 0 && eyeX < x) face(t, 4, x, y, z, x, y, c, x, b, c, x, b, z);
            if ((faces & (1 << 5)) != 0 && eyeX > a) face(t, 5, a, y, c, a, y, z, a, b, z, a, b, c);
        }

        private void face(Tessellator t, int side, double x, double y, double z, double a, double b, double c, double d,
            double e, double f, double g, double h, double i) {
            IIcon icon = block.getIcon(side, meta);
            if (icon == null) return;
            t.addVertexWithUV(x, y, z, icon.getMinU(), icon.getMaxV());
            t.addVertexWithUV(a, b, c, icon.getMaxU(), icon.getMaxV());
            t.addVertexWithUV(d, e, f, icon.getMaxU(), icon.getMinV());
            t.addVertexWithUV(g, h, i, icon.getMinU(), icon.getMinV());
        }
    }
}
