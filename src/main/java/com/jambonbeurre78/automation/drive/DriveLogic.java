package com.jambonbeurre78.automation.drive;

/**
 * The drive electronics, without any Minecraft world: setpoint selection, ramps, braking energy and faults. One call of
 * {@link #step} is one tick. A ramp is 256 rpm in so many ticks. The motor runs down by itself in {@link #NATURAL_TICKS}; a
 * shorter deceleration ramp makes the motor feed energy back into the drive, which the DC bus cannot hold: with no brake
 * the drive trips (OVERVOLTAGE), a braking resistor burns it (and heats up: past its limit the drive falls back to the
 * natural run-down with a warning), the regenerative option hands it back as energy.
 */
public final class DriveLogic {
    // ---- cyclic process data (control word from the PLC, status word to it)
    public static final int C_RUN = 1, C_REVERSE = 2, C_RESET = 4, C_PRESET_SHIFT = 4, C_PRESET_MASK = 0xF;
    public static final int S_READY = 1, S_RUNNING = 2, S_AT_SPEED = 4, S_FAULT = 8, S_BRAKING = 16, S_WARNING = 32, S_REVERSE = 64;
    /** The fault code travels in bits 8..15 of the status word. */
    public static final int FAULT_NONE = 0, FAULT_OVERVOLTAGE = 1;

    public static final int NATURAL_TICKS = 200;
    public static final float NATURAL_STEP = 256f / NATURAL_TICKS;
    /** FE the motor holds per rpm squared when the motor does not tell (256 rpm = 3277 FE). */
    public static final float DEFAULT_K = 0.05f;
    public static final float BUS_CAPACITY = 60f, BUS_DECAY = 2f;
    public static final float HEAT_PER_FE = 0.02f, HEAT_LIMIT = 100f, HEAT_RESUME = 60f, COOL_PER_TICK = 0.25f;
    public static final float REGEN_EFFICIENCY = 0.8f;
    /** FE per tick a drive draws at full speed. */
    public static final int FULL_SPEED_FE = 32;
    /** FE a drive that lost its supply waits for before it runs again (1 s at full speed): on a supply weaker than the drive's
     *  draw it cycles every second or so, not every other tick (which made the target speed flip between 0 and the setpoint). */
    public static final int RESTART_FE = FULL_SPEED_FE * 20;

    // ---- state
    public float actual;
    public int fault = FAULT_NONE;
    public boolean warning, braking, ready;
    public float heat, bus;
    /** FE per tick drawn by the last step, and FE handed back to the supply by it. */
    public int drawFe, regenFe;
    /** Energy (FE) the last step took out of the motor beyond its natural run-down. */
    public float excessFe;
    private float target;
    /** Whether the supply fed the drive at the last {@link #supply} (hysteresis of the power-on). */
    public boolean supplied;

    public static int preset(int ctrl) { return (ctrl >> C_PRESET_SHIFT) & C_PRESET_MASK; }

    /** The speed asked for (rpm, 0 when not running), from the command the drive got and the configured source. */
    public static float target(DriveConfig c, boolean run, boolean reverse, int preset, int word, int redstone, int keypadRpm) {
        float rpm;
        switch (c.source) {
            case DriveConfig.SRC_PRESET_BITS -> rpm = c.presets[preset & 15];
            case DriveConfig.SRC_PRESET_WORD -> rpm = c.presets[Math.max(0, Math.min(15, word))];
            case DriveConfig.SRC_ANALOG -> rpm = word;
            case DriveConfig.SRC_SCALED -> rpm = c.minRpm + (c.maxRpm - c.minRpm) * Math.max(0, Math.min(15, word)) / 15f;
            case DriveConfig.SRC_KEYPAD -> rpm = keypadRpm;
            default -> {
                run = redstone > 0;
                rpm = c.minRpm + (c.maxRpm - c.minRpm) * (Math.max(1, redstone) - 1) / 14f;
            }
        }
        if (!run) return 0;
        rpm = Math.max(c.minRpm, Math.min(c.maxRpm, rpm));
        return reverse ? -rpm : rpm;
    }

    /**
     * Whether the drive's buffer (energy FE) can feed this tick: while supplied, as long as it holds the draw of the last tick;
     * once it ran dry, only from {@link #RESTART_FE} on.
     */
    public boolean supply(int energy) {
        supplied = energy > 0 && energy >= (supplied ? drawFe : Math.max(drawFe, RESTART_FE));
        return supplied;
    }

