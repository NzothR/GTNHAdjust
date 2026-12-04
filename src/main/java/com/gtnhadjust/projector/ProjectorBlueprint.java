package com.gtnhadjust.projector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.gtnewhorizon.structurelib.alignment.constructable.ChannelDataAccessor;
import com.gtnewhorizon.structurelib.alignment.constructable.IConstructable;
import com.gtnewhorizon.structurelib.alignment.enumerable.ExtendedFacing;
import com.gtnewhorizon.structurelib.alignment.enumerable.Flip;
import com.gtnewhorizon.structurelib.alignment.enumerable.Rotation;
import com.gtnewhorizon.structurelib.structure.AutoPlaceEnvironment;
import com.gtnewhorizon.structurelib.structure.IStructureDefinition;
import com.gtnewhorizon.structurelib.structure.IStructureElement;
import com.gtnewhorizon.structurelib.structure.IStructureElement.BlocksToPlace;
import com.gtnewhorizon.structurelib.structure.IStructureElementCheckOnly;
import com.gtnewhorizon.structurelib.structure.IStructureElementNoPlacement;
import com.gtnewhorizon.structurelib.structure.StructureUtility;
import com.science.gtnl.common.machine.hatch.CustomFluidHatch;

import cpw.mods.fml.common.Loader;
import gregtech.api.enums.MetaTileEntityIDs;
import gregtech.api.interfaces.metatileentity.IMetaTileEntity;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.BaseMetaTileEntity;
import gregtech.api.metatileentity.implementations.MTEEnhancedMultiBlockBase;
import gregtech.api.metatileentity.implementations.MTEHatch;
import gregtech.common.blocks.ItemMachines;
import gregtech.common.tileentities.machines.IDualInputHatch;
import gtPlusPlus.xmod.gregtech.api.metatileentity.implementations.base.MTESteamMultiBlockBase;

public final class ProjectorBlueprint {

    private static final ThreadLocal<Map<ChunkCoordinates, PieceCell>> CAPTURE = new ThreadLocal<>();
    private static final ThreadLocal<Set<ChunkCoordinates>> CHECKED = new ThreadLocal<>();
    private static final ThreadLocal<IMetaTileEntity> HATCH_BEING_PROBED = new ThreadLocal<>();
    private static final ThreadLocal<Hint> HINT = new ThreadLocal<>();
    private static final ForgeDirection[] FACINGS = { ForgeDirection.NORTH, ForgeDirection.EAST, ForgeDirection.SOUTH,
        ForgeDirection.WEST };

    private static final class PieceCell {

        final IStructureElement<Object> element;
        final IStructureDefinition<?> definition;
        final String piece;
        final int[] base;
        final int[] local;

        PieceCell(IStructureElement<Object> element, IStructureDefinition<?> definition, String piece, int[] base,
            int[] local) {
            this.element = element;
            this.definition = definition;
            this.piece = piece;
            this.base = base;
            this.local = local;
        }
    }

    public static final class Cell {

        private final ChunkCoordinates offset;
        private final PieceCell piece;
        private final ExtendedFacing facing;
        final FixedProjectorBlock fixed;
        final ItemStack fixedMaterial;

        Cell(ChunkCoordinates offset, PieceCell piece, ExtendedFacing facing) {
            this.offset = offset;
            this.piece = piece;
            this.facing = facing;
            fixed = piece == null ? null : FixedProjectorBlock.of(piece.element);
            fixedMaterial = fixed == null ? null : fixed.material();
        }

        public ChunkCoordinates offset() {
            return offset;
        }

        public IStructureElement<Object> element() {
            return piece == null ? null : piece.element;
        }

        AutoPlaceEnvironment environment(AutoPlaceEnvironment base) {
            if (piece == null) return base;
            return com.gtnhadjust.mixins.projector.ProjectorPlacementEnvironment.gtnhadjust$create(
                base.getSource(),
                base.getActor(),
                base.getChatter(),
                piece.definition,
                piece.piece,
                facing,
                piece.local,
                piece.base);
        }
    }

    public static final class Channel {

        private final String name;
        private final ItemStack icon;
        private final int value;

        Channel(String name, ItemStack icon, int value) {
            this.name = name;
            this.icon = icon;
            this.value = value;
        }

        public String name() {
            return name;
        }

