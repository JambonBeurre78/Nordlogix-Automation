package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.PlcPort;
import com.jambonbeurre78.automation.electrotech.core.Site;
import com.jambonbeurre78.automation.electrotech.core.Solver;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A wiring cabinet (the block entity sits in the lower left block of a multi-block cabinet): the devices on its plate, the
 * wire ends it holds, and an FE buffer. Cabinets joined by wires form a network that one of them evaluates each tick
 * (see {@link Solver}); a network with nothing going on is not evaluated at all.
 */
public class CabinetBlockEntity extends BlockEntity implements Site {
    public static final int CAPACITY = 100_000;
    public static final int WIRE_RANGE = 32;

    /** Bumped when any cabinet loads, unloads or changes its devices or wires: the cached networks are then rebuilt. */
    private static int EPOCH;

    public final List<Comp> comps = new ArrayList<>();
    public final List<Wire> wires = new ArrayList<>();
    private int nextId = 1, energy;
    @Nullable
    private PlcBridge.Rack rack;
    /** Terminals lit by the tester ({comp, terminal} packed), and until when. */
    public final Set<Long> highlight = new HashSet<>();
    private long highlightUntil;
    private int sig;

    // ---- the network this cabinet belongs to
    public static final class Network {
        public final List<CabinetBlockEntity> sites = new ArrayList<>();
        final int epoch;
        boolean dirty = true, active;
        long lastTick = -1;
        @Nullable
        public Solver.Snapshot snapshot;

        Network(int epoch) {
            this.epoch = epoch;
        }
    }

    @Nullable
    private Network network;

    public CabinetBlockEntity(BlockPos pos, BlockState state) {
        super(Electrotech.CABINET_BE.get(), pos, state);
    }

    public CabinetKind kind() {
        return ((CabinetBlock) getBlockState().getBlock()).kind;
    }

    public Direction facing() {
        return getBlockState().getValue(CabinetBlock.FACING);
    }

    public boolean isOpen() {
        return getBlockState().getValue(CabinetBlock.OPEN);
    }

    // ---- Site
    @Override
    public long id() {
        return worldPosition.asLong();
    }

    @Override
    public List<Comp> comps() {
        return comps;
    }

    @Override
    public List<Wire> wires() {
        return wires;
    }

    @Override
    public int energy() {
        return energy;
    }

    @Override
    public int extract(int max) {
        int n = Math.max(0, Math.min(max, energy));
        energy -= n;
        return n;
    }

    // ---- faces
    public final FaceMode[] faceMode = new FaceMode[6];
    /** Target device (0 = any) and terminal of each face. */
    public final int[] faceComp = new int[6], faceTerm = new int[6];
    private int rsOutMask;

    {
        resetFaces();
    }

    /** The default mapping: FE in at the back, power out at the top, control cables at the bottom. */
    public void resetFaces() {
        java.util.Arrays.fill(faceMode, FaceMode.NONE);
        java.util.Arrays.fill(faceComp, 0);
        java.util.Arrays.fill(faceTerm, 0);
        faceMode[Face.BACK.ordinal()] = FaceMode.FE_IN;
        faceMode[Face.TOP.ordinal()] = FaceMode.FE_OUT;
        faceMode[Face.BOTTOM.ordinal()] = FaceMode.CONTROL;
    }

    public FaceMode mode(Face f) {
        return faceMode[f.ordinal()];
    }

    /** Maps a face. comp / term: the target device and terminal (control: the gland strip, motor output: the output; 0 = any). */
    public void setFace(Face f, FaceMode m, int comp, int term) {
        faceMode[f.ordinal()] = m;
        faceComp[f.ordinal()] = comp;
        faceTerm[f.ordinal()] = term;
        if (m != FaceMode.RS_OUT) setRsOut(f, false);
        changed(true);
        if (level != null) level.invalidateCapabilities(worldPosition);
        for (BlockPos p : parts())
            if (level != null) {
                level.invalidateCapabilities(p);
                level.updateNeighborsAt(p, getBlockState().getBlock());
            }
    }

