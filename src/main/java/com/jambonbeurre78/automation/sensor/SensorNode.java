package com.jambonbeurre78.automation.sensor;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.drive.BusDevice;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.Set;

/**
 * The block entity of every sensor and encoder: a node of the ME network, like the field modules. The cabinet reads {@link #digital()}
 * (input bit) and {@link #analog()} (analog word); an encoder (or a Hall sensor with a device number) is also a {@link BusDevice}: a
 * channel of the high speed counter cards, with control word (enable, reset, preset, invert), preset value, status, speed and count.
 */
public class SensorNode extends GridBlockEntity implements BusDevice {
    public final SensorConfig cfg = new SensorConfig();
    final ShaftTracker tracker = new ShaftTracker();
    public final HscLogic hsc = new HscLogic();
    /** The detection before the contact is inverted, and the analog value. */
    private boolean detected;
    private float value;
    private boolean hasSource;
    private int ctrl;
    private long preset;
    private long busTick = -1000;
    private int hscStatus;
    private double rpm, lastLinear = Double.NaN;

    public SensorNode(BlockPos pos, BlockState state) {
        super(Automation.SENSOR_BE.get(), pos, state, "sensor");
        cfg.load(kindOf(state), new CompoundTag());
    }

    private static SensorKind kindOf(BlockState s) {
        return s.getBlock() instanceof SensorBlock b ? b.kind : SensorKind.CAPACITIVE;
    }

    @Override
    protected Set<Direction> exposedSides() {
        // the shaft face of an encoder carries the shaft, not the ME cable; every other face (and every face of the other sensors) connects
        EnumSet<Direction> all = EnumSet.allOf(Direction.class);
        BlockState bs = getBlockState();
        if (kindOf(bs) == SensorKind.ROTARY && bs.hasProperty(SensorBlock.FACING)) all.remove(bs.getValue(SensorBlock.FACING));
        return all;
    }

    public SensorKind kind() { return kindOf(getBlockState()); }

    public Direction facing() { return getBlockState().getValue(SensorBlock.FACING); }

    public int channel() { return getBlockState().getValue(SensorBlock.CHANNEL); }

    public String displayName() {
        return cfg.name.isEmpty() ? kind().id.toUpperCase(java.util.Locale.ROOT) + "_" + channel() : cfg.name;
    }

