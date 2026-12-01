package com.gtnhadjust.bracelet;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.oredict.ShapedOreRecipe;

import com.gtnhadjust.bracelet.Bracelet.Waypoint;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;

public final class BraceletNetwork {

    static final int SAVE = 0, OPEN = 1, FAVORITE = 2, DELETE = 3, QUICK = 4, RENAME = 5, MOVE_BEFORE = 6,
        MOVE_AFTER = 7;
    private static final ConcurrentLinkedQueue<Runnable> PENDING = new ConcurrentLinkedQueue<>();
    static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("gtnha_rift");

    /** Registers the item, recipe, and transient portal lifecycle on their respective sides. */
    public static void register() {
        Bracelet bracelet = new Bracelet();
        GameRegistry.registerItem(bracelet, "rift_bracelet");
        GameRegistry.addRecipe(
            new ShapedOreRecipe(new ItemStack(bracelet), "SSS", "SLS", "SSS", 'S', "plateSteel", 'L', "logWood"));
        CHANNEL.registerMessage(RequestHandler.class, Request.class, 0, Side.SERVER);
        CHANNEL.registerMessage(EffectHandler.class, Effect.class, 1, Side.CLIENT);
        BraceletNetwork network = new BraceletNetwork();
        FMLCommonHandler.instance()
            .bus()
            .register(network);
        FMLCommonHandler.instance()
            .bus()
            .register(RiftPortals.INSTANCE);
        MinecraftForge.EVENT_BUS.register(RiftPortals.INSTANCE);
        if (FMLCommonHandler.instance()
            .getSide()
            .isClient()) BraceletClient.register();
    }

    /** Applies client requests on the server thread before checking portal crossings. */
    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        for (Runnable work; (work = PENDING.poll()) != null;) work.run();
    }

    public static void stop() {
        PENDING.clear();
        RiftPortals.INSTANCE.clear();
    }

    private static void apply(EntityPlayerMP player, Request request) {
        if (player.isDead || !player.playerNetServerHandler.netManager.isChannelOpen()
            || player.inventory.currentItem != request.slot) return;
        ItemStack stack = player.getHeldItem();
        if (stack == null || !(stack.getItem() instanceof Bracelet)) return;
        List<Waypoint> points = Bracelet.points(stack);
        String favorite = Bracelet.data(stack)
            .getString("Favorite");
        String id = request.action == QUICK ? favorite : request.id;
        Waypoint point = points.stream()
            .filter(
                p -> p.id()
                    .equals(id))
            .findFirst()
            .orElse(null);
        String name = request.name.replaceAll("[\\p{Cntrl}§]", "")
            .trim();
        if (request.action == SAVE || request.action == RENAME) {
            if (name.isEmpty() || name.length() > 40) return;
        }
        switch (request.action) {
            case SAVE -> {
                if (points.size() >= 128) {
                    player.addChatMessage(new ChatComponentTranslation("gtnhadjust.rift.limit"));
                    return;
                }
                points.add(
                    new Waypoint(
                        UUID.randomUUID()
                            .toString(),
                        name,
                        player.dimension,
                        player.posX,
                        player.boundingBox.minY,
                        player.posZ,
                        player.rotationYaw));
            }
            case OPEN, QUICK -> {
                if (point != null) RiftPortals.INSTANCE.open(player, point);
                else if (request.action == QUICK)
                    player.addChatMessage(new ChatComponentTranslation("gtnhadjust.rift.no_favorite"));
                return;
            }
            case FAVORITE -> {
                if (point == null) return;
                favorite = id.equals(favorite) ? "" : id;
            }
            case DELETE -> {
                if (point == null) return;
                points.remove(point);
                if (id.equals(favorite)) favorite = "";
            }
            case RENAME -> {
                if (point == null) return;
                points.set(
                    points.indexOf(point),
                    new Waypoint(id, name, point.dimension(), point.x(), point.y(), point.z(), point.yaw()));
            }
            case MOVE_BEFORE, MOVE_AFTER -> {
                if (point == null || id.equals(request.name)) return;
                Waypoint anchor = points.stream()
                    .filter(
                        p -> p.id()
                            .equals(request.name))
                    .findFirst()
                    .orElse(null);
                if (anchor == null) return;
                points.remove(point);
                points.add(points.indexOf(anchor) + (request.action == MOVE_AFTER ? 1 : 0), point);
            }
            default -> {
                return;
            }
        }
        Bracelet.store(stack, points, favorite);
        player.inventory.markDirty();
        player.inventoryContainer.detectAndSendChanges();
    }

    public static final class Request implements IMessage {

        int action, slot;
        String id, name;

        public Request() {}

        Request(int action, int slot, String id, String name) {
            this.action = action;
            this.slot = slot;
            this.id = id;
            this.name = name;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeByte(action)
                .writeByte(slot);
            ByteBufUtils.writeUTF8String(buf, id);
            ByteBufUtils.writeUTF8String(buf, name);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            action = buf.readUnsignedByte();
            slot = buf.readUnsignedByte();
            id = ByteBufUtils.readUTF8String(buf);
            name = ByteBufUtils.readUTF8String(buf);
        }
    }

    public static final class RequestHandler implements IMessageHandler<Request, IMessage> {

        @Override
        public IMessage onMessage(Request message, MessageContext context) {
            EntityPlayerMP player = context.getServerHandler().playerEntity;
            PENDING.add(() -> apply(player, message));
            return null;
        }
    }

    public static final class Effect implements IMessage {

        long id;
        int dimension, kind, ticks;
        double x, y, z;
        float yaw;

        public Effect() {}

        Effect(long id, RiftPortals.End end, int kind, int ticks) {
            this.id = id;
            dimension = end.dimension();
            x = end.x();
            y = end.y();
            z = end.z();
            yaw = end.yaw();
            this.kind = kind;
            this.ticks = ticks;
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(id)
                .writeInt(dimension)
                .writeByte(kind)
                .writeInt(ticks)
                .writeDouble(x)
                .writeDouble(y)
                .writeDouble(z)
                .writeFloat(yaw);
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            id = buf.readLong();
            dimension = buf.readInt();
            kind = buf.readUnsignedByte();
            ticks = buf.readInt();
            x = buf.readDouble();
            y = buf.readDouble();
            z = buf.readDouble();
            yaw = buf.readFloat();
        }
    }

    public static final class EffectHandler implements IMessageHandler<Effect, IMessage> {

        @Override
        public IMessage onMessage(Effect message, MessageContext context) {
            BraceletClient.receive(message, context.getClientHandler());
            return null;
        }
    }
}