    /** All the block positions of the cabinet. */
    public java.util.List<BlockPos> parts() {
        CabinetKind k = kind();
        Direction r = Geometry.right(facing());
        java.util.List<BlockPos> out = new ArrayList<>();
        for (int x = 0; x < k.bw; x++) for (int y = 0; y < k.bh; y++) out.add(worldPosition.relative(r, x).above(y));
        return out;
    }

    /** The blocks that touch a face of the cabinet: {position of the cabinet part, position of the neighbour, direction from part to neighbour}. */
    public java.util.List<Object[]> contacts(Face f) {
        CabinetKind k = kind();
        Direction fc = facing(), r = Geometry.right(fc), g = f.global(fc);
        java.util.List<Object[]> out = new ArrayList<>();
        for (int x = 0; x < k.bw; x++)
            for (int y = 0; y < k.bh; y++)
                if (f.outer(k, x, y)) {
                    BlockPos part = worldPosition.relative(r, x).above(y);
                    out.add(new Object[]{part, part.relative(g), g});
                }
        return out;
    }

    /** The cabinet and the face a part block touches in direction `toward` (null: not an outer face). */
    @Nullable
    public static Object[] faceOf(net.minecraft.world.level.BlockGetter level, BlockPos part, Direction toward) {
        BlockState s = level.getBlockState(part);
        if (!(s.getBlock() instanceof CabinetBlock cb)) return null;
        Face f = Face.of(s.getValue(CabinetBlock.FACING), toward);
        if (!f.outer(cb.kind, s.getValue(CabinetBlock.DX), s.getValue(CabinetBlock.DY))) return null;
        CabinetBlockEntity be = CabinetBlock.originEntity(level, part, s);
        return be == null ? null : new Object[]{be, f};
    }

    @Override
    public int push(int comp, int max) {
        if (level == null || max <= 0) return 0;
        int left = max;
        for (Face f : Face.values()) {
            if (mode(f) != FaceMode.FE_OUT || faceComp[f.ordinal()] != 0 && faceComp[f.ordinal()] != comp) continue;
            for (Object[] c : contacts(f)) {
                if (left <= 0) return max;
                BlockPos np = (BlockPos) c[1];
                if (!level.hasChunkAt(np)) continue;
                IEnergyStorage st = level.getCapability(Capabilities.EnergyStorage.BLOCK, np, ((Direction) c[2]).getOpposite());
                if (st != null && st.canReceive()) left -= st.receiveEnergy(left, false);
            }
        }
        return max - left;
    }

    // ---- redstone and control cables on the faces
    @Override
    public int[][] redstoneIn() {
        java.util.List<int[]> out = null;
        for (Face f : Face.values()) {
            if (mode(f) != FaceMode.RS_IN || comp(faceComp[f.ordinal()]) == null || level == null) continue;
            int best = 0;
            for (Object[] c : contacts(f)) {
                BlockPos np = (BlockPos) c[1];
                if (level.hasChunkAt(np)) best = Math.max(best, level.getSignal(np, (Direction) c[2]));
            }
            if (out == null) out = new ArrayList<>();
            out.add(new int[]{faceComp[f.ordinal()], faceTerm[f.ordinal()], best});
        }
        return out == null ? new int[0][] : out.toArray(new int[0][]);
    }

    @Override
    public int[][] redstoneOutTargets() {
        java.util.List<int[]> out = null;
        for (Face f : Face.values())
            if (mode(f) == FaceMode.RS_OUT && comp(faceComp[f.ordinal()]) != null) {
                if (out == null) out = new ArrayList<>();
                out.add(new int[]{f.ordinal(), faceComp[f.ordinal()], faceTerm[f.ordinal()]});
            }
        if (out == null) {
            if (rsOutMask != 0) for (Face f : Face.values()) setRsOut(f, false);
            return new int[0][];
        }
        return out.toArray(new int[0][]);
    }

