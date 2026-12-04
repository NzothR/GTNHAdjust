package com.gtnhadjust.projector;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import com.gtnewhorizon.structurelib.StructureLibAPI;
import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.gui.EmptyContainer;
import com.gtnhadjust.GTNHAdjust;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import gregtech.api.GregTechAPI;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.util.GTUtility;
import io.netty.buffer.ByteBuf;

public final class ProjectorRegistration implements IGuiHandler {

    static final int SELECT = 0, TOGGLE = 1, ROTATE = 2, PIN = 3, CLEAR_PIN = 4;
    static final String[] MODES = { "projectorDismantle", "projectorContinuous", "projectorReplace",
        ProjectorCut.MODE };
    private static final ConcurrentLinkedQueue<Runnable> PENDING = new ConcurrentLinkedQueue<>();
    private static SimpleNetworkWrapper channel;

    public static void register() {
        ProjectorItem item = new ProjectorItem();
        GameRegistry.registerItem(item, "better_projector");
        com.gtnewhorizon.structurelib.ChannelDescription
            .set(ProjectorItem.BUILD_SIZE, "gtnhadjust", "gtnhadjust.projector.build_size");
        com.gtnewhorizon.structurelib.ChannelDescription
            .set(ProjectorItem.LAYERS, "gtnhadjust", "gtnhadjust.projector.layers");
        com.gtnewhorizon.structurelib.ChannelDescription
            .set(ProjectorItem.BLOCKS, "gtnhadjust", "gtnhadjust.projector.blocks");
        com.gtnewhorizon.structurelib.ChannelDescription
            .set(ProjectorItem.INTERVAL, "gtnhadjust", "gtnhadjust.projector.interval");
        com.gtnewhorizon.structurelib.ChannelDescription
            .set(ProjectorItem.REACH, "gtnhadjust", "gtnhadjust.projector.reach");
        GameRegistry.addShapelessRecipe(new ItemStack(item), new ItemStack(StructureLibAPI.getDefaultHologramItem()));
        channel = NetworkRegistry.INSTANCE.newSimpleChannel("gtnha_projector");
        channel.registerMessage(Handler.class, Command.class, 0, Side.SERVER);
        channel.registerMessage(PinSnapshotHandler.class, PinSnapshot.class, 1, Side.CLIENT);
        channel.registerMessage(ChannelSettingsHandler.class, ChannelSettings.class, 2, Side.SERVER);
        ProjectorRegistration registration = new ProjectorRegistration();
        NetworkRegistry.INSTANCE.registerGuiHandler(GTNHAdjust.instance, registration);
        FMLCommonHandler.instance()
            .bus()
            .register(registration);
        FMLCommonHandler.instance()
            .bus()
            .register(new ProjectorBuild());
        ProjectorCut cut = new ProjectorCut();
        FMLCommonHandler.instance()
            .bus()
            .register(cut);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(cut);
        if (FMLCommonHandler.instance()
            .getSide()
            .isClient()) ProjectorClient.register();
    }

    static void send(int type, int value) {
        channel.sendToServer(new Command(type, value));
    }

    static void sendChannels(int slot, ItemStack stack) {
        ChannelSettings message = new ChannelSettings();
        message.slot = slot;
        ChannelDataAccessor.iterateChannelData(stack)
            .forEach(entry -> message.values.put(entry.getKey(), entry.getValue()));
        channel.sendToServer(message);
    }

    static void syncPins(EntityPlayerMP player) {
        PinSnapshot message = new PinSnapshot();
        NBTTagList pins = ProjectorBuild.pins(player);
        ProjectorBuild.prunePinLayouts(player, pins);
        message.data.setTag("pins", pins.copy());
        channel.sendTo(message, player);
    }

    static void syncCut(EntityPlayerMP player, String token, int[] geometry) {
        PinSnapshot message = new PinSnapshot();
        message.data.setString("cutToken", token);
        message.data.setIntArray("cutGeometry", geometry);
        channel.sendTo(message, player);
    }

    /** Sends identities so the receiving client can resolve modded display names and translations. */
    static void sendMissing(EntityPlayerMP player, Object material, int count) {
        NBTTagCompound missing = new NBTTagCompound();
        missing.setInteger("count", count);
        if (material instanceof GTUtility.ItemId item) {
            missing.setTag(
                "item",
                item.getItemStack()
                    .writeToNBT(new NBTTagCompound()));
        } else if (material instanceof Fluid fluid) {
            missing.setString("fluid", FluidRegistry.getFluidName(fluid));
        } else {
            missing.setString("description", (String) material);
        }
        PinSnapshot message = new PinSnapshot();
        message.data.setTag("missing", missing);
        channel.sendTo(message, player);
    }

    static ItemStack controllerStack(int id) {
        if (id < 0 || id >= GregTechAPI.METATILEENTITIES.length) return null;
        IMetaTileEntity controller = GregTechAPI.METATILEENTITIES[id];
        return controller == null ? null : controller.getStackForm(1);
    }

    @Override
    public Object getServerGuiElement(int id, EntityPlayer player, World world, int slot, int y, int z) {
        return id == 0 && player.getHeldItem() != null
            && player.getHeldItem()
                .getItem() instanceof ProjectorItem ? new EmptyContainer(player) : null;
    }

    @Override
    public Object getClientGuiElement(int id, EntityPlayer player, World world, int slot, int y, int z) {
        ItemStack stack = player.getHeldItem();
        return id == 0 && stack != null && stack.getItem() instanceof ProjectorItem
            ? ProjectorClient.screen(player, stack)
            : null;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        for (Runnable work; (work = PENDING.poll()) != null;) work.run();
    }

