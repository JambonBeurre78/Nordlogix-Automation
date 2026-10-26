package com.jambonbeurre78.automation.drive;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The drive electronics: setpoint sources, presets, ramps, braking, faults, and the configuration. */
class DriveLogicTest {
    private static DriveConfig cfg() {
        DriveConfig c = new DriveConfig();
        c.accelTicks = 20;
        c.decelTicks = 20;
        return c;
    }

    private static void run(DriveLogic l, DriveConfig c, float asked, int ticks, boolean resistor, int room) {
        for (int i = 0; i < ticks; i++) l.step(c, asked, false, true, resistor, room, DriveLogic.DEFAULT_K);
    }

    // ---- setpoint
    @Test
    void presetSelectedByFourBitsOfTheControlWord() {
        DriveConfig c = cfg();
        c.presets[5] = 77;
        int ctrl = DriveLogic.C_RUN | 5 << DriveLogic.C_PRESET_SHIFT;
        assertEquals(5, DriveLogic.preset(ctrl));
        assertEquals(77f, DriveLogic.target(c, true, false, DriveLogic.preset(ctrl), 0, 0, 0));
        assertEquals(-77f, DriveLogic.target(c, true, true, 5, 0, 0, 0));
        assertEquals(0f, DriveLogic.target(c, false, false, 5, 0, 0, 0), "not running = 0");
    }

    @Test
    void presetSelectedByTheSetpointWord() {
        DriveConfig c = cfg();
        c.source = DriveConfig.SRC_PRESET_WORD;
        c.presets[12] = 200;
        assertEquals(200f, DriveLogic.target(c, true, false, 0, 12, 0, 0));
        assertEquals(c.presets[15], DriveLogic.target(c, true, false, 0, 99, 0, 0), "a word above 15 selects P15");
    }

    @Test
    void analogWordIsRpmClampedToTheLimits() {
        DriveConfig c = cfg();
        c.source = DriveConfig.SRC_ANALOG;
        c.minRpm = -100;
        c.maxRpm = 150;
        assertEquals(120f, DriveLogic.target(c, true, false, 0, 120, 0, 0));
        assertEquals(150f, DriveLogic.target(c, true, false, 0, 250, 0, 0));
        assertEquals(-100f, DriveLogic.target(c, true, false, 0, -250, 0, 0));
    }

    @Test
    void scaledWordSpansMinToMax() {
        DriveConfig c = cfg();
        c.source = DriveConfig.SRC_SCALED;
        c.minRpm = 30;
        c.maxRpm = 180;
        assertEquals(30f, DriveLogic.target(c, true, false, 0, 0, 0, 0));
        assertEquals(180f, DriveLogic.target(c, true, false, 0, 15, 0, 0));
        assertEquals(30f + 150f * 7 / 15f, DriveLogic.target(c, true, false, 0, 7, 0, 0), 0.01f);
    }

    @Test
    void redstoneRunsWhenPoweredAndScalesTheSpeed() {
        DriveConfig c = cfg();
        c.source = DriveConfig.SRC_REDSTONE;
        c.minRpm = 0;
        c.maxRpm = 140;
        assertEquals(0f, DriveLogic.target(c, true, false, 0, 0, 0, 0));
        assertEquals(0f, DriveLogic.target(c, false, false, 0, 0, 1, 0), "the run bit does not matter, the signal does: 1 = min");
        assertEquals(140f, DriveLogic.target(c, false, false, 0, 0, 15, 0));
    }

    @Test
    void keypadSourceUsesTheTypedSpeed() {
        DriveConfig c = cfg();
        c.source = DriveConfig.SRC_KEYPAD;
        assertEquals(64f, DriveLogic.target(c, true, false, 0, 0, 0, 64));
        c.maxRpm = 50;
        assertEquals(50f, DriveLogic.target(c, true, false, 0, 0, 0, 64));
    }