        public ItemStack icon() {
            return icon;
        }

        public int value() {
            return value;
        }
    }

    public static final class Layout {

        private final ExtendedFacing facing;
        private final ChunkCoordinates controller;
        private final List<Cell> cells;
        private final ChunkCoordinates min;
        private final ChunkCoordinates max;

        Layout(ExtendedFacing facing, ChunkCoordinates controller, List<Cell> cells, ChunkCoordinates min,
            ChunkCoordinates max) {
            this.facing = facing;
            this.controller = controller;
            this.cells = cells;
            this.min = min;
            this.max = max;
        }

        public ExtendedFacing facing() {
            return facing;
        }

        public ChunkCoordinates controller() {
            return controller;
        }

        public List<Cell> cells() {
            return cells;
        }

        public ChunkCoordinates min() {
            return min;
        }

        public ChunkCoordinates max() {
            return max;
        }
    }

    public static final class Hint {

        public Block block;
        public int meta;
    }

    /** Lets the structure supply a texture or a source fluid without creating a particle. */
    public static <T> Hint hint(IStructureElement<T> element, T context, World world, int x, int y, int z,
        ItemStack trigger) {
        Hint hint = new Hint();
        HINT.set(hint);
        try {
            element.spawnHint(context, world, x, y, z, trigger);
        } catch (RuntimeException failure) {
            if (com.gtnhadjust.GTNHAdjust.debug)
                com.gtnhadjust.GTNHAdjust.LOG.debug("Could not read projector block hint", failure);
        } finally {
            HINT.remove();
        }
        return hint;
    }

    public static boolean captureHint(Block block, int meta) {
        Hint hint = HINT.get();
        if (hint == null) return false;
        if (hint.block == null && block != null) {
            hint.block = block;
            hint.meta = meta;
        }
        return true;
    }

    public Hint hint(Cell cell, World world, ItemStack trigger) {
        ChunkCoordinates at = cell.offset();
        return hint(cell.element(), probe, world, at.posX, at.posY, at.posZ, trigger);
    }

    private final ItemStack controller;
    private final Object probe;
    private final Map<ChunkCoordinates, PieceCell> shape;
    private final Map<ChunkCoordinates, InstalledHatch> acceptedHatches = new HashMap<>();

    private ProjectorBlueprint(ItemStack controller, Object probe, Map<ChunkCoordinates, PieceCell> shape) {
        this.controller = controller;
        this.probe = probe;
        this.shape = shape;
    }

    public static boolean isController(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemMachines
            && ItemMachines.getMetaTileEntity(stack) instanceof MTEEnhancedMultiBlockBase<?>;
    }

    /** Captures the pieces selected by the controller's own construction method. */
    public static ProjectorBlueprint read(ItemStack controller, ItemStack trigger) {
        if (!isController(controller)) return null;
        Map<ChunkCoordinates, PieceCell> shape = new LinkedHashMap<>();
        CAPTURE.set(shape);
        try {
            IMetaTileEntity probe = ItemMachines.getMetaTileEntity(controller)
                .newMetaEntity(null);
            if (!(probe instanceof IConstructable constructable)) return null;
            constructable.construct(trigger, true);
            if (!hasPlacement(shape)) return null;
            shape.put(new ChunkCoordinates(0, 0, 0), null);
            return new ProjectorBlueprint(controller, probe, shape);
        } catch (RuntimeException failure) {
            if (com.gtnhadjust.GTNHAdjust.debug)
                com.gtnhadjust.GTNHAdjust.LOG.debug("Could not read projector structure", failure);
            return null;
        } finally {
            CAPTURE.remove();
        }
    }

    public static ProjectorBlueprint readPlaced(MTEEnhancedMultiBlockBase<?> controller, ItemStack trigger) {
        Map<ChunkCoordinates, PieceCell> shape = new LinkedHashMap<>();
        CAPTURE.set(shape);
        try {
            ((IConstructable) controller).construct(trigger, true);
            return hasPlacement(shape) ? new ProjectorBlueprint(controller.getStackForm(1), controller, shape) : null;
        } finally {
            CAPTURE.remove();
        }
    }

    private static boolean hasPlacement(Map<ChunkCoordinates, PieceCell> shape) {
        return shape.values()
            .stream()
            .anyMatch(piece -> piece.element != StructureUtility.isAir());
    }

