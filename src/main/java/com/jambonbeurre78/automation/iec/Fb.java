package com.jambonbeurre78.automation.iec;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A standard function block instance: inputs, outputs and inner memory kept from one scan to the next (and saved).
 * Edge memories (R_TRIG, F_TRIG, counters, TP) are seeded with the current input on the first scan of a fresh or
 * reloaded instance, so loading a world never makes a false edge.
 */
public abstract class Fb {
    /** The kind of a block: its pins. */
    public record Def(String name, String[] in, Type[] inT, String[] out, Type[] outT, Supplier<Fb> make) {
        public int inPin(String n) { return find(in, n); }

        public int outPin(String n) { return find(out, n); }

        private static int find(String[] a, String n) {
            for (int i = 0; i < a.length; i++) if (a[i].equalsIgnoreCase(n)) return i;
            return -1;
        }
    }

    public final Def def;
    public final double[] in, out;
    /** Inner memory beyond the outputs (elapsed time, previous input...). */
    protected final double[] mem;
    /** False until the first scan after creation or loading: edge memories take the input then. */
    protected boolean seeded;

    protected Fb(Def def, int memSize) {
        this.def = def;
        in = new double[def.in.length];
        out = new double[def.out.length];
        mem = new double[memSize];
    }

    /** One execution with the inputs already set; dtMs = time since the previous scan. */
    public final void exec(long dtMs) {
        run(dtMs);
        seeded = true;
    }

    protected abstract void run(long dtMs);

    /** Names of the inner memory cells, for the debug view. */
    protected String[] memNames() { return new String[0]; }

