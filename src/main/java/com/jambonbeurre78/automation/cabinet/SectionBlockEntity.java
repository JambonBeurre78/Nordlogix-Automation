package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.menu.RackMenu;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The lower half of a cabinet section: its 8 rack slots. The head section (leftmost seen from the front) also runs the
 * controller of the whole cabinet: hardware check, program from the CPU module, I/O modules around, drives, doors.
 */
public class SectionBlockEntity extends BlockEntity {
    public static final int SLOTS = 8;
    /** Radius in which I/O modules and motor terminals link to a cabinet. */
    public static final int LINK_RADIUS = 16;
    private static final Map<Level, Set<BlockPos>> LOADED = Collections.synchronizedMap(new WeakHashMap<>());

    public final ItemStackHandler slots = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof RackModuleItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    };

    // ---- head only
    public final Plc plc = new Plc();
    private final List<BlockPos> modules = new ArrayList<>();
    private final float[] driveActual = new float[8];
    private int viewers, closeDelay = -1, syncTimer, lastSig = -1, sectionCount = 1;
    private Hardware.Fault fault = Hardware.Fault.NO_PSU;
    @Nullable
    private ItemStack lastCpu;
    private boolean firstTick = true;

    public SectionBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.SECTION_BE.get(), pos, state);
    }

    // ---- cabinet layout
    private Direction facing() {
        return getBlockState().getValue(CabinetSectionBlock.FACING);
    }

    private static boolean sectionAt(Level level, BlockPos p, Direction f) {
        if (!level.hasChunkAt(p)) return false;
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof CabinetSectionBlock && s.getValue(CabinetSectionBlock.FACING) == f
                && s.getValue(CabinetSectionBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    /** The head of the cabinet a lower section belongs to: rows longer than 8 sections are split into cabinets of 8. */
    @Nullable
    public static SectionBlockEntity headOf(Level level, BlockPos lower) {
        BlockState s = level.getBlockState(lower);
        if (!(s.getBlock() instanceof CabinetSectionBlock)) return null;
        Direction f = s.getValue(CabinetSectionBlock.FACING);
        Direction left = CabinetSectionBlock.left(f);
        int n = 0;
        BlockPos p = lower;
        while (n < 64 && sectionAt(level, p.relative(left), f)) {
            p = p.relative(left);
            n++;
        }
        BlockPos head = p.relative(left.getOpposite(), (n / CabinetSectionBlock.MAX_SECTIONS) * CabinetSectionBlock.MAX_SECTIONS);
        return level.getBlockEntity(head) instanceof SectionBlockEntity be ? be : null;
    }

    public boolean isHead() {
        return level != null && headOf(level, worldPosition) == this;
    }

    /** The lower blocks of the sections of this (head's) cabinet, left to right. */
    public List<BlockPos> sections() {
        List<BlockPos> out = new ArrayList<>();
        if (level == null) return out;
        Direction f = facing(), right = CabinetSectionBlock.right(f);
        BlockPos p = worldPosition;
        while (out.size() < CabinetSectionBlock.MAX_SECTIONS && sectionAt(level, p, f)) {
            out.add(p);
            p = p.relative(right);
        }
        return out;
    }

    /** The rack slots of every section of this (head's) cabinet, in order. */
    public List<ItemStack> rack() {
        List<ItemStack> out = new ArrayList<>();
        for (SectionBlockEntity s : sectionEntities())
            for (int i = 0; i < SLOTS; i++) out.add(s.slots.getStackInSlot(i));
        return out;
    }

    public List<SectionBlockEntity> sectionEntities() {
        List<SectionBlockEntity> out = new ArrayList<>();
        if (level == null) return out;
        for (BlockPos p : sections()) if (level.getBlockEntity(p) instanceof SectionBlockEntity s) out.add(s);
        return out;
    }

    public Hardware hardware() {
        return new Hardware(rack());
    }

    public Hardware.Fault fault() { return fault; }

    public int sectionCount() { return sectionCount; }

    // ---- loaded sections, for the modules looking for a cabinet
    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) LOADED.computeIfAbsent(level, l -> Collections.synchronizedSet(new java.util.HashSet<>())).add(worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        unregister();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unregister();
    }

    private void unregister() {
        if (level == null) return;
        Set<BlockPos> s = LOADED.get(level);
        if (s != null) s.remove(worldPosition);
    }

    /** The head of the loaded cabinet closest to pos within the link radius, or null. Never loads a chunk. */
    @Nullable
    public static SectionBlockEntity nearestHead(Level level, BlockPos pos) {
        Set<BlockPos> s = LOADED.get(level);
        if (s == null) return null;
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        synchronized (s) {
            for (BlockPos p : s) {
                double d = p.distSqr(pos);
                if (d <= LINK_RADIUS * LINK_RADIUS && d < bd && level.hasChunkAt(p)) {
                    best = p;
                    bd = d;
                }
            }
        }
        return best == null ? null : headOf(level, best);
    }

    public void addModule(BlockPos p) {
        if (!modules.contains(p)) {
            modules.add(p.immutable());
            setChanged();
        }
    }

    private void linkNearbyModules() {
        if (level == null) return;
        for (BlockPos p : BlockPos.betweenClosed(worldPosition.offset(-LINK_RADIUS, -LINK_RADIUS, -LINK_RADIUS),
                worldPosition.offset(LINK_RADIUS, LINK_RADIUS, LINK_RADIUS))) {
            if (!level.hasChunkAt(p)) continue;
            Block b = level.getBlockState(p).getBlock();
            if (b instanceof IoBlock || b instanceof MotorTerminalBlock) addModule(p);
        }
    }

    // ---- the controller
    public void serverTick() {
        if (level == null || !isHead()) return;
        List<BlockPos> secs = sections();
        sectionCount = secs.size();
        // doors close a little after the last screen, so switching screens does not flap them
        if (closeDelay > 0 && --closeDelay == 0 && viewers == 0) CabinetSectionBlock.setOpen(level, secs, false);
        if (firstTick || level.getGameTime() % 100 == Math.floorMod(worldPosition.hashCode(), 100)) {
            firstTick = false;
            linkNearbyModules();
        }
        List<ItemStack> rack = rack();
        Hardware hw = new Hardware(rack);
        fault = hw.fault;
        // the program lives on the CPU: load it when the CPU changes
        ItemStack cpu = hw.cpuSlot >= 0 ? rack.get(hw.cpuSlot) : ItemStack.EMPTY;
        if (cpu != lastCpu) {
            lastCpu = cpu;
            if (cpu.isEmpty()) plc.clearProgram();
            else {
                boolean run = plc.running;
                Hardware.readProgram(cpu, plc);
                plc.running = run;
            }
        }
        if (!hw.ok() && plc.running) plc.stop();

        boolean[] inputs = new boolean[32];
        List<BlockPos> outputs = new ArrayList<>(), motors = new ArrayList<>();
        for (var it = modules.iterator(); it.hasNext(); ) {
            BlockPos p = it.next();
            if (!level.hasChunkAt(p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof MotorTerminalBlock) {
                motors.add(p);
                continue;
            }
            if (!(s.getBlock() instanceof IoBlock io)) {
                it.remove();
                setChanged();
                continue;
            }
            int ch = s.getValue(IoBlock.CHANNEL);
            if (io.output) {
                outputs.add(p);
            } else {
                // a channel without its DI card reads nothing
                boolean sig = ch < hw.inputs && level.hasNeighborSignal(p);
                inputs[ch] |= sig;
                if (s.getValue(IoBlock.LIT) != sig) level.setBlock(p, s.setValue(IoBlock.LIT, sig), Block.UPDATE_CLIENTS);
            }
        }
        boolean[] out = plc.scan(inputs);
        for (BlockPos p : outputs) {
            BlockState s = level.getBlockState(p);
            int ch = s.getValue(IoBlock.CHANNEL);
            boolean on = ch < hw.outputs && out[ch];
            if (s.getValue(IoBlock.LIT) != on) level.setBlock(p, s.setValue(IoBlock.LIT, on), Block.UPDATE_ALL);
        }
        // drives: ramp towards speed 1 or 2 while their run bit is on
        for (int k = 0; k < 8; k++) {
            float target = 0;
            float step = 256f;
            if (k < hw.drives.size()) {
                ItemStack vfd = rack.get(hw.drives.get(k));
                if (plc.running && plc.driveRun[k])
                    target = Hardware.driveParam(vfd, plc.driveFast[k] ? Hardware.SPEED2 : Hardware.SPEED1);
                int ramp = Hardware.driveParam(vfd, Hardware.RAMP);
                step = ramp <= 0 ? 512f : 256f / ramp;
            }
            float a = driveActual[k];
            a = a < target ? Math.min(target, a + step) : Math.max(target, a - step);
            driveActual[k] = a;
            plc.driveSpeed[k] = Math.round(a);
            plc.driveRunning[k] = Math.abs(a) >= 0.5f;
        }
        boolean createTick = level.getGameTime() % 20 == 0;
        for (BlockPos p : motors) {
            BlockState s = level.getBlockState(p);
            int ch = s.getValue(MotorTerminalBlock.CHANNEL);
            int rpm = plc.driveSpeed[ch];
            int power = Math.min(15, Math.round(Math.abs(rpm) * 15f / 256f));
            if (s.getValue(MotorTerminalBlock.POWER) != power) level.setBlock(p, s.setValue(MotorTerminalBlock.POWER, power), Block.UPDATE_ALL);
            // Create: the speed follows the ramp, sent once a second (Create breaks shafts that change speed too often)
            if (createTick || (rpm == 0) != (lastSent(p) == 0)) {
                MotorTerminalBlock.driveNeighbours(level, p, rpm);
                sent.put(p.immutable(), rpm);
            }
        }
        // sync: every 2 ticks while someone watches, at once when an output changes, else once a second
        int sig = 0;
        for (int i = 0; i < 32; i++) sig = sig * 31 + (out[i] ? 1 : 0) + (plc.in[i] ? 2 : 0);
        for (int k = 0; k < 8; k++) sig = sig * 31 + plc.driveSpeed[k];
        if (sig != lastSig || ++syncTimer >= (viewers > 0 ? 2 : 20)) {
            lastSig = sig;
            syncTimer = 0;
            sync();
        }
    }

    private final Map<BlockPos, Integer> sent = new java.util.HashMap<>();

    private int lastSent(BlockPos p) {
        return sent.getOrDefault(p, 0);
    }

    /** Applies a program edit: the program goes back onto the CPU module. */
    public void programChanged() {
        List<ItemStack> rack = rack();
        Hardware hw = new Hardware(rack);
        if (hw.cpuSlot >= 0) {
            ItemStack cpu = rack.get(hw.cpuSlot);
            Hardware.writeProgram(cpu, plc);
            lastCpu = cpu;
            for (SectionBlockEntity s : sectionEntities()) s.setChanged();
        }
        sync();
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- screens and doors
    public void openRack(Player player) {
        if (player instanceof ServerPlayer sp) {
            int n = sections().size();
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new RackMenu(id, inv, this), Component.translatable("screen.mcautomation.rack")),
                    buf -> {
                        buf.writeBlockPos(worldPosition);
                        buf.writeVarInt(n);
                    });
        }
    }

    public void openProgram(Player player) {
        if (player instanceof ServerPlayer sp)
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new CabinetMenu(id, inv, worldPosition), Component.translatable("screen.mcautomation.title")),
                    buf -> buf.writeBlockPos(worldPosition));
    }

    public void viewerAdded() {
        viewers++;
        closeDelay = -1;
        if (level != null) CabinetSectionBlock.setOpen(level, sections(), true);
    }

    public void viewerRemoved() {
        viewers = Math.max(0, viewers - 1);
        if (viewers == 0) closeDelay = 10;
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Slots", slots.serializeNBT(reg));
        CompoundTag st = new CompoundTag();
        plc.saveState(st);
        tag.put("State", st);
        ListTag l = new ListTag();
        for (BlockPos p : modules) l.add(NbtUtils.writeBlockPos(p));
        tag.put("Modules", l);
        tag.putInt("Fault", fault.ordinal());
        tag.putInt("Sections", sectionCount);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        slots.deserializeNBT(reg, tag.getCompound("Slots"));
        plc.loadState(tag.getCompound("State"));
        if (tag.contains("Program")) plc.loadProgram(tag.getCompound("Program"));
        modules.clear();
        for (Tag t : tag.getList("Modules", Tag.TAG_INT_ARRAY)) {
            int[] a = ((IntArrayTag) t).getAsIntArray();
            if (a.length == 3) modules.add(new BlockPos(a[0], a[1], a[2]));
        }
        fault = Hardware.Fault.values()[Math.max(0, Math.min(tag.getInt("Fault"), Hardware.Fault.values().length - 1))];
        sectionCount = Math.max(1, tag.getInt("Sections"));
    }

    /** The client also gets the program (it lives on the CPU on the server) for the program screen. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        saveAdditional(t, reg);
        CompoundTag prog = new CompoundTag();
        plc.saveProgram(prog);
        t.put("Program", prog);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
