package com.jambonbeurre78.automation.drive;

/**
 * The position loop of a drive in servo mode (DriveConfig.MODE_POSITION), without any Minecraft world: PLCopen-style motion
 * commands (absolute, relative, velocity, home, stop) on the process data of the network card, a stopping-distance speed profile
 * closed on the encoder, an in-position window, homing on a digital input and a following error fault. One call of {@link #step}
 * is one tick; it returns the speed (rpm) the drive's own ramps then follow.
 *
 * Words of the slot: control word (POWER, RESET, EXECUTE rising edge, command in bits 4-6, speed override in bits 8-14 as %,
 * 0 = 100), set point (a position or a distance in units, or rpm for a velocity move); status word, speed (rpm), position (units).
 */
public final class ServoLogic {
    // ---- control word
    public static final int C_POWER = 1, C_RESET = 2, C_EXECUTE = 4, C_CMD_SHIFT = 4, C_CMD_MASK = 7, C_OVERRIDE_SHIFT = 8, C_OVERRIDE_MASK = 0x7F;
    public static final int CMD_ABSOLUTE = 0, CMD_RELATIVE = 1, CMD_VELOCITY = 2, CMD_HOME = 3, CMD_STOP = 4;
    // ---- status word (fault code in bits 8-15)
    public static final int S_READY = 1, S_BUSY = 2, S_DONE = 4, S_FAULT = 8, S_HOMED = 16, S_POWER = 32, S_STANDSTILL = 64, S_HOMING = 128;
    public static final int F_NONE = 0, F_FOLLOWING = 1, F_NO_ENCODER = 2, F_HOME = 3, F_DRIVE = 4;

    /** Fraction of the drive's deceleration the profile uses (the rest absorbs the lag of the shaft measurement). */
    static final double BRAKE_SHARE = 0.55;
    /** Ticks of delay the profile looks ahead (measurement and motor lag). */
    static final double LAG_TICKS = 6;
    static final int SETTLE_TICKS = 5;
    /** Near the goal the speed is this fraction of the distance per tick (a time constant of 1 / gain ticks, slower than the lag). */
    static final double LINEAR_GAIN = 0.15;

    private enum Mode { HOLD, POSITION, VELOCITY, STOP, HOMING }

    // ---- state
    public int fault = F_NONE;
    public boolean homed, busy, done, homing;
    /** raw encoder units minus zero = position; homing moves the zero. */
    public double zero;
    public double position, goal, cmdRpm;
    private Mode mode = Mode.HOLD;
    private boolean execPrev, resetPrev, powered, standstill = true;
    private double velRpm, refPos, modelRpm;
    private int settle, homeTicks;

    public static int command(int ctrl) { return (ctrl >> C_CMD_SHIFT) & C_CMD_MASK; }

    public static int overridePct(int ctrl) {
        int o = (ctrl >> C_OVERRIDE_SHIFT) & C_OVERRIDE_MASK;
        return o <= 0 || o > 100 ? 100 : o;
    }

    public int statusWord() {
        int s = 0;
        if (powered && fault == F_NONE) s |= S_READY;
        if (busy) s |= S_BUSY;
        if (done) s |= S_DONE;
        if (fault != F_NONE) s |= S_FAULT;
        if (homed) s |= S_HOMED;
        if (powered) s |= S_POWER;
        if (standstill) s |= S_STANDSTILL;
        if (homing) s |= S_HOMING;
        return s | fault << 8;
    }

    /** Units per tick of a speed in rpm, and back. */
    static double perTick(DriveConfig c, double rpm) { return rpm / 1200.0 * c.unitsPerRev; }

    static double rpmOf(DriveConfig c, double unitsPerTick) { return unitsPerTick * 1200.0 / c.unitsPerRev; }

    /** The drive's ramp step, in rpm per tick. */
    private static double ramp(int ticks) { return ticks <= 0 ? 512.0 : 256.0 / ticks; }

