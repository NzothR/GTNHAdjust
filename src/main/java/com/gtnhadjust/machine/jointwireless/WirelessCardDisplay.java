package com.gtnhadjust.machine.jointwireless;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import io.netty.buffer.ByteBuf;

public final class WirelessCardDisplay {

    private static final int RANGE = 128;
    private static final int MAX_NODES = 2048;
    private static final String MODE = "GTNHAdjustLinkDisplay";
    private static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel("gtnha_wireless");
    private static final ConcurrentMap<EntityPlayerMP, Integer> PENDING_TOGGLES = new ConcurrentHashMap<>();
    static volatile Snapshot latest;

    public static void register() {
        NETWORK.registerMessage(SnapshotHandler.class, Snapshot.class, 0, Side.CLIENT);
        NETWORK.registerMessage(ToggleNodesHandler.class, ToggleNodes.class, 1, Side.SERVER);
        FMLCommonHandler.instance()
            .bus()
            .register(new WirelessCardDisplay());
        if (FMLCommonHandler.instance()
            .getSide()
            .isClient()) WirelessCardOverlay.register();
    }

    static void requestToggle(int slot) {
        NETWORK.sendToServer(new ToggleNodes(slot));
    }

    static boolean showsNodes(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof JointWirelessConfigurator) || !stack.hasTagCompound())
            return false;
        byte mode = stack.getTagCompound()
            .getByte(MODE);
        // Both legacy visible modes now mean nodes only.
        return mode == 1 || mode == 2;
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING_TOGGLES.remove(event.player);
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        Integer slot = PENDING_TOGGLES.remove(player);
        ItemStack card = player.getHeldItem();
        if (card == null || !(card.getItem() instanceof JointWirelessConfigurator)) return;
        boolean toggled = slot != null && player.inventory.currentItem == slot && player.isSneaking() && !player.isDead;
        if (toggled) {
            boolean visible = !showsNodes(card);
            if (!card.hasTagCompound()) card.setTagCompound(new NBTTagCompound());
            card.getTagCompound()
                .setByte(MODE, (byte) (visible ? 2 : 0));
            player.inventory.markDirty();
            player.inventoryContainer.detectAndSendChanges();
            player.addChatMessage(
                new ChatComponentTranslation("gtnhadjust.jointwireless.card.mode." + (visible ? "nodes" : "hidden")));
        }
        if (!showsNodes(card) || !toggled && player.ticksExisted % 10 != 0) return;
        UUID network = JointWirelessConfigurator.getControllerId(card);
        if (network == null) return;
        WorldServer world = player.getServerForPlayer();
        JointWirelessWorldData data = JointWirelessWorldData.get(world);
        var controller = data == null ? null : data.find(network);
        ChunkCoordinates center = null;
        List<ChunkCoordinates> nodes = new ArrayList<>();
        if (JointWirelessConfigurator.canUseGrid(player, controller)) {
            if (controller.dimension == player.dimension && nearby(player, controller.x, controller.y, controller.z)) {
                center = new ChunkCoordinates(controller.x, controller.y, controller.z);
            }
            collectNodes(player, world, network, nodes);
        }
        NETWORK.sendTo(new Snapshot(network, player.dimension, center, nodes), player);
    }

    /** Inspect only tile entities in nearby chunks that are already loaded. */
    private static void collectNodes(EntityPlayerMP player, WorldServer world, UUID network,
        List<ChunkCoordinates> nodes) {
        int x = MathHelper.floor_double(player.posX), z = MathHelper.floor_double(player.posZ);
        var chunks = world.theChunkProviderServer;
        for (int cx = (x - RANGE) >> 4; cx <= (x + RANGE) >> 4; cx++) {
            for (int cz = (z - RANGE) >> 4; cz <= (z + RANGE) >> 4; cz++) {
                if (!chunks.chunkExists(cx, cz)) continue;
                for (TileEntity tile : chunks.provideChunk(cx, cz).chunkTileEntityMap.values()) {
                    if (!tile.isInvalid() && tile instanceof IGregTechTileEntity gt
                        && gt.getMetaTileEntity() instanceof JointEnergyHatch hatch
                        && network.equals(hatch.getControllerId())
                        && nearby(player, tile.xCoord, tile.yCoord, tile.zCoord)) {
                        nodes.add(new ChunkCoordinates(tile.xCoord, tile.yCoord, tile.zCoord));
                        if (nodes.size() == MAX_NODES) return;
                    }
                }
            }
        }
    }

    private static boolean nearby(EntityPlayer player, int x, int y, int z) {
        return player.getDistanceSq(x + 0.5, y + 0.5, z + 0.5) <= RANGE * RANGE;
    }

    public static final class ToggleNodes implements IMessage {

        private int slot;

        public ToggleNodes() {}

        ToggleNodes(int slot) {
            this.slot = slot;
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeByte(slot);
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            slot = buffer.readUnsignedByte();
        }
    }

    public static final class ToggleNodesHandler implements IMessageHandler<ToggleNodes, IMessage> {

        @Override
        public IMessage onMessage(ToggleNodes message, MessageContext context) {
            if (message.slot < 9) PENDING_TOGGLES.put(context.getServerHandler().playerEntity, message.slot);
            return null;
        }
    }

    public static final class Snapshot implements IMessage {

        UUID network;
        int dimension;
        ChunkCoordinates center;
        List<ChunkCoordinates> nodes;
        long received;

        public Snapshot() {}

        Snapshot(UUID network, int dimension, ChunkCoordinates center, List<ChunkCoordinates> nodes) {
            this.network = network;
            this.dimension = dimension;
            this.center = center;
            this.nodes = nodes;
        }

        @Override
        public void toBytes(ByteBuf buffer) {
            buffer.writeLong(network.getMostSignificantBits());
            buffer.writeLong(network.getLeastSignificantBits());
            buffer.writeInt(dimension);
            buffer.writeBoolean(center != null);
            if (center != null) writePoint(buffer, center);
            buffer.writeShort(nodes.size());
            for (ChunkCoordinates node : nodes) writePoint(buffer, node);
        }

        @Override
        public void fromBytes(ByteBuf buffer) {
            network = new UUID(buffer.readLong(), buffer.readLong());
            dimension = buffer.readInt();
            center = buffer.readBoolean() ? readPoint(buffer) : null;
            int count = buffer.readUnsignedShort();
            if (count > MAX_NODES || buffer.readableBytes() != count * 12) {
                throw new IllegalArgumentException("Invalid wireless card node count");
            }
            nodes = new ArrayList<>(count);
            for (int i = 0; i < count; i++) nodes.add(readPoint(buffer));
            received = System.nanoTime();
        }

        private static void writePoint(ByteBuf buffer, ChunkCoordinates point) {
            buffer.writeInt(point.posX);
            buffer.writeInt(point.posY);
            buffer.writeInt(point.posZ);
        }

        private static ChunkCoordinates readPoint(ByteBuf buffer) {
            return new ChunkCoordinates(buffer.readInt(), buffer.readInt(), buffer.readInt());
        }
    }

    public static final class SnapshotHandler implements IMessageHandler<Snapshot, IMessage> {

        @Override
        public IMessage onMessage(Snapshot message, MessageContext context) {
            latest = message;
            return null;
        }
    }
}
