package com.gtnhadjust.projector;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import com.gtnewhorizon.structurelib.StructureLibAPI;
import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.alignment.constructable.IConstructable;
import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IItemSource;
import com.gtnewhorizon.structurelib.structure.IStructureElement.BlocksToPlace;
import com.gtnewhorizon.structurelib.structure.IStructureElement.PlaceResult;
import com.gtnewhorizon.structurelib.structure.StructureUtility;
import com.gtnewhorizon.structurelib.util.ItemStackPredicate.NBTMode;
import com.gtnhadjust.GTNHAdjust;
import com.gtnhadjust.projector.ProjectorBlueprint.Cell;
import com.gtnhadjust.structurelib.AeAutoPlaceItemSource;
import com.gtnhadjust.structurelib.HologramFluidPlacement;
import com.gtnhadjust.structurelib.HologramReplacement;
import com.gtnhadjust.structurelib.HologramReplacementContext;
import com.gtnhadjust.structurelib.ProjectorDismantle;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEHatchMuffler;
import gregtech.api.util.GTUtility;
import gregtech.common.blocks.ItemMachines;
import gregtech.common.misc.GTStructureChannels;

public final class ProjectorBuild {

    private static final Map<EntityPlayerMP, Job> JOBS = new WeakHashMap<>();
    private static final Map<EntityPlayerMP, Long> LAST_BATCH = new WeakHashMap<>();
    private static final Map<UUID, NBTTagList> SERVER_PINS = new HashMap<>();
    private static final Map<UUID, Map<NBTTagCompound, CachedPin>> PIN_LAYOUTS = new HashMap<>();

    private static final class CachedPin {

        final ProjectorBlueprint blueprint;
        final ProjectorBlueprint.Layout layout;

        CachedPin(ProjectorBlueprint blueprint, ProjectorBlueprint.Layout layout) {
            this.blueprint = blueprint;
            this.layout = layout;
        }
    }

    private static final Map<EntityPlayer, NBTTagList> CLIENT_PINS = new WeakHashMap<>();

    // Zero means timing is disabled. Durations are wall-clock time on the server thread.
    private static long timingStart() {
        return GTNHAdjust.projectorBuildTiming ? System.nanoTime() : 0;
    }

    private static long elapsed(long start) {
        return start == 0 ? 0 : System.nanoTime() - start;
    }

    private static double millis(long nanos) {
        return nanos / 1_000_000.0;
    }

    private static void logStage(World world, ChunkCoordinates controller, String stage, long start) {
        if (start == 0) return;
        GTNHAdjust.LOG.info(
            "Projector timing stage={} dim={} controller={} tick={} ms={}",
            stage,
            world.provider.dimensionId,
            controller,
            world.getTotalWorldTime(),
            millis(elapsed(start)));
    }

    static NBTTagList pins(EntityPlayer player) {
        if (player.worldObj.isRemote) return CLIENT_PINS.computeIfAbsent(player, ignored -> new NBTTagList());
        return SERVER_PINS.computeIfAbsent(player.getUniqueID(), ignored -> new NBTTagList());
    }

    static void replaceClientPins(EntityPlayer player, NBTTagList pins) {
        CLIENT_PINS.put(player, pins);
    }

