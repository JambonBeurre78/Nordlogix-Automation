package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.menu.RackMenu;
import com.jambonbeurre78.automation.net.bus.BusNetwork;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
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
    public static final int MAX_CC_PERIPHERALS = 48, MAX_CC_METHODS = 96;
    /** What the ComputerCraft bridge last reported seeing: {name, type} and the methods of each. Not saved. */
    private final List<String[]> ccPeripherals = new ArrayList<>();
    private final List<List<String>> ccMethods = new ArrayList<>();
    private long ccSeen = -1;

    public void setCcPeripherals(List<String[]> list, List<List<String>> methods) {
        ccPeripherals.clear();
        ccPeripherals.addAll(list);
        ccMethods.clear();
        ccMethods.addAll(methods);
        ccSeen = level == null ? 0 : level.getGameTime();
    }

    // ---- peripherals seen natively, no computer: data probes on machines (named "<type>_<n>" like ComputerCraft) and the other PLCs on the bus ("plc_<n>")
    private final List<String[]> natPeripherals = new ArrayList<>();
    private final List<List<String>> natMethods = new ArrayList<>();
    private final java.util.Map<String, Object> natLast = new java.util.HashMap<>();

    public List<String[]> nativePeripherals() { return natPeripherals; }

    public List<List<String>> nativeMethods() { return natMethods; }

    /** A peripheral the cabinet reads: a probe's machine, or another cabinet's program. */
    private record Native(String name, String type, BlockPos probe, Direction face, SectionBlockEntity plc) {}

    private static String cleanType(String t) {
        String c = t.replaceAll("^[a-z_0-9]+:", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return c.isEmpty() ? "device" : c;
    }

    /** Every second: lists what the probes face and the other PLCs, runs the bindings aimed at them (in: read into the tag, out: write on change). */
    private void nativeBindings(List<BlockPos> probes, BusNetwork.Reach reach) {
        if (level == null || level.getGameTime() % 20 != 0) return;
        var acc = com.jambonbeurre78.automation.io.Peripherals.ACCESS;
        java.util.Map<String, Native> per = new java.util.LinkedHashMap<>();
        // probes: type from the ComputerCraft peripheral (or the block), numbered by position
        java.util.Map<String, Integer> count = new java.util.HashMap<>();
        List<BlockPos> sorted = new ArrayList<>(probes);
        java.util.Collections.sort(sorted);
        for (BlockPos pp : sorted) {
            BlockState ps = level.getBlockState(pp);
            if (!(ps.getBlock() instanceof com.jambonbeurre78.automation.io.ProbeBlock)) continue;
            Direction f = ps.getValue(com.jambonbeurre78.automation.io.ProbeBlock.FACING);
            BlockPos target = pp.relative(f);
            if (!level.hasChunkAt(target)) continue;
            String type = acc == null ? null : acc.type(level, target, f.getOpposite());
            if (type == null) type = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(target).getBlock()).getPath();
            type = cleanType(type);
            int n = count.merge(type, 1, Integer::sum) - 1;
            per.put(type + "_" + n, new Native(type + "_" + n, type, pp, f, null));
        }
        // the other PLCs on the bus (Ethernet/IP style): each one is a peripheral
        java.util.TreeSet<BlockPos> heads = new java.util.TreeSet<>();
        for (BlockPos l : reach.sections) {
            if (!level.hasChunkAt(l)) continue;
            var h = SectionBlockEntity.headOf(level, l);
            if (h != null && !h.getBlockPos().equals(worldPosition)) heads.add(h.getBlockPos());
        }
        int k = 0;
        for (BlockPos hp : heads) {
            if (level.getBlockEntity(hp) instanceof SectionBlockEntity h) per.put("plc_" + k, new Native("plc_" + k, "nx_plc", null, null, h));
            k++;
        }
        natPeripherals.clear();
        natMethods.clear();
        for (Native nv : per.values()) {
            List<String> ms = new ArrayList<>();
            if (nv.plc != null) {
                ms.add("isRunning");
                ms.add("getFault");
                for (var e : nv.plc.plc.tags.entrySet()) {
                    ms.add("read." + e.getValue()[0]);
                    int area = com.jambonbeurre78.automation.plc.Operand.area(e.getKey());
                    if (area == com.jambonbeurre78.automation.plc.Operand.M || area == com.jambonbeurre78.automation.plc.Operand.MW) ms.add("write." + e.getValue()[0]);
                }
            } else if (acc != null) {
                ms.addAll(acc.methods(level, nv.probe.relative(nv.face), nv.face.getOpposite()));
            }
            natPeripherals.add(new String[]{nv.name, nv.type});
            natMethods.add(ms.size() > MAX_CC_METHODS ? ms.subList(0, MAX_CC_METHODS) : ms);
        }
        if (!plc.running) return;
        for (String[] b : plc.binds) {
            Native nv = per.get(b[0]);
            if (nv == null && b[0].matches("probe\\d+")) {
                // old names: probeN = the Nth probe
                int idx = Integer.parseInt(b[0].substring(5));
                if (idx < sorted.size()) {
                    BlockState ps = level.getBlockState(sorted.get(idx));
                    if (ps.getBlock() instanceof com.jambonbeurre78.automation.io.ProbeBlock) nv = new Native(b[0], "", sorted.get(idx), ps.getValue(com.jambonbeurre78.automation.io.ProbeBlock.FACING), null);
                }
            }
            if (nv == null) continue;
            Integer op = com.jambonbeurre78.automation.station.ProjectFile.address(b[3]);
            if (op == null || !com.jambonbeurre78.automation.plc.Operand.valid(op)) continue;
            boolean bit = com.jambonbeurre78.automation.plc.Operand.area(op) == com.jambonbeurre78.automation.plc.Operand.M;
            if (b[2].equals("in")) {
                Object v = call(nv, acc, b[1], null);
                if (v == null) continue;
                double num = v instanceof Number n ? n.doubleValue() : v instanceof Boolean bo ? (bo ? 1 : 0) : Double.NaN;
                if (bit) plc.mem[com.jambonbeurre78.automation.plc.Operand.index(op)] = num != 0 && !Double.isNaN(num);
                else if (com.jambonbeurre78.automation.plc.Operand.numeric(op) && !Double.isNaN(num)) plc.setValue(op, (float) num);
            } else {
                Object now = bit ? (Object) plc.bit(op) : (Object) (double) plc.value(op);
                String key = b[0] + "/" + b[1];
                if (!now.equals(natLast.get(key))) {
                    natLast.put(key, now);
                    call(nv, acc, b[1], now);
                }
            }
        }
    }

    /** Calls a method of a native peripheral: a probe's machine through the ComputerCraft API, or "read.Tag" / "write.Tag" / "isRunning" / "getFault" on another PLC. */
    private Object call(Native nv, com.jambonbeurre78.automation.io.Peripherals.Access acc, String method, Object arg) {
        if (nv.plc == null) {
            if (acc == null) return null;
            BlockPos t = nv.probe.relative(nv.face);
            return arg == null ? acc.call(level, t, nv.face.getOpposite(), method) : acc.call(level, t, nv.face.getOpposite(), method, arg);
        }
        Plc r = nv.plc.plc;
        switch (method) {
            case "isRunning": return r.running;
            case "getFault": return (double) nv.plc.fault().ordinal();
            default: break;
        }
        boolean write = method.startsWith("write.");
        if (!write && !method.startsWith("read.")) return null;
        Integer op = r.findTag(method.substring(method.indexOf('.') + 1));
        if (op == null) return null;
        int area = com.jambonbeurre78.automation.plc.Operand.area(op), i = com.jambonbeurre78.automation.plc.Operand.index(op);
        if (!write) return area == com.jambonbeurre78.automation.plc.Operand.MW || area == com.jambonbeurre78.automation.plc.Operand.IW || area == com.jambonbeurre78.automation.plc.Operand.QW ? (Object) (double) r.value(op) : (Object) r.bit(op);
        if (area == com.jambonbeurre78.automation.plc.Operand.M) r.mem[i] = arg instanceof Boolean b ? b : arg instanceof Number n && n.doubleValue() != 0;
        else if (area == com.jambonbeurre78.automation.plc.Operand.MW && arg instanceof Number n) r.mw[i] = n.floatValue();
        return null;
    }

    public List<String[]> ccPeripherals() { return ccPeripherals; }

    public List<List<String>> ccMethods() { return ccMethods; }

    /** Game ticks since the bridge last reported (-1: never). */
    public long ccAge() { return ccSeen < 0 || level == null ? -1 : level.getGameTime() - ccSeen; }
    public static final int CAPACITY = 20000;
    private int energy, usage;
    /** Energy in from the field cables or straight into a section (cables and sections forward to the head). */
    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(max, CAPACITY - energy));
            if (!simulate && n > 0) {
                energy += n;
                setChanged();
            }
            return n;
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };
    private final List<BlockPos> modules = new ArrayList<>();
    private final float[] driveActual = new float[8];
    private int viewers, closeDelay = -1, syncTimer, lastSig = -1, sectionCount = 1;
    private Hardware.Fault fault = Hardware.Fault.NO_PSU;
    @Nullable
    private ItemStack lastCpu;
    /** Was in RUN when the power failed: goes back to RUN when it returns (like a PLC set to restart after a power loss). */
    private boolean resumeAfterPower;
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

    public int energy() { return energy; }

    /** FE per tick drawn last tick. */
    public int usage() { return usage; }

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

    // ---- the controller
    public void serverTick() {
        if (level == null || !isHead()) return;
        List<BlockPos> secs = sections();
        sectionCount = secs.size();
        // doors close a little after the last screen, so switching screens does not flap them
        if (closeDelay > 0 && --closeDelay == 0 && viewers == 0) CabinetSectionBlock.setOpen(level, secs, false);
        // what the field cables reach: devices (I/O, drives, modems) and energy sources
        BusNetwork.Reach reach = BusNetwork.reach(level, secs);
        modules.clear();
        modules.addAll(reach.devices);
        List<ItemStack> rack = rack();
        Hardware hw = new Hardware(rack);
        // power: pull from the sources on the cables, then draw what the rack and the running drives need
        for (var src : reach.sources) {
            if (energy >= CAPACITY) break;
            IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, src.getKey(), src.getValue());
            if (e != null) energy += e.extractEnergy(CAPACITY - energy, false);
        }
        int need = hw.draw * Hardware.FE_PER_AMP;
        for (int k = 0; k < 8; k++) need += Math.round(Math.abs(driveActual[k]) / 256f * Hardware.DRIVE_FE);
        boolean powered = hw.supply > 0 && energy >= need;
        if (powered) energy -= need;
        usage = powered ? need : 0;
        fault = hw.fault != Hardware.Fault.NONE ? hw.fault : powered ? Hardware.Fault.NONE : Hardware.Fault.NO_POWER;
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
        if (fault != Hardware.Fault.NONE && plc.running) {
            resumeAfterPower = fault == Hardware.Fault.NO_POWER;
            plc.stop();
        } else if (fault == Hardware.Fault.NONE && resumeAfterPower) {
            resumeAfterPower = false;
            plc.running = true;
        }

        boolean[] inputs = new boolean[32];
        List<BlockPos> outputs = new ArrayList<>(), motors = new ArrayList<>(), analogIns = new ArrayList<>(), analogOuts = new ArrayList<>();
        List<BlockPos> probes = new ArrayList<>();
        for (var it = modules.iterator(); it.hasNext(); ) {
            BlockPos p = it.next();
            if (!level.hasChunkAt(p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof MotorTerminalBlock) {
                motors.add(p);
                continue;
            }
            if (s.getBlock() instanceof com.jambonbeurre78.automation.io.AnalogBlock ab) {
                (ab.output ? analogOuts : analogIns).add(p);
                continue;
            }
            if (s.getBlock() instanceof com.jambonbeurre78.automation.io.ProbeBlock) probes.add(p.immutable());
            if (s.getBlock() instanceof com.jambonbeurre78.automation.net.bus.BusDevice && level.getBlockEntity(p) instanceof com.jambonbeurre78.automation.io.WordSource ws) {
                // ME coupler, probes: numeric words from the devices on the bus into %MW
                float[] w = ws.words();
                for (int i = 0; i < w.length && ws.base() + i < plc.mw.length; i++) plc.mw[ws.base() + i] = w[i];
                continue;
            }
            // modems, engineering stations: on the bus, no I/O
            if (!(s.getBlock() instanceof IoBlock io)) continue;
            int ch = s.getValue(IoBlock.CHANNEL);
            if (io.output) {
                outputs.add(p);
            } else {
                // a channel without its DI card reads nothing
                boolean sig = fault == Hardware.Fault.NONE && ch < hw.inputs && level.hasNeighborSignal(p);
                inputs[ch] |= sig;
                if (s.getValue(IoBlock.LIT) != sig) level.setBlock(p, s.setValue(IoBlock.LIT, sig), Block.UPDATE_CLIENTS);
            }
        }
        // analog inputs: the strongest redstone signal around each module, only on channels a card provides
        java.util.Arrays.fill(plc.iw, 0f);
        for (BlockPos p : analogIns) {
            BlockState s = level.getBlockState(p);
            int ch = s.getValue(com.jambonbeurre78.automation.io.AnalogBlock.CHANNEL);
            if (fault == Hardware.Fault.NONE && ch < hw.analogIn) plc.iw[ch] = Math.max(plc.iw[ch], level.getBestNeighborSignal(p));
        }
        nativeBindings(probes, reach);
        boolean[] out = plc.scan(inputs);
        for (BlockPos p : analogOuts) {
            BlockState s = level.getBlockState(p);
            int ch = s.getValue(com.jambonbeurre78.automation.io.AnalogBlock.CHANNEL);
            int power = ch < hw.analogOut && fault == Hardware.Fault.NONE ? Math.max(0, Math.min(15, Math.round(plc.qw[ch]))) : 0;
            if (s.getValue(com.jambonbeurre78.automation.io.AnalogBlock.POWER) != power)
                level.setBlock(p, s.setValue(com.jambonbeurre78.automation.io.AnalogBlock.POWER, power), Block.UPDATE_ALL);
        }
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
            int power = MotorTerminalBlock.drivesCreate(level, p) ? 0 : Math.min(15, Math.round(Math.abs(rpm) * 15f / 256f));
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
        for (int i = 0; i < 8; i++) sig = sig * 31 + Float.floatToIntBits(plc.iw[i]) + Float.floatToIntBits(plc.qw[i]);
        for (int i = 0; i < 16; i++) sig = sig * 31 + Float.floatToIntBits(plc.mw[i]);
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

        tag.putInt("Fault", fault.ordinal());
        tag.putInt("Energy", energy);
        tag.putInt("Usage", usage);
        tag.putInt("Sections", sectionCount);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        slots.deserializeNBT(reg, tag.getCompound("Slots"));
        plc.loadState(tag.getCompound("State"));
        if (tag.contains("Program")) plc.loadProgram(tag.getCompound("Program"));

        fault = Hardware.Fault.values()[Math.max(0, Math.min(tag.getInt("Fault"), Hardware.Fault.values().length - 1))];
        sectionCount = Math.max(1, tag.getInt("Sections"));
        energy = tag.getInt("Energy");
        usage = tag.getInt("Usage");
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