    public static boolean capture(MTEEnhancedMultiBlockBase<?> machine, String piece, int a, int b, int c) {
        return CAPTURE.get() != null && capture(machine.getStructureDefinition(), piece, a, b, c);
    }

    public static boolean isCapturing() {
        return CAPTURE.get() != null;
    }

    /** Reads the same navigation steps used by StructureLib, without visiting or changing the world. */
    @SuppressWarnings("unchecked")
    public static boolean capture(IStructureDefinition<?> definition, String piece, int a, int b, int c) {
        Map<ChunkCoordinates, PieceCell> shape = CAPTURE.get();
        if (shape == null) return false;
        int x = -a, y = -b, z = -c;
        int[] base = { a, b, c };
        for (IStructureElement<?> element : definition.getStructureFor(piece)) {
            if (element.isNavigating()) {
                x = (element.resetA() ? -a : x) + element.getStepA();
                y = (element.resetB() ? -b : y) + element.getStepB();
                z = (element.resetC() ? -c : z) + element.getStepC();
            } else {
                if (element == StructureUtility.isAir()
                    || element != StructureUtility.notAir() && !(element instanceof IStructureElementCheckOnly<?>)
                        && !(element instanceof IStructureElementNoPlacement<?>)) {
                    if (shape.size() >= 131072) throw new IllegalArgumentException("Structure exceeds projector limit");
                    ChunkCoordinates position = new ChunkCoordinates(x, y, z);
                    PieceCell cell = new PieceCell(
                        (IStructureElement<Object>) element,
                        definition,
                        piece,
                        base,
                        new int[] { x, y, z });
                    if (element == StructureUtility.isAir()) shape.putIfAbsent(position, cell);
                    else shape.put(position, cell);
                }
                x++;
            }
        }
        return true;
    }

    /** Anchors the left-bottom-front corner after applying rotation and mirroring. */
    public Layout layout(int x, int y, int z, int rotation, boolean mirror) {
        return layout(x, y, z, rotation, mirror, 0);
    }

    public Layout layout(int x, int y, int z, int rotation, boolean mirror, int corner) {
        return layout(x, y, z, rotation, mirror, corner, rotation, 0, false);
    }

    public Layout layout(int x, int y, int z, int rotation, boolean mirror, int corner, int viewer, int roll,
        boolean gridCorner) {
        ForgeDirection direction = FACINGS[Math.floorMod(viewer, FACINGS.length)];
        ExtendedFacing facing = ExtendedFacing.of(
            FACINGS[Math.floorMod(rotation, FACINGS.length)],
            Rotation.byIndex(roll),
            mirror ? Flip.HORIZONTAL : Flip.NONE);
        boolean rightAnchor = corner == 1 || corner == 2;
        boolean topAnchor = gridCorner && (roll & 1) != 0;
        if (gridCorner) {
            // The anchor is a grid vertex. Choose the cell extending inwards from it.
            int lateral = rightAnchor ? -1 : 1;
            x += Math.min(0, lateral * direction.offsetZ - direction.offsetX);
            z += Math.min(0, -lateral * direction.offsetX - direction.offsetZ);
            if (topAnchor) y--;
        }
        List<Cell> offsets = new ArrayList<>();
        int left = Integer.MAX_VALUE, bottom = Integer.MAX_VALUE, front = Integer.MAX_VALUE;
        int right = Integer.MIN_VALUE, back = Integer.MIN_VALUE, top = Integer.MIN_VALUE;
        for (var entry : shape.entrySet()) {
            if (entry.getValue() != null && entry.getValue().element == StructureUtility.isAir()) continue;
            ChunkCoordinates p = entry.getKey();
            int[] out = new int[3];
            facing.getWorldOffset(new int[] { p.posX, p.posY, p.posZ }, out);
            offsets.add(new Cell(new ChunkCoordinates(out[0], out[1], out[2]), entry.getValue(), facing));
            left = Math.min(left, out[0] * direction.offsetZ - out[2] * direction.offsetX);
            right = Math.max(right, out[0] * direction.offsetZ - out[2] * direction.offsetX);
            back = Math.max(back, -out[0] * direction.offsetX - out[2] * direction.offsetZ);
            bottom = Math.min(bottom, out[1]);
            top = Math.max(top, out[1]);
            front = Math.min(front, -out[0] * direction.offsetX - out[2] * direction.offsetZ);
        }
        if (rightAnchor) left = right;
        if (corner == 2 || corner == 3) front = back;
        ChunkCoordinates origin = new ChunkCoordinates(
            x - left * direction.offsetZ + front * direction.offsetX,
            y - (topAnchor ? top : bottom),
            z + left * direction.offsetX + front * direction.offsetZ);
        List<Cell> cells = new ArrayList<>();
        ChunkCoordinates min = new ChunkCoordinates(origin), max = new ChunkCoordinates(origin);
        for (Cell cell : offsets) {
            ChunkCoordinates p = cell.offset();
            ChunkCoordinates at = new ChunkCoordinates(
                p.posX + origin.posX,
                p.posY + origin.posY,
                p.posZ + origin.posZ);
            cells.add(new Cell(at, cell.piece, facing));
            min.posX = Math.min(min.posX, at.posX);
            min.posY = Math.min(min.posY, at.posY);
            min.posZ = Math.min(min.posZ, at.posZ);
            max.posX = Math.max(max.posX, at.posX);
            max.posY = Math.max(max.posY, at.posY);
            max.posZ = Math.max(max.posZ, at.posZ);
        }
        cells.sort(Comparator.comparingInt(cell -> cell.offset().posY));
        return new Layout(facing, origin, cells, min, max);
    }