    @SubscribeEvent
    public void onLogout(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player instanceof EntityPlayerMP player) endJob(player);
        SERVER_PINS.remove(event.player.getUniqueID());
        PIN_LAYOUTS.remove(event.player.getUniqueID());
    }

    @SubscribeEvent
    public void onChangeDimension(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player instanceof EntityPlayerMP player) ProjectorRegistration.syncPins(player);
    }

    @SubscribeEvent
    public void onRespawn(cpw.mods.fml.common.gameevent.PlayerEvent.PlayerRespawnEvent event) {
        if (event.player instanceof EntityPlayerMP player) ProjectorRegistration.syncPins(player);
    }

    static void pin(EntityPlayerMP player, ItemStack stack, ChunkCoordinates anchor) {
        if (JOBS.containsKey(player) || ProjectorItem.dismantling(stack)) return;
        ItemStack controller = ProjectorItem.selected(stack, player);
        if (controller == null || anchor.posY < 0 || anchor.posY > player.worldObj.getHeight()) return;
        ItemStack trigger = ProjectorItem.trigger(stack);
        ProjectorBlueprint blueprint = ProjectorBlueprint.read(controller, trigger);
        if (blueprint == null) {
            message(player, "unsupported");
            return;
        }
        NBTTagList pins = pins(player);
        int count = 0;
        for (int i = 0; i < pins.tagCount(); i++) {
            NBTTagCompound pin = pins.getCompoundTagAt(i);
            if (pin.getInteger("dim") == player.dimension && pin.getInteger("x") == anchor.posX
                && pin.getInteger("y") == anchor.posY
                && pin.getInteger("z") == anchor.posZ) {
                if (player.isSneaking()) {
                    pins.removeTag(i);
                    ProjectorRegistration.syncPins(player);
                }
                return;
            }
            if (pin.getInteger("id") == controller.getItemDamage() && !pin.getBoolean("controllerPlaced")) count++;
        }
        if (player.isSneaking()) return;
        int available = ProjectorItem.count(player, controller);
        if (count >= available) {
            message(player, "controllers");
            return;
        }
        NBTTagCompound pin = new NBTTagCompound();
        pin.setInteger("x", anchor.posX);
        pin.setInteger("y", anchor.posY);
        pin.setInteger("z", anchor.posZ);
        pin.setInteger("dim", player.dimension);
        pin.setInteger("id", controller.getItemDamage());
        int viewer = ProjectorItem.facingPlayer(player, anchor);
        pin.setInteger("viewer", viewer);
        pin.setInteger("rotation", (viewer + ProjectorItem.yaw(stack)) & 3);
        pin.setInteger("roll", ProjectorItem.roll(stack));
        pin.setInteger("corner", ProjectorItem.mode(stack, "projectorRight") ? 1 : 0);
        pin.setBoolean("mirror", ProjectorItem.mode(stack, "projectorMirror"));
        pin.setTag("trigger", trigger.getTagCompound());
        pins.appendTag(pin);
        cachedPins(player).put(pin, new CachedPin(blueprint, layout(blueprint, pin)));

        if (count + 1 == available) ProjectorItem.selectController(stack, -1);
        ProjectorRegistration.syncPins(player);
        sync(player);
    }

    private static Map<NBTTagCompound, CachedPin> cachedPins(EntityPlayerMP player) {
        return PIN_LAYOUTS.computeIfAbsent(player.getUniqueID(), ignored -> new IdentityHashMap<>());
    }

    /** Releases cached layouts as pins are removed, including when cut mode clears all pins. */
    static void prunePinLayouts(EntityPlayerMP player, NBTTagList pins) {
        Map<NBTTagCompound, CachedPin> cached = PIN_LAYOUTS.get(player.getUniqueID());
        if (cached == null) return;
        Set<NBTTagCompound> live = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < pins.tagCount(); i++) live.add(pins.getCompoundTagAt(i));
        cached.keySet()
            .retainAll(live);
    }

    private static ProjectorBlueprint.Layout layout(ProjectorBlueprint blueprint, NBTTagCompound pin) {
        return blueprint.layout(
            pin.getInteger("x"),
            pin.getInteger("y"),
            pin.getInteger("z"),
            pin.getInteger("rotation"),
            pin.getBoolean("mirror"),
            pin.getInteger("corner"),
            pin.hasKey("viewer") ? pin.getInteger("viewer") : pin.getInteger("rotation"),
            pin.getInteger("roll"),
            pin.hasKey("viewer"));
    }

    static int aimedPin(net.minecraft.entity.player.EntityPlayer player, ItemStack stack) {
        var eye = ProjectorItem.eye(player);
        var look = player.getLookVec();
        int reach = ProjectorItem.reach(stack);
        var end = eye.addVector(look.xCoord * reach, look.yCoord * reach, look.zCoord * reach);
        var obstruction = ProjectorItem.aim(player, stack);
        double best = obstruction == null ? reach * reach : eye.squareDistanceTo(obstruction.hitVec) + 0.001;
        int selected = -1;
        NBTTagList pins = pins(player);
        for (int i = 0; i < pins.tagCount(); i++) {
            NBTTagCompound pin = pins.getCompoundTagAt(i);
            if (pin.getInteger("dim") != player.dimension) continue;
            CachedPin cached = player instanceof EntityPlayerMP server ? cachedPins(server).get(pin) : null;
            ProjectorBlueprint.Layout layout;
            if (cached != null) layout = cached.layout;
            else {
                var blueprint = ProjectorBlueprint
                    .read(ProjectorRegistration.controllerStack(pin.getInteger("id")), pinTrigger(stack, pin));
                if (blueprint == null) continue;
                layout = layout(blueprint, pin);
            }
            var min = layout.min();
            var max = layout.max();
            var box = net.minecraft.util.AxisAlignedBB
                .getBoundingBox(min.posX, min.posY, min.posZ, max.posX + 1, max.posY + 1, max.posZ + 1);
            var hit = box.calculateIntercept(eye, end);
            double distance = box.isVecInside(eye) ? 0
                : hit == null ? Double.POSITIVE_INFINITY : eye.squareDistanceTo(hit.hitVec);
            if (distance >= best) continue;
            best = distance;
            selected = i;
        }
        return selected;
    }

    static void clearAimedPin(EntityPlayerMP player, ItemStack stack) {
        int index = aimedPin(player, stack);
        if (index < 0) return;
        NBTTagCompound removed = (NBTTagCompound) pins(player).removeTag(index);
        Job job = JOBS.get(player);
        if (job != null) {
            job.plans.removeIf(plan -> {
                if (plan.pin != removed) return false;
                for (SharedCell group : plan.shared.values()) {
                    group.placements.removeIf(part -> part.plan == plan);
                    if (group.placements.size() == 1) {
                        Placement remaining = group.placements.get(0);
                        remaining.plan.shared.remove(remaining.cell);
                        if (group.item != null) remaining.plan.reserved.put(remaining.cell, group.item);
                    }
                }
                return true;
            });
            if (job.plans.stream()
                .allMatch(Plan::done)) endJob(player);
        }
        ProjectorRegistration.syncPins(player);
    }

    static void startPins(EntityPlayerMP player, ItemStack stack) {
        Job current = JOBS.get(player);
        if (current != null) {
            if (current.stack != stack || current.existing
                || current.dimension != player.dimension
                || current.plans.stream()
                    .noneMatch(plan -> plan.materialWait != null))
                return;
            endJob(player);
        }
        List<Plan> plans = new ArrayList<>();
        NBTTagList pins = pins(player);
        for (int i = 0; i < pins.tagCount(); i++) {
            NBTTagCompound pin = pins.getCompoundTagAt(i);
            if (pin.getInteger("dim") != player.dimension) continue;
            ItemStack trigger = pinTrigger(stack, pin);
            long layoutStart = timingStart();
            CachedPin cached = cachedPins(player).get(pin);
            if (cached == null) {
                ItemStack controller = ProjectorItem.controller(player, pin.getInteger("id"));
                if (controller == null) controller = ProjectorRegistration.controllerStack(pin.getInteger("id"));
                ProjectorBlueprint blueprint = ProjectorBlueprint.read(controller, trigger);
                if (blueprint == null) {
                    message(player, "unsupported");
                    return;
                }
                cached = new CachedPin(blueprint, layout(blueprint, pin));
                cachedPins(player).put(pin, cached);
                logStage(player.worldObj, cached.layout.controller(), "pinnedLayout", layoutStart);
            } else {
                logStage(player.worldObj, cached.layout.controller(), "pinnedLayoutCacheHit", layoutStart);
            }
            var layout = cached.layout;
            plans.add(
                new Plan(
                    cached.blueprint,
                    new ArrayList<>(layout.cells()),
                    trigger,
                    layout.controller(),
                    layout.facing(),
                    pin,
                    false));
        }
        if (!plans.isEmpty()) start(player, stack, plans, false);
    }

    static ItemStack pinTrigger(ItemStack stack, NBTTagCompound pin) {
        ItemStack copy = new ItemStack(stack.getItem());
        copy.setTagCompound(
            (NBTTagCompound) pin.getCompoundTag("trigger")
                .copy());
        return ProjectorItem.trigger(copy);
    }

    static boolean startExisting(EntityPlayerMP player, ItemStack stack, IConstructable target, int x, int y, int z) {
        if (!(target instanceof MTEEnhancedMultiBlockBase<?>machine)) {
            return false;
        }
        if (JOBS.containsKey(player) || !ready(player, stack)) return true;
        if (machine.getBaseMetaTileEntity()
            .isActive()) {
            message(player, "active");
            return true;
        }
        ItemStack trigger = ProjectorItem.trigger(stack);
        ChunkCoordinates controller = new ChunkCoordinates(x, y, z);
        try {
            long layoutStart = timingStart();
            ProjectorBlueprint blueprint = ProjectorBlueprint.readPlaced(machine, trigger);
            if (blueprint == null) {
                return false;
            }
            ExtendedFacing facing = machine.getExtendedFacing();
            boolean dismantle = ProjectorItem.dismantling(stack);
            logStage(player.worldObj, controller, "existingBlueprint", layoutStart);
            if (!dismantle) {
                long hatchStart = timingStart();
                blueprint.rememberInstalledHatches(machine);
                logStage(player.worldObj, controller, "installedHatches", hatchStart);
            }
            layoutStart = timingStart();
            Plan plan = new Plan(
                blueprint,
                blueprint.placedCells(x, y, z, facing),
                trigger,
                controller,
                facing,
                null,
                dismantle);
            logStage(player.worldObj, controller, "existingLayout", layoutStart);
            start(player, stack, java.util.Collections.singletonList(plan), true);
        } catch (RuntimeException error) {
            fail(player, error);
        }
        return true;
    }

    static boolean busy(EntityPlayerMP player) {
        return JOBS.containsKey(player);
    }

    static boolean hasPreviewCapacity(EntityPlayer player, ItemStack controller) {
        int remaining = ProjectorItem.count(player, controller);
        NBTTagList pins = pins(player);
        for (int i = 0; i < pins.tagCount(); i++) {
            NBTTagCompound pin = pins.getCompoundTagAt(i);
            if (pin.getInteger("id") == controller.getItemDamage() && !pin.getBoolean("controllerPlaced")) remaining--;
        }
        return remaining > 0;
    }

    private static void start(EntityPlayerMP player, ItemStack stack, List<Plan> plans, boolean existing) {
        boolean continuous = ProjectorItem.mode(stack, "projectorContinuous");
        Job job = new Job(stack, player.dimension, plans, continuous, existing);
        try {
            boolean creative = player.capabilities.isCreativeMode;
            long sharedStart = timingStart();
            boolean shared = findSharedCells(plans);
            logStage(player.worldObj, plans.get(0).controller, "sharedCells", sharedStart);
            boolean checkMaterials = continuous && !creative;
            boolean checkAll = checkMaterials || creative && !existing;
            if (!plans.get(0).dismantle && (shared || checkAll)) {
                long preflightStart = timingStart();
                String result = preflight(player, plans, checkMaterials, checkAll);
                logStage(player.worldObj, plans.get(0).controller, "preflight", preflightStart);
                if (result != null) {
                    if (!result.isEmpty()) message(player, result);
                    return;
                }
            }
            endJob(player);
            JOBS.put(player, job);
            if (ready(player, stack)) tick(player, job);
        } catch (RuntimeException error) {
            if (JOBS.get(player) == job) endJob(player);
            fail(player, error);
        }
    }

    /** Index only shared placement positions so an ordinary plan can keep its existing build path. */
    private static boolean findSharedCells(List<Plan> plans) {
        if (plans.size() < 2) return false;
        Map<ChunkCoordinates, Placement> first = new HashMap<>();
        boolean shared = false;
        for (Plan plan : plans) {
            for (Cell cell : plan.cells) {
                Placement placement = new Placement(plan, cell);
                Placement previous = first.putIfAbsent(cell.offset(), placement);
                if (previous == null) continue;
                SharedCell group = previous.plan.shared
                    .computeIfAbsent(previous.cell, ignored -> new SharedCell(previous));
                group.placements.add(placement);
                plan.shared.put(cell, group);
                shared = true;
            }
        }
        for (Plan plan : plans) {
            for (ChunkCoordinates air : plan.blueprint.requiredAir(plan.controller, plan.facing)) {
                Placement other = first.get(air);
                if (other == null || other.plan == plan) continue;
                other.plan.shared.computeIfAbsent(other.cell, ignored -> new SharedCell(other)).requiresAir = true;
                shared = true;
            }
        }
        return shared;
    }

    private static String preflight(EntityPlayerMP player, List<Plan> plans, boolean checkMaterials, boolean checkAll) {
        IItemSource source = source(player);
        AutoPlaceEnvironment env = environment(player, source);
        Map<GTUtility.ItemId, Integer> itemCounts = new HashMap<>();
        IItemSource inventory = IItemSource.fromPlayer(player);
        Map<Fluid, Integer> fluidCounts = new HashMap<>();
        Map<Object, Integer> missing = new java.util.LinkedHashMap<>();
        // Controllers can only come from the player. Set aside their stock before allocating flexible body positions.
        boolean shortfall = checkMaterials && !reserveControllers(player, plans, env, inventory, itemCounts, missing);
        for (Plan plan : plans) {
            for (Cell cell : plan.cells) {
                SharedCell shared = plan.shared.get(cell);
                if (shared == null && !checkAll || shared != null && shared.placements.get(0).cell != cell) continue;
                ChunkCoordinates p = cell.offset();
                if (!player.worldObj.blockExists(p.posX, p.posY, p.posZ)) return positionFailure(
                    player,
                    p,
                    p.posY < 0 || p.posY >= player.worldObj.getHeight() ? "outside_height" : "unloaded");
                if (shared != null) {
                    if (shared.requiresAir || shared.placements.stream()
                        .anyMatch(part -> part.cell.element() == null)) return positionFailure(player, p, "overlap");
                    if (shared.accepts(player.worldObj)) continue;
                    shared.needsPlacement = true;
                    if (shared.placements.stream()
                        .anyMatch(part -> part.plan.accepts(part.cell, player.worldObj)))
                        return positionFailure(player, p, "overlap");
                } else if (plan.alreadyPlaced(cell, player, env)) continue;
                if (!canEdit(player, p, plan.trigger)) return positionFailure(player, p, "protected");
                Fluid fluid = requiredFluid(plan.blueprint, cell, player.worldObj, plan.trigger, env);
                ItemStack tierTarget = null;
                if (!replaceable(player, p, fluid)) {
                    tierTarget = plan.replacementTarget(cell, player, env);
                    if (tierTarget == null) return positionFailure(player, p, "blocked");
                }
                if (fluid == net.minecraftforge.fluids.FluidRegistry.WATER && player.worldObj.provider.isHellWorld)
                    return positionFailure(player, p, "fluid_dimension");
                if (shared != null) {
                    for (Placement part : shared.placements) {
                        if (requiredFluid(part.plan.blueprint, part.cell, player.worldObj, part.plan.trigger, env)
                            != fluid
                            || !replaceable(player, p, fluid) && !part.plan.canReplaceTier(part.cell, player, env))
                            return positionFailure(player, p, "overlap");
                    }
                } else if (!checkMaterials) continue;
                if (cell.element() == null) continue;
                if (fluid != null) {
                    if (!checkMaterials) continue;
                    int remaining = fluidCounts.computeIfAbsent(
                        fluid,
                        f -> ProjectorFluids.available(player, new FluidStack(f, 1000), Integer.MAX_VALUE));
                    if (remaining < 1000) {
                        shortfall = true;
                        missing.merge(fluid, 1, Integer::sum);
                    } else fluidCounts.put(fluid, remaining - 1000);
                    continue;
                }
                BlocksToPlace choices = shared == null && tierTarget != null ? BlocksToPlace.create(tierTarget)
                    : plan.blueprint.choices(cell, player.worldObj, plan.trigger, env);
                if (choices == null) return "unsupported";
                Iterable<ItemStack> variants = choices.getStacks();
                if (shared != null) {
                    List<ItemStack> common = shared.commonChoices(player.worldObj, env, source, choices);
                    if (common.isEmpty()) return positionFailure(player, p, "overlap");
                    variants = common;
                } else if (variants == null || !variants.iterator()
                    .hasNext())
                    variants = source.take(choices.getPredicate(), true, Integer.MAX_VALUE)
                        .keySet();
                boolean reserved = false;
                for (ItemStack variant : preferHigherMufflers(variants)) {
                    if (variant == null || !(variant.getItem() instanceof ItemBlock)) continue;
                    if (!checkMaterials) {
                        if (shared.item == null) shared.item = variant;
                        if (player.capabilities.isCreativeMode
                            || source.takeOne(candidate -> same(candidate, variant), true) != null) {
                            shared.item = variant;
                            break;
                        }
                        continue;
                    }
                    GTUtility.ItemId key = GTUtility.ItemId.create(variant);
                    int remaining = itemCounts
                        .computeIfAbsent(key, ignored -> count(source, candidate -> same(candidate, variant)));
                    if (remaining <= 0) continue;
                    itemCounts.put(key, remaining - 1);
                    if (shared == null) plan.reserved.put(cell, variant);
                    else shared.item = variant;
                    reserved = true;
                    break;
                }
                if (checkMaterials && !reserved) {
                    shortfall = true;
                    Object material = missingMaterial(plan, cell, shared == null ? choices.getStacks() : variants);
                    if (material != null) missing.merge(material, 1, Integer::sum);
                }
            }
        }
        for (var entry : missing.entrySet())
            ProjectorRegistration.sendMissing(player, entry.getKey(), entry.getValue());
        return shortfall ? "materials" : null;
    }

    private static boolean reserveControllers(EntityPlayerMP player, List<Plan> plans, AutoPlaceEnvironment env,
        IItemSource inventory, Map<GTUtility.ItemId, Integer> itemCounts, Map<Object, Integer> missing) {
        Map<GTUtility.ItemId, Integer> carriedCounts = new HashMap<>();
        boolean sufficient = true;
        for (Plan plan : plans) {
            if (plan.pin == null) continue;
            for (Cell cell : plan.cells) {
                if (cell.element() != null) continue;
                ChunkCoordinates p = cell.offset();
                if (!player.worldObj.blockExists(p.posX, p.posY, p.posZ) || plan.accepts(cell, player.worldObj)) break;
                ItemStack stack = ProjectorBlueprint
                    .first(plan.blueprint.choices(cell, player.worldObj, plan.trigger, env));
                GTUtility.ItemId key = GTUtility.ItemId.create(stack);
                int carried = carriedCounts
                    .computeIfAbsent(key, ignored -> count(inventory, item -> same(item, stack)));
                if (carried <= 0) {
                    missing.merge(key, 1, Integer::sum);
                    sufficient = false;
                } else {
                    carriedCounts.put(key, carried - 1);
                    itemCounts.compute(
                        key,
                        (ignored, total) -> (total == null ? count(env.getSource(), item -> same(item, stack)) : total)
                            - 1);
                }
                break;
            }
        }
        return sufficient;
    }

    private static int mufflerTier(ItemStack item) {
        return item != null && item.getItem() instanceof ItemMachines
            && ItemMachines.getMetaTileEntity(item) instanceof MTEHatchMuffler muffler ? muffler.getTierForStructure()
                : -1;
    }

    /** Sorts the muffler alternatives without changing the order of different material categories. */
    private static List<ItemStack> preferHigherMufflers(Iterable<ItemStack> variants) {
        List<ItemStack> ordered = new ArrayList<>();
        List<ItemStack> mufflers = new ArrayList<>();
        for (ItemStack item : variants) {
            ordered.add(item);
            if (mufflerTier(item) >= 0) mufflers.add(item);
        }
        mufflers.sort(
            Comparator.comparingInt(ProjectorBuild::mufflerTier)
                .reversed());
        int next = 0;
        for (int i = 0; i < ordered.size(); i++) {
            if (mufflerTier(ordered.get(i)) >= 0) ordered.set(i, mufflers.get(next++));
        }
        return ordered;
    }

    private static final Set<String> ORDINARY_HATCHES = new HashSet<>(
        java.util.Arrays.asList(
            "MTEHatchInput",
            "MTEHatchOutput",
            "MTEHatchInputBus",
            "MTEHatchOutputBus",
            "MTEHatchEnergy",
            "MTEHatchDynamo",
            "MTEHatchMaintenance"));

    private static Object missingMaterial(Plan plan, Cell cell, Iterable<ItemStack> choices) {
        boolean ordinary = false;
        if (choices != null) for (ItemStack item : choices) {
            if (item == null || !(item.getItem() instanceof ItemBlock)) continue;
            if (item.getItem() instanceof gregtech.common.blocks.ItemMachines) {
                var meta = gregtech.common.blocks.ItemMachines.getMetaTileEntity(item);
                if (meta != null && ORDINARY_HATCHES.contains(
                    meta.getClass()
                        .getSimpleName())) {
                    ordinary = true;
                    continue;
                }
            }
            return GTUtility.ItemId.create(item);
        }
        if (ordinary || cell.element() == null) return null;
        var descriptions = cell.element()
            .getDescription(plan.blueprint.probe());
        return descriptions == null || descriptions.isEmpty() ? null : descriptions.get(0);
    }

    private static int count(IItemSource source, Predicate<ItemStack> predicate) {
        return source.take(predicate, true, Integer.MAX_VALUE)
            .values()
            .stream()
            .mapToInt(Integer::intValue)
            .sum();
    }

    static IItemSource source(EntityPlayerMP player) {
        IItemSource inventory = IItemSource.fromPlayer(player);
        return Loader.isModLoaded("appliedenergistics2") ? AeAutoPlaceItemSource.wrap(inventory, player) : inventory;
    }

    private static AutoPlaceEnvironment environment(EntityPlayerMP player, IItemSource source) {
        return AutoPlaceEnvironment
            .fromLegacy(source, player, message -> { if (GTNHAdjust.debug) player.addChatMessage(message); });
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first.isItemEqual(second) && ItemStack.areItemStackTagsEqual(first, second);
    }

    private static boolean canEdit(EntityPlayerMP player, ChunkCoordinates p, ItemStack trigger) {
        World world = player.worldObj;
        return world.blockExists(p.posX, p.posY, p.posZ) && world.canMineBlock(player, p.posX, p.posY, p.posZ)
            && player.canPlayerEdit(p.posX, p.posY, p.posZ, ForgeDirection.UP.ordinal(), trigger);
    }

    private static String positionFailure(EntityPlayerMP player, ChunkCoordinates p, String key) {
        player.addChatMessage(new ChatComponentTranslation("gtnhadjust.projector." + key, p.posX, p.posY, p.posZ));
        return "";
    }

    private static Fluid requiredFluid(ProjectorBlueprint blueprint, Cell cell, World world, ItemStack trigger,
        AutoPlaceEnvironment env) {
        if (cell.element() == null) return null;
        ChunkCoordinates p = cell.offset();
        return HologramFluidPlacement
            .fluid(cell.element(), blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, cell.environment(env));
    }

    private static boolean replaceable(EntityPlayer player, ChunkCoordinates p, Fluid wanted) {
        World world = player.worldObj;
        if (world.isAirBlock(p.posX, p.posY, p.posZ)) return true;
        if (world.getTileEntity(p.posX, p.posY, p.posZ) != null) return false;
        return StructureLibAPI.isBlockTriviallyReplaceable(world, p.posX, p.posY, p.posZ, player)
            || wanted != null && ProjectorFluids.of(world.getBlock(p.posX, p.posY, p.posZ)) == wanted;
    }

    static boolean obstructed(ProjectorBlueprint blueprint, Cell cell, ExtendedFacing facing, EntityPlayer player,
        ItemStack trigger, AutoPlaceEnvironment env) {
        World world = player.worldObj;
        ChunkCoordinates p = cell.offset();
        if (!world.blockExists(p.posX, p.posY, p.posZ) || world.isAirBlock(p.posX, p.posY, p.posZ)) return false;
        return !blueprint.accepts(cell, world, trigger, facing)
            && !replaceable(player, p, requiredFluid(blueprint, cell, world, trigger, env))
            && !canReplaceTier(blueprint, cell, player, trigger, env);
    }

    private static boolean canReplaceTier(ProjectorBlueprint blueprint, Cell cell, EntityPlayer player,
        ItemStack trigger, AutoPlaceEnvironment env) {
        ChunkCoordinates p = cell.offset();
        return cell.element() != null && ProjectorItem.replaceTiers(trigger)
            && HologramReplacement.canReplace(
                cell.element(),
                blueprint.probe(),
                player.worldObj,
                p.posX,
                p.posY,
                p.posZ,
                trigger,
                cell.environment(env));
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP player)) return;
        Job job = JOBS.get(player);
        if (job == null) return;
        if (player.isDead || player.dimension != job.dimension
            || !hasProjector(player, job.stack)
            || !job.continuous && !job.existing && (!player.isUsingItem() || !player.isSneaking())) {
            endJob(player);
            return;
        }
        if (!ready(player, job.stack)) return;
        try {
            tick(player, job);
        } catch (RuntimeException error) {
            endJob(player);
            fail(player, error);
        }
    }

    private static void endJob(EntityPlayerMP player) {
        Job job = JOBS.remove(player);
        if (job != null) {
            for (Plan plan : job.plans) plan.notifyStructureUpdate();
        }
    }

    private static boolean hasProjector(EntityPlayerMP player, ItemStack projector) {
        for (ItemStack stack : player.inventory.mainInventory) if (stack == projector) return true;
        return false;
    }

    /** Recompute the interval from the current projector so channel edits also apply to an outstanding cooldown. */
    private static boolean ready(EntityPlayerMP player, ItemStack stack) {
        Long last = LAST_BATCH.get(player);
        int interval = ProjectorItem.setting(stack, ProjectorItem.INTERVAL, GTNHAdjust.projectorInterval, 1200);
        return last == null || player.ticksExisted - last >= interval;
    }

    private static void tick(EntityPlayerMP player, Job job) {
        long batchStart = timingStart();
        int blocks = ProjectorItem.setting(job.stack, ProjectorItem.BLOCKS, GTNHAdjust.projectorBlocks, 65536);
        int layers = ProjectorItem.setting(job.stack, ProjectorItem.LAYERS, GTNHAdjust.projectorLayers, 256);
        LAST_BATCH.put(player, (long) player.ticksExisted);
        IItemSource source = source(player);
        AutoPlaceEnvironment env = environment(player, source);
        boolean pinsChanged = false;
        boolean attempted = false;
        NBTTagList pins = pins(player);
        for (Plan plan : job.plans) {
            if (plan.done()) continue;
            if (plan.paused) {
                long resumeStart = player.ticksExisted >= plan.nextMaterialCheck && plan.materialWait != null
                    ? timingStart()
                    : 0;
                boolean resumed = plan.resumeWithMaterials(player, env);
                logStage(player.worldObj, plan.controller, "resumeMaterials", resumeStart);
                if (!resumed) continue;
            }
            attempted = true;
            boolean controllerPlaced = plan.pin != null && plan.pin.getBoolean("controllerPlaced");
            int before = plan.finished.cardinality();
            if (plan.dismantle) plan.dismantle(player, env, blocks, layers);
            else if (player.capabilities.isCreativeMode && plan.pin != null && plan.shared.isEmpty())
                plan.creative(player);
            else if (player.capabilities.isCreativeMode)
                plan.build(player, env, Integer.MAX_VALUE, Integer.MAX_VALUE, true);
            else plan.build(player, env, blocks, layers, false);
            boolean advanced = plan.finished.cardinality() != before;
            plan.paused = !plan.done() && (plan.missing || !advanced);
            if (!job.continuous) plan.materialWait = null;
            if (plan.done() || plan.paused) plan.notifyStructureUpdate();
            if (plan.paused && !plan.missing) message(player, "paused");
            if (plan.pin != null && controllerPlaced != plan.pin.getBoolean("controllerPlaced")) pinsChanged = true;
            if (plan.done() && plan.pin != null) {
                for (int i = pins.tagCount() - 1; i >= 0; i--) {
                    if (pins.getCompoundTagAt(i) == plan.pin) {
                        pins.removeTag(i);
                        pinsChanged = true;
                        break;
                    }
                }
            }
        }
        long syncStart = attempted ? timingStart() : 0;
        if (pinsChanged) ProjectorRegistration.syncPins(player);
        if (attempted) sync(player);
        logStage(player.worldObj, job.plans.get(0).controller, "sync", syncStart);
        if (job.plans.stream()
            .allMatch(Plan::done)) {
            endJob(player);
            message(player, job.plans.get(0).dismantle ? "removed" : "complete");
        } else if (job.plans.stream()
            .allMatch(plan -> plan.done() || plan.paused && plan.materialWait == null)
            || job.existing && !job.continuous) {
                endJob(player);
            }
        if (attempted) logStage(player.worldObj, job.plans.get(0).controller, "batchTotal", batchStart);
    }

    static void sync(EntityPlayerMP player) {
        player.inventory.markDirty();
        player.inventoryContainer.detectAndSendChanges();
    }

    static void message(EntityPlayerMP player, String key) {
        player.addChatMessage(new ChatComponentTranslation("gtnhadjust.projector." + key));
    }

    private static void fail(EntityPlayerMP player, RuntimeException error) {
        GTNHAdjust.LOG.warn("Projector operation interrupted", error);
        LAST_BATCH.put(player, (long) player.ticksExisted);
        String detail = error.getMessage();
        player.addChatMessage(
            new ChatComponentTranslation(
                "gtnhadjust.projector.operation_error",
                detail == null || detail.isEmpty() ? error.getClass()
                    .getSimpleName() : detail));
    }

    private static final class Job {

        final ItemStack stack;
        final int dimension;
        final List<Plan> plans;
        final boolean continuous, existing;

        Job(ItemStack stack, int dimension, List<Plan> plans, boolean continuous, boolean existing) {
            this.stack = stack;
            this.dimension = dimension;
            this.plans = plans;
            this.continuous = continuous;
            this.existing = existing;
        }
    }

    private static final class Placement {

        final Plan plan;
        final Cell cell;

        Placement(Plan plan, Cell cell) {
            this.plan = plan;
            this.cell = cell;
        }
    }

    /** A shared position has one material allocation and must satisfy every participating structure. */
    private static final class SharedCell {

        final List<Placement> placements = new ArrayList<>();
        ItemStack item;
        boolean requiresAir;
        boolean needsPlacement;

        SharedCell(Placement first) {
            placements.add(first);
        }

        boolean accepts(World world) {
            return placements.stream()
                .allMatch(part -> part.plan.accepts(part.cell, world));
        }

        List<ItemStack> commonChoices(World world, AutoPlaceEnvironment env, IItemSource source, BlocksToPlace first) {
            List<Predicate<ItemStack>> requirements = new ArrayList<>();
            List<Iterable<ItemStack>> choicesByPart = new ArrayList<>();
            boolean hasOpenChoices = false;
            for (int i = 0; i < placements.size(); i++) {
                Placement part = placements.get(i);
                BlocksToPlace choices = i == 0 ? first
                    : part.plan.blueprint.choices(part.cell, world, part.plan.trigger, env);
                if (choices == null || choices.getPredicate() == null) return java.util.Collections.emptyList();
                requirements.add(choices.getPredicate());
                if (choices.getStacks() == null) hasOpenChoices = true;
                else choicesByPart.add(choices.getStacks());
            }
            Predicate<ItemStack> common = stack -> stack != null && stack.getItem() instanceof ItemBlock
                && requirements.stream()
                    .allMatch(filter -> filter.test(stack));
            Map<GTUtility.ItemId, ItemStack> result = new java.util.LinkedHashMap<>();
            for (Iterable<ItemStack> candidates : choicesByPart) {
                for (ItemStack candidate : candidates) {
                    if (common.test(candidate)) result.putIfAbsent(GTUtility.ItemId.create(candidate), candidate);
                }
            }
            if (hasOpenChoices && result.isEmpty()) {
                return new ArrayList<>(
                    source.take(common, true, Integer.MAX_VALUE)
                        .keySet());
            }
            return new ArrayList<>(result.values());
        }
    }

    private static final class ReservedSource implements IItemSource {

        private final IItemSource source;
        private final ItemStack reserved;
        private boolean filteredAvailable;
        private boolean extracted;

        ReservedSource(IItemSource source, ItemStack reserved) {
            this.source = source;
            this.reserved = reserved;
        }

        @Override
        public Map<ItemStack, Integer> take(Predicate<ItemStack> predicate, boolean simulate, int count) {
            Map<ItemStack, Integer> result = source
                .take(item -> same(item, reserved) && predicate.test(item), simulate, count);
            if (result.isEmpty() && !filteredAvailable && !predicate.test(reserved)) {
                filteredAvailable = !source.take(predicate, true, count)
                    .isEmpty();
            }
            if (!simulate && !result.isEmpty()) extracted = true;
            return result;
        }
    }

    private static final class Plan {

        final ProjectorBlueprint blueprint;
        final List<Cell> cells;
        final ItemStack trigger;
        final ChunkCoordinates controller;
        final ExtendedFacing facing;
        final NBTTagCompound pin;
        final boolean dismantle;
        final Map<Cell, ItemStack> reserved = new HashMap<>();
        final Map<Cell, SharedCell> shared = new HashMap<>();
        final BitSet finished = new BitSet();
        int cursor;
        boolean missing;
        boolean paused;
        boolean structureUpdatePending;
        long fixedWriteNanos;
        Cell materialWait;
        int nextMaterialCheck;

        Plan(ProjectorBlueprint blueprint, List<Cell> cells, ItemStack trigger, ChunkCoordinates controller,
            ExtendedFacing facing, NBTTagCompound pin, boolean dismantle) {
            this.blueprint = blueprint;
            this.cells = cells;
            this.trigger = trigger;
            this.controller = controller;
            this.facing = facing;
            this.pin = pin;
            this.dismantle = dismantle;
            Comparator<Cell> byHeight = Comparator.comparingInt(cell -> cell.offset().posY);
            cells.sort(dismantle ? byHeight.reversed() : byHeight);
        }

        boolean done() {
            return cursor >= cells.size();
        }

        boolean accepts(Cell cell, World world) {
            return blueprint.accepts(cell, world, trigger, facing);
        }

        /** Recognizes the selected tier independently of the current machine-wide tier during replacement. */
        boolean alreadyPlaced(Cell cell, EntityPlayerMP player, AutoPlaceEnvironment env) {
            World world = player.worldObj;
            boolean valid = accepts(cell, world);
            if (pin != null || cell.element() == null || !ProjectorItem.replaceTiers(trigger)) return valid;
            if (valid) return !canReplaceTier(cell, player, env);
            ChunkCoordinates p = cell.offset();
            return HologramReplacement.matchesPlacement(
                cell.element(),
                blueprint.probe(),
                world,
                p.posX,
                p.posY,
                p.posZ,
                trigger,
                cell.environment(env));
        }

        /** Selects a contiguous window of unfinished layers, then places every solid before any source liquid. */
        void build(EntityPlayerMP player, AutoPlaceEnvironment env, int maximum, int layers, boolean creative) {
            World world = player.worldObj;
            if (world
                .getTileEntity(controller.posX, controller.posY, controller.posZ) instanceof IGregTechTileEntity tile
                && tile.isActive()) {
                message(player, "active");
                missing = true;
                return;
            }
            long scanStart = timingStart();
            int scanned = 0;
            int fastMatches = 0;
            List<Integer> solids = new ArrayList<>(), fluids = new ArrayList<>();
            int level = Integer.MIN_VALUE;
            for (int i = cursor; i < cells.size(); i = finished.nextClearBit(i + 1)) {
                Cell cell = cells.get(i);
                ChunkCoordinates p = cell.offset();
                if (p.posY != level && layers == 0) break;
                scanned++;
                if (!world.blockExists(p.posX, p.posY, p.posZ)) {
                    positionFailure(
                        player,
                        p,
                        p.posY < 0 || p.posY >= world.getHeight() ? "outside_height" : "unloaded");
                    missing = true;
                    logStage(player.worldObj, controller, "scanUnloaded", scanStart);
                    return;
                }
                SharedCell group = shared.get(cell);
                boolean fixed = !creative && fastBlock(cell, group);
                Block current = fixed ? world.getBlock(p.posX, p.posY, p.posZ) : null;
                boolean matched = fixed && cell.fixed.matches(current, world, p);
                if (matched) fastMatches++;
                if (matched || (fixed ? current != Blocks.air && alreadyPlaced(cell, player, env)
                    : group == null ? alreadyPlaced(cell, player, env) : group.accepts(world))) {
                    if (pin != null && cell.element() == null) pin.setBoolean("controllerPlaced", true);
                    finished.set(i);
                    continue;
                }
                if (p.posY != level) {
                    if (layers-- == 0) break;
                    level = p.posY;
                }
                Fluid fluid = cell.element() == null || fixed ? null
                    : HologramFluidPlacement.fluid(
                        cell.element(),
                        blueprint.probe(),
                        world,
                        p.posX,
                        p.posY,
                        p.posZ,
                        trigger,
                        cell.environment(env));
                (fluid == null ? solids : fluids).add(i);
            }
            solids.addAll(fluids);
            long scanNanos = elapsed(scanStart);
            long placementStart = timingStart();
            int placementCalls = 0;
            int fastCalls = 0;
            long fastPlaceNanos = 0;
            fixedWriteNanos = 0;
            int fastPlaced = 0;
            long placeNanos = 0;
            long maxPlaceNanos = 0;
            int changed = 0;
            for (int i : solids) {
                if (changed >= maximum) break;
                Cell cell = cells.get(i);
                SharedCell group = shared.get(cell);
                if (group != null) {
                    if (group.accepts(world)) {
                        finished.set(i);
                        continue;
                    }
                    if (!group.needsPlacement || group.placements.stream()
                        .anyMatch(part -> part.plan.accepts(part.cell, world))) {
                        positionFailure(player, cell.offset(), "overlap");
                        missing = true;
                        break;
                    }
                }
                ChunkCoordinates pos = cell.offset();
                boolean editable = canEdit(player, pos, trigger);
                boolean fast = !creative && fastBlock(cell, group)
                    && world.getBlock(pos.posX, pos.posY, pos.posZ) == Blocks.air;
                if (!editable || !fast && obstructed(blueprint, cell, facing, player, trigger, env)) {
                    positionFailure(player, cell.offset(), editable ? "blocked" : "protected");
                    missing = true;
                    break;
                }
                List<IChatComponent> details = new ArrayList<>();
                long placeStart = timingStart();
                PlaceResult result = fast ? placeFixed(player, env.getSource(), cell)
                    : creative ? placeCreative(player, env, cell, group)
                        : place(player, env.withChatter(details::add), cell);
                if (placeStart != 0) {
                    long duration = elapsed(placeStart);
                    placementCalls++;
                    placeNanos += duration;
                    if (fast) {
                        fastCalls++;
                        fastPlaceNanos += duration;
                    }
                    maxPlaceNanos = Math.max(maxPlaceNanos, duration);
                }
                if (result != PlaceResult.ACCEPT && result != PlaceResult.ACCEPT_STOP
                    && (result != PlaceResult.SKIP
                        || !(group == null ? alreadyPlaced(cell, player, env) : group.accepts(world)))) {
                    if (!checkMissing(player, env, cell)) {
                        for (IChatComponent detail : details) player.addChatMessage(detail);
                        ChunkCoordinates p = cell.offset();
                        player.addChatMessage(
                            new ChatComponentTranslation(
                                "gtnhadjust.projector.placement_result",
                                p.posX,
                                p.posY,
                                p.posZ,
                                result.name()));
                        missing = true;
                    }
                    if (GTNHAdjust.debug) GTNHAdjust.LOG.info(
                        "Projector placement {} at {}, {}, {} (block {}:{})",
                        result,
                        cell.offset().posX,
                        cell.offset().posY,
                        cell.offset().posZ,
                        world.getBlock(cell.offset().posX, cell.offset().posY, cell.offset().posZ),
                        world.getBlockMetadata(cell.offset().posX, cell.offset().posY, cell.offset().posZ));
                    break;
                }
                if (result == PlaceResult.ACCEPT || result == PlaceResult.ACCEPT_STOP) {
                    changed++;
                    if (fast) fastPlaced++;
                    if (!creative && pin == null) structureUpdatePending = true;
                }
                if (group != null && !group.accepts(world)) {
                    positionFailure(player, cell.offset(), "overlap");
                    missing = true;
                    break;
                }
                if (pin != null && cell.element() == null && accepts(cell, world))
                    pin.setBoolean("controllerPlaced", true);
                finished.set(i);
            }
            cursor = finished.nextClearBit(cursor);
            if (placementStart != 0) GTNHAdjust.LOG.info(
                "Projector timing stage=build dim={} controller={} tick={} creative={} cells={} scanned={} queued={} "
                    + "calls={} placed={} fastMatches={} fastCalls={} fastPlaced={} fallbackCalls={} fastPlaceMs={} fastWriteMs={} "
                    + "scanMs={} placementLoopMs={} placeMs={} maxPlaceMs={}",
                player.dimension,
                controller,
                world.getTotalWorldTime(),
                creative,
                cells.size(),
                scanned,
                solids.size(),
                placementCalls,
                changed,
                fastMatches,
                fastCalls,
                fastPlaced,
                placementCalls - fastCalls,
                millis(fastPlaceNanos),
                millis(fixedWriteNanos),
                millis(scanNanos),
                millis(elapsed(placementStart)),
                millis(placeNanos),
                millis(maxPlaceNanos));
            if (creative && changed > 0
                && pin == null
                && blueprint.probe() instanceof MTEEnhancedMultiBlockBase<?>machine) {
                long checkStart = timingStart();
                machine.checkStructure(true, machine.getBaseMetaTileEntity());
                logStage(player.worldObj, controller, "creativeStructureCheck", checkStart);
            }
        }

        /** Lets GregTech schedule a single refresh when this survival build stops modifying the machine. */
        void notifyStructureUpdate() {
            if (!structureUpdatePending) return;
            structureUpdatePending = false;
            if (!(blueprint.probe() instanceof MTEEnhancedMultiBlockBase<?>machine)) return;
            IGregTechTileEntity base = machine.getBaseMetaTileEntity();
            if (base == null) return;
            World world = base.getWorld();
            int x = controller.posX, y = controller.posY, z = controller.posZ;
            if (world != null && world.blockExists(x, y, z) && world.getTileEntity(x, y, z) == base) {
                long updateStart = timingStart();
                machine.onMachineBlockUpdate();
                logStage(world, controller, "scheduleStructureCheck", updateStart);
            }
        }

        /** A suspended plan waits for its failed position to become placeable before retrying the batch. */
        boolean resumeWithMaterials(EntityPlayerMP player, AutoPlaceEnvironment env) {
            if (materialWait == null || player.ticksExisted < nextMaterialCheck) return false;
            nextMaterialCheck = player.ticksExisted + 20;
            ChunkCoordinates p = materialWait.offset();
            if (!player.worldObj.blockExists(p.posX, p.posY, p.posZ)) return false;
            SharedCell group = shared.get(materialWait);
            boolean placed = group == null ? alreadyPlaced(materialWait, player, env) : group.accepts(player.worldObj);
            if (!placed && missingMaterialAt(player, env, materialWait) != null) return false;
            materialWait = null;
            missing = false;
            paused = false;
            return true;
        }

        private boolean checkMissing(EntityPlayerMP player, AutoPlaceEnvironment env, Cell cell) {
            Object material = missingMaterialAt(player, env, cell);
            if (material == null) return false;
            missing = true;
            materialWait = cell;
            nextMaterialCheck = player.ticksExisted + 20;
            if (material == Boolean.TRUE) message(player, "paused");
            else ProjectorRegistration.sendMissing(player, material, 1);
            return true;
        }

        private Object missingMaterialAt(EntityPlayerMP player, AutoPlaceEnvironment env, Cell cell) {
            World world = player.worldObj;
            Fluid fluid = requiredFluid(blueprint, cell, world, trigger, env);
            if (fluid != null) {
                return ProjectorFluids.take(player, new FluidStack(fluid, 1000), true) ? null : fluid;
            }
            ItemStack replacement = replacementTarget(cell, player, env);
            var choices = replacement == null ? blueprint.choices(cell, world, trigger, env)
                : BlocksToPlace.create(replacement);
            if (choices == null || choices.getPredicate() == null) return null;
            IItemSource source = cell.element() == null ? IItemSource.fromPlayer(player) : env.getSource();
            ItemStack allocation = shared.containsKey(cell) ? shared.get(cell).item : reserved.get(cell);
            if (source.takeOne(
                item -> choices.getPredicate()
                    .test(item) && (allocation == null || same(item, allocation)),
                true) != null) return null;
            Object material = missingMaterial(
                this,
                cell,
                allocation == null ? choices.getStacks() : java.util.Collections.singletonList(allocation));
            // Ordinary hatches may have no item-specific message but still need to suspend and resume.
            return material == null ? Boolean.TRUE : material;
        }

        boolean canReplaceTier(Cell cell, EntityPlayerMP player, AutoPlaceEnvironment env) {
            return replacementTarget(cell, player, env) != null;
        }

        ItemStack replacementTarget(Cell cell, EntityPlayerMP player, AutoPlaceEnvironment env) {
            if (cell.element() == null) return null;
            ChunkCoordinates p = cell.offset();
            return HologramReplacement.replacementTarget(
                cell.element(),
                blueprint.probe(),
                player.worldObj,
                p.posX,
                p.posY,
                p.posZ,
                trigger,
                cell.environment(env));
        }

        /** A fixed, unshared cell can use the exact material without consulting the placement element again. */
        private boolean fastBlock(Cell cell, SharedCell group) {
            if (group != null || cell.fixedMaterial == null || pin == null && ProjectorItem.replaceTiers(trigger))
                return false;
            ItemStack allocation = reserved.get(cell);
            return allocation == null || same(allocation, cell.fixedMaterial);
        }

        /** Uses the item's normal placement hook so Forge events and block initialization still run. */
        private PlaceResult placeFixed(EntityPlayerMP player, IItemSource source, Cell cell) {
            ItemStack material = cell.fixedMaterial;
            ChunkCoordinates p = cell.offset();
            World world = player.worldObj;
            if (!source.takeOne(material, true)) return PlaceResult.REJECT;
            long writeStart = timingStart();
            boolean placed = material.copy()
                .tryPlaceItemIntoWorld(
                    player,
                    world,
                    p.posX,
                    p.posY,
                    p.posZ,
                    ForgeDirection.UP.ordinal(),
                    0.5f,
                    0.5f,
                    0.5f);
            fixedWriteNanos += elapsed(writeStart);
            if (!placed) return PlaceResult.REJECT;
            if (source.takeOne(material, false)) return PlaceResult.ACCEPT;
            world.setBlockToAir(p.posX, p.posY, p.posZ);
            return PlaceResult.REJECT;
        }

        private PlaceResult place(EntityPlayerMP player, AutoPlaceEnvironment env, Cell cell) {
            ChunkCoordinates p = cell.offset();
            World world = player.worldObj;
            if (cell.element() == null) {
                ItemStack stack = ProjectorBlueprint.first(blueprint.choices(cell, world, trigger, env));
                PlaceResult result = StructureUtility.survivalPlaceBlock(
                    stack,
                    NBTMode.EXACT,
                    stack.getTagCompound(),
                    false,
                    world,
                    p.posX,
                    p.posY,
                    p.posZ,
                    IItemSource.fromPlayer(player),
                    player);
                orient(world);
                return result;
            }
            AutoPlaceEnvironment placement = cell.environment(env);
            PlaceResult fluid = HologramFluidPlacement
                .tryPlace(cell.element(), blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, placement);
            if (fluid != null) return fluid;
            if (canReplaceTier(cell, player, env)) return HologramReplacementContext.withReplacement(
                () -> HologramReplacement
                    .tryReplace(cell.element(), blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, placement));
            if (!replaceable(player, p, null)) return PlaceResult.REJECT;
            BlocksToPlace choices = blueprint.choices(cell, world, trigger, env);
            if (choices == null) return PlaceResult.REJECT;
            ItemStack allocation = shared.containsKey(cell) ? shared.get(cell).item : reserved.get(cell);
            PlaceResult muffler = placeMuffler(cell, world, placement, choices, allocation);
            if (muffler != null) return muffler;
            if (allocation == null) return cell.element()
                .survivalPlaceBlock(blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, placement);

            // A chained element may advertise several candidates but request a different branch at placement time.
            // Retry only when the reservation blocked a real request and the first attempt changed nothing.
            Block before = world.getBlock(p.posX, p.posY, p.posZ);
            int meta = world.getBlockMetadata(p.posX, p.posY, p.posZ);
            List<IChatComponent> reservationDetails = new ArrayList<>();
            ReservedSource reservedSource = new ReservedSource(env.getSource(), allocation);
            PlaceResult result = cell.element()
                .survivalPlaceBlock(
                    blueprint.probe(),
                    world,
                    p.posX,
                    p.posY,
                    p.posZ,
                    trigger,
                    placement.withSource(reservedSource)
                        .withChatter(reservationDetails::add));
            if ((result == PlaceResult.REJECT || result == PlaceResult.REJECT_CONTINUE) && !shared.containsKey(cell)
                && reservedSource.filteredAvailable
                && !reservedSource.extracted
                && before == world.getBlock(p.posX, p.posY, p.posZ)
                && meta == world.getBlockMetadata(p.posX, p.posY, p.posZ)) {
                reserved.remove(cell);
                return cell.element()
                    .survivalPlaceBlock(blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, placement);
            }
            reservationDetails.forEach(env.getChatter());
            return result;
        }

        /** A muffler is selected from the slot's live stock, then placed by its original hatch element. */
        private PlaceResult placeMuffler(Cell cell, World world, AutoPlaceEnvironment placement, BlocksToPlace choices,
            ItemStack allocation) {
            if (allocation != null && mufflerTier(allocation) < 0 || choices.getPredicate() == null) return null;
            IItemSource source = placement.getSource();
            Predicate<ItemStack> accepted = choices.getPredicate();
            List<ItemStack> candidates;
            if (allocation != null) {
                candidates = java.util.Collections.singletonList(allocation);
            } else {
                // With no preflight reservation, keep the element's normal priority between casings and hatch types.
                if (shared.containsKey(cell)) return null;
                if (choices.getStacks() != null) {
                    for (ItemStack item : choices.getStacks()) if (mufflerTier(item) < 0) return null;
                }
                List<ItemStack> stock = new ArrayList<>(
                    source.take(accepted, true, Integer.MAX_VALUE)
                        .keySet());
                if (stock.isEmpty() || stock.stream()
                    .anyMatch(item -> mufflerTier(item) < 0)) return null;
                candidates = preferHigherMufflers(stock);
            }
            if (candidates.isEmpty()) return null;

            ItemStack hatchTrigger = trigger;
            if (!GTStructureChannels.HATCH.hasValue(trigger)) {
                hatchTrigger = trigger.copy();
                ChannelDataAccessor.setChannelData(hatchTrigger, GTStructureChannels.HATCH.get(), 1);
            }
            ChunkCoordinates p = cell.offset();
            Block before = world.getBlock(p.posX, p.posY, p.posZ);
            int meta = world.getBlockMetadata(p.posX, p.posY, p.posZ);
            PlaceResult result = PlaceResult.REJECT;
            List<IChatComponent> details = new ArrayList<>();
            for (ItemStack candidate : candidates) {
                details.clear();
                ReservedSource candidateSource = new ReservedSource(source, candidate);
                result = cell.element()
                    .survivalPlaceBlock(
                        blueprint.probe(),
                        world,
                        p.posX,
                        p.posY,
                        p.posZ,
                        hatchTrigger,
                        placement.withSource(candidateSource)
                            .withChatter(details::add));
                if ((result != PlaceResult.REJECT && result != PlaceResult.REJECT_CONTINUE) || candidateSource.extracted
                    || before != world.getBlock(p.posX, p.posY, p.posZ)
                    || meta != world.getBlockMetadata(p.posX, p.posY, p.posZ)) {
                    details.forEach(placement.getChatter());
                    return result;
                }
            }
            return null;
        }

        /** Creative shared builds place cells individually to preserve the agreed block at each overlap. */
        private PlaceResult placeCreative(EntityPlayerMP player, AutoPlaceEnvironment env, Cell cell,
            SharedCell group) {
            World world = player.worldObj;
            ChunkCoordinates p = cell.offset();
            if (cell.element() != null && (group == null || canReplaceTier(cell, player, env))) {
                return cell.element()
                    .placeBlock(blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger) ? PlaceResult.ACCEPT
                        : PlaceResult.REJECT;
            }
            Fluid fluid = requiredFluid(blueprint, cell, world, trigger, env);
            if (fluid != null)
                return world.setBlock(p.posX, p.posY, p.posZ, fluid.getBlock(), 0, 3) ? PlaceResult.ACCEPT
                    : PlaceResult.REJECT;
            ItemStack stack = group == null ? ProjectorBlueprint.first(blueprint.choices(cell, world, trigger, env))
                : group.item;
            if (stack == null || !stack.copy()
                .tryPlaceItemIntoWorld(
                    player,
                    world,
                    p.posX,
                    p.posY,
                    p.posZ,
                    ForgeDirection.UP.ordinal(),
                    0.5f,
                    0.5f,
                    0.5f))
                return PlaceResult.REJECT;
            if (cell.element() == null) orient(world);
            return PlaceResult.ACCEPT;
        }

        void creative(EntityPlayerMP player) {
            World world = player.worldObj;
            if (cells.stream()
                .anyMatch(cell -> !canEdit(player, cell.offset(), trigger))) return;
            if (pin != null) {
                Cell origin = cells.stream()
                    .filter(cell -> cell.element() == null)
                    .findFirst()
                    .orElseThrow(IllegalStateException::new);
                if (!accepts(origin, world)) {
                    ItemStack stack = ProjectorBlueprint.first(
                        blueprint.choices(origin, world, trigger, environment(player, IItemSource.fromPlayer(player))));
                    if (!canEdit(player, controller, trigger) || !replaceable(player, controller, null)
                        || !stack.copy()
                            .tryPlaceItemIntoWorld(
                                player,
                                world,
                                controller.posX,
                                controller.posY,
                                controller.posZ,
                                ForgeDirection.UP.ordinal(),
                                0.5f,
                                0.5f,
                                0.5f))
                        return;
                    orient(world);
                }
            }
            IConstructable target = ProjectorItem.at(world, controller.posX, controller.posY, controller.posZ);
            if (target == null) return;
            long constructStart = timingStart();
            target.construct(trigger, false);
            logStage(player.worldObj, controller, "creativeConstruct", constructStart);
            cursor = cells.size();
            finished.set(0, cursor);
        }

        private void orient(World world) {
            if (world
                .getTileEntity(controller.posX, controller.posY, controller.posZ) instanceof IGregTechTileEntity tile) {
                tile.setFrontFacing(facing.getDirection());
                if (tile.getMetaTileEntity() instanceof MTEEnhancedMultiBlockBase<?>machine)
                    machine.setExtendedFacing(facing);
            }
        }

        /** Selects layers from the top and empties their fluids before removing the surrounding shell. */
        void dismantle(EntityPlayerMP player, AutoPlaceEnvironment env, int maximum, int layers) {
            World world = player.worldObj;
            ProjectorDismantle.layered(player, trigger, controller, maximum, scope -> {
                List<Integer> fluids = new ArrayList<>(), solids = new ArrayList<>();
                int level = Integer.MAX_VALUE, remaining = layers;
                for (int i = cursor; i < cells.size(); i = finished.nextClearBit(i + 1)) {
                    Cell cell = cells.get(i);
                    ChunkCoordinates p = cell.offset();
                    if (!world.blockExists(p.posX, p.posY, p.posZ)) return;
                    if (!scope.matchesAt(
                        cell.element(),
                        blueprint.probe(),
                        world,
                        p.posX,
                        p.posY,
                        p.posZ,
                        trigger,
                        cell.environment(env))) {
                        finished.set(i);
                        continue;
                    }
                    if (p.posY != level) {
                        if (remaining-- == 0) break;
                        level = p.posY;
                    }
                    (ProjectorFluids.of(world.getBlock(p.posX, p.posY, p.posZ)) == null ? solids : fluids).add(i);
                }
                fluids.addAll(solids);
                int changed = 0;
                for (int i : fluids) {
                    if (changed >= maximum) break;
                    Cell cell = cells.get(i);
                    ChunkCoordinates p = cell.offset();
                    PlaceResult result = scope
                        .visit(cell.element(), blueprint.probe(), world, p.posX, p.posY, p.posZ, trigger, env);
                    if (result == PlaceResult.STOP || result == PlaceResult.REJECT) break;
                    if (result == PlaceResult.ACCEPT || result == PlaceResult.ACCEPT_STOP) changed++;
                    finished.set(i);
                }
                cursor = finished.nextClearBit(cursor);
            });
        }
    }
}
