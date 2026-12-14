package com.jambonbeurre78.automation.drive;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.compat.MdgBrake;
import com.jambonbeurre78.automation.compat.MdgMotors;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.sensor.SensorNode;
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
    /** Servo mode: the position loop, the encoder it reads, the keypad's pending motion command. */
    public final ServoLogic servo = new ServoLogic();
    @Nullable
    private SensorNode encoder;
    private java.util.List<SensorNode> switches = java.util.List.of();
    private int keyCommand, keyExecTicks;
    private double keyTarget;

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

    public boolean servoMode() { return cfg.mode == DriveConfig.MODE_POSITION; }

    public int statusWord() { return servoMode() ? servo.statusWord() : logic.statusWord(); }

    public int speedWord() { return servoMode() && encoder != null ? (int) Math.round(encoder.rpm()) : Math.round(logic.actual); }

    /** The third process word: the current (FE/t), in servo mode the actual position in units. */
    public int currentWord() { return servoMode() ? (int) Math.round(servo.position) : logic.drawFe; }

    @Nullable
    public SensorNode encoder() { return encoder; }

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

    /** Servo keypad: a motion command from the page (power comes from the run key). Absolute / relative target in units. */
    public void keyMove(int cmd, int target) {
        keyCommand = cmd;
        keyTarget = target;
        keyExecTicks = 2;
    }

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
        boolean keyed = keyReset;
        keyReset = false;
        float asked;
        if (servoMode()) {
            if (net) reset = (ctrl & ServoLogic.C_RESET) != 0 || keyed;
            asked = (float) servoAsked(net, keyed);
        } else asked = DriveLogic.target(cfg, run, rev, preset, w, level.getBestNeighborSignal(worldPosition), keyRpm);
        float k = DriveLogic.DEFAULT_K;
        if (motor != null && Math.abs(logic.actual) >= 16) {
            double e = MdgBrake.kineticEnergy(level, motor);
            if (e > 0) k = (float) (e / ((double) logic.actual * logic.actual));
        }
        boolean powered = logic.supply(energy);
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

    /** Servo mode: one step of the position loop on the encoder; the speed it returns is the drive's setpoint. */
    private double servoAsked(boolean net, boolean keyed) {
        int c;
        double sp;
        if (net) {
            c = ctrl;
            sp = word;
        } else {
            c = (keyRun ? ServoLogic.C_POWER : 0) | (keyExecTicks > 0 ? ServoLogic.C_EXECUTE : 0) | keyCommand << ServoLogic.C_CMD_SHIFT
                    | (keyed ? ServoLogic.C_RESET : 0);
            sp = keyTarget;
            if (keyExecTicks > 0) keyExecTicks--;
        }
        SensorNode enc = encoder != null && !encoder.isRemoved() ? encoder : null;
        double raw = enc == null ? 0 : enc.units(cfg.unitsPerRev);
        double rpm = enc == null ? 0 : enc.rpm();
        boolean home = false;
        if (cfg.homeChannel >= 0) for (SensorNode s : switches) if (!s.isRemoved() && s.channel() == cfg.homeChannel && s.digital()) home = true;
        return servo.step(cfg, c, sp, raw, rpm, enc != null, home, logic.fault != DriveLogic.FAULT_NONE);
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
        if (cfg.mode == DriveConfig.MODE_POSITION) findEncoder();
    }

    /** The encoder of this servo: one whose link is this drive's device number, else the nearest free one within 8 blocks. */
    private void findEncoder() {
        var g = grid();
        encoder = null;
        switches = java.util.List.of();
        if (g == null) return;
        double best = 64.5;
        java.util.List<SensorNode> sw = new java.util.ArrayList<>();
        for (SensorNode n : g.getMachines(SensorNode.class)) {
            if (n.isRemoved()) continue;
            var kind = n.kind();
            if (kind.digital) sw.add(n);
            if (kind != com.jambonbeurre78.automation.sensor.SensorKind.ROTARY && kind != com.jambonbeurre78.automation.sensor.SensorKind.LINEAR) continue;
            if (cfg.address > 0 && n.cfg.link == cfg.address) {
                encoder = n;
                best = -1;
            } else if (best >= 0 && n.cfg.link == 0) {
                double d = n.getBlockPos().distSqr(worldPosition);
                if (d < best) {
                    best = d;
                    encoder = n;
                }
            }
        }
        switches = sw;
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
                if (logic.brakesMotor()) MdgBrake.brake(level, motor, (int) Math.ceil(logic.excessFe), false);
            } else {
                int rpm = Math.round(logic.actual);
                // a speed on the motor is refreshed every second (MDG can take back a remote speed nobody refreshes)
                if (rpm != sentRpm && (now - lastSend >= (servoMode() ? 2 : 5) || rpm == target) || rpm != 0 && now % 20 == 0) {
                    MdgMotors.set(level, motor, rpm);
                    sentRpm = rpm;
                    lastSend = now;
                }
            }
        } else if (now % (servoMode() ? 5 : 20) == 0 && MotorTerminalBlock.drivesCreate(level, worldPosition)) {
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
        tag.putDouble("SZero", servo.zero);
        tag.putBoolean("SHomed", servo.homed);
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
        servo.zero = tag.getDouble("SZero");
        servo.homed = tag.getBoolean("SHomed");
    }
}
