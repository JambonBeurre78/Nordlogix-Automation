package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.List;

/**
 * The standard function blocks (IEC 61131-3 timers, counters, edge detectors, bistables) and the PID and BLINK extras, as
 * native code over the slots of an instance: inputs first, then outputs, then inner memory. Edge memories are kept in
 * the instance, so they are saved with it and a reloaded world makes no false edge.
 */
final class Std {
    private Std() {}

    interface Run { void run(Rt r, int b); }

    /** pins: names and types; memNames: inner memory cells (for the debug view); inDefault: start values of inputs (raw bits). */
    record Def(String name, String[] in, Type[] inT, String[] out, Type[] outT, String[] memNames, Type[] memT, long[] inDefault, Run run) {
        int size() { return in.length + out.length + memNames.length; }
    }

    private static final Type B = Type.BOOL, T = Type.TIME, R = Type.REAL;

    private static String[] n(String... s) { return s; }

    private static Type[] t(Type... s) { return s; }

    private static boolean on(Rt r, int a) { return r.w[a] != 0; }

    private static long bit(boolean v) { return v ? 1 : 0; }

    static final List<Def> ALL = new ArrayList<>();

    private static Def add(Def d) {
        ALL.add(d);
        return d;
    }

    static Def find(String name) {
        for (Def d : ALL) if (d.name.equalsIgnoreCase(name)) return d;
        return null;
    }

    /** A servo move block: EXECUTE, a value (position, distance or rpm), the speed OVERRIDE in % (0 = 100), CTRL_IN and SETPOINT_IN to chain, STATUS. */
    private static Def motion(String name, String value, int cmd) {
        return new Def(name, n("EXECUTE", value, "OVERRIDE", "CTRL_IN", "SETPOINT_IN", "STATUS"),
                t(B, cmd == 2 ? Type.INT : Type.DINT, Type.INT, Type.INT, Type.DINT, Type.INT), n("CTRL", "SETPOINT", "DONE", "BUSY", "ERROR"),
                t(Type.INT, Type.DINT, B, B, B), n(), t(), null, (r, b) -> {
            boolean ex = on(r, b);
            long ov = Math.max(0, Math.min(100, r.w[b + 2]));
            long st = r.w[b + 5];
            r.w[b + 6] = r.w[b + 3] | (ex ? 4 | (long) cmd << 4 | ov << 8 : 0);
            r.w[b + 7] = ex ? r.w[b + 1] : r.w[b + 4];
            r.w[b + 8] = bit(ex && (st & 4) != 0);
            r.w[b + 9] = bit(ex && (st & 2) != 0);
            r.w[b + 10] = bit((st & 8) != 0);
        });
    }

    /** A servo command without a value (home, stop). */
    private static Def command(String name, int cmd) {
        return new Def(name, n("EXECUTE", "CTRL_IN", "SETPOINT_IN", "STATUS"), t(B, Type.INT, Type.DINT, Type.INT),
                n("CTRL", "SETPOINT", "DONE", "BUSY", "ERROR"), t(Type.INT, Type.DINT, B, B, B), n(), t(), null, (r, b) -> {
            boolean ex = on(r, b);
            long st = r.w[b + 3];
            r.w[b + 4] = r.w[b + 1] | (ex ? 4 | (long) cmd << 4 : 0);
            r.w[b + 5] = r.w[b + 2];
            r.w[b + 6] = bit(ex && (st & 4) != 0);
            r.w[b + 7] = bit(ex && (st & 2) != 0);
            r.w[b + 8] = bit((st & 8) != 0);
        });
    }