    @Override
    public void redstoneOut(int face, boolean on) {
        setRsOut(Face.values()[face], on);
    }

    private void setRsOut(Face f, boolean on) {
        boolean was = (rsOutMask >> f.ordinal() & 1) != 0;
        if (was == on) return;
        rsOutMask = on ? rsOutMask | 1 << f.ordinal() : rsOutMask & ~(1 << f.ordinal());
        if (level == null) return;
        for (Object[] c : contacts(f)) level.updateNeighborsAt((BlockPos) c[0], getBlockState().getBlock());
    }

    /** Whether redstone power is given out on a face. */
    public boolean rsOut(Face f) {
        return (rsOutMask >> f.ordinal() & 1) != 0;
    }

    /** A control cable network a cabinet face is plugged in: its id (the lowest cable position + 1) and the cabinets on it. */
    public record CableNet(long id, java.util.Set<Long> hosts, java.util.Set<Long> cables) {}

    private final java.util.Map<Face, java.util.List<CableNet>> nets = new java.util.EnumMap<>(Face.class);
    private int netsEpoch = -1;

    /** The cable networks of the control faces of this cabinet (cached until a cable or cabinet changes). */
    public java.util.Map<Face, java.util.List<CableNet>> cableNets() {
        if (netsEpoch == EPOCH || level == null) return nets;
        netsEpoch = EPOCH;
        nets.clear();
        for (Face f : Face.values()) {
            if (mode(f) != FaceMode.CONTROL) continue;
            java.util.List<CableNet> list = new ArrayList<>();
            for (Object[] c : contacts(f)) {
                BlockPos np = (BlockPos) c[1];
                if (!level.hasChunkAt(np) || !(level.getBlockState(np).getBlock() instanceof ControlCableBlock)) continue;
                boolean known = false;
                for (CableNet n : list) if (n.cables().contains(np.asLong())) known = true;
                if (!known) list.add(walkCable(np));
            }
            if (!list.isEmpty()) nets.put(f, list);
        }
        return nets;
    }

    private CableNet walkCable(BlockPos start) {
        java.util.Set<BlockPos> seen = new HashSet<>();
        java.util.Deque<BlockPos> todo = new java.util.ArrayDeque<>();
        java.util.Set<Long> hosts = new HashSet<>(), cables = new HashSet<>();
        todo.add(start);
        seen.add(start);
        long lowest = start.asLong();
        while (!todo.isEmpty() && seen.size() < 2048) {
            BlockPos c = todo.poll();
            lowest = Math.min(lowest, c.asLong());
            cables.add(c.asLong());
            for (Direction d : Direction.values()) {
                BlockPos q = c.relative(d);
                if (!level.hasChunkAt(q)) continue;
                if (level.getBlockState(q).getBlock() instanceof ControlCableBlock) {
                    if (seen.add(q)) todo.add(q);
                } else {
                    Object[] fo = faceOf(level, q, d.getOpposite());
                    if (fo != null && ((CabinetBlockEntity) fo[0]).mode((Face) fo[1]) == FaceMode.CONTROL) hosts.add(((CabinetBlockEntity) fo[0]).id());
                }
            }
        }
        return new CableNet(lowest + 1, hosts, cables);
    }

    @Override
    public long[] coreNets(int comp) {
        java.util.List<Long> out = new ArrayList<>();
        for (var e : cableNets().entrySet()) {
            int t = faceComp[e.getKey().ordinal()];
            if (t == 0 || t == comp) for (CableNet n : e.getValue()) out.add(n.id());
        }
        return out.stream().mapToLong(Long::longValue).toArray();
    }

    /** Ids of the cabinets reachable through the control cables of this one. */
    java.util.Set<Long> cableHosts() {
        java.util.Set<Long> out = new HashSet<>();
        for (var l : cableNets().values()) for (CableNet n : l) out.addAll(n.hosts());
        return out;
    }

    /** Wakes the network (redstone or a cable changed next to the cabinet). */
    public static void bump() {
        EPOCH++;
    }

