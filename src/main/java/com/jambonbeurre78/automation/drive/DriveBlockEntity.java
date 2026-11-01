package com.jambonbeurre78.automation.drive;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.compat.MdgBrake;
import com.jambonbeurre78.automation.compat.MdgMotors;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/**
 * A standalone variable speed drive: it takes FE, runs the motor next to it (an MDG motor, or a Create machine with a speed
 * setting) and is commanded by its keypad, by redstone or over the bus by the network card of a PLC (cyclic control and setpoint
 * words in, status, speed and current out). Its parameters are on its own config page in NX Studio.
 */
public class DriveBlockEntity extends GridBlockEntity implements BusDevice {
    public static final int CAPACITY = 20_000;

    public final DriveConfig cfg = new DriveConfig();
    public final DriveLogic logic = new DriveLogic();
    /** The keypad: run, reverse, preset and speed typed in. */
    public boolean keyRun, keyReverse;
    /** Keypad preset of a new drive: P8 (half speed), so run on a fresh drive turns the motor (P0 is 0 rpm). */
    public int keyPreset = 8, keyRpm = DriveConfig.MAX_RPM * 8 / 15;
    private boolean keyReset;
    int energy;
    private int ctrl, word;
    private long busTick = -1000;
    @Nullable
    private BlockPos motor;
    private boolean resistor, rampMode;
    private int rampKey = -1, sentRpm = Integer.MIN_VALUE;
    private long lastSend = -1000;
    private int saveTimer;

    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(max, CAPACITY - energy));
            if (!simulate) energy += n;
            return n;
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    public DriveBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.DRIVE_BE.get(), pos, state, "drive");
    }

    @Override
    protected Set<Direction> exposedSides() {
        return EnumSet.allOf(Direction.class);
    }

    // ---- bus (called by the network card each PLC scan)
    @Override
    public void busWrite(int control, int setpoint) {
        ctrl = control;
        word = setpoint;
        busTick = level == null ? 0 : level.getGameTime();
    }

    @Override public int busAddress() { return cfg.address; }

    @Override public int busWord(int i) { return i == 0 ? statusWord() : i == 1 ? speedWord() : currentWord(); }

    public boolean networked() {
        return level != null && level.getGameTime() - busTick <= 3;
    }

    public int statusWord() { return logic.statusWord(); }

    public int speedWord() { return Math.round(logic.actual); }

    public int currentWord() { return logic.drawFe; }

    public String displayName() {
        return cfg.name.isEmpty() ? "DRIVE_" + (worldPosition.getX() & 0xff) + "_" + (worldPosition.getZ() & 0xff) : cfg.name;
    }

    public int energy() { return energy; }

    public boolean hasMotor() { return motor != null; }

    /** The drive is gone (broken): the motor must not go on turning at the last speed it was given. */
    public void releaseMotor() {
        if (level != null && !level.isClientSide && motor != null && level.hasChunkAt(motor)) {
            MdgMotors.set(level, motor, 0);
            if (rampMode) MdgBrake.setRamp(level, motor, 0, DriveLogic.NATURAL_TICKS);
        }
        motor = null;
    }

    public boolean hasResistor() { return resistor; }

    // ---- keypad / config
    public void setConfig(CompoundTag t) {
        cfg.load(t);
        rampKey = -1;
        changed();
    }

    public void keyReset() { keyReset = true; }

    public void keyPreset(int p) {
        keyPreset = p & 15;
        keyRpm = cfg.presets[keyPreset];
    }

    public void keyRpm(int rpm) { keyRpm = DriveConfig.clampRpm(rpm); }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---- tick
    public void serverTick() {
        if (level == null) return;
        long now = level.getGameTime();
        if (now % 20 == (worldPosition.hashCode() & 7) || motor == null && now % 5 == 0) findLinks();
        boolean net = networked();
        boolean run, rev, reset = keyReset;
        int preset, w;
        if (net && cfg.source != DriveConfig.SRC_KEYPAD) {
            run = (ctrl & DriveLogic.C_RUN) != 0;
            rev = (ctrl & DriveLogic.C_REVERSE) != 0;
            reset |= (ctrl & DriveLogic.C_RESET) != 0;
            preset = DriveLogic.preset(ctrl);
            w = word;
        } else {
            run = keyRun;
            rev = keyReverse;
            reset |= net && (ctrl & DriveLogic.C_RESET) != 0;
            preset = keyPreset;
            w = cfg.source == DriveConfig.SRC_ANALOG ? keyRpm : keyPreset;
        }
        keyReset = false;
        float asked = DriveLogic.target(cfg, run, rev, preset, w, level.getBestNeighborSignal(worldPosition), keyRpm);
        float k = DriveLogic.DEFAULT_K;
        if (motor != null && Math.abs(logic.actual) >= 16) {
            double e = MdgBrake.kineticEnergy(level, motor);
            if (e > 0) k = (float) (e / ((double) logic.actual * logic.actual));
        }
        boolean powered = energy >= logic.drawFe && energy > 0;
        if (powered) energy -= logic.drawFe;
        int fault0 = logic.fault;
        logic.step(cfg, asked, reset, powered, resistor, CAPACITY - energy, k);
        energy = Math.min(CAPACITY, energy + logic.regenFe);
        if (logic.fault != fault0) changed();
        output(now);
        if (++saveTimer >= 100) {
            saveTimer = 0;
            setChanged();
        }
    }

    private void findLinks() {
        BlockPos m = null;
        boolean res = false;
        for (Direction d : Direction.values()) {
            BlockPos n = worldPosition.relative(d);
            if (!level.hasChunkAt(n)) continue;
            if (m == null && (cfg.motorSide < 0 || cfg.motorSide == d.ordinal()) && MdgMotors.isMotor(level, n)) m = n;
            if (level.getBlockState(n).getBlock() instanceof BrakeResistorBlock) res = true;
        }
        if (m == null && motor != null) {
            sentRpm = Integer.MIN_VALUE;
            rampKey = -1;
        }
        motor = m;
        resistor = res;
    }

    /** Speed to the motor: an MDG motor with the brake API ramps by itself (we give it the target and the ramps), else we step it. */
    private void output(long now) {
        int target = Math.round(logic.target());
        if (motor != null) {
            boolean coast = logic.fault != DriveLogic.FAULT_NONE || !logic.ready;
            int key = cfg.accelTicks * 10_000 + (coast ? DriveLogic.NATURAL_TICKS : cfg.decelTicks);
            if (key != rampKey) {
                rampKey = key;
                rampMode = MdgBrake.setRamp(level, motor, cfg.accelTicks, coast ? DriveLogic.NATURAL_TICKS : cfg.decelTicks);
            }
            if (rampMode) {
                if (target != sentRpm || now % 20 == 0) {
                    MdgMotors.set(level, motor, target);
                    sentRpm = target;
                }
                if (logic.excessFe > 0) MdgBrake.brake(level, motor, (int) Math.ceil(logic.excessFe), false);
            } else {
                int rpm = Math.round(logic.actual);
                if (rpm != sentRpm && (now - lastSend >= 5 || rpm == target)) {
                    MdgMotors.set(level, motor, rpm);
                    sentRpm = rpm;
                    lastSend = now;
                }
            }
        } else if (now % 20 == 0 && MotorTerminalBlock.drivesCreate(level, worldPosition)) {
            int rpm = Math.round(logic.actual);
            if (rpm != sentRpm || now % 200 == 0) {
                MotorTerminalBlock.driveNeighbours(level, worldPosition, rpm);
                sentRpm = rpm;
            }
        }
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Cfg", cfg.save());
        tag.putInt("Energy", energy);
        tag.putFloat("Actual", logic.actual);
        tag.putInt("Fault", logic.fault);
        tag.putFloat("Heat", logic.heat);
        tag.putBoolean("KRun", keyRun);
        tag.putBoolean("KRev", keyReverse);
        tag.putInt("KPre", keyPreset);
        tag.putInt("KRpm", keyRpm);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        cfg.load(tag.getCompound("Cfg"));
        energy = Math.max(0, Math.min(CAPACITY, tag.getInt("Energy")));
        logic.load(Math.round(tag.getFloat("Actual")), tag.getInt("Fault"), tag.getFloat("Heat"));
        keyRun = tag.getBoolean("KRun");
        keyReverse = tag.getBoolean("KRev");
        keyPreset = tag.contains("KPre") ? tag.getInt("KPre") & 15 : 8;
        keyRpm = tag.contains("KRpm") ? DriveConfig.clampRpm(tag.getInt("KRpm")) : cfg.presets[keyPreset];
        sentRpm = Integer.MIN_VALUE;
        rampKey = -1;
    }
}
