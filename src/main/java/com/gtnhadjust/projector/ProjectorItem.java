package com.gtnhadjust.projector;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.EnumAction;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.StructureLibAPI;
import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.alignment.constructable.ConstructableUtility;
import com.gtnewhorizon.structurelib.alignment.constructable.IConstructable;
import com.gtnewhorizon.structurelib.alignment.constructable.IConstructableProvider;
import com.gtnewhorizon.structurelib.alignment.constructable.IMultiblockInfoContainer;
import com.gtnewhorizon.structurelib.item.ItemConstructableTrigger;
import com.gtnhadjust.GTNHAdjust;

public final class ProjectorItem extends ItemConstructableTrigger {

    public static final String BUILD_SIZE = "xy_build_size";
    public static final String LAYERS = "xy_build_layers";
    public static final String BLOCKS = "xy_build_blocks";
    public static final String INTERVAL = "xy_build_interval";
    public static final String REACH = "xy_preview_reach";
    private static final ThreadLocal<Boolean> NATIVE = new ThreadLocal<>();

    public ProjectorItem() {
        setUnlocalizedName("gtnhadjust.betterProjector");
        setMaxStackSize(1);
    }

    public static NBTTagCompound data(ItemStack stack) {
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        return stack.getTagCompound();
    }

    static ItemStack selected(ItemStack projector, EntityPlayer player) {
        if (ProjectorCut.enabled(projector) && ProjectorCut.view(projector)
            .hasKey("id"))
            return ProjectorRegistration.controllerStack(
                ProjectorCut.view(projector)
                    .getInteger("id"));
        NBTTagCompound tag = projector.getTagCompound();
        if (tag == null || !tag.hasKey("projectorController", 3)) return null;
        return controller(player, tag.getInteger("projectorController"));
    }

    static boolean hasSelection(ItemStack projector) {
        return projector.hasTagCompound() && projector.getTagCompound()
            .hasKey("projectorController", 3);
    }

    static void selectController(ItemStack projector, int id) {
        NBTTagCompound tag = data(projector);
        tag.removeTag("projectorYaw");
        tag.removeTag("projectorRoll");
        tag.removeTag("projectorRight");
        tag.removeTag("projectorMirror");
        tag.removeTag("projectorCorner");
        if (id < 0) tag.removeTag("projectorController");
        else tag.setInteger("projectorController", id);
    }