    static {
        // TON: Q follows IN after PT; ET counts from the scan where IN rose (0 there)
        add(new Def("TON", n("IN", "PT"), t(B, T), n("Q", "ET"), t(B, T), n("IN_prev"), t(B), null, (r, b) -> {
            boolean in = on(r, b);
            long pt = r.w[b + 1];
            if (!in) {
                r.w[b + 3] = 0;
                r.w[b + 2] = 0;
            } else {
                r.w[b + 3] = r.w[b + 4] == 0 ? 0 : Math.min(Math.max(pt, 0), r.w[b + 3] + r.dt);
                r.w[b + 2] = bit(r.w[b + 3] >= pt);
            }
            r.w[b + 4] = bit(in);
        }));
        // TOF: Q stays TRUE for PT after IN fell
        add(new Def("TOF", n("IN", "PT"), t(B, T), n("Q", "ET"), t(B, T), n("IN_prev"), t(B), null, (r, b) -> {
            boolean in = on(r, b);
            long pt = r.w[b + 1];
            if (in) {
                r.w[b + 2] = 1;
                r.w[b + 3] = 0;
            } else if (r.w[b + 4] != 0) {
                r.w[b + 3] = 0;   // the falling edge: the delay starts now
            } else if (r.w[b + 2] != 0) r.w[b + 3] = Math.min(Math.max(pt, 0), r.w[b + 3] + r.dt);
            if (!in && r.w[b + 2] != 0 && r.w[b + 3] >= pt) r.w[b + 2] = 0;
            r.w[b + 4] = bit(in);
        }));
        // TP: a rising IN starts a pulse of PT, whatever IN does meanwhile
        add(new Def("TP", n("IN", "PT"), t(B, T), n("Q", "ET"), t(B, T), n("IN_prev"), t(B), null, (r, b) -> {
            boolean in = on(r, b);
            long pt = r.w[b + 1];
            if (r.w[b + 2] != 0) {
                r.w[b + 3] = Math.min(Math.max(pt, 0), r.w[b + 3] + r.dt);
                if (r.w[b + 3] >= pt) r.w[b + 2] = 0;
            } else if (in && r.w[b + 4] == 0) {
                r.w[b + 2] = bit(pt > 0);
                r.w[b + 3] = 0;
            } else if (!in) r.w[b + 3] = 0;
            r.w[b + 4] = bit(in);
        }));
        for (Type ct : new Type[] {Type.INT, Type.DINT, Type.LINT, Type.UDINT, Type.ULINT}) {
            String sfx = ct == Type.INT ? "" : "_" + ct.name;
            long lo = ct.min(), hi = ct.max();
            boolean uns = ct.unsigned64();
            // CTU: counts rising edges of CU up to the largest value, R clears
            add(new Def("CTU" + sfx, n("CU", "R", "PV"), t(B, B, ct), n("Q", "CV"), t(B, ct), n("CU_prev"), t(B), null, (r, b) -> {
                boolean cu = on(r, b);
                if (on(r, b + 1)) r.w[b + 4] = 0;
                else if (cu && r.w[b + 5] == 0 && r.w[b + 4] != hi) r.w[b + 4]++;
                r.w[b + 5] = bit(cu);
                r.w[b + 3] = bit(cmp(r.w[b + 4], r.w[b + 2], uns) >= 0);
            }));
            // CTD: counts rising edges of CD down, LD loads PV
            add(new Def("CTD" + sfx, n("CD", "LD", "PV"), t(B, B, ct), n("Q", "CV"), t(B, ct), n("CD_prev"), t(B), null, (r, b) -> {
                boolean cd = on(r, b);
                if (on(r, b + 1)) r.w[b + 4] = r.w[b + 2];
                else if (cd && r.w[b + 5] == 0 && r.w[b + 4] != lo) r.w[b + 4]--;
                r.w[b + 5] = bit(cd);
                r.w[b + 3] = bit(cmp(r.w[b + 4], 0, uns) <= 0);
            }));
            add(new Def("CTUD" + sfx, n("CU", "CD", "R", "LD", "PV"), t(B, B, B, B, ct), n("QU", "QD", "CV"), t(B, B, ct),
                    n("CU_prev", "CD_prev"), t(B, B), null, (r, b) -> {
                boolean cu = on(r, b), cd = on(r, b + 1);
                boolean up = cu && r.w[b + 8] == 0, down = cd && r.w[b + 9] == 0;
                if (on(r, b + 2)) r.w[b + 7] = 0;
                else if (on(r, b + 3)) r.w[b + 7] = r.w[b + 4];
                else if (up && !down && r.w[b + 7] != hi) r.w[b + 7]++;
                else if (down && !up && r.w[b + 7] != lo) r.w[b + 7]--;
                r.w[b + 8] = bit(cu);
                r.w[b + 9] = bit(cd);
                r.w[b + 5] = bit(cmp(r.w[b + 7], r.w[b + 4], uns) >= 0);
                r.w[b + 6] = bit(cmp(r.w[b + 7], 0, uns) <= 0);
            }));
        }
        // R_TRIG / F_TRIG: Q is TRUE for the scan where CLK went up / down
        add(new Def("R_TRIG", n("CLK"), t(B), n("Q"), t(B), n("M"), t(B), null, (r, b) -> {
            boolean clk = on(r, b);
            r.w[b + 1] = bit(clk && r.w[b + 2] == 0);
            r.w[b + 2] = bit(clk);
        }));
        add(new Def("F_TRIG", n("CLK"), t(B), n("Q"), t(B), n("M"), t(B), null, (r, b) -> {
            boolean clk = on(r, b);
            r.w[b + 1] = bit(!clk && r.w[b + 2] != 0);
            r.w[b + 2] = bit(clk);
        }));
        // SR: set dominant; RS: reset dominant
        add(new Def("SR", n("S1", "R"), t(B, B), n("Q1"), t(B), n(), t(), null, (r, b) -> r.w[b + 2] = bit(on(r, b) || !on(r, b + 1) && on(r, b + 2))));
        add(new Def("RS", n("S", "R1"), t(B, B), n("Q1"), t(B), n(), t(), null, (r, b) -> r.w[b + 2] = bit(!on(r, b + 1) && (on(r, b) || on(r, b + 2)))));
        // PID
        long[] pidDef = new long[10];
        pidDef[2] = Double.doubleToRawLongBits(1.0);
        pidDef[6] = Double.doubleToRawLongBits(100.0);
        add(new Def("PID", n("PV", "SP", "KP", "TI", "TD", "MIN", "MAX", "MAN", "MAN_OUT", "REVERSE"), t(R, R, R, R, R, R, R, B, R, B),
                n("OUT", "ERR"), t(R, R), n("I", "E_prev", "has_prev"), t(R, R, B), pidDef, Std::pid));
        // DRIVE_CTRL: packs the control word of a drive on the network card (%QW) and unpacks its status word (%IW), see DriveLogic
        add(new Def("DRIVE_CTRL", n("RUN", "REVERSE", "RESET", "PRESET", "STATUS"), t(B, B, B, Type.INT, Type.INT),
                n("CTRL", "READY", "RUNNING", "AT_SPEED", "FAULT", "BRAKING", "WARNING", "FAULT_CODE"), t(Type.INT, B, B, B, B, B, B, Type.INT), n(), t(), null, (r, b) -> {
            long st = r.w[b + 4];
            r.w[b + 5] = (on(r, b) ? 1 : 0) | (on(r, b + 1) ? 2 : 0) | (on(r, b + 2) ? 4 : 0) | (r.w[b + 3] & 15) << 4;
            r.w[b + 6] = bit((st & 1) != 0);
            r.w[b + 7] = bit((st & 2) != 0);
            r.w[b + 8] = bit((st & 4) != 0);
            r.w[b + 9] = bit((st & 8) != 0);
            r.w[b + 10] = bit((st & 16) != 0);
            r.w[b + 11] = bit((st & 32) != 0);
            r.w[b + 12] = st >> 8 & 0xFF;
        }));
        // ROBOT_CTRL: packs the control word of a robot on the network card (%QW) and unpacks its status and step words (%IW), see RobotLogic
        add(new Def("ROBOT_CTRL", n("RUN", "RESET", "PROGRAM", "STEP", "INPUTS", "STATUS", "STEPW", "HOME"), t(B, B, Type.INT, B, Type.INT, Type.INT, Type.INT, B),
                n("CTRL", "READY", "RUNNING", "DONE", "FAULT", "WAITING", "HOLDING", "FAULT_CODE", "STEP_NO", "HOMED"),
                t(Type.INT, B, B, B, B, B, B, Type.INT, Type.INT, B),
                n(), t(), null, (r, b) -> {
            long st = r.w[b + 5];
            r.w[b + 8] = (on(r, b) ? 1 : 0) | (on(r, b + 1) ? 2 : 0) | (r.w[b + 2] & 15) << 4 | (on(r, b + 3) ? 0x100 : 0) | (on(r, b + 7) ? 0x200 : 0)
                    | (r.w[b + 4] & 15) << 12;
            r.w[b + 9] = bit((st & 1) != 0);
            r.w[b + 10] = bit((st & 2) != 0);
            r.w[b + 11] = bit((st & 4) != 0);
            r.w[b + 12] = bit((st & 8) != 0);
            r.w[b + 13] = bit((st & 16) != 0);
            r.w[b + 14] = bit((st & 32) != 0);
            r.w[b + 15] = st >> 8 & 0xFF;
            r.w[b + 16] = r.w[b + 6];
            r.w[b + 17] = bit((st & 128) != 0);
        }));
        // Small robot boxes for LAD / FBD: each adds its bits to the control word CTRL_IN (chain them: 0 -> HOME -> RESET -> START -> %QW8),
        // ROBOT_DONE decodes the status word. The same words as ROBOT_CTRL.
        add(new Def("ROBOT_START", n("START", "PROGRAM", "CTRL_IN"), t(B, Type.INT, Type.INT), n("CTRL"), t(Type.INT), n(), t(), null,
                (r, b) -> r.w[b + 3] = r.w[b + 2] | (on(r, b) ? 1 : 0) | (r.w[b + 1] & 15) << 4));
        add(new Def("ROBOT_HOME", n("HOME", "CTRL_IN"), t(B, Type.INT), n("CTRL"), t(Type.INT), n(), t(), null,
                (r, b) -> r.w[b + 2] = r.w[b + 1] | (on(r, b) ? 0x200 : 0)));
        add(new Def("ROBOT_FAULT_RESET", n("RESET", "CTRL_IN"), t(B, Type.INT), n("CTRL"), t(Type.INT), n(), t(), null,
                (r, b) -> r.w[b + 2] = r.w[b + 1] | (on(r, b) ? 2 : 0)));
        add(new Def("ROBOT_DONE", n("STATUS"), t(Type.INT), n("DONE", "READY", "FAULT", "HOMED", "FAULT_CODE"), t(B, B, B, B, Type.INT), n(), t(), null, (r, b) -> {
            long st = r.w[b];
            r.w[b + 1] = bit((st & 4) != 0);
            r.w[b + 2] = bit((st & 1) != 0);
            r.w[b + 3] = bit((st & 8) != 0);
            r.w[b + 4] = bit((st & 128) != 0);
            r.w[b + 5] = st >> 8 & 0xFF;
        }));
        // HSC_CTRL: packs the control word of a high speed counter channel on the HSC card (%QW) and unpacks its status and count (%IW), see HscLogic.
        // The preset value goes to the set point word %QW(9+2n) by hand. COUNT is the count word read as a DINT (%ID).
        add(new Def("HSC_CTRL", n("ENABLE", "RESET", "PRESET", "INVERT", "STATUS", "COUNT"), t(B, B, B, B, Type.INT, Type.DINT),
                n("CTRL", "CV", "EQ", "GE", "UP", "DOWN", "OVERFLOW"), t(Type.INT, Type.DINT, B, B, B, B, B), n(), t(), null, (r, b) -> {
            long st = r.w[b + 4];
            r.w[b + 6] = (on(r, b) ? 1 : 0) | (on(r, b + 1) ? 2 : 0) | (on(r, b + 2) ? 4 : 0) | (on(r, b + 3) ? 8 : 0);
            r.w[b + 7] = r.w[b + 5];
            r.w[b + 8] = bit((st & 2) != 0);
            r.w[b + 9] = bit((st & 4) != 0);
            r.w[b + 10] = bit((st & 8) != 0);
            r.w[b + 11] = bit((st & 16) != 0);
            r.w[b + 12] = bit((st & 32) != 0);
        }));
        // MC_*: PLCopen-style motion of a servo (VF-2 in position mode) on the network card. Each block adds its bits to the control word
        // CTRL_IN (chain them: 0 -> MC_POWER -> a move -> %QW8) and passes its set point on; the status word comes back as STATUS (%IW8).
        add(new Def("MC_POWER", n("ENABLE", "CTRL_IN", "STATUS"), t(B, Type.INT, Type.INT), n("CTRL", "STATUS_ON", "ERROR", "ERROR_ID"), t(Type.INT, B, B, Type.INT),
                n(), t(), null, (r, b) -> {
            long st = r.w[b + 2];
            r.w[b + 3] = r.w[b + 1] | (on(r, b) ? 1 : 0);
            r.w[b + 4] = bit((st & 32) != 0 && (st & 8) == 0);
            r.w[b + 5] = bit((st & 8) != 0);
            r.w[b + 6] = st >> 8 & 0xFF;
        }));
        add(new Def("MC_RESET", n("EXECUTE", "CTRL_IN", "STATUS"), t(B, Type.INT, Type.INT), n("CTRL", "DONE"), t(Type.INT, B), n(), t(), null,
                (r, b) -> {
            r.w[b + 3] = r.w[b + 1] | (on(r, b) ? 2 : 0);
            r.w[b + 4] = bit(on(r, b) && (r.w[b + 2] & 8) == 0);
        }));
        add(motion("MC_MOVEABSOLUTE", "POSITION", 0));
        add(motion("MC_MOVERELATIVE", "DISTANCE", 1));
        add(motion("MC_MOVEVELOCITY", "VELOCITY", 2));
        add(command("MC_HOME", 3));
        add(command("MC_STOP", 4));
        add(new Def("MC_STATUS", n("STATUS"), t(Type.INT), n("READY", "BUSY", "DONE", "ERROR", "HOMED", "STANDSTILL", "HOMING", "POWER", "ERROR_ID"),
                t(B, B, B, B, B, B, B, B, Type.INT), n(), t(), null, (r, b) -> {
            long st = r.w[b];
            for (int i = 0; i < 8; i++) r.w[b + 1 + i] = bit((st & 1L << i) != 0);
            r.w[b + 9] = st >> 8 & 0xFF;
        }));
        // BLINK: OUT pulses TRUE for TIMEHIGH then FALSE for TIMELOW while ENABLE
        add(new Def("BLINK", n("ENABLE", "TIMEHIGH", "TIMELOW"), t(B, T, T), n("OUT"), t(B), n("elapsed", "en_prev"), t(T, B),
                new long[] {0, 500, 500}, (r, b) -> {
            boolean en = on(r, b);
            long th = Math.max(0, r.w[b + 1]), tl = Math.max(0, r.w[b + 2]);
            if (!en) {
                r.w[b + 3] = 0;
                r.w[b + 4] = 0;
            } else {
                r.w[b + 4] = r.w[b + 5] == 0 ? 0 : r.w[b + 4] + r.dt;
                if (th + tl > 0) r.w[b + 4] %= th + tl;
                r.w[b + 3] = bit(r.w[b + 4] < th);
            }
            r.w[b + 5] = bit(en);
        }));
    }