    /**
     * One tick. raw = encoder position in units; rpm = measured shaft speed; encoderOk = an encoder is linked; homeSwitch = the home
     * input; driveFault = the drive tripped. Returns the commanded speed in rpm (0 while not powered or faulted).
     */
    public double step(DriveConfig c, int ctrl, double setpoint, double raw, double rpm, boolean encoderOk, boolean homeSwitch, boolean driveFault) {
        boolean power = (ctrl & C_POWER) != 0, exec = (ctrl & C_EXECUTE) != 0, reset = (ctrl & C_RESET) != 0;
        boolean execEdge = exec && !execPrev, resetEdge = reset && !resetPrev;
        execPrev = exec;
        resetPrev = reset;
        double pos = raw - zero;
        position = pos;
        standstill = Math.abs(rpm) < 0.5;
        int max = Math.max(1, Math.max(Math.abs(c.maxRpm), Math.abs(c.minRpm)));
        double lim = max * overridePct(ctrl) / 100.0;

        if (resetEdge && fault != F_NONE) {
            fault = F_NONE;
            hold(pos);
        }
        if (fault == F_NONE && power) {
            if (!encoderOk) fault = F_NO_ENCODER;
            else if (driveFault) fault = F_DRIVE;
        }
        if (!power || fault != F_NONE) {
            // off or faulted: no command, the drive coasts down; the profile starts again from where the shaft is
            if (!power) done = false;
            powered = power;
            busy = false;
            homing = false;
            hold(pos);
            modelRpm = rpm;
            cmdRpm = 0;
            return 0;
        }
        if (!powered) {
            // power on: hold where the shaft is
            powered = true;
            hold(pos);
            modelRpm = rpm;
        }

        if (execEdge) start(c, ctrl, setpoint, raw, pos);

        double out = 0;
        switch (mode) {
            case POSITION, HOLD -> {
                double dist = Math.abs(goal - pos);
                double err = goal - (pos + perTick(c, rpm) * LAG_TICKS);
                if (dist <= c.window) {
                    if (mode == Mode.POSITION && Math.abs(rpm) <= 2 && ++settle >= SETTLE_TICKS) finishMove();
                } else {
                    settle = 0;
                    out = profile(c, err, lim);
                }
            }
            case VELOCITY -> {
                out = Math.max(-lim, Math.min(lim, velRpm * overridePct(ctrl) / 100.0));
                done = Math.abs(rpm - out) < 3;
            }
            case STOP -> {
                if (Math.abs(rpm) <= 1) {
                    busy = false;
                    done = true;
                    hold(pos);
                }
            }
            default -> {   // HOMING: search at the home speed until the switch comes on, then the position here is the home offset
                homeTicks++;
                if (homeSwitch) {
                    zero = raw - c.homeOffset;
                    position = pos = c.homeOffset;
                    homed = true;
                    homing = false;
                    mode = Mode.POSITION;
                    goal = c.homeOffset;
                    refPos = pos;
                    settle = 0;
                } else if (homeTicks > c.homeTimeout) {
                    fault = F_HOME;
                    busy = false;
                    homing = false;
                    hold(pos);
                } else out = c.homeDir * Math.min(lim, c.homeRpm);
            }
        }
        out = Math.max(-max, Math.min(max, out));

        // following error: the position the drive's ramps should have reached, against the encoder
        modelRpm = out > modelRpm ? Math.min(out, modelRpm + ramp(c.accelTicks)) : Math.max(out, modelRpm - ramp(c.decelTicks));
        if (Math.abs(modelRpm) < 0.01 && Math.abs(rpm) < 1) refPos = pos;
        else refPos += perTick(c, modelRpm);
        if (Math.abs(refPos - pos) > c.followError && fault == F_NONE) {
            fault = F_FOLLOWING;
            busy = false;
            homing = false;
            hold(pos);
            out = 0;
        }
        cmdRpm = out;
        return out;
    }

    private void hold(double pos) {
        mode = Mode.HOLD;
        goal = pos;
        refPos = pos;
        settle = 0;
    }

    private void finishMove() {
        busy = false;
        done = true;
        mode = Mode.HOLD;
        settle = 0;
    }

    private void start(DriveConfig c, int ctrl, double setpoint, double raw, double pos) {
        settle = 0;
        switch (command(ctrl)) {
            case CMD_ABSOLUTE -> {
                goal = setpoint;
                begin(Mode.POSITION);
            }
            case CMD_RELATIVE -> {
                goal = pos + setpoint;
                begin(Mode.POSITION);
            }
            case CMD_VELOCITY -> {
                velRpm = setpoint;
                begin(Mode.VELOCITY);
            }
            case CMD_STOP -> begin(Mode.STOP);
            case CMD_HOME -> {
                if (c.homeChannel < 0) {
                    // no switch: the position here becomes the home position
                    zero = raw - c.homeOffset;
                    position = c.homeOffset;
                    homed = true;
                    hold(c.homeOffset);
                    busy = false;
                    done = true;
                    homing = false;
                } else {
                    homed = false;
                    homeTicks = 0;
                    homing = true;
                    begin(Mode.HOMING);
                }
            }
            default -> { }
        }
    }

    private void begin(Mode m) {
        mode = m;
        busy = true;
        done = false;
    }

    /** Speed (rpm, signed) that stops at the goal under the drive's deceleration, never above the limit and never under 1 rpm. */
    private static double profile(DriveConfig c, double err, double lim) {
        double dec = ramp(c.decelTicks) / 1200.0 * c.unitsPerRev * BRAKE_SHARE;   // units per tick squared
        double room = Math.max(0, Math.abs(err) - c.window * 0.25);
        double v = rpmOf(c, Math.min(Math.sqrt(2 * dec * room), LINEAR_GAIN * Math.abs(err)));   // linear near the goal: no hunting
        return Math.signum(err) * Math.max(1.0, Math.min(lim, v));
    }
}
