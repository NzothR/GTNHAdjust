package com.gtnhadjust.bracelet;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S1DPacketEntityEffect;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ServerConfigurationManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.Teleporter;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.WorldEvent;

import com.github.bsideup.jabel.Desugar;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.bracelet.Bracelet.Waypoint;
import com.gtnhadjust.bracelet.BraceletNetwork.Effect;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry.TargetPoint;

public final class RiftPortals {

    static final RiftPortals INSTANCE = new RiftPortals();
    static final int ACTIVE = 0, CLOSE = 1, ARRIVAL = 2, REFRESH = 3;
    static final int VISUAL_REFRESH = 20, ARRIVAL_TICKS = 18;
    private final Map<UUID, Portal> open = new HashMap<>();
    private long time, sequence;

    /** Creates the remote entrance only if its chunk and opening are already available. */
    void open(EntityPlayerMP player, Waypoint point) {
        End source = new End(player.dimension, player.posX, player.boundingBox.minY, player.posZ, player.rotationYaw)
            .forward(3);
        End target = new End(point.dimension(), point.x(), point.y(), point.z(), point.yaw());
        if (!DimensionManager.isDimensionRegistered(target.dimension)) {
            message(player, "unavailable");
            return;
        }
        WorldServer origin = (WorldServer) player.worldObj;
        if (!source.opening(origin) || origin.rayTraceBlocks(
            Vec3.createVectorHelper(player.posX, source.y + 1.2, player.posZ),
            Vec3.createVectorHelper(source.x, source.y + 1.2, source.z)) != null) {
            message(player, "obstructed");
            return;
        }
        End remote = target.opening(DimensionManager.getWorld(target.dimension))
            && (source.dimension != target.dimension || !source.bounds()
                .intersectsWith(target.bounds())) ? target : null;
        UUID owner = player.getUniqueID();
        close(open.remove(owner));
        Portal portal = new Portal(owner, ++sequence, source, target, remote, time + GTNHAdjust.riftLifetime);
        open.put(owner, portal);
        update(portal, ACTIVE, GTNHAdjust.riftLifetime);
        debug("Opened rift {} from {} to {} (paired={})", portal.id, source, target, remote != null);
    }

    /** Advances live portals, expiring both endpoints together on owner transit or timeout. */
    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        time++;
        Iterator<Portal> iterator = open.values()
            .iterator();
        while (iterator.hasNext()) {
            Portal portal = iterator.next();
            if (time >= portal.expires || DimensionManager.getWorld(portal.source.dimension) == null
                || cross(portal, portal.source, portal.target, portal.remote != null)
                || (portal.remote != null && cross(portal, portal.remote, portal.source, true))) {
                iterator.remove();
                close(portal);
            } else if (time % VISUAL_REFRESH == 0) {
                update(portal, REFRESH, (int) (portal.expires - time));
            }
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        close(open.remove(event.player.getUniqueID()));
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload event) {
        if (event.world.isRemote) return;
        int dimension = event.world.provider.dimensionId;
        Iterator<Portal> iterator = open.values()
            .iterator();
        while (iterator.hasNext()) {
            Portal portal = iterator.next();
            if (portal.source.dimension == dimension
                || (portal.remote != null && portal.remote.dimension == dimension)) {
                iterator.remove();
                close(portal);
            }
        }
    }

    void clear() {
        open.clear();
        time = 0;
    }

    private boolean cross(Portal portal, End from, End to, boolean paired) {
        WorldServer world = DimensionManager.getWorld(from.dimension);
        if (!from.loaded(world)) return false;
        for (EntityLivingBase entity : world.getEntitiesWithinAABB(EntityLivingBase.class, from.bounds())) {
            if (!entity.isEntityAlive() || entity.ridingEntity != null
                || entity.riddenByEntity != null
                || !from.touching(entity)) continue;
            if (!transfer(entity, to, paired)) continue;
            if (!paired) broadcast(++sequence * 2, to, ARRIVAL, ARRIVAL_TICKS);
            debug("Rift {} moved {} to {}", portal.id, entity.getCommandSenderName(), to);
            if (entity.getUniqueID()
                .equals(portal.owner)) return true;
        }
        return false;
    }

