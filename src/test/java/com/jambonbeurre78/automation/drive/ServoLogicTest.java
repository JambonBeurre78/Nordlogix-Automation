package com.jambonbeurre78.automation.drive;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayDeque;
import org.junit.jupiter.api.Test;

/** The servo loop against a plant that behaves like the drive and a motor: the drive's ramps, 2 ticks of lag, an encoder in degrees. */
class ServoLogicTest {
    static final int POWER = ServoLogic.C_POWER, EXEC = ServoLogic.C_EXECUTE;

    /** Drive ramps + delayed shaft + encoder. */
    static final class Rig {
        final DriveConfig c = new DriveConfig();
        final DriveLogic drive = new DriveLogic();
        final ServoLogic servo = new ServoLogic();
        final ArrayDeque<Double> lag = new ArrayDeque<>();
        double raw, rpm, maxOvershoot, peak;
        /** Ticks between two speed settings reaching the motor (1 = every tick; 5 = a drive that writes the setting 4 times a second). */
        int hold = 1;
        double held;
        /** 1 = healthy motor, 0 = a seized shaft. */
        double health = 1;
        /** The home switch is on while the raw position is at or below this. */
        double switchAt = Double.NEGATIVE_INFINITY;
        boolean encoder = true;
        int ticks;

        Rig() {
            c.mode = DriveConfig.MODE_POSITION;
            c.brake = DriveConfig.BRAKE_REGEN;
            c.accelTicks = 40;
            c.decelTicks = 60;
            c.maxRpm = 128;
            c.unitsPerRev = 360;
            c.window = 2;
            lag.add(0.0);
            lag.add(0.0);
        }

        void tick(int ctrl, double setpoint) {
            double cmd = servo.step(c, ctrl, setpoint, raw, rpm, encoder, raw <= switchAt, drive.fault != DriveLogic.FAULT_NONE);
            drive.step(c, Math.round(cmd), false, true, false, 1_000_000, DriveLogic.DEFAULT_K);
            if (ticks % hold == 0) held = drive.actual;
            lag.add(held * health);
            rpm = lag.poll();
            raw += ServoLogic.perTick(c, rpm);
            ticks++;
        }

        /** Runs until done (or the limit), returns the ticks used. */
        int until(int ctrl, double setpoint, int limit) {
            int n = 0;
            while (n < limit && !servo.done && servo.fault == ServoLogic.F_NONE) {
                tick(ctrl, setpoint);
                n++;
            }
            return n;
        }

        void command(int cmd, double setpoint) {
            tick(POWER, setpoint);
            tick(POWER | EXEC | cmd << ServoLogic.C_CMD_SHIFT, setpoint);
        }

        void run(int n) { for (int i = 0; i < n; i++) tick(POWER, 0); }
    }

    @Test
    void absoluteMoveReachesTheWindowWithoutOvershoot() {
        for (double target : new double[]{90, 180, 270, 1000, -450}) {
            Rig r = new Rig();
            r.run(5);
            r.command(ServoLogic.CMD_ABSOLUTE, target);
            double over = 0;
            int n = 0;
            while (!r.servo.done && n++ < 6000) {
                r.tick(POWER, target);
                double e = (r.raw - target) * Math.signum(target);
                over = Math.max(over, e);
            }
            assertTrue(r.servo.done, "move to " + target + " finished (ticks " + n + ", pos " + r.servo.position + ", fault " + r.servo.fault + ")");
            assertEquals(ServoLogic.F_NONE, r.servo.fault);
            assertEquals(target, r.servo.position, r.c.window + 0.5, "in position");
            assertTrue(over <= r.c.window, "overshoot " + over + " within the window for " + target);
            assertTrue(!r.servo.busy && (r.servo.statusWord() & ServoLogic.S_DONE) != 0 && (r.servo.statusWord() & ServoLogic.S_READY) != 0);
        }
    }

    @Test
    void slowSettingUpdatesStillStopInTheWindow() {
        for (int hold : new int[]{2, 5}) for (double target : new double[]{90, 360, 1500, -200}) {
            Rig r = new Rig();
            r.hold = hold;
            r.run(5);
            r.command(ServoLogic.CMD_ABSOLUTE, target);
            double over = 0;
            int n = 0;
            while (!r.servo.done && n++ < 8000) {
                r.tick(POWER, target);
                over = Math.max(over, (r.raw - target) * Math.signum(target));
            }
            assertTrue(r.servo.done && r.servo.fault == 0, "hold " + hold + " target " + target + " finished (fault " + r.servo.fault + ", pos " + r.servo.position + ")");
            assertTrue(over <= r.c.window, "hold " + hold + " target " + target + ": overshoot " + over);
        }
    }

    @Test
    void relativeMoveAndHoldKeepThePosition() {
        Rig r = new Rig();
        r.run(5);
        r.command(ServoLogic.CMD_ABSOLUTE, 90);
        r.until(POWER, 90, 3000);
        double at = r.servo.position;
        r.command(ServoLogic.CMD_RELATIVE, 45);
        assertFalse(r.servo.done, "a new command clears done");
        r.until(POWER, 45, 3000);
        assertEquals(at + 45, r.servo.position, r.c.window + 0.5);
        // an outside push is corrected while the servo holds
        r.raw += 12;
        r.run(400);
        assertEquals(at + 45, r.servo.position, r.c.window + 0.5, "held against a push");
    }