    // ---- ramps
    @Test
    void accelerationRampTakesItsTicks() {
        DriveConfig c = cfg();
        c.accelTicks = 60;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        assertEquals(128f, l.actual, 0.5f);
        run(l, c, 256, 30, false, 0);
        assertEquals(256f, l.actual, 0.01f);
        assertTrue(l.atSpeed());
        assertTrue((l.statusWord() & DriveLogic.S_AT_SPEED) != 0);
    }

    @Test
    void reversingStopsFirstThenAccelerates() {
        DriveConfig c = cfg();
        c.decelTicks = 200;
        DriveLogic l = new DriveLogic();
        run(l, c, 100, 40, false, 0);
        assertEquals(100f, l.actual, 0.01f);
        run(l, c, -100, 10, false, 0);
        assertTrue(l.actual > 0 && l.actual < 100, "still turning forward while it brakes: " + l.actual);
        run(l, c, -100, 200, false, 0);
        assertEquals(-100f, l.actual, 0.01f);
        assertNotEquals(0, l.statusWord() & DriveLogic.S_REVERSE);
    }

    // ---- braking
    @Test
    void naturalLengthRampNeedsNoBrake() {
        DriveConfig c = cfg();
        c.decelTicks = DriveLogic.NATURAL_TICKS;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        run(l, c, 0, 300, false, 0);
        assertEquals(0f, l.actual, 0.01f);
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
    }

    @Test
    void shortDecelWithoutBrakeTripsOvervoltage() {
        DriveConfig c = cfg();
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        run(l, c, 0, 5, false, 0);
        assertEquals(DriveLogic.FAULT_OVERVOLTAGE, l.fault);
        assertNotEquals(0, l.statusWord() & DriveLogic.S_FAULT);
        assertEquals(DriveLogic.FAULT_OVERVOLTAGE, l.statusWord() >> 8 & 0xFF);
        // it coasts down by itself and refuses to run until reset
        float coasting = l.actual;
        run(l, c, 256, 10, false, 0);
        assertTrue(l.actual < coasting, "a faulted drive does not accelerate");
        run(l, c, 0, 300, false, 0);
        assertEquals(0f, l.actual, 0.01f);
        assertEquals(DriveLogic.FAULT_OVERVOLTAGE, l.fault, "the fault stays until it is reset");
        l.step(c, 0, true, true, false, 0, DriveLogic.DEFAULT_K);
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
    }

    @Test
    void aResistorSettingWithoutTheResistorBlockIsNoBrake() {
        DriveConfig c = cfg();
        c.brake = DriveConfig.BRAKE_RESISTOR;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        run(l, c, 0, 5, false, 0);
        assertEquals(DriveLogic.FAULT_OVERVOLTAGE, l.fault);
    }

