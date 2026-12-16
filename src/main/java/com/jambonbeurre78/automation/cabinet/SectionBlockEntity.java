package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.Config;
import appeng.api.networking.pathing.ControllerState;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import com.jambonbeurre78.automation.part.*;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.menu.RackMenu;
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
public class SectionBlockEntity extends GridBlockEntity implements com.jambonbeurre78.automation.net.NetDevice {
    public static final int SLOTS = 8;
    /** PLC cabinets one ME network (one patch cabinet's sub-network) can run: {@link Config#maxPlc()}. */

    /** Bumped when any rack slot changes or a section loads / unloads: the cached hardware of every cabinet is then rebuilt. */
    private static long RACK_EPOCH;
    /** Hardware and rack list of the last tick, valid while the epoch and the section count are the same. */
    private Hardware hwCache;
    private List<ItemStack> rackCache = List.of();
    private long hwEpoch = -1;
    private int hwSections = -1;
    /** ME network membership of the last tick: valid while it is the same grid with the same number of nodes (and for 100 ticks at most). */
    private appeng.api.networking.IGrid memGrid;
    private int memSize = -1;
    private long memTime = -100;
    private final List<AutoPart> memParts = new ArrayList<>();
    private final List<SectionBlockEntity> memHeads = new ArrayList<>();
    private final List<com.jambonbeurre78.automation.io.ModuleNode> memModules = new ArrayList<>();
    private final List<com.jambonbeurre78.automation.drive.BusDevice> memDrives = new ArrayList<>();
    private final List<com.jambonbeurre78.automation.sensor.SensorNode> memSensors = new ArrayList<>();
    private List<NetworkAdapterPart> lastAdapters = new ArrayList<>();
    /** What the next client update must carry besides the I/O state (see {@link #getUpdatePacket()}). */
    private boolean slotsDirty = true, programDirty = true;
    /** Duration of the last scan in microseconds, ME channels the cabinet uses: shown by Jade (kept in the updates, not saved). */
    private int scanMicros, channelsUsed;

    public int scanMicros() { return scanMicros; }

    public int channelsUsed() { return channelsUsed; }

