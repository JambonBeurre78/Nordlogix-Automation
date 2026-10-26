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
        clamp();
    }

    public DriveConfig copy() {
        DriveConfig c = new DriveConfig();
        c.load(save());
        return c;
    }
}