    @Test
    void speedLimitAndOverride() {
        Rig a = new Rig(), b = new Rig();
        a.run(3);
        b.run(3);
        a.command(ServoLogic.CMD_ABSOLUTE, 3600);
        b.tick(POWER, 0);
        b.tick(POWER | EXEC | 50 << ServoLogic.C_OVERRIDE_SHIFT, 3600);
        double ma = 0, mb = 0;
        for (int i = 0; i < 400; i++) {
            a.tick(POWER, 3600);
            b.tick(POWER | 50 << ServoLogic.C_OVERRIDE_SHIFT, 3600);
            ma = Math.max(ma, Math.abs(a.rpm));
            mb = Math.max(mb, Math.abs(b.rpm));
        }
        assertEquals(128, ma, 1.5);
        assertEquals(64, mb, 1.5, "50 % override halves the top speed");
    }

    @Test
    void followingErrorStopsASeizedMotor() {
        Rig r = new Rig();
        r.run(3);
        r.health = 0;
        r.command(ServoLogic.CMD_ABSOLUTE, 720);
        int n = 0;
        while (r.servo.fault == ServoLogic.F_NONE && n++ < 2000) r.tick(POWER, 720);
        assertEquals(ServoLogic.F_FOLLOWING, r.servo.fault, "seized shaft: following error");
        assertEquals(0, r.servo.cmdRpm, "no command while faulted");
        assertTrue((r.servo.statusWord() & ServoLogic.S_FAULT) != 0 && (r.servo.statusWord() >> 8) == ServoLogic.F_FOLLOWING);
        // reset on a healthy motor works again
        r.health = 1;
        r.tick(POWER | ServoLogic.C_RESET, 0);
        r.tick(POWER, 0);
        assertEquals(ServoLogic.F_NONE, r.servo.fault);
    }

    @Test
    void noEncoderIsAFaultAndPowerOffClearsBusy() {
        Rig r = new Rig();
        r.encoder = false;
        r.tick(POWER, 0);
        assertEquals(ServoLogic.F_NO_ENCODER, r.servo.fault);
        Rig p = new Rig();
        p.run(3);
        p.command(ServoLogic.CMD_ABSOLUTE, 500);
        p.run(50);
        assertTrue(p.servo.busy);
        p.tick(0, 500);
        assertFalse(p.servo.busy);
        assertEquals(0, p.servo.cmdRpm);
    }

    @Test
    void homingToTheSwitchSetsTheZero() {
        Rig r = new Rig();
        r.c.homeChannel = 3;
        r.c.homeDir = -1;
        r.c.homeRpm = 40;
        r.c.homeOffset = 10;
        r.raw = 500;
        r.switchAt = 120;   // the switch is on at raw <= 120
        r.run(3);
        r.command(ServoLogic.CMD_HOME, 0);
        assertTrue(r.servo.homing || r.servo.busy);
        int n = r.until(POWER, 0, 4000);
        assertTrue(r.servo.done && r.servo.homed, "homed after " + n + " ticks, fault " + r.servo.fault);
        assertTrue((r.servo.statusWord() & ServoLogic.S_HOMED) != 0);
        // position is 10 where the switch came on; the shaft coasts a little past it and comes back to the offset
        assertEquals(10, r.servo.position, r.c.window + 0.5);
        assertEquals(120 - 0, r.raw + 0, 40, "the shaft stopped near the switch");
    }

    @Test
    void homingWithoutAnySwitchTimesOut() {
        Rig r = new Rig();
        r.c.homeChannel = 2;
        r.c.homeTimeout = 100;
        r.run(3);
        r.command(ServoLogic.CMD_HOME, 0);
        int n = 0;
        while (r.servo.fault == ServoLogic.F_NONE && n++ < 500) r.tick(POWER, 0);
        assertEquals(ServoLogic.F_HOME, r.servo.fault);
        assertFalse(r.servo.homed);
    }

    @Test
    void homeWithoutSensorJustSetsThePosition() {
        Rig r = new Rig();
        r.c.homeChannel = -1;
        r.c.homeOffset = 25;
        r.raw = 777;
        r.run(3);
        r.command(ServoLogic.CMD_HOME, 0);
        assertTrue(r.servo.homed && r.servo.done);
        assertEquals(25, r.servo.position, 0.01);
    }

    @Test
    void velocityMoveAndStop() {
        Rig r = new Rig();
        r.run(3);
        r.command(ServoLogic.CMD_VELOCITY, 80);
        for (int i = 0; i < 300; i++) r.tick(POWER, 80);
        assertEquals(80, r.rpm, 1.5);
        assertTrue(r.servo.done, "in velocity");
        r.tick(POWER, 0);
        r.tick(POWER | EXEC | ServoLogic.CMD_STOP << ServoLogic.C_CMD_SHIFT, 0);
        int n = 0;
        while (!r.servo.done && n++ < 600) r.tick(POWER, 0);
        assertTrue(r.servo.done && Math.abs(r.rpm) <= 1, "stopped");
        double p = r.servo.position;
        r.run(100);
        assertEquals(p, r.servo.position, 1.0, "held after the stop");
    }
}