    /**
     * Whether the energy of a fast deceleration is taken out of the motor (MDG MotorBrake.brake): only on the way to a stop
     * or a reversal. MDG's brake starts the motor's stop ramp (its contract: the setting at 0), so braking a slow-down to a
     * lower speed sent the motor to a standstill and restarted it (the speed went down to 0 and back up, again and again).
     */
    public boolean brakesMotor() {
        return excessFe > 0 && target * actual <= 0;
    }

    private static float toward(float a, float goal, float step) {
        return a < goal ? Math.min(goal, a + step) : Math.max(goal, a - step);
    }

    private static float rampStep(int ticks) { return ticks <= 0 ? 512f : 256f / ticks; }

    /**
     * One tick. powered = the supply can feed the drive (else it only coasts); resistor = a braking resistor is wired;
     * regenRoom = FE the supply can take back; k = FE per rpm squared of the motor (DEFAULT_K when unknown).
     */
    public void step(DriveConfig c, float asked, boolean reset, boolean powered, boolean resistor, int regenRoom, float k) {
        if (reset && fault != FAULT_NONE) {
            fault = FAULT_NONE;
            bus = 0;
        }
        boolean coast = fault != FAULT_NONE || !powered;
        float t = coast ? 0 : asked;
        target = t;
        float a = actual;
        // reversing first brings the motor to a stop
        float goal = t * a < 0 ? 0 : t;
        excessFe = 0;
        regenFe = 0;
        if (c.brake == DriveConfig.BRAKE_REGEN) warning = false;   // judged again at each braking tick
        braking = false;
        boolean accel = false;
        if (Math.abs(goal) < Math.abs(a)) {
            float step = coast ? NATURAL_STEP : rampStep(c.decelTicks);
            if (step > NATURAL_STEP && !coast) {
                float natural = a > 0 ? Math.max(0, a - NATURAL_STEP) : Math.min(0, a + NATURAL_STEP);
                float fast = toward(a, goal, step);
                float ex = Math.max(0, k * (a * a - fast * fast) - k * (a * a - natural * natural));
                boolean limit = false;
                switch (effectiveBrake(c, resistor)) {
                    case DriveConfig.BRAKE_RESISTOR -> {
                        if (warning) limit = true;
                        else {
                            heat += ex * HEAT_PER_FE;
                            braking = true;
                            if (heat > HEAT_LIMIT) warning = true;
                        }
                    }
                    case DriveConfig.BRAKE_REGEN -> {
                        int back = Math.round(ex * REGEN_EFFICIENCY);
                        if (back > regenRoom) {
                            warning = true;
                            limit = true;
                        } else {
                            warning = false;
                            regenFe = back;
                            braking = true;
                        }
                    }
                    default -> {
                        bus += ex;
                        if (bus > BUS_CAPACITY) {
                            fault = FAULT_OVERVOLTAGE;
                            limit = true;
                        }
                    }
                }
                if (limit) a = toward(a, goal, NATURAL_STEP);
                else {
                    a = fast;
                    excessFe = ex;
                }
            } else a = toward(a, goal, step);
        } else if (goal != a) {
            a = toward(a, goal, rampStep(c.accelTicks));
            accel = true;
        }
        actual = a;
        bus = Math.max(0, bus - BUS_DECAY);
        heat = Math.max(0, heat - COOL_PER_TICK);
        if (warning && c.brake == DriveConfig.BRAKE_RESISTOR && heat < HEAT_RESUME) warning = false;
        if (c.brake == DriveConfig.BRAKE_NONE) warning = false;
        ready = powered && fault == FAULT_NONE;
        drawFe = powered ? Math.round(Math.abs(a) / 256f * FULL_SPEED_FE) + (accel ? FULL_SPEED_FE / 2 : 0) + (ready ? 1 : 0) : 0;
    }

    /** A resistor setting without a resistor is no brake at all. */
    public static int effectiveBrake(DriveConfig c, boolean resistor) {
        return c.brake == DriveConfig.BRAKE_RESISTOR && !resistor ? DriveConfig.BRAKE_NONE : c.brake;
    }

    public boolean running() { return Math.abs(actual) >= 0.5f; }

    public boolean atSpeed() { return ready && running() && Math.abs(actual - target) < 1f; }

    public float target() { return target; }

    public int statusWord() {
        int s = 0;
        if (ready) s |= S_READY;
        if (running()) s |= S_RUNNING;
        if (atSpeed()) s |= S_AT_SPEED;
        if (fault != FAULT_NONE) s |= S_FAULT;
        if (braking) s |= S_BRAKING;
        if (warning) s |= S_WARNING;
        if (actual < -0.5f) s |= S_REVERSE;
        return s | fault << 8;
    }

    public void load(int actualRpm, int fault, float heat) {
        this.actual = actualRpm;
        this.fault = fault;
        this.heat = heat;
    }
}