    public List<Cell> placedCells(int x, int y, int z, ExtendedFacing facing) {
        List<Cell> cells = new ArrayList<>();
        for (var entry : shape.entrySet()) {
            if (entry.getValue() != null && entry.getValue().element == StructureUtility.isAir()) continue;
            ChunkCoordinates p = entry.getKey();
            int[] out = new int[3];
            facing.getWorldOffset(new int[] { p.posX, p.posY, p.posZ }, out);
            cells.add(new Cell(new ChunkCoordinates(x + out[0], y + out[1], z + out[2]), entry.getValue(), facing));
        }
        return cells;
    }

    /** The source constructor describes the surrounding pieces; include the actual controller as cargo. */
    List<Cell> cutCells(int x, int y, int z, ExtendedFacing facing) {
        List<Cell> cells = placedCells(x, y, z, facing);
        cells.add(0, new Cell(new ChunkCoordinates(x, y, z), null, facing));
        return cells;
    }

    /** Explicit air checks participate in overlap validation without becoming placement cells or shifting anchors. */
    List<ChunkCoordinates> requiredAir(ChunkCoordinates origin, ExtendedFacing facing) {
        List<ChunkCoordinates> air = new ArrayList<>();
        for (var entry : shape.entrySet()) {
            PieceCell piece = entry.getValue();
            if (piece == null || piece.element != StructureUtility.isAir()) continue;
            ChunkCoordinates local = entry.getKey();
            int[] out = new int[3];
            facing.getWorldOffset(new int[] { local.posX, local.posY, local.posZ }, out);
            air.add(new ChunkCoordinates(origin.posX + out[0], origin.posY + out[1], origin.posZ + out[2]));
        }
        return air;
    }

    Object probe() {
        return probe;
    }

    public BlocksToPlace choices(Cell cell, World world, ItemStack trigger, AutoPlaceEnvironment env) {
        if (cell.element() == null) return BlocksToPlace.create(controller);
        ChunkCoordinates p = cell.offset();
        return cell.element()
            .getBlocksToPlace(probe, world, p.posX, p.posY, p.posZ, trigger, cell.environment(env));
    }

    /** Reuses the full machine check for existing hatches before a build starts. */
    void rememberInstalledHatches(MTEEnhancedMultiBlockBase<?> machine) {
        World world = machine.getBaseMetaTileEntity()
            .getWorld();
        for (ChunkCoordinates p : checkedCells(machine)) {
            if (world.getTileEntity(p.posX, p.posY, p.posZ) instanceof IGregTechTileEntity tile
                && isHatch(tile.getMetaTileEntity())) {
                acceptedHatches.put(p, new InstalledHatch(tile));
            }
        }
    }

    private static boolean isHatch(IMetaTileEntity meta) {
        return meta instanceof MTEHatch || meta instanceof IDualInputHatch;
    }

    private static final class InstalledHatch {

        private final IMetaTileEntity meta;
        private final ForgeDirection front;

