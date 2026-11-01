package com.jambonbeurre78.automation.drive;

import net.minecraft.nbt.CompoundTag;

/**
 * The parameters of a standalone variable speed drive (its own config page in NX Studio, like an HMI): name, device number on
 * the bus, speed limits, the 16 preset speeds, the ramps, where the setpoint comes from and how it brakes. All speeds in rpm.
 */
public final class DriveConfig {
    /** Setpoint sources. */
    public static final int SRC_PRESET_BITS = 0, SRC_PRESET_WORD = 1, SRC_ANALOG = 2, SRC_SCALED = 3, SRC_KEYPAD = 4, SRC_REDSTONE = 5;
    /** Braking. */
    public static final int BRAKE_NONE = 0, BRAKE_RESISTOR = 1, BRAKE_REGEN = 2;
    public static final int PRESETS = 16, MAX_RPM = 256, MAX_RAMP = 1200, MAX_ADDRESS = 8;

    public String name = "";
    /** Device number 1..8 on the network card slots; 0 = the next free one, by position. */
    public int address = 0;
    public int minRpm = 0, maxRpm = MAX_RPM;
    public final int[] presets = new int[PRESETS];
    /** Ticks to go from 0 to 256 rpm, and back (the default decel is the motor run-down, so a new drive never trips). */
    public int accelTicks = 60, decelTicks = 200;
    public int source = SRC_PRESET_BITS, brake = BRAKE_NONE;
    /** Side of the drive its motor is on (a Direction's ordinal), -1 = any side. */
    public int motorSide = -1;

    // ---- servo (position mode, 0.33): the drive closes a position loop on an encoder instead of following a speed setpoint
    public static final int MODE_SPEED = 0, MODE_POSITION = 1;
    public static final int MAX_UNITS = 100_000;
    public int mode = MODE_SPEED;
    /** Position units per shaft revolution (360 = degrees), the in-position window and the following error limit, in units. */
    public int unitsPerRev = 360, window = 2, followError = 360;
    /** Homing: speed (rpm), direction (-1 / +1), the position the home switch has (units), the digital input channel (sensor I0..I31, -1 = none:
     *  homing just sets the position), and the time to find the switch (ticks). */
    public int homeRpm = 30, homeDir = -1, homeOffset = 0, homeChannel = -1, homeTimeout = 1200;

    public DriveConfig() {
        for (int i = 0; i < PRESETS; i++) presets[i] = Math.round(MAX_RPM * i / 15f);
    }

    public static int clampRpm(int v) { return Math.max(-MAX_RPM, Math.min(MAX_RPM, v)); }

    /** Brings every field back into its range. */
    public void clamp() {
        if (name == null) name = "";
        name = name.length() > 24 ? name.substring(0, 24) : name;
        address = Math.max(0, Math.min(MAX_ADDRESS, address));
        minRpm = clampRpm(minRpm);
        maxRpm = clampRpm(maxRpm);
        if (minRpm > maxRpm) {
            int t = minRpm;
            minRpm = maxRpm;
            maxRpm = t;
        }
        for (int i = 0; i < PRESETS; i++) presets[i] = clampRpm(presets[i]);
        accelTicks = Math.max(0, Math.min(MAX_RAMP, accelTicks));
        decelTicks = Math.max(0, Math.min(MAX_RAMP, decelTicks));
        source = Math.max(SRC_PRESET_BITS, Math.min(SRC_REDSTONE, source));
        brake = Math.max(BRAKE_NONE, Math.min(BRAKE_REGEN, brake));
        motorSide = Math.max(-1, Math.min(5, motorSide));
        mode = Math.max(MODE_SPEED, Math.min(MODE_POSITION, mode));
        unitsPerRev = Math.max(1, Math.min(MAX_UNITS, unitsPerRev));
        window = Math.max(0, Math.min(MAX_UNITS, window));
        followError = Math.max(1, Math.min(MAX_UNITS, followError));
        homeRpm = Math.max(1, Math.min(MAX_RPM, homeRpm));
        homeDir = homeDir < 0 ? -1 : 1;
        homeOffset = Math.max(-MAX_UNITS, Math.min(MAX_UNITS, homeOffset));
        homeChannel = Math.max(-1, Math.min(31, homeChannel));
        homeTimeout = Math.max(20, Math.min(72_000, homeTimeout));
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Name", name);
        t.putInt("Addr", address);
        t.putInt("Min", minRpm);
        t.putInt("Max", maxRpm);
        t.putIntArray("Presets", presets.clone());
        t.putInt("Accel", accelTicks);
        t.putInt("Decel", decelTicks);
        t.putInt("Src", source);
        t.putInt("Brake", brake);
        t.putInt("Side", motorSide);
        t.putInt("Mode", mode);
        t.putInt("Upr", unitsPerRev);
        t.putInt("Win", window);
        t.putInt("FErr", followError);
        t.putInt("HRpm", homeRpm);
        t.putInt("HDir", homeDir);
        t.putInt("HOff", homeOffset);
        t.putInt("HCh", homeChannel);
        t.putInt("HTime", homeTimeout);
        return t;
    }

    public void load(CompoundTag t) {
        DriveConfig d = new DriveConfig();
        name = t.contains("Name") ? t.getString("Name") : d.name;
        address = t.contains("Addr") ? t.getInt("Addr") : d.address;
        minRpm = t.contains("Min") ? t.getInt("Min") : d.minRpm;
        maxRpm = t.contains("Max") ? t.getInt("Max") : d.maxRpm;
        int[] p = t.getIntArray("Presets");
        for (int i = 0; i < PRESETS; i++) presets[i] = i < p.length ? p[i] : d.presets[i];
        accelTicks = t.contains("Accel") ? t.getInt("Accel") : d.accelTicks;
        decelTicks = t.contains("Decel") ? t.getInt("Decel") : d.decelTicks;
        source = t.contains("Src") ? t.getInt("Src") : d.source;
        brake = t.contains("Brake") ? t.getInt("Brake") : d.brake;
        motorSide = t.contains("Side") ? t.getInt("Side") : d.motorSide;
        mode = t.contains("Mode") ? t.getInt("Mode") : d.mode;
        unitsPerRev = t.contains("Upr") ? t.getInt("Upr") : d.unitsPerRev;
        window = t.contains("Win") ? t.getInt("Win") : d.window;
        followError = t.contains("FErr") ? t.getInt("FErr") : d.followError;
        homeRpm = t.contains("HRpm") ? t.getInt("HRpm") : d.homeRpm;
        homeDir = t.contains("HDir") ? t.getInt("HDir") : d.homeDir;
        homeOffset = t.contains("HOff") ? t.getInt("HOff") : d.homeOffset;
        homeChannel = t.contains("HCh") ? t.getInt("HCh") : d.homeChannel;
        homeTimeout = t.contains("HTime") ? t.getInt("HTime") : d.homeTimeout;
        clamp();
    }

    public DriveConfig copy() {
        DriveConfig c = new DriveConfig();
        c.load(save());
        return c;
    }
}