    private static void apply(EntityPlayerMP player, Command command) {
        ItemStack stack = player.getHeldItem();
        if (player.isDead || stack == null || !(stack.getItem() instanceof ProjectorItem)) return;
        NBTTagCompound data = ProjectorItem.data(stack);
        switch (command.type) {
            case SELECT -> {
                if (ProjectorCut.enabled(stack)) return;
                if (command.value >= 0 && ProjectorItem.controller(player, command.value) == null) return;
                ProjectorItem.selectController(stack, command.value);
            }
            case TOGGLE -> {
                if (command.value < 0 || command.value >= MODES.length) return;
                if (command.value == 3) {
                    ProjectorCut.toggle(player, stack);
                    return;
                }
                if (ProjectorCut.enabled(stack)) return;
                String key = MODES[command.value];
                data.setBoolean(key, command.value == 2 ? !ProjectorItem.replaceTiers(stack) : !data.getBoolean(key));
                if (command.value == 0) com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor
                    .unsetChannelData(stack, "dismantle");
            }
            case ROTATE -> {
                ItemStack controller = ProjectorItem.selected(stack, player);
                if (controller == null || ProjectorItem.dismantling(stack)
                    || (!ProjectorCut.enabled(stack) && !ProjectorBuild.hasPreviewCapacity(player, controller))) return;
                switch (command.value) {
                    case 0 -> data.setInteger("projectorYaw", (ProjectorItem.yaw(stack) + 1) & 3);
                    case 1 -> data.setBoolean("projectorMirror", !data.getBoolean("projectorMirror"));
                    case 2 -> data.setInteger("projectorRoll", (ProjectorItem.roll(stack) + 1) & 3);
                    case 3 -> data.setBoolean("projectorRight", !data.getBoolean("projectorRight"));
                    default -> {
                        return;
                    }
                }
            }
            case PIN -> {
                if (ProjectorItem.dismantling(stack) || ProjectorItem.selected(stack, player) == null) return;
                MovingObjectPosition hit = ProjectorItem.aim(player, stack);
                if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK)
                    if (ProjectorCut.enabled(stack)) ProjectorCut.pin(player, stack, ProjectorItem.anchor(hit));
                    else ProjectorBuild.pin(player, stack, ProjectorItem.anchor(hit));
            }
            case CLEAR_PIN -> {
                if (ProjectorCut.enabled(stack)) ProjectorCut.clear(player, stack);
                else if (!ProjectorItem.dismantling(stack)) ProjectorBuild.clearAimedPin(player, stack);
                return;
            }
            default -> {
                return;
            }
        }
        ProjectorBuild.sync(player);
    }

    public static class ChannelSettings implements IMessage {

        private final Map<String, Integer> values = new LinkedHashMap<>();
        private int slot;

        @Override
        public void fromBytes(ByteBuf buffer) {
            slot = buffer.readUnsignedByte();
            int count = ByteBufUtils.readVarShort(buffer);
            for (int i = 0; i < count; i++) {
                String key = ByteBufUtils.readUTF8String(buffer);
                int value = buffer.readInt();
                if (!key.isEmpty() && key.equals(key.toLowerCase(java.util.Locale.ROOT)) && value > 0)
                    values.put(key, value);
            }
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeByte(slot);
            ByteBufUtils.writeVarShort(buffer, values.size());
            values.forEach((key, value) -> {
                ByteBufUtils.writeUTF8String(buffer, key);
                buffer.writeInt(value);
            });
        }
    }

    public static class ChannelSettingsHandler implements IMessageHandler<ChannelSettings, IMessage> {

        @Override
        public IMessage onMessage(ChannelSettings message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            PENDING.add(() -> {
                if (player.isDead || message.slot >= 9) return;
                ItemStack stack = player.inventory.getStackInSlot(message.slot);
                if (stack == null || !(stack.getItem() instanceof ProjectorItem)) return;
                ChannelDataAccessor.wipeChannelData(stack);
                message.values.forEach((key, value) -> ChannelDataAccessor.setChannelData(stack, key, value));
                ProjectorBuild.sync(player);
            });
            return null;
        }
    }

    public static class Command implements IMessage {

        int type, value;

        public Command() {}

        Command(int type, int value) {
            this.type = type;
            this.value = value;
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            type = buffer.readUnsignedByte();
            value = buffer.readInt();
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeByte(type);
            buffer.writeInt(value);
        }
    }

    public static class PinSnapshot implements IMessage {

        private NBTTagCompound data = new NBTTagCompound();

        @Override
        public void fromBytes(ByteBuf buffer) {
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            try {
                data = CompressedStreamTools.func_152457_a(bytes, new NBTSizeTracker(16 * 1024 * 1024));
            } catch (IOException error) {
                throw new IllegalStateException("Cannot read projector previews", error);
            }
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            try {
                buffer.writeBytes(CompressedStreamTools.compress(data));
            } catch (IOException error) {
                throw new IllegalStateException("Cannot send projector previews", error);
            }
        }
    }

    public static class PinSnapshotHandler implements IMessageHandler<PinSnapshot, IMessage> {

        @Override
        public IMessage onMessage(PinSnapshot message, MessageContext context) {
            if (message.data.hasKey("missing")) ProjectorClient.receiveMissing(message.data.getCompoundTag("missing"));
            else if (message.data.hasKey("cutToken"))
                ProjectorClient.receiveCut(message.data.getString("cutToken"), message.data.getIntArray("cutGeometry"));
            else ProjectorClient.receivePins(message.data.getTagList("pins", 10));
            return null;
        }
    }

    public static class Handler implements IMessageHandler<Command, IMessage> {

        @Override
        public IMessage onMessage(Command message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            PENDING.add(() -> {
                try {
                    apply(player, message);
                } catch (RuntimeException error) {
                    GTNHAdjust.LOG.warn("Projector input failed", error);
                }
            });
            return null;
        }
    }
}