        InstalledHatch(IGregTechTileEntity tile) {
            meta = tile.getMetaTileEntity();
            front = tile.getFrontFacing();
        }

        boolean matches(IGregTechTileEntity tile) {
            return meta == tile.getMetaTileEntity() && front == tile.getFrontFacing();
        }
    }

    /** Installed hatches use the position's structure check rather than its auto-placement quota. */
    boolean accepts(Cell cell, World world, ItemStack trigger, ExtendedFacing facing) {
        ChunkCoordinates p = cell.offset();
        if (cell.element() == null) {
            return world.getTileEntity(p.posX, p.posY, p.posZ) instanceof IGregTechTileEntity tile
                && tile.getMetaTileEntity() instanceof MTEEnhancedMultiBlockBase<?>machine
                && machine.getStackForm(1)
                    .isItemEqual(controller)
                && machine.getExtendedFacing() == facing;
        }
        if (world.getTileEntity(p.posX, p.posY, p.posZ) instanceof IGregTechTileEntity tile) {
            if (isHatch(tile.getMetaTileEntity())) {
                InstalledHatch accepted = acceptedHatches.get(p);
                if (accepted != null && accepted.matches(tile)) return true;

                // Checking a hatch may add it to a single-slot list. Keep a successful result for this plan.
                if (!checkInstalledHatch(cell, world, tile)) return false;
                acceptedHatches.put(p, new InstalledHatch(tile));
                return true;
            }
        }
        return cell.element()
            .couldBeValid(probe, world, p.posX, p.posY, p.posZ, trigger)
            && cell.element()
                .check(probe, world, p.posX, p.posY, p.posZ);
    }

    /** A positional probe may use a hatch adder, which normally changes the live hatch's casing texture. */
    public static boolean isProbingHatch(IMetaTileEntity hatch) {
        return HATCH_BEING_PROBED.get() == hatch;
    }

    /** Steam adders reject already populated input lists, even while validating an existing block. */
    private boolean checkInstalledHatch(Cell cell, World world, IGregTechTileEntity tile) {
        Object context = probe;
        if (probe instanceof MTESteamMultiBlockBase<?>
            && (tile.getMetaTileID() == MetaTileEntityIDs.Hatch_Input_Steam.ID
                || (Loader.isModLoaded("sciencenotleisure") && tile.getMetaTileEntity() instanceof CustomFluidHatch))) {
            // GT's steam adder reads the controller ID and coordinates to set the hatch's crafting icon.
            // The temporary controller has a base but is never installed in the world.
            BaseMetaTileEntity base = new BaseMetaTileEntity();
            int[] offset = new int[3];
            cell.facing.getWorldOffset(cell.piece.local, offset);
            ChunkCoordinates p = cell.offset();
            base.xCoord = p.posX - offset[0];
            base.yCoord = p.posY - offset[1];
            base.zCoord = p.posZ - offset[2];
            base.setWorldObj(world);
            base.setInitialValuesAsNBT(null, (short) controller.getItemDamage());
            context = base.getMetaTileEntity();
        }
        ChunkCoordinates p = cell.offset();
        IMetaTileEntity previous = HATCH_BEING_PROBED.get();
        HATCH_BEING_PROBED.set(tile.getMetaTileEntity());
        try {
            return cell.element()
                .check(context, world, p.posX, p.posY, p.posZ);
        } catch (RuntimeException error) {
            throw new IllegalStateException(
                p.posX + ", "
                    + p.posY
                    + ", "
                    + p.posZ
                    + " ("
                    + error.getClass()
                        .getSimpleName()
                    + ")",
                error);
        } finally {
            if (previous == null) HATCH_BEING_PROBED.remove();
            else HATCH_BEING_PROBED.set(previous);
        }
    }

    /** Captures only pieces that the controller itself accepted after rebuilding its hatch lists. */
    static Set<ChunkCoordinates> checkedCells(MTEEnhancedMultiBlockBase<?> machine) {
        if (!machine.mMachine) return java.util.Collections.emptySet();
        Set<ChunkCoordinates> checked = new HashSet<>();
        CHECKED.set(checked);
        try {
            if (!machine.checkStructure(true, machine.getBaseMetaTileEntity())) checked.clear();
            return checked;
        } finally {
            CHECKED.remove();
        }
    }