    /** Loads the landing chunk during traversal and checks clearance for the actual traveler. */
    private static boolean transfer(EntityLivingBase entity, End to, boolean paired) {
        if (!DimensionManager.isDimensionRegistered(to.dimension)) return false;
        WorldServer target = MinecraftServer.getServer()
            .worldServerForDimension(to.dimension);
        if (target == null) return false;
        Set<ChunkCoordIntPair> loadedHere = new HashSet<>();
        try {
            double distance = Math.max(0.92, entity.width * 0.75 + 0.35);
            End exit = to.forward(distance);
            if (!fits(target, entity, exit, loadedHere)) {
                End back = new End(to.dimension, to.x, to.y, to.z, to.yaw + 180).forward(distance);
                if (paired && fits(target, entity, back, loadedHere)) exit = back;
                else if (!paired && fits(target, entity, to, loadedHere)) exit = to;
                else return false;
            }
            if (entity instanceof EntityPlayerMP player) {
                transferPlayer(player, target, exit);
            } else if (entity.worldObj == target) {
                entity.setPositionAndUpdate(exit.x, exit.y + entity.yOffset, exit.z);
                entity.rotationYaw = exit.yaw;
            } else {
                String type = EntityList.getEntityString(entity);
                if (type == null) return false;
                Entity copy = EntityList.createEntityByName(type, target);
                if (copy == null) return false;
                copy.copyDataFrom(entity, true);
                copy.dimension = to.dimension;
                copy.setLocationAndAngles(exit.x, exit.y, exit.z, exit.yaw, entity.rotationPitch);
                copy.motionX = copy.motionY = copy.motionZ = copy.fallDistance = 0;
                if (!target.spawnEntityInWorld(copy)) return false;
                entity.worldObj.removePlayerEntityDangerously(entity);
            }
            entity.motionX = entity.motionY = entity.motionZ = entity.fallDistance = 0;
            return true;
        } finally {
            // Unwatched landing chunks loaded for a mob or failed traversal return to vanilla's save/unload queue.
            for (ChunkCoordIntPair chunk : loadedHere) {
                if (!target.getPlayerManager()
                    .func_152621_a(chunk.chunkXPos, chunk.chunkZPos)) {
                    target.theChunkProviderServer.unloadChunksIfNotNearSpawn(chunk.chunkXPos, chunk.chunkZPos);
                }
            }
        }
    }

    private static void transferPlayer(EntityPlayerMP player, WorldServer target, End exit) {
        if (player.dimension == exit.dimension) {
            player.playerNetServerHandler.setPlayerLocation(exit.x, exit.y, exit.z, exit.yaw, player.rotationPitch);
            target.getPlayerManager()
                .updatePlayerPertinentChunks(player);
            return;
        }
        ServerConfigurationManager players = MinecraftServer.getServer()
            .getConfigurationManager();
        if (player.dimension != 1 && exit.dimension != 1) {
            players.transferPlayerToDimension(player, exit.dimension, new DirectTeleporter(target, exit));
            return;
        }

        // Forge 1.7.10 stages arrivals at the End spawn and skips the custom teleporter entirely when leaving the End.
        // Register the player at the real exit before installing the new chunk watchers and firing the dimension event.
        int previous = player.dimension;
        WorldServer origin = (WorldServer) player.worldObj;
        origin.getPlayerManager()
            .removePlayer(player);
        origin.removePlayerEntityDangerously(player);
        player.isDead = false;
        player.dimension = exit.dimension;
        player.setWorld(target);
        player.playerNetServerHandler.sendPacket(
            new S07PacketRespawn(
                exit.dimension,
                target.difficultySetting,
                target.getWorldInfo()
                    .getTerrainType(),
                player.theItemInWorldManager.getGameType()));
        player.setLocationAndAngles(exit.x, exit.y, exit.z, exit.yaw, player.rotationPitch);
        target.spawnEntityInWorld(player);
        target.getPlayerManager()
            .addPlayer(player);
        player.playerNetServerHandler.setPlayerLocation(exit.x, exit.y, exit.z, exit.yaw, player.rotationPitch);
        player.theItemInWorldManager.setWorld(target);
        players.updateTimeAndWeatherForPlayer(player, target);
        players.syncPlayerInventory(player);
        for (Object active : player.getActivePotionEffects()) {
            player.playerNetServerHandler
                .sendPacket(new S1DPacketEntityEffect(player.getEntityId(), (PotionEffect) active));
        }
        FMLCommonHandler.instance()
            .firePlayerChangedDimensionEvent(player, previous, exit.dimension);
    }