    private float[] sense;
    private long senseAt = -100;

    /** The motor around the cabinet (see {@link MdgBridge}), read at most every 4 ticks. */
    @Nullable
    @Override
    public float[] senseMotor() {
        if (level == null) return null;
        long now = level.getGameTime();
        if (now - senseAt < 4 && now >= senseAt) return sense;
        senseAt = now;
        sense = null;
        if (!net.neoforged.fml.ModList.get().isLoaded("mekanismdieselgenerators")) return null;
        for (Face f : Face.values()) {
            if (mode(f) != FaceMode.FE_OUT) continue;
            for (Object[] c : contacts(f)) {
                BlockPos np = (BlockPos) c[1];
                if (!level.hasChunkAt(np) || level.getBlockState(np).getBlock() instanceof CabinetBlock) continue;
                sense = MdgBridge.motor(level, np);
                if (sense != null) return sense;
            }
        }
        return sense;
    }

    @Nullable
    @Override
    public PlcPort plc() {
        boolean cpu = false;
        for (Comp c : comps) if (c.type.kind == ComponentType.Kind.CPU) cpu = true;
        if (!cpu) return null;
        if (rack == null) rack = new PlcBridge.Rack();
        return rack;
    }

    /** The PLC of this cabinet (for Jade and tests), or null. */
    @Nullable
    public PlcBridge.Rack rack() {
        plc();
        return rack;
    }

