package com.jambonbeurre78.automation.mfg;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.jambonbeurre78.automation.drive.BusDevice;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A part-making machine: takes FE, one or two input items, a tool and a USB key, and makes the part of the first recipe of its kind that
 * the key has the program for. It is a node of the ME network (AE2 pattern providers push processing patterns into it, the part goes back
 * to the network), a NET card device (control word: bit 0 enable, 1 reset, setpoint = feed override %) and exposes its inputs and output
 * as an item handler for robots, hoppers and pipes.
 */
public class FabBlockEntity extends GridBlockEntity implements BusDevice, IActionHost, MenuProvider, ICraftingMachine {
    public static final int CAPACITY = 32_000, MAX_RECEIVE = 4_000;
    public static final int ST_IDLE = 0, ST_RUN = 1, ST_NO_KEY = 2, ST_NO_TOOL = 3, ST_FULL = 4, ST_NO_POWER = 5, ST_HOLD = 6, ST_NO_JOB = 7, ST_NOT_FORMED = 8;
    /** Status word bits for the PLC. */
    public static final int B_READY = 1, B_RUNNING = 2, B_DONE = 4, B_FAULT = 8, B_NOKEY = 16, B_NOTOOL = 32, B_NOPOWER = 64, B_FULL = 128;

    public final MachineKind kind;
    public final FabInv inv;
    public final IItemHandler handler = new Handler(true, true);
    /** Handlers of the item ports of a multiblock: input only, output only. */
    public final IItemHandler inputHandler = new Handler(true, false), outputHandler = new Handler(false, true);
    /** Multiblock layout (null for the single block machines, which are always formed). */
    @Nullable
    public final MbLayout layout;
    private final List<BlockPos> parts = new ArrayList<>();
    /** Coolant / lubricant tank filled through the fluid ports: a cooled cut wears the tool half as much (1 mB per tick of work). */
    public final net.neoforged.neoforge.fluids.capability.templates.FluidTank coolant = new net.neoforged.neoforge.fluids.capability.templates.FluidTank(4000);
    private int coolantTicks;
    private double wearAcc;
    int energy;
    double progress;
    @Nullable
    RecipeHolder<MachiningRecipe> job;
    public int status = ST_IDLE;
    private boolean rescan = true, fromGrid;
    private int address, ctrl, override;
    private long busTick = -1000;
    private int lastValue, lastTotal, lastFe;
    /** Autocraft requests through the ME network (NET words, API, CC). */
    public final CraftRequester craft = new CraftRequester(this);
    /** Set false by the API / CC to hold the machine (like the NET enable bit, but without a PLC). */
    private boolean apiEnabled = true;
    private boolean prevStart, prevCancel;

    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(Math.min(max, MAX_RECEIVE), CAPACITY - energy));
            if (!simulate) energy += n;
            return n;
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    public final ContainerData data = new ContainerData() {
        @Override
        public int get(int i) {
            return switch (i) {
                case 0 -> (int) progress;
                case 1 -> lastTotal;
                case 2 -> (int) ((long) energy * 1000 / CAPACITY);
                case 3 -> status;
                case 4 -> toolPermille();
                case 5 -> lastValue;
                case 6 -> networked() ? 1 : 0;
                default -> lastFe;
            };
        }

        @Override public void set(int i, int v) {}
        @Override public int getCount() { return FabMenu.DATA; }
    };

    public FabBlockEntity(BlockPos pos, BlockState state) {
        super(Mfg.BE.get(), pos, state, "fab");
        this.kind = ((FabBlock) state.getBlock()).kind;
        this.layout = state.getBlock() instanceof ControllerBlock c ? c.layout : null;
        node.addService(appeng.api.networking.crafting.ICraftingRequester.class, craft);
        this.inv = new FabInv(kind, () -> level, () -> {
            rescan = true;
            setChanged();
            if (level != null && !level.isClientSide) level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        });
    }

    @Override
    protected Set<Direction> exposedSides() { return layout == null ? EnumSet.allOf(Direction.class) : EnumSet.noneOf(Direction.class); }

    // ---- multiblock
    /** True when this machine was formed with the old (solid box) layout; such machines built before the Modern Industrialization style keep working. */
    private boolean legacyShape;

    /** The shape the machine is formed in (the new layout unless it was formed with the old one). */
    @Nullable
    public MbLayout shape() {
        return layout == null ? null : legacyShape && layout.legacyShape != null ? layout.legacyShape : layout;
    }

    public boolean isLegacyShape() { return legacyShape; }

    public boolean isFormed() {
        return layout == null || getBlockState().hasProperty(ControllerBlock.FORMED) && getBlockState().getValue(ControllerBlock.FORMED);
    }

    /** Checks the structure and forms it. Returns null on success, else the message about the first missing / wrong cell. */
    @Nullable
    public Component tryForm() {
        if (layout == null || level == null || level.isClientSide) return null;
        if (isFormed()) return null;
        Direction f = getBlockState().getValue(FabBlock.FACING);
        List<BlockPos> found = new ArrayList<>();
        MbLayout shape = layout;
        Component err = layout.check(level, worldPosition, f, found);
        if (err != null && layout.legacyShape != null) {
            // not the new layout: machines built with the old solid box (3 x 2 x 3 ...) still form
            List<BlockPos> old = new ArrayList<>();
            if (layout.legacyShape.check(level, worldPosition, f, old) == null) { shape = layout.legacyShape; found = old; err = null; }
        }
        if (err != null) return err;
        legacyShape = shape.legacy;
        int machine = shape.machineIndex();
        for (int z = 0; z < shape.h; z++) for (int y = 0; y < shape.d; y++) for (int x = 0; x < shape.w; x++) {
            if (x == shape.cx && y == shape.cy && z == shape.cz) continue;
            BlockPos p = shape.pos(worldPosition, f, x, y, z);
            BlockState cur = level.getBlockState(p);
            if (!(cur.getBlock() instanceof MbPartBlock)) continue; // hollow cell of the new shape
            int cell = shape.legacy ? shape.cellIndex(x, y, z) : shape.exteriorMask(x, y, z);
            BlockState st = MbPartBlock.formed(cur, machine, cell, f);
            level.setBlock(p, st, 3);
            if (level.getBlockEntity(p) instanceof MbPart part) part.setController(worldPosition);
        }
        parts.clear();
        parts.addAll(found);
        level.setBlock(worldPosition, getBlockState().setValue(ControllerBlock.FORMED, true).setValue(ControllerBlock.LEGACY, legacyShape), 3);
        rescan = true;
        setChanged();
        return null;
    }

    /** The machine is broken (a part was removed, or the controller): every part goes back to a plain casing. */
    public void unform() {
        if (layout == null || level == null || level.isClientSide) return;
        for (BlockPos p : parts) {
            if (!level.isLoaded(p)) continue;
            BlockState st = level.getBlockState(p);
            if (st.getBlock() instanceof MbPartBlock) {
                level.setBlock(p, MbPartBlock.loose(st), 3);
                if (level.getBlockEntity(p) instanceof MbPart part) part.setController(null);
            }
        }
        parts.clear();
        job = null;
        progress = 0;
        BlockState me = getBlockState();
        if (me.getBlock() instanceof ControllerBlock && me.getValue(ControllerBlock.FORMED)) level.setBlock(worldPosition, me.setValue(ControllerBlock.FORMED, false).setValue(ControllerBlock.LEGACY, false), 3);
        legacyShape = false;
        status = ST_NOT_FORMED;
        setChanged();
    }

    public List<BlockPos> parts() { return parts; }

    // ---- accessors for the public API (api/) and the compat modules
    public boolean apiEnabled() { return apiEnabled; }

    public void setApiEnabled(boolean on) {
        apiEnabled = on;
        setChanged();
    }

    /** The recipe being worked on, or null. */
    @Nullable
    public RecipeHolder<MachiningRecipe> currentJob() { return job; }

    /** Progress of the current job, 0..100. */
    public int progressPercent() { return job == null || lastTotal <= 0 ? 0 : (int) Math.min(100, progress * 100 / lastTotal); }

    public double jobProgressTicks() { return progress; }

    public int energyStored() { return energy; }

    /** Programs the USB key in the machine holds (empty without a key). */
    public java.util.Set<String> keyPrograms() {
        return inv.getStackInSlot(FabInv.KEY).getItem() instanceof ProgramKeyItem k && k.kind == kind ? k.programs : java.util.Set.of();
    }

    /** Formed machines are re-checked now and then (an explosion or a piston can remove a part without the block telling us) and their network ports linked. */
    private void multiblockTick(long t) {
        if (t % 40 != 7) return;
        Direction f = getBlockState().getValue(FabBlock.FACING);
        if (t % 200 == 7) {
            var again = shape().check(level, worldPosition, f, new ArrayList<>());
            if (again != null) { unform(); return; }
        }
        for (BlockPos p : parts) if (level.isLoaded(p) && level.getBlockEntity(p) instanceof NetPortBlockEntity np) np.ensureLink(node.getNode());
    }

    @Override
    public Component getDisplayName() { return Component.translatable("block.mcautomation." + kind.blockId); }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory pinv, Player p) { return new FabMenu(id, pinv, worldPosition, kind, inv, data); }

    @Nullable
    @Override
    public IGridNode getActionableNode() { return node.getNode(); }

    // ---- bus (NET card)
    @Override
    public void busWrite(int control, int setpoint) {
        ctrl = control;
        // setpoint: bits 0..7 feed override %, bits 8.. registry id of the item to autocraft; control: bit 2 start (edge), bit 3 cancel / reset (edge), bits 8..23 amount
        override = setpoint & 0xFF;
        boolean start = (control & 4) != 0, cancel = (control & 8) != 0;
        if (level != null && !level.isClientSide) {
            if (start && !prevStart) {
                var it = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(setpoint >> 8);
                craft.request(it == net.minecraft.world.item.Items.AIR ? null : it, (control >> 8) & 0xFFFF);
            }
            if (cancel && !prevCancel) craft.reset();
        }
        prevStart = start;
        prevCancel = cancel;
        busTick = level == null ? 0 : level.getGameTime();
    }

    @Override public int busAddress() { return address; }

    public void nextAddress() { address = (address + 1) % 9; setChanged(); }

    public boolean networked() { return level != null && level.getGameTime() - busTick <= 3; }

    @Override
    public int busWord(int i) {
        if (i == 0) {
            int w = 0;
            ItemStack out = inv.getStackInSlot(FabInv.OUT);
            if (status == ST_IDLE || status == ST_NO_JOB) w |= B_READY;
            if (status == ST_RUN) w |= B_RUNNING;
            if (!out.isEmpty()) w |= B_DONE;
            if (status == ST_NOT_FORMED) w |= B_FAULT;
            if (status == ST_NO_KEY) w |= B_FAULT | B_NOKEY;
            if (status == ST_NO_TOOL) w |= B_FAULT | B_NOTOOL;
            if (status == ST_NO_POWER) w |= B_NOPOWER;
            if (status == ST_FULL) w |= B_FULL;
            return w | (toolPermille() / 10) << 8 | craft.state().code << 16 | craft.progress() * 15 / 100 << 19;
        }
        return i == 1 ? lastValue : (int) (lastTotal <= 0 ? 0 : Math.min(100, progress * 100 / lastTotal));
    }

    /** Percent override of the feed: 100 standalone, the PLC setpoint (10..150, 0 = 100) when networked. */
    private int feedPercent() {
        if (!networked()) return 100;
        return override == 0 ? 100 : Math.max(10, Math.min(150, override));
    }

    private int toolPermille() {
        ItemStack t = inv.getStackInSlot(FabInv.TOOL);
        if (t.isEmpty() || !t.isDamageableItem()) return 0;
        return (t.getMaxDamage() - t.getDamageValue()) * 1000 / t.getMaxDamage();
    }

    // ---- recipes
    private List<RecipeHolder<MachiningRecipe>> candidates(FabInput in) {
        List<RecipeHolder<MachiningRecipe>> out = new ArrayList<>();
        for (var h : level.getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get())) if (h.value().kind() == kind && h.value().assign(in) != null) out.add(h);
        // the most demanding recipe first (the key may hold casing and gear programs: two filaments make a casing, not two gears)
        out.sort(java.util.Comparator.comparingInt((RecipeHolder<MachiningRecipe> h) -> -h.value().inputs().stream().mapToInt(i -> i.count()).sum())
                .thenComparing(h -> h.id().toString()));
        return out;
    }

    private boolean keyHas(String program) {
        return inv.getStackInSlot(FabInv.KEY).getItem() instanceof ProgramKeyItem k && k.kind == kind && k.has(program);
    }

    private boolean toolOk(MachiningRecipe r) {
        if (r.tool().isEmpty()) return true;
        ItemStack t = inv.getStackInSlot(FabInv.TOOL);
        return !t.isEmpty() && BuiltInRegistries.ITEM.getKey(t.getItem()).toString().equals(r.tool());
    }

    private boolean outputRoom(MachiningRecipe r) {
        ItemStack out = inv.getStackInSlot(FabInv.OUT);
        return out.isEmpty() || ItemStack.isSameItemSameComponents(out, r.result()) && out.getCount() + r.result().getCount() <= out.getMaxStackSize();
    }

    /** The first runnable recipe for these inputs, or null with {@link #status} telling why not. */
    @Nullable
    private RecipeHolder<MachiningRecipe> pick(FabInput in, boolean setStatus) {
        var c = candidates(in);
        int st;
        RecipeHolder<MachiningRecipe> found = null;
        if (c.isEmpty()) st = in.a().isEmpty() && in.b().isEmpty() ? ST_IDLE : ST_NO_JOB;
        else {
            st = ST_NO_KEY;
            boolean key = false, tool = false;
            for (var h : c) {
                if (!keyHas(h.value().program())) continue;
                key = true;
                if (!toolOk(h.value())) continue;
                tool = true;
                if (outputRoom(h.value())) { found = h; break; }
            }
            st = found != null ? ST_RUN : !key ? ST_NO_KEY : !tool ? ST_NO_TOOL : ST_FULL;
        }
        if (setStatus) status = st;
        return found;
    }

    private FabInput input() { return new FabInput(inv.getStackInSlot(FabInv.IN_A), inv.getStackInSlot(FabInv.IN_B)); }

    public void serverTick() {
        if (level == null) return;
        craft.tick();
        long t = level.getGameTime();
        if (layout != null) {
            if (!isFormed()) { status = ST_NOT_FORMED; job = null; return; }
            var me = getBlockState();
            // worlds saved before the new layouts: a formed controller without a shape was formed with the old one
            if (me.getValue(ControllerBlock.LEGACY) != legacyShape) level.setBlock(worldPosition, me.setValue(ControllerBlock.LEGACY, legacyShape), 3);
            multiblockTick(t);
        }
        if (job != null && (rescan || t % 20 == 0)) {
            // the job still stands only while its inputs, tool, key and room are there
            var again = pick(input(), false);
            if (again == null || !again.id().equals(job.id())) { job = null; progress = 0; }
        }
        if (job == null && (rescan || t % 10 == 0)) {
            rescan = false;
            job = pick(input(), true);
            if (job != null) progress = 0;
        }
        if (job != null) run();
        else {
            if (status == ST_RUN) status = ST_IDLE;
        }
        if (fromGrid) pushToGrid();
        boolean running = status == ST_RUN;
        BlockState s = getBlockState();
        if (s.getValue(FabBlock.RUNNING) != running) level.setBlock(worldPosition, s.setValue(FabBlock.RUNNING, running), 3);
    }

    private void run() {
        MachiningRecipe r = job.value();
        lastValue = r.value();
        lastTotal = r.ticks();
        if (!apiEnabled || level.hasNeighborSignal(worldPosition) || networked() && (ctrl & 1) == 0) { status = ST_HOLD; lastFe = 0; return; }
        int ov = feedPercent();
        int fe = (int) Math.ceil(r.fe() * ov / 100.0);
        lastFe = fe;
        if (energy < fe) { status = ST_NO_POWER; return; }
        energy -= fe;
        if (layout != null && !coolant.isEmpty() && coolant.drain(1, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount() > 0) coolantTicks++;
        status = ST_RUN;
        progress += ov / 100.0;
        if (progress >= r.ticks()) finish(ov);
        if (level.getGameTime() % 20 == 0) setChanged();
    }

    private void finish(int ov) {
        MachiningRecipe r = job.value();
        FabInput in = input();
        int[] a = r.assign(in);
        if (a == null) { job = null; progress = 0; return; }
        for (int k = 0; k < r.inputs().size(); k++) inv.extractItem(a[k], r.inputs().get(k).count(), false);
        ItemStack out = inv.getStackInSlot(FabInv.OUT);
        if (out.isEmpty()) inv.setStackInSlot(FabInv.OUT, r.result().copy());
        else { out = out.copy(); out.grow(r.result().getCount()); inv.setStackInSlot(FabInv.OUT, out); }
        if (!r.tool().isEmpty() && r.wear() > 0) {
            ItemStack tool = inv.getStackInSlot(FabInv.TOOL).copy();
            // a faster feed wears the tool faster (Taylor: life falls with the square of the speed)
            boolean cooled = coolantTicks * 2 >= r.ticks();
            wearAcc += r.wear() * ov * (double) ov / 10_000.0 * (cooled ? 0.5 : 1.0);
            int dmg = (int) wearAcc;
            wearAcc -= dmg;
            tool.setDamageValue(tool.getDamageValue() + dmg);
            if (tool.getDamageValue() >= tool.getMaxDamage()) {
                tool = ItemStack.EMPTY;
                level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.ITEM_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
            }
            inv.setStackInSlot(FabInv.TOOL, tool);
        }
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new com.jambonbeurre78.automation.api.event.JobFinishedEvent(this, job.id()));
        job = null;
        progress = 0;
        coolantTicks = 0;
        rescan = true;
    }

    private void pushToGrid() {
        ItemStack out = inv.getStackInSlot(FabInv.OUT);
        if (out.isEmpty()) { if (job == null && inv.getStackInSlot(FabInv.IN_A).isEmpty() && inv.getStackInSlot(FabInv.IN_B).isEmpty()) fromGrid = false; return; }
        var g = grid();
        if (g == null) return;
        long n = g.getStorageService().getInventory().insert(AEItemKey.of(out), out.getCount(), Actionable.MODULATE, IActionSource.ofMachine(this));
        if (n > 0) inv.extractItem(FabInv.OUT, (int) n, false);
    }

    // ---- AE2 pattern provider: processing patterns of the machine's recipes
    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        return new PatternContainerGroup(AEItemKey.of(getBlockState().getBlock()), getDisplayName(), List.of());
    }

    @Override
    public boolean acceptsPlans() { return true; }

    @Override
    public boolean pushPattern(IPatternDetails details, KeyCounter[] inputs, Direction dir) {
        if (level == null || job != null || !inv.getStackInSlot(FabInv.IN_A).isEmpty() || !inv.getStackInSlot(FabInv.IN_B).isEmpty()
                || !inv.getStackInSlot(FabInv.OUT).isEmpty()) return false;
        List<ItemStack> stacks = new ArrayList<>();
        for (KeyCounter kc : inputs) {
            for (var e : kc) {
                AEKey k = e.getKey();
                if (!(k instanceof AEItemKey ik) || e.getLongValue() > ik.getMaxStackSize()) return false;
                boolean merged = false;
                for (ItemStack s : stacks) if (ik.matches(s) && s.getCount() + e.getLongValue() <= s.getMaxStackSize()) { s.grow((int) e.getLongValue()); merged = true; }
                if (!merged) stacks.add(ik.toStack((int) e.getLongValue()));
            }
        }
        if (stacks.isEmpty() || stacks.size() > 2) return false;
        FabInput in = new FabInput(stacks.get(0), stacks.size() > 1 ? stacks.get(1) : ItemStack.EMPTY);
        if (pick(in, false) == null) return false;
        inv.setStackInSlot(FabInv.IN_A, in.a());
        if (!in.b().isEmpty()) inv.setStackInSlot(FabInv.IN_B, in.b());
        fromGrid = true;
        rescan = true;
        setChanged();
        return true;
    }

    // ---- automation view: input A, input B, output (tool and key are for the player)
    private final class Handler implements IItemHandler {
        private final boolean in, out;

        Handler(boolean in, boolean out) { this.in = in; this.out = out; }

        // views: both = input A, input B, output; input only = A, B; output only = the output
        @Override public int getSlots() { return in && out ? 3 : in ? 2 : 1; }
        private int map(int s) { return out && (!in || s == 2) ? FabInv.OUT : s; }
        private boolean isOut(int s) { return map(s) == FabInv.OUT; }
        @Override public ItemStack getStackInSlot(int s) { return inv.getStackInSlot(map(s)); }
        @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) { return isOut(s) ? st : inv.insertItem(s, st, sim); }
        @Override public ItemStack extractItem(int s, int n, boolean sim) { return isOut(s) ? inv.extractItem(FabInv.OUT, n, sim) : ItemStack.EMPTY; }
        @Override public int getSlotLimit(int s) { return 64; }
        @Override public boolean isItemValid(int s, ItemStack st) { return !isOut(s) && inv.isItemValid(s, st); }
    }

    /** The item view of the item port of this layout entry. */
    public IItemHandler handlerFor(@Nullable MbLayout.Port port) {
        if (port == null || port.io().equals("both")) return handler;
        return port.io().equals("in") ? inputHandler : outputHandler;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Inv", inv.serializeNBT(reg));
        tag.putInt("Energy", energy);
        tag.putDouble("Progress", progress);
        tag.putInt("Address", address);
        tag.putBoolean("Grid", fromGrid);
        tag.putDouble("WearAcc", wearAcc);
        tag.putBoolean("ApiEnabled", apiEnabled);
        craft.save(tag, reg);
        tag.put("Coolant", coolant.writeToNBT(reg, new CompoundTag()));
        long[] ps = new long[parts.size()];
        for (int i = 0; i < ps.length; i++) ps[i] = parts.get(i).asLong();
        tag.putLongArray("Parts", ps);
        if (layout != null) tag.putBoolean("OldShape", legacyShape);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        inv.deserializeNBT(reg, tag.getCompound("Inv"));
        energy = tag.getInt("Energy");
        progress = tag.getDouble("Progress");
        address = tag.getInt("Address");
        fromGrid = tag.getBoolean("Grid");
        wearAcc = tag.getDouble("WearAcc");
        apiEnabled = !tag.contains("ApiEnabled") || tag.getBoolean("ApiEnabled");
        craft.load(tag, reg);
        if (tag.contains("Coolant")) coolant.readFromNBT(reg, tag.getCompound("Coolant"));
        parts.clear();
        for (long l : tag.getLongArray("Parts")) parts.add(BlockPos.of(l));
        // no shape recorded = saved before the new layouts existed: a machine that was already formed uses the old layout
        legacyShape = layout != null && layout.legacyShape != null && (tag.contains("OldShape") ? tag.getBoolean("OldShape") : !parts.isEmpty());
        rescan = true;
    }
}