    private static int cmp(long a, long b, boolean uns) { return uns ? Long.compareUnsigned(a, b) : Long.compare(a, b); }

    /**
     * PID controller (like Siemens PID_Compact, simplified): OUT = KP * (e + 1/TI * integral(e) + TD * de/dt), e = SP - PV
     * (REVERSE: e = PV - SP, e.g. a pump that lowers a level), limited to MIN..MAX with anti-windup. MAN: OUT = MAN_OUT
     * (bumpless back to auto). TI and TD in seconds (TI 0 = no integral). Runs on the real scan time.
     */
    private static void pid(Rt r, int b) {
        // slots: 0 PV 1 SP 2 KP 3 TI 4 TD 5 MIN 6 MAX 7 MAN 8 MAN_OUT 9 REVERSE | 10 OUT 11 ERR | 12 I 13 E_prev 14 has_prev
        double pv = r.d(b), sp = r.d(b + 1), kp = r.d(b + 2), ti = r.d(b + 3), td = r.d(b + 4);
        double lo = Math.min(r.d(b + 5), r.d(b + 6)), hi = Math.max(r.d(b + 5), r.d(b + 6));
        double s = r.dt / 1000.0;
        double e = r.w[b + 9] != 0 ? pv - sp : sp - pv;
        double d = r.w[b + 14] != 0 && s > 0 ? (e - r.d(b + 13)) / s : 0;
        r.d(b + 13, e);
        r.w[b + 14] = 1;
        r.d(b + 11, (float) e);
        if (r.w[b + 7] != 0) {
            double o = Math.max(lo, Math.min(hi, r.d(b + 8)));
            r.d(b + 10, (float) o);
            // bumpless: the integral takes what the manual output needs
            r.d(b + 12, kp != 0 && ti > 0 ? (o / kp - e - td * d) * ti : 0);
            return;
        }
        double integ = r.d(b + 12) + (ti > 0 ? e * s : 0);
        double o = kp * (e + (ti > 0 ? integ / ti : 0) + td * d);
        if (o > hi || o < lo) o = Math.max(lo, Math.min(hi, o));   // anti-windup: keep the integral where it was
        else r.d(b + 12, integ);
        r.d(b + 10, (float) o);
    }
}