    public String describe() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < out.length; i++) b.append(i == 0 ? "" : " ").append(def.out[i]).append('=').append(def.outT[i].show(out[i]));
        String[] mn = memNames();
        for (int i = 0; i < mn.length && i < mem.length; i++) b.append(' ').append(mn[i]).append('=').append(fmt(mem[i]));
        return b.toString();
    }

    private static String fmt(double v) { return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.2f", v); }

    public void save(String key, Map<String, Double> m) {
        for (int i = 0; i < in.length; i++) m.put(key + ".in." + def.in[i], in[i]);
        for (int i = 0; i < out.length; i++) m.put(key + ".out." + def.out[i], out[i]);
        for (int i = 0; i < mem.length; i++) m.put(key + ".mem." + i, mem[i]);
    }

    public void load(String key, Map<String, Double> m) {
        for (int i = 0; i < in.length; i++) in[i] = m.getOrDefault(key + ".in." + def.in[i], in[i]);
        for (int i = 0; i < out.length; i++) out[i] = m.getOrDefault(key + ".out." + def.out[i], out[i]);
        for (int i = 0; i < mem.length; i++) mem[i] = m.getOrDefault(key + ".mem." + i, mem[i]);
        seeded = false;
    }

    protected static boolean b(double v) { return v != 0; }

    protected static double d(boolean v) { return v ? 1 : 0; }

    // ------------------------------------------------------------------ the standard blocks

    private static final Type B = Type.BOOL, I = Type.INT, T = Type.TIME;

    public static final Def TON = new Def("TON", new String[] {"IN", "PT"}, new Type[] {B, T}, new String[] {"Q", "ET"}, new Type[] {B, T}, () -> new Fb(Fb.TON, 0) {
        @Override
        protected void run(long dt) {
            if (b(in[0])) out[1] = Math.min(in[1], out[1] + dt);
            else out[1] = 0;
            out[0] = d(b(in[0]) && out[1] >= in[1]);
        }
    });

    public static final Def TOF = new Def("TOF", new String[] {"IN", "PT"}, new Type[] {B, T}, new String[] {"Q", "ET"}, new Type[] {B, T}, () -> new Fb(Fb.TOF, 0) {
        @Override
        protected void run(long dt) {
            if (b(in[0])) {
                out[0] = 1;
                out[1] = 0;
            } else if (b(out[0])) {
                out[1] = Math.min(in[1], out[1] + dt);
                if (out[1] >= in[1]) out[0] = 0;
            }
        }
    });

    /** Pulse: a rising IN starts a pulse of PT, whatever IN does meanwhile. */
    public static final Def TP = new Def("TP", new String[] {"IN", "PT"}, new Type[] {B, T}, new String[] {"Q", "ET"}, new Type[] {B, T}, () -> new Fb(Fb.TP, 1) {
        @Override
        protected void run(long dt) {
            boolean x = b(in[0]);
            if (!seeded) mem[0] = d(x);
            boolean rise = x && !b(mem[0]);
            mem[0] = d(x);
            if (b(out[0])) {
                out[1] = Math.min(in[1], out[1] + dt);
                if (out[1] >= in[1]) out[0] = 0;
            } else if (rise) {
                out[0] = d(in[1] > 0);
                out[1] = 0;
            } else if (!x) out[1] = 0;
        }

        @Override
        protected String[] memNames() { return new String[] {"IN_prev"}; }
    });

    public static final Def CTU = new Def("CTU", new String[] {"CU", "R", "PV"}, new Type[] {B, B, I}, new String[] {"Q", "CV"}, new Type[] {B, I}, () -> new Fb(Fb.CTU, 1) {
        @Override
        protected void run(long dt) {
            boolean cu = b(in[0]);
            if (!seeded) mem[0] = d(cu);
            if (b(in[1])) out[1] = 0;
            else if (cu && !b(mem[0]) && out[1] < Integer.MAX_VALUE) out[1]++;
            mem[0] = d(cu);
            out[0] = d(out[1] >= in[2]);
        }

        @Override
        protected String[] memNames() { return new String[] {"CU_prev"}; }
    });

    public static final Def CTD = new Def("CTD", new String[] {"CD", "LD", "PV"}, new Type[] {B, B, I}, new String[] {"Q", "CV"}, new Type[] {B, I}, () -> new Fb(Fb.CTD, 1) {
        @Override
        protected void run(long dt) {
            boolean cd = b(in[0]);
            if (!seeded) mem[0] = d(cd);
            if (b(in[1])) out[1] = in[2];
            else if (cd && !b(mem[0]) && out[1] > Integer.MIN_VALUE) out[1]--;
            mem[0] = d(cd);
            out[0] = d(out[1] <= 0);
        }

        @Override
        protected String[] memNames() { return new String[] {"CD_prev"}; }
    });

    public static final Def CTUD = new Def("CTUD", new String[] {"CU", "CD", "R", "LD", "PV"}, new Type[] {B, B, B, B, I},
            new String[] {"QU", "QD", "CV"}, new Type[] {B, B, I}, () -> new Fb(Fb.CTUD, 2) {
        @Override
        protected void run(long dt) {
            boolean cu = b(in[0]), cd = b(in[1]);
            if (!seeded) {
                mem[0] = d(cu);
                mem[1] = d(cd);
            }
            if (b(in[2])) out[2] = 0;
            else if (b(in[3])) out[2] = in[4];
            else {
                if (cu && !b(mem[0]) && out[2] < Integer.MAX_VALUE) out[2]++;
                if (cd && !b(mem[1]) && out[2] > Integer.MIN_VALUE) out[2]--;
            }
            mem[0] = d(cu);
            mem[1] = d(cd);
            out[0] = d(out[2] >= in[4]);
            out[1] = d(out[2] <= 0);
        }

        @Override
        protected String[] memNames() { return new String[] {"CU_prev", "CD_prev"}; }
    });

    /** Q is TRUE only on the scan where CLK goes FALSE -> TRUE. */
    public static final Def R_TRIG = new Def("R_TRIG", new String[] {"CLK"}, new Type[] {B}, new String[] {"Q"}, new Type[] {B}, () -> new Fb(Fb.R_TRIG, 1) {
        @Override
        protected void run(long dt) {
            boolean clk = b(in[0]);
            if (!seeded) mem[0] = d(clk);
            out[0] = d(clk && !b(mem[0]));
            mem[0] = d(clk);
        }

        @Override
        protected String[] memNames() { return new String[] {"M"}; }
    });

    /** Q is TRUE only on the scan where CLK goes TRUE -> FALSE. */
    public static final Def F_TRIG = new Def("F_TRIG", new String[] {"CLK"}, new Type[] {B}, new String[] {"Q"}, new Type[] {B}, () -> new Fb(Fb.F_TRIG, 1) {
        @Override
        protected void run(long dt) {
            boolean clk = b(in[0]);
            if (!seeded) mem[0] = d(clk);
            out[0] = d(!clk && b(mem[0]));
            mem[0] = d(clk);
        }

        @Override
        protected String[] memNames() { return new String[] {"M"}; }
    });

    /** Set-dominant latch: S1 wins over R. */
    public static final Def SR = new Def("SR", new String[] {"S1", "R"}, new Type[] {B, B}, new String[] {"Q1"}, new Type[] {B}, () -> new Fb(Fb.SR, 0) {
        @Override
        protected void run(long dt) { out[0] = d(b(in[0]) || !b(in[1]) && b(out[0])); }
    });

    /** Reset-dominant latch: R1 wins over S. */
    public static final Def RS = new Def("RS", new String[] {"S", "R1"}, new Type[] {B, B}, new String[] {"Q1"}, new Type[] {B}, () -> new Fb(Fb.RS, 0) {
        @Override
        protected void run(long dt) { out[0] = d(!b(in[1]) && (b(in[0]) || b(out[0]))); }
    });

    private static final Type R = Type.REAL;

    /**
     * PID controller (like Siemens PID_Compact, simplified): OUT = KP * (e + 1/TI * integral(e) + TD * de/dt), e = SP - PV
     * (REVERSE: e = PV - SP, e.g. a pump that lowers a level), limited to MIN..MAX with anti-windup. MAN: OUT = MAN_OUT
     * (bumpless back to auto). TI and TD in seconds (TI 0 = no integral). Runs on the real scan time.
     */
    public static final Def PID = new Def("PID", new String[] {"PV", "SP", "KP", "TI", "TD", "MIN", "MAX", "MAN", "MAN_OUT", "REVERSE"},
            new Type[] {R, R, R, R, R, R, R, B, R, B}, new String[] {"OUT", "ERR"}, new Type[] {R, R}, () -> new Fb(Fb.PID, 2) {
        {
            in[2] = 1;      // KP
            in[6] = 100;    // MAX
        }

        @Override
        protected void run(long dt) {
            double s = dt / 1000.0;
            double e = b(in[9]) ? in[0] - in[1] : in[1] - in[0];
            double kp = in[2], ti = in[3], td = in[4], lo = Math.min(in[5], in[6]), hi = Math.max(in[5], in[6]);
            double d = seeded && s > 0 ? (e - mem[1]) / s : 0;
            mem[1] = e;
            out[1] = e;
            if (b(in[7])) {
                out[0] = Math.max(lo, Math.min(hi, in[8]));
                // bumpless: the integral takes what the manual output needs
                mem[0] = kp != 0 && ti > 0 ? (out[0] / kp - e - td * d) * ti : 0;
                return;
            }
            double integ = mem[0] + (ti > 0 ? e * s : 0);
            double o = kp * (e + (ti > 0 ? integ / ti : 0) + td * d);
            if (o > hi || o < lo) o = Math.max(lo, Math.min(hi, o));   // anti-windup: keep the integral where it was
            else mem[0] = integ;
            out[0] = o;
        }

        @Override
        protected String[] memNames() { return new String[] {"I", "E_prev"}; }
    });

    public static final Def[] ALL = {TON, TOF, TP, CTU, CTD, CTUD, R_TRIG, F_TRIG, SR, RS, PID};

    public static Def def(String name) {
        for (Def d : ALL) if (d.name.equalsIgnoreCase(name)) return d;
        return null;
    }
}