    private static boolean fits(WorldServer world, Entity entity, End end, Set<ChunkCoordIntPair> loadedHere) {
        double half = entity.width / 2.0;
        AxisAlignedBB box = AxisAlignedBB
            .getBoundingBox(end.x - half, end.y, end.z - half, end.x + half, end.y + entity.height, end.z + half);
        if (box.minY < 0 || box.maxY > world.getActualHeight()) return false;
        for (int x = MathHelper.floor_double(box.minX) >> 4; x <= MathHelper.floor_double(box.maxX) >> 4; x++) {
            for (int z = MathHelper.floor_double(box.minZ) >> 4; z <= MathHelper.floor_double(box.maxZ) >> 4; z++) {
                if (!world.theChunkProviderServer.chunkExists(x, z)) {
                    loadedHere.add(new ChunkCoordIntPair(x, z));
                    world.theChunkProviderServer.loadChunk(x, z);
                }
            }
        }
        return world.getCollidingBoundingBoxes(entity, box)
            .isEmpty();
    }

    private static void close(Portal portal) {
        if (portal == null) return;
        update(portal, CLOSE, 8);
        debug("Closed rift {}", portal.id);
    }

    private static void update(Portal portal, int kind, int ticks) {
        broadcast(portal.id * 2, portal.source, kind, ticks);
        if (portal.remote != null) broadcast(portal.id * 2 + 1, portal.remote, kind, ticks);
    }

    private static void broadcast(long id, End end, int kind, int ticks) {
        BraceletNetwork.CHANNEL
            .sendToAllAround(new Effect(id, end, kind, ticks), new TargetPoint(end.dimension, end.x, end.y, end.z, 72));
    }

    private static void message(EntityPlayerMP player, String key) {
        player.addChatMessage(new ChatComponentTranslation("gtnhadjust.rift." + key));
    }

    private static void debug(String message, Object... args) {
        if (GTNHAdjust.debug) GTNHAdjust.LOG.info(message, args);
    }

    @Desugar
    record End(int dimension, double x, double y, double z, float yaw) {

        End forward(double blocks) {
            return new End(
                dimension,
                x - Math.sin(Math.toRadians(yaw)) * blocks,
                y,
                z + Math.cos(Math.toRadians(yaw)) * blocks,
                yaw);
        }

        AxisAlignedBB bounds() {
            double angle = Math.toRadians(yaw);
            double dx = Math.abs(Math.cos(angle)) * 0.85 + Math.abs(Math.sin(angle)) * 0.17;
            double dz = Math.abs(Math.sin(angle)) * 0.85 + Math.abs(Math.cos(angle)) * 0.17;
            return AxisAlignedBB.getBoundingBox(x - dx, y, z - dz, x + dx, y + 2.55, z + dz);
        }

        boolean touching(Entity entity) {
            double angle = Math.toRadians(yaw), dx = entity.posX - x, dz = entity.posZ - z;
            return Math.abs(dx * Math.sin(angle) - dz * Math.cos(angle)) <= 0.17 + entity.width * 0.5
                && Math.abs(dx * Math.cos(angle) + dz * Math.sin(angle)) <= 0.85;
        }

        boolean loaded(WorldServer world) {
            return world != null && world.theChunkProviderServer
                .chunkExists(MathHelper.floor_double(x) >> 4, MathHelper.floor_double(z) >> 4);
        }

        boolean opening(WorldServer world) {
            if (!loaded(world)) return false;
            AxisAlignedBB box = bounds();
            for (int x = MathHelper.floor_double(box.minX) >> 4; x <= MathHelper.floor_double(box.maxX) >> 4; x++) {
                for (int z = MathHelper.floor_double(box.minZ) >> 4; z <= MathHelper.floor_double(box.maxZ) >> 4; z++) {
                    if (!world.theChunkProviderServer.chunkExists(x, z)) return false;
                }
            }
            return box.minY >= 0 && box.maxY <= world.getActualHeight()
                && world.func_147461_a(box)
                    .isEmpty();
        }
    }

    @Desugar
    private record Portal(UUID owner, long id, End source, End target, End remote, long expires) {}

    /** Supplies the exact landing position to Forge's player transfer without creating vanilla portals. */
    private static final class DirectTeleporter extends Teleporter {

        private final End exit;

        DirectTeleporter(WorldServer world, End exit) {
            super(world);
            this.exit = exit;
        }

        @Override
        public void placeInPortal(Entity entity, double x, double y, double z, float yaw) {
            entity.setLocationAndAngles(exit.x, exit.y, exit.z, exit.yaw, entity.rotationPitch);
        }
    }
}