    public final ItemStackHandler slots = new ItemStackHandler(SLOTS) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof RackModuleItem m && m.family == family();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            RACK_EPOCH++;
            setChanged();
            slotsDirty = true;
            if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    };

    // ---- head only
    public final Plc plc = new Plc();

    // ---- network level 1: the address of this PLC (made only when something needs it), and its remote tags
    private final com.jambonbeurre78.automation.net.NetIdentity netId = new com.jambonbeurre78.automation.net.NetIdentity();
    @Nullable
    private com.jambonbeurre78.automation.net.NetPlc netPlc;

    @Override public com.jambonbeurre78.automation.net.NetIdentity netIdentity() { return netId; }
    @Override public String netKind() { return "plc"; }
    @Override public String netName() { return plcName; }
    @Override public BlockPos netPos() { return worldPosition; }

    @Override
    public boolean sameDevice(net.minecraft.world.level.block.entity.BlockEntity other) {
        return other instanceof SectionBlockEntity s && (sectionEntities().contains(s) || s.sectionEntities().contains(this));
    }

    @Override
    public void netChanged() {
        for (SectionBlockEntity s : sectionEntities()) if (s != this) {
            s.netId.copyFrom(netId);
            s.setChanged();
        }
        setChanged();
    }

    @Override
    public String netState() {
        return fault != Hardware.Fault.NONE ? "fault" : plc.running ? "run" : "stop";
    }

    /** The remote tags this PLC uses right now, for the network page. */
    public net.minecraft.nbt.ListTag netLinks() {
        var out = new net.minecraft.nbt.ListTag();
        if (netPlc == null) return out;
        for (var l : netPlc.exchange().links()) {
            var c = new CompoundTag();
            c.putString("Unit", l.unit);
            c.putString("Key", l.key);
            c.putInt("Q", l.quality().ordinal());
            c.putInt("W", l.writeQuality().ordinal());
            c.putBoolean("Wr", l.writeQuality() != com.jambonbeurre78.automation.net.lan.TagExchange.Quality.PENDING);
            c.putDouble("V", l.value());
            out.add(c);
        }
        return out;
    }

    /** The address of this cabinet (made now if it has none); a section added at the left of a cabinet keeps the address of the cabinet. */
    @Nullable
    public com.jambonbeurre78.automation.net.lan.AddressDirectory.Entry ensureNet() {
        if (!netId.has()) for (SectionBlockEntity s : sectionEntities()) if (s != this && s.netId.has()) {
            netId.copyFrom(s.netId);
            break;
        }
        return com.jambonbeurre78.automation.net.NetService.ensure(this);
    }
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

    /** A peripheral the cabinet reads: the machine a network adapter faces, or another cabinet's program. */
    private record Native(String name, String type, @Nullable NetworkAdapterPart adapter, @Nullable SectionBlockEntity plc) {}

    private static String cleanType(String t) {
        String c = t.replaceAll("^[a-z_0-9]+:", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return c.isEmpty() ? "device" : c;
    }

    /** Every second: lists what the adapters face and the other PLCs, runs the bindings aimed at them (in: read into the tag, out: write on change). */
    private void nativeBindings(List<NetworkAdapterPart> adapters, List<SectionBlockEntity> heads) {
        if (level == null || level.getGameTime() % 20 != 0) return;
        var acc = com.jambonbeurre78.automation.io.Peripherals.ACCESS;
        java.util.Map<String, Native> per = new java.util.LinkedHashMap<>();
        // adapters: type from the ComputerCraft peripheral (or the block), numbered by position
        java.util.Map<String, Integer> count = new java.util.HashMap<>();
        for (NetworkAdapterPart a : adapters) {
            BlockPos target = a.target();
            if (!level.hasChunkAt(target)) continue;
            String type = acc == null ? null : acc.type(level, target, a.faceOfTarget());
            if (type == null) type = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(target).getBlock()).getPath();
            type = cleanType(type);
            int n = count.merge(type, 1, Integer::sum) - 1;
            per.put(type + "_" + n, new Native(type + "_" + n, type, a, null));
        }
        // the other PLCs on the network (Ethernet/IP style): each one is a peripheral
        int k = 0;
        for (SectionBlockEntity h : heads) {
            if (h == this) continue;
            per.put("plc_" + k, new Native("plc_" + k, "nx_plc", null, h));
            k++;
        }
        natPeripherals.clear();
        natMethods.clear();
        for (Native nv : per.values()) {
            List<String> ms = new ArrayList<>();
            if (nv.plc != null) {
                ms.add("isRunning");
                ms.add("getFault");
                boolean up = upstream(nv.plc);
                for (var e : nv.plc.plc.tags.entrySet()) {
                    if (up && !nv.plc.plc.isShared(e.getKey())) continue;
                    ms.add("read." + e.getValue()[0]);
                    int area = com.jambonbeurre78.automation.plc.Operand.area(e.getKey());
                    if (area == com.jambonbeurre78.automation.plc.Operand.M || area == com.jambonbeurre78.automation.plc.Operand.MW) ms.add("write." + e.getValue()[0]);
                }
            } else if (acc != null) {
                ms.addAll(acc.methods(level, nv.adapter.target(), nv.adapter.faceOfTarget()));
            }
            natPeripherals.add(new String[]{nv.name, nv.type});
            natMethods.add(ms.size() > MAX_CC_METHODS ? ms.subList(0, MAX_CC_METHODS) : ms);
        }
        if (!plc.running) return;
        for (String[] b : plc.binds) {
            Native nv = per.get(b[0]);
            if (nv == null && b[0].matches("probe\\d+")) {
                int idx = Integer.parseInt(b[0].substring(5));
                if (idx < adapters.size()) nv = new Native(b[0], "", adapters.get(idx), null);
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

    private List<SectionBlockEntity> chain = new ArrayList<>();

    /** Data flows down the chain of cabinets: a cabinet nearer the ME uplink is upstream, and only its shared tags are open to the ones below. */
    private boolean upstream(SectionBlockEntity other) {
        return chain.indexOf(other) < chain.indexOf(this);
    }

    /** Calls a method of a native peripheral: a machine through the ComputerCraft API, or "read.Tag" / "write.Tag" / "isRunning" / "getFault" on another PLC. */
    private Object call(Native nv, com.jambonbeurre78.automation.io.Peripherals.Access acc, String method, Object arg) {
        if (nv.plc == null) {
            if (acc == null) return null;
            BlockPos t = nv.adapter.target();
            return arg == null ? acc.call(level, t, nv.adapter.faceOfTarget(), method) : acc.call(level, t, nv.adapter.faceOfTarget(), method, arg);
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
        if (upstream(nv.plc) && !r.isShared(op)) return null;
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
    /** Strong current goes into the cabinet from outside (any energy cable): the buffer feeds the rack and every network adapter. */
    public static final int CAPACITY = 2_000_000;
    private int energy, usage, capsFor = -1;
    /** Energy in from the field cables or straight into a section (cables and sections forward to the head). */
    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(max, Config.buffer() - energy));
            if (!simulate && n > 0) {
                energy += n;
                setChanged();
            }
            return n;
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return Config.buffer(); }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };
    private final float[] driveActual = new float[8];
    private int viewers, closeDelay = -1, syncTimer, lastSig = -1, sectionCount = 1;
    private Hardware.Fault fault = Hardware.Fault.NO_PSU;
    @Nullable
    private ItemStack lastCpu;
    /** Was in RUN when the power failed: goes back to RUN when it returns (like a PLC set to restart after a power loss). */
    private boolean resumeAfterPower;
    /** Who placed the cabinet, and whether only they (and their team, and operators) may command the PLC. */
    @Nullable
    private java.util.UUID ownerId;
    private String ownerName = "";
    private boolean locked;

    @Nullable
    public java.util.UUID ownerId() { return ownerId; }

    public String ownerName() { return ownerName; }

    public boolean isLocked() { return locked; }

    /** The first player to place a cabinet section owns the PLC. */
    public void claim(Player p) {
        if (ownerId != null) return;
        // a section added to a cabinet that already has an owner (it may become the new head) joins that owner's PLC
        for (SectionBlockEntity s : sectionEntities())
            if (s != this && s.ownerId != null) {
                ownerId = s.ownerId;
                ownerName = s.ownerName;
                locked = s.locked;
                sync();
                return;
            }
        ownerId = p.getUUID();
        ownerName = p.getGameProfile().getName();
        locked = Config.lockNew();
        sync();
    }

    public void setLocked(boolean l) {
        locked = l;
        sync();
    }

    /** The PLC's name (renamed with a name tag, an anvil-named cabinet or the engineering tool); empty = PLC_n. */
    private String plcName = "";

    public String customName() { return plcName; }

    public void setPlcName(String n) {
        String c = n == null ? "" : n.trim().replaceAll("[^A-Za-z0-9_]", "_");
        if (c.length() > 20) c = c.substring(0, 20);
        if (!c.isEmpty() && Character.isDigit(c.charAt(0))) c = "P" + c;
        plcName = c;
        setChanged();
        sync();
    }

    /** What the engineering tool, the HMI and the other PLCs call the PLC at index i of the network's (sorted) heads. */
    public static String nameOf(List<SectionBlockEntity> heads, int i) {
        String n = i >= 0 && i < heads.size() ? heads.get(i).plcName : "";
        return n.isEmpty() ? "PLC_" + (i + 1) : n;
    }
    /** Names of the machines the PLC sees (for the engineering tool). */
    private java.util.Set<String> lastUnits = java.util.Set.of();

    public java.util.Set<String> units() { return lastUnits; }

    /** The network couplers on this cabinet's ME network. */
    public List<NetworkAdapterPart> gridAdapters() {
        var g = grid();
        return g == null ? List.of() : new ArrayList<>(g.getMachines(NetworkAdapterPart.class));
    }
    private boolean firstTick = true;

    public SectionBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.SECTION_BE.get(), pos, state, "cabinet");
    }

    // ---- cabinet layout
    private Direction facing() {
        return getBlockState().getValue(CabinetSectionBlock.FACING);
    }

    /** The family of this cabinet (set by its block). */
    public Family family() {
        return getBlockState().getBlock() instanceof CabinetSectionBlock b ? b.family() : Family.NORDLOGIX;
    }

    /** A lower section of the same block (a Redwell chassis never joins a Nordlogix cabinet) facing `f`. */
    private static boolean sectionAt(Level level, BlockPos p, Direction f, Block block) {
        if (!level.hasChunkAt(p)) return false;
        BlockState s = level.getBlockState(p);
        return s.getBlock() == block && s.getValue(CabinetSectionBlock.FACING) == f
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
        while (n < 64 && sectionAt(level, p.relative(left), f, s.getBlock())) {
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
        Block own = getBlockState().getBlock();
        while (out.size() < CabinetSectionBlock.MAX_SECTIONS && sectionAt(level, p, f, own)) {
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

    @Override
    protected java.util.Set<Direction> exposedSides() {
        return java.util.EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
    }

    /** Takes energy for a network adapter (PoE), keeping what the cabinet itself needs. */
    public int drawPoe(int want) {
        int take = Math.min(want, Math.max(0, energy - usage * 2));
        if (take > 0) energy -= take;
        return Math.max(0, take);
    }

    // ---- the controller
    public void serverTick() {
        if (level == null || !isHead()) return;
        List<BlockPos> secs = sections();
        // cables cache the energy capability: asked during chunk load (head not there yet) or before sections joined, it stayed null
        if (secs.size() != capsFor) {
            capsFor = secs.size();
            for (BlockPos q : secs) {
                level.invalidateCapabilities(q);
                level.invalidateCapabilities(q.above());
            }
        }
        sectionCount = secs.size();
        // doors close a little after the last screen, so switching screens does not flap them
        if (closeDelay > 0 && --closeDelay == 0 && viewers == 0) CabinetSectionBlock.setOpen(level, secs, false);
        // the hardware only changes with the rack: rebuilt when a slot or a section changed, not every tick
        if (hwCache == null || hwEpoch != RACK_EPOCH || hwSections != secs.size()) {
            rackCache = rack();
            hwCache = new Hardware(rackCache);
            hwEpoch = RACK_EPOCH;
            hwSections = secs.size();
        }
        List<ItemStack> rack = rackCache;
        Hardware hw = hwCache;
        // the ME network the cabinet is on: devices clipped on its cables, the other PLCs, the rules of the network
        var grid = grid();
        boolean controlled = false;
        if (grid != null) {
            long now = level.getGameTime();
            boolean stale = grid != memGrid || grid.size() != memSize || now - memTime >= 100 || now < memTime;
            if (!stale) for (SectionBlockEntity h : memHeads) if (h.isRemoved()) { stale = true; break; }
            if (stale) {
                memGrid = grid;
                memSize = grid.size();
                memTime = now;
                memParts.clear();
                memHeads.clear();
                memModules.clear();
                // AE2 indexes machines by their exact class
                for (Class<? extends AutoPart> c : java.util.List.of(DigitalPart.class, NetworkAdapterPart.class, StockPart.class))
                    memParts.addAll(grid.getMachines(c));
                memModules.addAll(grid.getMachines(com.jambonbeurre78.automation.io.ModuleNode.class));
                memDrives.clear();
                for (var d : grid.getMachines(com.jambonbeurre78.automation.drive.DriveBlockEntity.class)) if (!d.isRemoved()) memDrives.add(d);
                for (var d : grid.getMachines(com.jambonbeurre78.automation.robot.RobotBlockEntity.class)) if (!d.isRemoved()) memDrives.add(d);
                for (var d : grid.getMachines(com.jambonbeurre78.automation.mfg.FabBlockEntity.class)) if (!d.isRemoved()) memDrives.add(d);
                memSensors.clear();
                for (var d : grid.getMachines(com.jambonbeurre78.automation.sensor.SensorNode.class)) if (!d.isRemoved()) memSensors.add(d);
                for (SectionBlockEntity h : grid.getMachines(SectionBlockEntity.class)) if (h.isHead() && !h.isRemoved()) memHeads.add(h);
                memHeads.sort(java.util.Comparator.comparing(SectionBlockEntity::getBlockPos));
                memParts.sort(java.util.Comparator.comparing((AutoPart q) -> q.hostPos()).thenComparing(AutoPart::getSide));
                memModules.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.io.ModuleNode::getBlockPos));
            }
            controlled = grid.getPathingService().getControllerState() != ControllerState.NO_CONTROLLER;
        } else if (memGrid != null) {
            memGrid = null;
            memSize = -1;
            memParts.clear();
            memHeads.clear();
            memModules.clear();
            memDrives.clear();
            memSensors.clear();
        }
        List<AutoPart> parts = memParts;
        List<SectionBlockEntity> heads = memHeads;
        List<com.jambonbeurre78.automation.io.ModuleNode> modules = memModules;
        int rank = heads.indexOf(this);
        chain = heads;
        // PoE: the first cabinet hands energy on to the machines through the network adapters
        if (rank == 0) for (AutoPart q : parts) if (q instanceof NetworkAdapterPart a) a.powerTarget(this);
        int need = hw.draw * Config.fePerAmp();
        for (int k = 0; k < 8; k++) need += Math.round(Math.abs(driveActual[k]) / 256f * Config.driveFe());
        boolean powered = hw.supply > 0 && energy >= need;
        if (powered) energy -= need;
        usage = powered ? need : 0;
        fault = hw.fault != Hardware.Fault.NONE ? hw.fault : controlled ? Hardware.Fault.ON_CONTROLLER : rank >= Config.maxPlc() ? Hardware.Fault.TOO_MANY
                : hw.cpuTier > 0 && plc.tags.size() > Hardware.tagCap(hw.cpuTier) ? Hardware.Fault.OVERSIZE
                : powered ? Hardware.Fault.NONE : Hardware.Fault.NO_POWER;
        // the program lives on the CPU: load it when the CPU changes
        ItemStack cpu = hw.cpuSlot >= 0 ? rack.get(hw.cpuSlot) : ItemStack.EMPTY;
        if (cpu != lastCpu) {
            lastCpu = cpu;
            if (cpu.isEmpty()) plc.clearProgram();
            else {
                boolean run = plc.running;
                Hardware.readProgram(cpu, plc);
                plc.running = run;
                programDirty = true;
            }
        }
        if (fault != Hardware.Fault.NONE && plc.running) {
            resumeAfterPower = fault == Hardware.Fault.NO_POWER;
            plc.stop();
        } else if (fault == Hardware.Fault.NONE && resumeAfterPower) {
            resumeAfterPower = false;
            plc.start(false);   // power is back: a warm restart, like a real CPU
        }

        boolean stockDone = false;
        boolean[] inputs = new boolean[32];
        List<DigitalPart> dOuts = new ArrayList<>();
        List<com.jambonbeurre78.automation.io.ModuleNode> aOuts = new ArrayList<>(), terms = new ArrayList<>(), dModOuts = new ArrayList<>(), lights = new ArrayList<>();
        List<NetworkAdapterPart> adapters = new ArrayList<>();
        java.util.Arrays.fill(plc.iw, 0f);
        // network card: the cyclic data of the drives on the bus (status, speed, current) into %IW8..
        // (drives and robots need a NET card, the counters of encoders an HSC card; both kinds of card give slots)
        List<com.jambonbeurre78.automation.drive.BusDevice> allDevices = new ArrayList<>(memDrives);
        for (var sn : memSensors) if (sn.counterOn()) allDevices.add(sn);
        List<com.jambonbeurre78.automation.drive.BusDevice> netDrives = hw.netSlots > 0
                ? com.jambonbeurre78.automation.drive.DriveBus.assign(allDevices.stream().filter(x -> !x.isRemoved()).toList(), hw.netSlots) : List.of();
        for (int k = 0; k < netDrives.size(); k++) {
            var d = netDrives.get(k);
            if (d == null || !served(d, hw)) continue;
            plc.iw[com.jambonbeurre78.automation.drive.DriveBus.iwStatus(k)] = d.busWord(0);
            plc.iw[com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(k)] = d.busWord(1);
            plc.iw[com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(k)] = d.busWord(2);
        }
        for (AutoPart q : parts) {
            if (q instanceof DigitalPart d) {
                if (d.output) dOuts.add(d);
                else if (fault == Hardware.Fault.NONE && d.channel() < hw.inputs && d.signal()) inputs[d.channel()] = true;
            } else if (q instanceof NetworkAdapterPart a) adapters.add(a);
            else if (q instanceof StockPart st && !stockDone) {
                // stock of the ME network behind the patch cabinet, into %MW8..
                stockDone = true;
                float[] w = st.words();
                for (int i = 0; i < w.length; i++) plc.mw[8 + i] = w[i];
            }
        }
        // field sensors: input bits and analog words
        if (fault == Hardware.Fault.NONE) for (var sn : memSensors) {
            var kind = sn.kind();
            int ch = sn.channel();
            if (kind.digital && ch < hw.inputs && sn.digital()) inputs[ch] = true;
            if (kind.analog && ch < hw.analogIn) plc.iw[ch] = Math.max(plc.iw[ch], sn.analog());
        }
        for (var m : modules) {
            if (m.isLightController()) lights.add(m);
            else if (m.isDigital()) {
                if (m.isOutput()) dModOuts.add(m);
                else if (fault == Hardware.Fault.NONE && m.channel() < hw.inputs && m.signal()) inputs[m.channel()] = true;
            } else if (m.isAnalog()) {
                if (m.isOutput()) aOuts.add(m);
                else if (fault == Hardware.Fault.NONE && m.channel() < hw.analogIn) plc.iw[m.channel()] = Math.max(plc.iw[m.channel()], m.reading());
            } else terms.add(m);
        }
        // the first adapters also give energy / fluid / item levels as words: %MW16.. (4 words each)
        for (int i = 0; i < adapters.size() && i < 4; i++) {
            float[] w = adapters.get(i).words();
            for (int j = 0; j < 4; j++) plc.mw[16 + 4 * i + j] = w[j];
        }
        // MDG machines watched by a running PLC through a coupler are supervised: they run better (MDG's PlantControl)
        if (plc.running && fault == Hardware.Fault.NONE && level.getGameTime() % 20 == 0)
            for (NetworkAdapterPart a : adapters) com.jambonbeurre78.automation.compat.MdgMotors.supervise(level, a.target(), 60);
        nativeBindings(adapters, heads);
        // named machines (UNIT.KEY in Structured Text): the couplers by name, duplicates numbered _2, _3 by position
        java.util.Map<String, NetworkAdapterPart> units = new java.util.HashMap<>();
        adapters.sort(java.util.Comparator.comparing(NetworkAdapterPart::hostPos));
        for (NetworkAdapterPart a : adapters) {
            String n = a.unitName(), u = n;
            for (int k = 2; units.containsKey(u); k++) u = n + "_" + k;
            units.put(u, a);
        }
        lastUnits = units.keySet();
        java.util.Set<String> peers = new java.util.HashSet<>();
        for (int k = 0; k < heads.size(); k++) peers.add(nameOf(heads, k).toUpperCase(java.util.Locale.ROOT));
        plc.peerNames = peers;
        // network level 1 (config): remote tags and the quality / fallback of the ones that are down; nothing at all while it is off
        if (Config.netEnabled() && level instanceof net.minecraft.server.level.ServerLevel sl) {
            if (netPlc == null) netPlc = new com.jambonbeurre78.automation.net.NetPlc(this, com.jambonbeurre78.automation.net.NetPlc.budget(sl));
            netPlc.setLocal(level.getGameTime(), heads);
            if (netId.has() && (level.getGameTime() + worldPosition.asLong()) % com.jambonbeurre78.automation.net.NetService.MAINTAIN_TICKS == 0)
                com.jambonbeurre78.automation.net.NetService.maintain(this);
        } else netPlc = null;
        final com.jambonbeurre78.automation.net.NetPlc netNow = netPlc;
        plc.remoteNames = netNow == null ? java.util.Set.of() : netNow.remoteNames();
        plc.external = new com.jambonbeurre78.automation.plc.Plc.External() {
            @Override
            public double get(String unit, String key) {
                NetworkAdapterPart a = units.get(unit);
                if (a != null) return a.signal(key);
                if (netNow != null) {
                    Double d = netNow.get(unit, key);
                    if (d != null) return d;
                }
                // PLC_n.Tag / NAME.MW3: another PLC of the network (by its name or PLC_n), its #shared tags only
                int named = -1;
                for (int k = 0; k < heads.size(); k++) if (nameOf(heads, k).equalsIgnoreCase(unit)) named = k;
                if (named >= 0 || unit.startsWith("PLC_")) try {
                    int n = named >= 0 ? named : Integer.parseInt(unit.substring(4)) - 1;
                    if (n < 0 || n >= heads.size()) return 0;
                    com.jambonbeurre78.automation.plc.Plc o = heads.get(n).plc;
                    Integer op = o.findTag(key);
                    if (op == null) {
                        int ad = com.jambonbeurre78.automation.plc.Plc.parseAddress(key);
                        op = ad < 0 ? null : ad;
                    }
                    if (op == null || !o.isShared(op)) return 0;
                    return com.jambonbeurre78.automation.plc.Operand.numeric(op) ? o.value(op) : o.bit(op) ? 1 : 0;
                } catch (NumberFormatException e) {
                    return 0;
                }
                return 0;
            }

            @Override
            public void set(String unit, String key, double value) {
                NetworkAdapterPart a = units.get(unit);
                if (a != null) a.command(key, value);
                else if (netNow != null) netNow.set(unit, key, value);
            }
        };
        long t0 = System.nanoTime();
        plc.dayTime = level == null ? 0 : level.getDayTime();
        boolean[] out = plc.scan(inputs);
        if (netNow != null) netNow.tick(level.getGameTime(), heads);
        scanMicros = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - t0) / 1000);
        if (plc.running && fault == Hardware.Fault.NONE) for (NetworkAdapterPart a : adapters) a.flushCommands();
        else for (NetworkAdapterPart a : adapters) a.failSafe();   // a stopped or faulted PLC takes its commands back to 0
        // a coupler that left the network since the last scan (cable cut, part broken) lost its link: fail-safe
        for (NetworkAdapterPart a : lastAdapters) if (!adapters.contains(a)) a.failSafe();
        lastAdapters = new ArrayList<>(adapters);
        // the control and setpoint words out to the drives (a stopped or faulted PLC sends zeros: the drives stop)
        boolean cyclic = plc.running && fault == Hardware.Fault.NONE;
        for (int k = 0; k < netDrives.size(); k++) {
            var d = netDrives.get(k);
            if (d == null || !served(d, hw)) continue;
            d.busWrite(cyclic ? word16(plc.qw[com.jambonbeurre78.automation.drive.DriveBus.qwControl(k)]) & 0xFFFF : 0,
                    cyclic ? wide(plc.qw[com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(k)]) : 0);
        }
        // a PLC drives only the channels its own modules give: with several PLCs on one network, the others leave them alone
        for (var a : aOuts)
            if (a.channel() < hw.analogOut) a.setPower(fault == Hardware.Fault.NONE ? a.scaleOut(plc.qw[a.channel()]) : 0);
        for (DigitalPart d : dOuts) if (d.channel() < hw.outputs) d.setOutput(fault == Hardware.Fault.NONE && out[d.channel()]);
        for (var d : dModOuts) if (d.channel() < hw.outputs) d.setLit(fault == Hardware.Fault.NONE && out[d.channel()]);
        // wireless light controllers: their 8 outputs to the light channels of Mekanism Diesel Generators
        for (var l : lights) l.driveLights(fault == Hardware.Fault.NONE ? out : null, hw.outputs);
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
        for (var t : terms) {
            if (t.channel() >= hw.drives.size()) continue;   // no drive module for this terminal in this cabinet
            int rpm = plc.driveSpeed[t.channel()];
            // Create: the speed follows the ramp, sent once a second (Create breaks shafts that change speed too often)
            boolean send = createTick || (rpm == 0) != (sent.getOrDefault(t, 0) == 0);
            if (send) sent.put(t, rpm);
            t.drive(rpm, send);
        }
        // sync: every 2 ticks while someone watches, at once when an output changes, else once a second
        int sig = 0;
        for (int i = 0; i < 32; i++) sig = sig * 31 + (out[i] ? 1 : 0) + (plc.in[i] ? 2 : 0);
        for (int i = 0; i < 32; i++) sig = sig * 31 + Float.floatToIntBits(plc.iw[i]) + Float.floatToIntBits(plc.qw[i]);
        for (int i = 0; i < 16; i++) sig = sig * 31 + Float.floatToIntBits(plc.mw[i]);
        for (int k = 0; k < 8; k++) sig = sig * 31 + plc.driveSpeed[k];
        if (sig != lastSig || ++syncTimer >= (viewers > 0 ? Config.syncWatched() : Config.syncIdle())) {
            lastSig = sig;
            syncTimer = 0;
            var gn = node.getNode();
            channelsUsed = gn == null ? 0 : gn.getUsedChannels();
            sync();
        }
    }

    /** A slot's device is served by the card of its kind: encoders by an HSC card, drives and robots by a NET card. */
    public static boolean served(com.jambonbeurre78.automation.drive.BusDevice d, Hardware hw) {
        return d instanceof com.jambonbeurre78.automation.sensor.SensorNode ? hw.hscCards > 0 : hw.netCards > 0;
    }

    /** A set point word read as a DINT (positions, counter presets), exact up to what a REAL word holds. */
    private static int wide(float v) {
        return Math.max(-16_777_215, Math.min(16_777_215, Math.round(v)));
    }

    private static int word16(float v) {
        return Math.max(-32768, Math.min(32767, Math.round(v)));
    }

    private final Map<com.jambonbeurre78.automation.io.ModuleNode, Integer> sent = new WeakHashMap<>();

    /** Applies a program edit: the program goes back onto the CPU module. */
    public void programChanged() {
        programDirty = true;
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
        programDirty = true;
        sync();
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
        save(tag, reg, true);
    }

    private void save(CompoundTag tag, HolderLookup.Provider reg, boolean withSlots) {
        super.saveAdditional(tag, reg);
        if (withSlots) tag.put("Slots", slots.serializeNBT(reg));
        CompoundTag st = new CompoundTag();
        plc.saveState(st);
        tag.put("State", st);

        tag.putInt("Fault", fault.ordinal());
        tag.putInt("Energy", energy);
        if (!plcName.isEmpty()) tag.putString("PlcName", plcName);
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
            tag.putString("OwnerName", ownerName);
        }
        tag.putBoolean("Locked", locked);
        netId.save(tag);
        tag.putInt("ScanUs", scanMicros);
        tag.putInt("Channels", channelsUsed);
        tag.putBoolean("Resume", resumeAfterPower);
        tag.putInt("Usage", usage);
        tag.putInt("Sections", sectionCount);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        // a client update without the rack slots (see getUpdatePacket) keeps the ones it has
        if (tag.contains("Slots")) slots.deserializeNBT(reg, tag.getCompound("Slots"));
        plc.loadState(tag.getCompound("State"));
        if (tag.contains("Program")) plc.loadProgram(tag.getCompound("Program"));

        fault = Hardware.Fault.values()[Math.max(0, Math.min(tag.getInt("Fault"), Hardware.Fault.values().length - 1))];
        sectionCount = Math.max(1, tag.getInt("Sections"));
        energy = tag.getInt("Energy");
        plcName = tag.getString("PlcName");
        ownerId = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        ownerName = tag.getString("OwnerName");
        locked = tag.getBoolean("Locked");
        netId.load(tag);
        scanMicros = tag.getInt("ScanUs");
        channelsUsed = tag.getInt("Channels");
        resumeAfterPower = tag.getBoolean("Resume");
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

    /**
     * The updates that follow a change of outputs / values (several a second while someone watches) carry the I/O and
     * memory state, not the program nor the rack slots: those go with the update that follows a change of either, when a
     * screen opens, and with the chunk (getUpdateTag).
     */
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this, (be, reg) -> ((SectionBlockEntity) be).leanTag(reg));
    }

    private CompoundTag leanTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        save(t, reg, slotsDirty);
        if (programDirty) {
            CompoundTag prog = new CompoundTag();
            plc.saveProgram(prog);
            t.put("Program", prog);
        }
        slotsDirty = false;
        programDirty = false;
        return t;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        RACK_EPOCH++;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        RACK_EPOCH++;
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        RACK_EPOCH++;
    }
}