    public void setConfig(CompoundTag t) {
        cfg.load(kind(), t);
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---- what the cabinet reads
    /** The digital output (input bit): the detection, inverted if the contact is normally closed. */
    public boolean digital() { return kind().digital && getBlockState().getValue(SensorBlock.LIT); }

    /** The analog word (level %, degrees C, angle): 0 while there is nothing to measure. */
    public float analog() { return kind().analog ? value : 0f; }

    public boolean hasSource() { return hasSource; }

    public double rpm() { return rpm; }

    public double shaftCounts() { return tracker.pos; }

    /** Encoder position in the units of a servo (units per revolution), for the drive's position loop. */
    public double units(int unitsPerRev) {
        return tracker.pos / Math.max(1, cfg.ppr) * unitsPerRev;
    }

    public void resetCount() {
        hsc.count = 0;
        hsc.overflow = false;
        changed();
    }

    // ---- the counter channel on the cards
    public boolean counterOn() { return kind().alwaysCounts() || kind() == SensorKind.HALL && cfg.address > 0; }

    @Override public int busAddress() { return cfg.address; }

    @Override
    public void busWrite(int control, int setpoint) {
        ctrl = control;
        preset = setpoint;
        busTick = level == null ? 0 : level.getGameTime();
    }

    @Override
    public int busWord(int i) {
        return i == 0 ? hscStatus : i == 1 ? (int) Math.round(hsc.rpm(cfg.ppr)) : (int) hsc.count;
    }

    public boolean networked() { return level != null && level.getGameTime() - busTick <= 3; }

    public int statusWord() { return hscStatus; }

    // ---- tick
    private boolean due(long now, int every) { return Math.floorMod(now + worldPosition.hashCode(), every) == 0; }

    public void serverTick() {
        Level l = level;
        if (l == null) return;
        long now = l.getGameTime();
        SensorKind k = kind();
        Direction f = facing();
        BlockPos front = worldPosition.relative(f);
        long delta = 0;
        boolean det = detected;
        switch (k) {
            case INDUCTIVE -> { if (due(now, 2)) det = SensorDetect.inductive(l, worldPosition, f, cfg.range); }
            case CAPACITIVE -> { if (due(now, 2)) det = SensorDetect.capacitive(l, worldPosition, f, cfg.range); }
            case PHOTO -> { if (due(now, 2)) det = SensorDetect.photo(l, worldPosition, f, cfg.range); }
            case LIMIT -> { if (due(now, 2)) det = SensorDetect.limit(l, worldPosition, f); }
            case HALL -> {
                double r = ShaftSource.rpm(l, front);
                if (!Double.isNaN(r)) {   // on a shaft: the magnet passes once per turn per magnet, at rest it reads the phase it stopped in
                    rpm = cfg.reverse ? -r : r;
                    delta = tracker.advance(rpm, cfg.ppr);
                    det = tracker.pos - Math.floor(tracker.pos) < 0.5;
                } else {
                    rpm = 0;
                    boolean m = SensorDetect.magnet(l, worldPosition, f, cfg.range);
                    if (m && !detected) delta = cfg.reverse ? -1 : 1;
                    det = m;
                }
            }
            case LEVEL -> {
                if (due(now, 5)) {
                    float v = SensorDetect.level(l, front, f.getOpposite());
                    hasSource = v >= 0;
                    value = Math.max(0, v);
                    det = hasSource && (cfg.low ? v <= cfg.limit : v >= cfg.limit);
                }
            }
            case TEMPERATURE -> {
                if (due(now, 5)) {
                    double t = SensorDetect.temperature(l, front);
                    hasSource = !Double.isNaN(t);
                    value = hasSource ? (float) t : 0f;
                    det = hasSource && (cfg.low ? t <= cfg.limit : t >= cfg.limit);
                }
            }
            case ANGLE -> {
                double r = ShaftSource.rpm(l, front);
                hasSource = !Double.isNaN(r);
                rpm = hasSource ? (cfg.reverse ? -r : r) : 0;
                tracker.advance(rpm, Math.max(1, cfg.ppr));
                value = (float) ((tracker.degrees(Math.max(1, cfg.ppr)) + cfg.zero) % 360.0);
            }
            case ROTARY -> {
                // a real encoder has ONE shaft stub, on the front (facing) face: it reads the machine it is placed against there only
                double r = ShaftSource.rpm(l, front);
                hasSource = !Double.isNaN(r);
                rpm = hasSource ? (cfg.reverse ? -r : r) : 0;
                delta = tracker.advance(rpm, cfg.ppr);
            }
            case LINEAR -> {
                double abs = ShaftSource.linear(l, front);
                if (!Double.isNaN(abs)) {
                    hasSource = true;
                    long before = tracker.counts();
                    tracker.pos = abs * cfg.ppr * (cfg.reverse ? -1 : 1);
                    delta = Double.isNaN(lastLinear) ? 0 : tracker.counts() - before;
                    lastLinear = abs;
                } else {
                    lastLinear = Double.NaN;
                    double g = ShaftSource.gantry(l, front);
                    hasSource = !Double.isNaN(g);
                    delta = hasSource ? tracker.advance(g * 1200.0 * (cfg.reverse ? -1 : 1), cfg.ppr) : 0;
                }
            }
        }
        if (counterOn()) {
            boolean net = networked();
            hscStatus = hsc.step(net ? ctrl : 0, preset, cfg.cmp, delta, !net);
            if (k.alwaysCounts()) det = cfg.cmp != 0 && (hscStatus & HscLogic.S_GE) != 0;
        }
        detected = det;
        if (k.digital) {
            boolean out = det ^ cfg.invert;
            BlockState s = getBlockState();
            if (s.getValue(SensorBlock.LIT) != out) l.setBlock(worldPosition, s.setValue(SensorBlock.LIT, out), Block.UPDATE_ALL);
        }
        if (now % 100 == worldPosition.hashCode() % 100 && (tracker.pos != 0 || hsc.count != 0)) setChanged();
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Cfg", cfg.save());
        tag.putDouble("Pos", tracker.pos);
        tag.putLong("Count", hsc.count);
        tag.putBoolean("Ovf", hsc.overflow);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        cfg.load(kindOf(getBlockState()), tag.getCompound("Cfg"));
        tracker.pos = tag.getDouble("Pos");
        hsc.count = HscLogic.clamp(tag.getLong("Count"));
        hsc.overflow = tag.getBoolean("Ovf");
    }
}