    /** The cabinet's FE buffer: current may come in at any face of the cabinet. */
    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(max, CAPACITY - energy));
            if (!simulate && n > 0) {
                if (energy < Solver.PSU_DRAW) markDirty();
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

    // ---- devices and wires
    /** The topology (devices, wires) or a device state changed: re-evaluate, redraw. */
    public void changed(boolean topology) {
        if (topology) EPOCH++;
        markDirty();
        sync();
    }

    public void markDirty() {
        network().dirty = true;
    }

    public void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Nullable
    public Comp comp(int id) {
        for (Comp c : comps) if (c.id == id) return c;
        return null;
    }

    /** Puts a device on the plate if the cells are free; returns it, or null. */
    @Nullable
    public Comp place(ComponentType type, int cx, int level, ItemStack stack) {
        CabinetKind k = kind();
        cx = Math.max(0, Math.min(cx, k.cells - type.w));
        level = Math.max(0, Math.min(level, k.levels - type.h));
        if (type.w > k.cells || type.h > k.levels) return null;
        for (Comp c : comps) if (c.overlaps(cx, level, type.w, type.h)) return null;
        Comp c = new Comp(nextId++, type, cx, level);
        if (type.isRack() && !stack.isEmpty()) c.stack = stack.copyWithCount(1);
        comps.add(c);
        changed(true);
        return c;
    }

    /** Takes a device off the plate with its wires; returns the item to give back. */
    public ItemStack remove(Comp c) {
        comps.remove(c);
        detach(c.id);
        changed(true);
        return itemOf(c);
    }

    public static ItemStack itemOf(Comp c) {
        if (c.type.isRack()) {
            if (!c.stack.isEmpty()) return c.stack.copy();
            var item = PlcBridge.itemOf(c.type);
            return item == null ? ItemStack.EMPTY : new ItemStack(item);
        }
        return new ItemStack(Electrotech.COMPONENT_ITEMS.get(c.type).get());
    }

    /** Removes every wire on a device (here and in the cabinets at their other ends). */
    private void detach(int compId) {
        for (Wire w : new ArrayList<>(wires)) if (w.touchesComp(id(), compId)) removeWire(w);
    }

    @Nullable
    public CabinetBlockEntity host(long id) {
        if (id == id()) return this;
        BlockPos p = BlockPos.of(id);
        if (level == null || !level.hasChunkAt(p)) return null;
        return level.getBlockEntity(p) instanceof CabinetBlockEntity c && !c.isRemoved() ? c : null;
    }

    /** Adds a wire between two terminals (both cabinets must be loaded); false if it already exists or an end does not exist. */
    public boolean addWire(Wire w) {
        CabinetBlockEntity a = host(w.hostA()), b = host(w.hostB());
        if (a == null || b == null) return false;
        Comp ca = a.comp(w.compA()), cb = b.comp(w.compB());
        if (ca == null || cb == null || w.termA() >= ca.type.terms.length || w.termB() >= cb.type.terms.length) return false;
        if (w.hostA() == w.hostB() && w.compA() == w.compB() && w.termA() == w.termB()) return false;
        for (Wire o : a.wires) if (o.same(w)) return false;
        a.wires.add(w);
        if (b != a) b.wires.add(w);
        a.changed(true);
        if (b != a) b.changed(true);
        return true;
    }

    public void removeWire(Wire w) {
        for (long h : new long[]{w.hostA(), w.hostB()}) {
            CabinetBlockEntity c = host(h);
            if (c == null) continue;
            c.wires.removeIf(o -> o.same(w));
            c.changed(true);
        }
    }

    /** The newest wire on a terminal, or null. */
    @Nullable
    public Wire lastWire(int compId, int term) {
        for (int i = wires.size() - 1; i >= 0; i--) if (wires.get(i).touches(id(), compId, term)) return wires.get(i);
        return null;
    }

    /** The cabinet is broken: its wires go, and the devices drop. */
    public void dropAll(Level level, BlockPos at) {
        for (Wire w : new ArrayList<>(wires)) {
            if (w.hostA() == id()) Block.popResource(level, at, new ItemStack(Electrotech.WIRE_ITEMS[w.color()].get()));
            removeWire(w);
        }
        for (Comp c : comps) {
            ItemStack s = itemOf(c);
            if (!s.isEmpty()) level.addFreshEntity(new ItemEntity(level, at.getX() + .5, at.getY() + .5, at.getZ() + .5, s));
        }
        comps.clear();
        EPOCH++;
    }

    // ---- network
    /** The cabinets reachable through wires (loaded ones only), cached until something changes. */
    public Network network() {
        Network n = network;
        if (n != null && n.epoch == EPOCH && !isRemoved()) {
            boolean ok = true;
            for (CabinetBlockEntity s : n.sites) if (s.isRemoved()) { ok = false; break; }
            if (ok) return n;
        }
        n = new Network(EPOCH);
        List<CabinetBlockEntity> todo = new ArrayList<>();
        todo.add(this);
        Set<Long> seen = new HashSet<>();
        seen.add(id());
        while (!todo.isEmpty()) {
            CabinetBlockEntity c = todo.remove(todo.size() - 1);
            n.sites.add(c);
            c.network = n;
            java.util.Set<Long> linked = new HashSet<>(c.cableHosts());
            for (Wire w : c.wires) {
                linked.add(w.hostA());
                linked.add(w.hostB());
            }
            for (long h : linked)
                if (seen.add(h)) {
                    CabinetBlockEntity o = c.host(h);
                    if (o != null) todo.add(o);
                }
        }
        n.sites.sort(java.util.Comparator.comparingLong(CabinetBlockEntity::id));
        return n;
    }

    /** One tick of the network this cabinet belongs to (once per game tick whichever member asks); true if it ran. */
    public boolean tickNetwork(long time) {
        Network n = network();
        if (n.lastTick == time || !n.dirty && !n.active) return false;
        n.lastTick = time;
        n.dirty = false;
        Solver.Snapshot s = Solver.evaluate(n.sites);
        n.snapshot = s;
        n.active = s.active;
        for (CabinetBlockEntity c : n.sites) {
            int h = c.signature();
            if (h != c.sig) {
                c.sig = h;
                c.sync();
            }
        }
        return true;
    }

    private int signature() {
        int h = comps.size();
        for (Comp c : comps) h = h * 31 + c.variant() + 7 * c.id + (c.powered ? 1 : 0) + (c.running ? 2 : 0) + c.bits * 13 + c.pos * 17;
        return h;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, CabinetBlockEntity be) {
        long t = level.getGameTime();
        be.tickNetwork(t);
        if (be.highlightUntil != 0 && t > be.highlightUntil) {
            be.highlightUntil = 0;
            be.highlight.clear();
            be.sync();
        }
    }

    /** Lights the terminals of the net of a terminal for a few seconds (the tester): on every cabinet of the network. */
    public void highlightNet(int compId, int term, long until) {
        Network n = network();
        Solver.Snapshot s = n.snapshot;
        for (CabinetBlockEntity c : n.sites) {
            c.highlight.clear();
            c.highlightUntil = 0;
        }
        if (s != null)
            for (long[] r : s.net(id(), compId, term)) {
                CabinetBlockEntity c = host(r[0]);
                if (c != null) {
                    c.highlight.add(r[1] << 8 | r[2]);
                    c.highlightUntil = until;
                }
            }
        for (CabinetBlockEntity c : n.sites) c.sync();
    }

    // ---- NBT and client sync
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        ListTag cl = new ListTag();
        for (Comp c : comps) cl.add(c.save(reg));
        tag.put("Comps", cl);
        ListTag wl = new ListTag();
        for (Wire w : wires) {
            CompoundTag t = new CompoundTag();
            t.putLong("Ha", w.hostA());
            t.putInt("Ca", w.compA());
            t.putInt("Ta", w.termA());
            t.putLong("Hb", w.hostB());
            t.putInt("Cb", w.compB());
            t.putInt("Tb", w.termB());
            t.putInt("Col", w.color());
            wl.add(t);
        }
        tag.put("Wires", wl);
        tag.putInt("Next", nextId);
        tag.putInt("Energy", energy);
        int[] fm = new int[6];
        for (int i = 0; i < 6; i++) fm[i] = faceMode[i].ordinal();
        tag.putIntArray("FaceMode", fm);
        tag.putIntArray("FaceComp", faceComp);
        tag.putIntArray("FaceTerm", faceTerm);
        tag.putInt("RsOut", rsOutMask);
        if (!highlight.isEmpty()) {
            tag.putLongArray("Hl", highlight.stream().mapToLong(Long::longValue).toArray());
            tag.putLong("HlUntil", highlightUntil);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        comps.clear();
        wires.clear();
        for (Tag t : tag.getList("Comps", Tag.TAG_COMPOUND)) {
            Comp c = Comp.load((CompoundTag) t, reg);
            if (c != null) comps.add(c);
        }
        for (Tag t : tag.getList("Wires", Tag.TAG_COMPOUND)) {
            CompoundTag w = (CompoundTag) t;
            wires.add(new Wire(w.getLong("Ha"), w.getInt("Ca"), w.getInt("Ta"), w.getLong("Hb"), w.getInt("Cb"), w.getInt("Tb"), w.getInt("Col")));
        }
        nextId = Math.max(1, tag.getInt("Next"));
        for (Comp c : comps) nextId = Math.max(nextId, c.id + 1);
        energy = Math.min(CAPACITY, tag.getInt("Energy"));
        if (tag.contains("FaceMode")) {
            int[] fm = tag.getIntArray("FaceMode"), fc = tag.getIntArray("FaceComp"), ft = tag.getIntArray("FaceTerm");
            for (int i = 0; i < 6 && i < fm.length; i++) {
                faceMode[i] = FaceMode.values()[Math.floorMod(fm[i], FaceMode.values().length)];
                faceComp[i] = i < fc.length ? fc[i] : 0;
                faceTerm[i] = i < ft.length ? ft[i] : 0;
            }
        }
        rsOutMask = tag.getInt("RsOut");
        highlight.clear();
        for (long l : tag.getLongArray("Hl")) highlight.add(l);
        highlightUntil = tag.getLong("HlUntil");
        rack = null;
        EPOCH++;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        saveAdditional(t, reg);
        return t;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        EPOCH++;
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        EPOCH++;
    }
}