    static ItemStack controller(EntityPlayer player, int id) {
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack != null && stack.getItemDamage() == id && ProjectorBlueprint.isController(stack)) {
                ItemStack copy = stack.copy();
                copy.stackSize = 1;
                return copy;
            }
        }
        return null;
    }

    static int count(EntityPlayer player, ItemStack controller) {
        int count = 0;
        for (ItemStack stack : player.inventory.mainInventory)
            if (stack != null && stack.isItemEqual(controller)) count += stack.stackSize;
        return count;
    }

    static boolean mode(ItemStack stack, String key) {
        return stack.hasTagCompound() && stack.getTagCompound()
            .getBoolean(key);
    }

    public static boolean replaceTiers(ItemStack stack) {
        return !stack.hasTagCompound() || !stack.getTagCompound()
            .hasKey("projectorReplace")
            || stack.getTagCompound()
                .getBoolean("projectorReplace");
    }

    private static boolean hasPinsHere(EntityPlayer player) {
        NBTTagList pinned = ProjectorBuild.pins(player);
        for (int i = 0; i < pinned.tagCount(); i++) if (pinned.getCompoundTagAt(i)
            .getInteger("dim") == player.dimension) return true;
        return false;
    }

    public static int setting(ItemStack stack, String channel, int fallback, int maximum) {
        if (!ChannelDataAccessor.hasSubChannel(stack, channel)) return fallback;
        return Math.max(1, Math.min(maximum, ChannelDataAccessor.getChannelData(stack, channel)));
    }

    public static ItemStack trigger(ItemStack stack) {
        ItemStack copy = stack.copy();
        copy.stackSize = setting(stack, BUILD_SIZE, 1, 64);
        selectController(copy, -1);
        NBTTagCompound tag = data(copy);
        tag.removeTag("projectorPins");
        return copy;
    }

    static boolean dismantling(ItemStack stack) {
        return !ProjectorCut.enabled(stack)
            && (mode(stack, "projectorDismantle") || ChannelDataAccessor.hasSubChannel(stack, "dismantle")
                && ChannelDataAccessor.getChannelData(stack, "dismantle") == 1);
    }

    public static boolean nativeActive() {
        return Boolean.TRUE.equals(NATIVE.get());
    }

    static int reach(ItemStack stack) {
        return setting(stack, REACH, GTNHAdjust.projectorReach, 64);
    }

    static MovingObjectPosition aim(EntityPlayer player, ItemStack stack) {
        Vec3 look = player.getLookVec();
        Vec3 from = eye(player);
        int reach = reach(stack);
        return player.worldObj.func_147447_a(
            from,
            from.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach),
            false,
            true,
            false);
    }

    static Vec3 eye(EntityPlayer player) {
        double eyeY = player.posY + player.getEyeHeight()
            - (player.worldObj.isRemote ? player.getDefaultEyeHeight() : 0);
        return Vec3.createVectorHelper(player.posX, eyeY, player.posZ);
    }

    static int facingPlayer(EntityPlayer player, ChunkCoordinates anchor) {
        double x = player.posX - anchor.posX;
        double z = player.posZ - anchor.posZ;
        return Math.abs(x) > Math.abs(z) ? (x > 0 ? 1 : 3) : (z > 0 ? 2 : 0);
    }

    static ChunkCoordinates anchor(MovingObjectPosition hit) {
        return anchor(
            hit.blockX,
            hit.blockY,
            hit.blockZ,
            hit.sideHit,
            hit.hitVec.xCoord - hit.blockX,
            hit.hitVec.yCoord - hit.blockY,
            hit.hitVec.zCoord - hit.blockZ);
    }

    private static ChunkCoordinates anchor(int x, int y, int z, int side, double hitX, double hitY, double hitZ) {
        ForgeDirection face = ForgeDirection.getOrientation(side);
        return new ChunkCoordinates(
            x + snap(face.offsetX, hitX),
            y + snap(face.offsetY, hitY),
            z + snap(face.offsetZ, hitZ));
    }

    private static int snap(int normal, double hit) {
        return normal == 0 ? (hit >= 0.5 ? 1 : 0) : Math.max(0, normal);
    }

    static int yaw(ItemStack stack) {
        return data(stack).getInteger("projectorYaw");
    }

    static int roll(ItemStack stack) {
        return data(stack).getInteger("projectorRoll");
    }

    static IConstructable at(World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof IConstructableProvider provider) return provider.getConstructable();
        return tile instanceof IConstructable constructable ? constructable : null;
    }

    private static boolean legacyController(World world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        return tile != null && IMultiblockInfoContainer.contains(tile.getClass());
    }

    /** Starts the fixed-preview queue and tracks held use for ordinary construction. */
    private boolean startPinnedBuild(ItemStack stack, EntityPlayer player) {
        if (dismantling(stack) || !hasPinsHere(player)) return false;
        player.setItemInUse(stack, getMaxItemUseDuration(stack));
        if (player instanceof EntityPlayerMP server) ProjectorBuild.startPins(server, stack);
        return true;
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        IConstructable target = at(world, x, y, z);
        boolean sneaking = player.isSneaking();
        if (ProjectorCut.enabled(stack)) {
            if (player instanceof EntityPlayerMP server) {
                if (sneaking && !ProjectorCut.view(stack)
                    .hasKey("id")) ProjectorCut.scan(server, stack, target, x, y, z);
                else if (sneaking) ProjectorCut.start(server, stack);
                else ProjectorCut.pin(server, stack, anchor(x, y, z, side, hitX, hitY, hitZ));
            }
            return !world.isRemote;
        }
        // Existing-machine construction depends on the editor selection, even without available preview capacity.
        boolean canBuildExisting = !sneaking || !hasSelection(stack);
        if (target != null && !canBuildExisting && !dismantling(stack)) return false;
        if (sneaking && target == null && !legacyController(world, x, y, z) && startPinnedBuild(stack, player))
            return !world.isRemote;
        ItemStack controller = selected(stack, player);
        boolean previewSelected = controller != null && ProjectorBuild.hasPreviewCapacity(player, controller);
        boolean errors = ChannelDataAccessor.hasSubChannel(stack, StructureLibAPI.CHANNEL_SHOW_ERROR);
        if (target != null && (sneaking || errors || !previewSelected)) {
            if (sneaking) {
                if (player instanceof EntityPlayerMP server) {
                    if (ProjectorBuild.startExisting(server, stack, target, x, y, z)) return true;
                    if (dismantling(stack) || mode(stack, "projectorContinuous")) {
                        ProjectorBuild.message(server, "unsupported");
                        return true;
                    }
                } else if (target instanceof gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase<?>
                    || dismantling(stack)) return false;
            }
            NATIVE.set(true);
            try {
                return ConstructableUtility.handle(trigger(stack), player, world, x, y, z, side);
            } finally {
                NATIVE.remove();
            }
        }
        if (!dismantling(stack) && previewSelected) {
            if (player instanceof EntityPlayerMP server) {
                int reach = reach(stack);
                if (eye(player).squareDistanceTo(Vec3.createVectorHelper(x + hitX, y + hitY, z + hitZ))
                    <= reach * reach) ProjectorBuild.pin(server, stack, anchor(x, y, z, side, hitX, hitY, hitZ));
            }
            return !world.isRemote;
        }
        if (canBuildExisting && !previewSelected && !dismantling(stack)) {
            NATIVE.set(true);
            try {
                return ConstructableUtility.handle(trigger(stack), player, world, x, y, z, side);
            } finally {
                NATIVE.remove();
            }
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (getMovingObjectPositionFromPlayer(world, player, false) != null) return stack;
        if (!player.isSneaking()) {
            if (!world.isRemote) player.openGui(GTNHAdjust.instance, 0, world, player.inventory.currentItem, 0, 0);
        } else if (ProjectorCut.enabled(stack)) {
            if (player instanceof EntityPlayerMP server) ProjectorCut.start(server, stack);
        } else {
            MovingObjectPosition hit = aim(player, stack);
            if (hit == null || at(world, hit.blockX, hit.blockY, hit.blockZ) == null
                && !legacyController(world, hit.blockX, hit.blockY, hit.blockZ)) startPinnedBuild(stack, player);
        }
        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public EnumAction getItemUseAction(ItemStack stack) {
        return EnumAction.block;
    }
}