    /** The GT center walker visits a piece only after the native structure check succeeds. */
    public static void recordCheckedCell(IStructureElement<?> element, World world, int x, int y, int z) {
        Set<ChunkCoordinates> checked = CHECKED.get();
        if (checked != null && element != StructureUtility.notAir()
            && element != StructureUtility.isAir()
            && !(element instanceof IStructureElementCheckOnly<?>)
            && world.blockExists(x, y, z)
            && !world.isAirBlock(x, y, z)) checked.add(new ChunkCoordinates(x, y, z));
    }

    /** Cut uses channels to select geometry and validates installed blocks independently of build material choices. */
    boolean acceptsCut(Cell cell, World world, ItemStack trigger, ExtendedFacing facing) {
        ChunkCoordinates p = cell.offset();
        if (cell.element() == null) return accepts(cell, world, trigger, facing);
        if (world.getTileEntity(p.posX, p.posY, p.posZ) instanceof IGregTechTileEntity tile
            && isHatch(tile.getMetaTileEntity())) return checkInstalledHatch(cell, world, tile);
        return cell.element()
            .check(probe, world, p.posX, p.posY, p.posZ);
    }

    public static ItemStack first(BlocksToPlace choices) {
        if (choices == null || choices.getStacks() == null) return null;
        for (ItemStack stack : choices.getStacks()) if (stack != null) return stack;
        return null;
    }

    public List<Channel> channels(EntityPlayer player, ItemStack projector) {
        ItemStack trigger = ProjectorItem.trigger(projector);
        Layout layout = layout((int) player.posX, (int) player.posY, (int) player.posZ, 0, false);
        AutoPlaceEnvironment env = AutoPlaceEnvironment
            .fromLegacy((p, simulate, count) -> java.util.Collections.emptyMap(), player, c -> {});
        Map<String, Channel> channels = new TreeMap<>();
        for (Cell cell : layout.cells()) {
            if (cell.element() == null) continue;
            for (String name : com.gtnhadjust.structurelib.HologramReplacement.channels(cell.element())) {
                if (channels.containsKey(name) && channels.get(name)
                    .icon() != null) continue;
                ItemStack defaults = trigger.copy();
                ChannelDataAccessor.setChannelData(defaults, name, 1);
                ItemStack icon = first(choices(cell, player.worldObj, defaults, env));
                if (icon == null) {
                    Hint hint = hint(cell, player.worldObj, defaults);
                    if (hint.block != null && hint.block != com.gtnewhorizon.structurelib.StructureLibAPI.getBlockHint()
                        && net.minecraft.item.Item.getItemFromBlock(hint.block) != null)
                        icon = new ItemStack(hint.block, 1, hint.meta);
                }
                if (icon != null) channels.put(name, new Channel(name, icon, 1));
                else channels.putIfAbsent(name, new Channel(name, null, 1));
            }
        }
        if (channels.isEmpty()) {
            ItemStack alternate = trigger.copy();
            alternate.stackSize = trigger.stackSize == 1 ? 2 : 1;
            ProjectorBlueprint other = read(controller, alternate);
            if (other != null && differentTier(other, layout, player.worldObj, trigger, alternate, env)) channels.put(
                ProjectorItem.BUILD_SIZE,
                new Channel(
                    ProjectorItem.BUILD_SIZE,
                    new ItemStack(com.gtnewhorizon.structurelib.StructureLibAPI.getDefaultHologramItem()),
                    1));
        }
        return new ArrayList<>(channels.values());
    }

    private boolean differentTier(ProjectorBlueprint other, Layout layout, World world, ItemStack first,
        ItemStack alternate, AutoPlaceEnvironment env) {
        if (!shape.keySet()
            .equals(other.shape.keySet())) return true;
        Map<ChunkCoordinates, Cell> alternatives = new LinkedHashMap<>();
        for (Cell cell : other
            .placedCells(layout.controller().posX, layout.controller().posY, layout.controller().posZ, layout.facing()))
            alternatives.put(cell.offset(), cell);
        for (Cell cell : layout.cells()) {
            if (cell.element() == null) continue;
            ItemStack original = first(choices(cell, world, first, env));
            ItemStack changed = first(other.choices(alternatives.get(cell.offset()), world, alternate, env));
            if (!ItemStack.areItemStacksEqual(original, changed)) return true;
        }
        return false;
    }
}