    @Test
    void resistorLetsAShortRampWorkOnce() {
        DriveConfig c = cfg();
        c.brake = DriveConfig.BRAKE_RESISTOR;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, true, 0);
        run(l, c, 0, 25, true, 0);
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
        assertEquals(0f, l.actual, 0.01f, "stopped in about the ramp time");
        assertTrue(l.heat > 10, "the resistor is hot: " + l.heat);
        assertFalse(l.warning);
    }

    @Test
    void anOverheatedResistorFallsBackToTheLongRampWithAWarning() {
        DriveConfig c = cfg();
        c.brake = DriveConfig.BRAKE_RESISTOR;
        DriveLogic l = new DriveLogic();
        boolean warned = false;
        for (int cycle = 0; cycle < 6 && !warned; cycle++) {
            run(l, c, 256, 25, true, 0);
            for (int t = 0; t < 25; t++) {
                l.step(c, 0, false, true, true, 0, DriveLogic.DEFAULT_K);
                if (l.warning) {
                    warned = true;
                    break;
                }
            }
        }
        assertTrue(warned, "never overheated");
        assertEquals(DriveLogic.FAULT_NONE, l.fault, "no trip with a resistor");
        float before = l.actual;
        l.step(c, 0, false, true, true, 0, DriveLogic.DEFAULT_K);
        assertEquals(DriveLogic.NATURAL_STEP, before - l.actual, 0.01f, "natural run-down while it is too hot");
        assertNotEquals(0, l.statusWord() & DriveLogic.S_WARNING);
        // it cools down and the short ramp is back
        run(l, c, 0, 800, true, 0);
        assertFalse(l.warning);
    }

    @Test
    void regenerationReturnsEnergyToTheSupply() {
        DriveConfig c = cfg();
        c.brake = DriveConfig.BRAKE_REGEN;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        int back = 0;
        for (int t = 0; t < 25; t++) {
            l.step(c, 0, false, true, false, 100_000, DriveLogic.DEFAULT_K);
            back += l.regenFe;
        }
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
        assertEquals(0f, l.actual, 0.01f);
        // 80 % of the energy 256 rpm holds, less what the natural run-down loses
        float total = DriveLogic.DEFAULT_K * 256 * 256;
        assertTrue(back > total * 0.5f && back < total * DriveLogic.REGEN_EFFICIENCY, "returned " + back + " of " + total);
    }

    @Test
    void regenerationWithAFullSupplyFallsBackWithAWarning() {
        DriveConfig c = cfg();
        c.brake = DriveConfig.BRAKE_REGEN;
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 30, false, 0);
        l.step(c, 0, false, true, false, 0, DriveLogic.DEFAULT_K);
        assertTrue(l.warning);
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
        assertEquals(DriveLogic.NATURAL_STEP, 256f - l.actual, 0.01f);
    }

    @Test
    void withoutPowerTheDriveCoastsAndIsNotReady() {
        DriveConfig c = cfg();
        DriveLogic l = new DriveLogic();
        run(l, c, 100, 30, false, 0);
        l.step(c, 100, false, false, false, 0, DriveLogic.DEFAULT_K);
        assertFalse(l.ready);
        assertEquals(0, l.statusWord() & DriveLogic.S_READY);
        assertEquals(100f - DriveLogic.NATURAL_STEP, l.actual, 0.01f);
        assertEquals(DriveLogic.FAULT_NONE, l.fault);
    }

    @Test
    void currentFollowsTheSpeed() {
        DriveConfig c = cfg();
        DriveLogic l = new DriveLogic();
        run(l, c, 256, 40, false, 0);
        int full = l.drawFe;
        run(l, c, 128, 400, false, 0);
        assertTrue(full >= DriveLogic.FULL_SPEED_FE && l.drawFe < full, full + " then " + l.drawFe);
    }

    // ---- configuration
    @Test
    void configRoundTripsAndIsClamped() {
        DriveConfig c = new DriveConfig();
        c.name = "Pump";
        c.address = 3;
        c.minRpm = 400;
        c.maxRpm = -9;
        c.presets[5] = 999;
        c.accelTicks = -4;
        c.decelTicks = 99999;
        c.source = 99;
        c.brake = 2;
        c.motorSide = 4;
        c.clamp();
        assertEquals(-9, c.minRpm);
        assertEquals(256, c.maxRpm);
        assertEquals(256, c.presets[5]);
        assertEquals(0, c.accelTicks);
        assertEquals(DriveConfig.MAX_RAMP, c.decelTicks);
        assertEquals(DriveConfig.SRC_REDSTONE, c.source);
        DriveConfig d = new DriveConfig();
        d.load(c.save());
        assertEquals("Pump", d.name);
        assertEquals(3, d.address);
        assertArrayEquals(c.presets, d.presets);
        assertEquals(4, d.motorSide);
        assertEquals(2, d.brake);
    }

    @Test
    void defaultPresetsSpreadOverTheRange() {
        DriveConfig c = new DriveConfig();
        assertEquals(0, c.presets[0]);
        assertEquals(256, c.presets[15]);
        assertEquals(85, c.presets[5]);
    }
}
