package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A compiled Structured Text program and its runtime: variables, block instances, one scan at a time. Nothing in here
 * touches Minecraft, so it runs in plain unit tests. Compiling never throws: errors are listed by {@link #errors()};
 * a run-time error (division by zero, index out of range, endless loop) stops the program and is kept in {@link #fault()}.
 * <p>
 * The language is IEC 61131-3 Structured Text: elementary and derived types, user functions and function blocks,
 * RETAIN / CONSTANT variables, the standard library. See the README (language reference).
 */
public final class StProgram {
    /** Watchdog: at most this many statements / loop turns in one scan, and this much wall time. */
    public static int STEP_LIMIT = 50_000;
    public static long TIME_LIMIT_NS = 5_000_000;

    /** A declared variable (without the block instances: those are {@link #instances()}). */
    public static final class Var {
        public final String name;
        public final Type type;
        /** AT address of the controller, else null. */
        public final String address;
        public final boolean retain, constant;

        Var(String name, Type type, String address, boolean retain, boolean constant) {
            this.name = name;
            this.type = type;
            this.address = address;
            this.retain = retain;
            this.constant = constant;
        }
    }

    /** A function block instance (hidden ones come from inline calls like R_TRIG(CLK := x)). */
    public static final class Inst {
        public final String name;
        public final String block;
        public final boolean hidden;

        Inst(String name, String block, boolean hidden) {
            this.name = name;
            this.block = block;
            this.hidden = hidden;
        }
    }

    /** One value of the memory: a variable, an element of an array, a field, a pin of an instance. */
    private static final class Leaf {
        final String path;
        final Type type;
        final int off;
        final IoBridge.Ref ref;

        Leaf(String path, Type type, int off, IoBridge.Ref ref) {
            this.path = path;
            this.type = type;
            this.off = off;
            this.ref = ref;
        }
    }

    public final String source;
    private final IoBridge io;
    private String name = "Main";
    private final List<StError> errors = new ArrayList<>();
    private final List<Var> vars = new ArrayList<>();
    private final List<Inst> insts = new ArrayList<>();
    private Compiler comp;
    private Rt rt;
    private long[] imgW;
    private Object[] imgO;
    private boolean[] retain;
    private Code.St body;
    private StError fault;
    private long scans;
    private int lastSteps;
    private Map<String, Leaf> leaves;
    private final boolean legacy;

    private StProgram(String source, IoBridge io) {
        this.source = source == null ? "" : source;
        this.io = io == null ? IoBridge.NONE : io;
        this.legacy = this.io.legacy();
    }

    public static StProgram compile(String source, IoBridge io) {
        StProgram p = new StProgram(source, io);
        try {
            Ast.Unit own = Parser.parse(p.source);
            List<Ast.Unit> libs = new ArrayList<>();
            for (String ls : p.io.library()) {
                if (ls == null || ls.equals(p.source)) continue;
                try {
                    Ast.Unit u = Parser.parse(ls);
                    u.program = null;
                    u.globals.clear();
                    if (!u.types.isEmpty() || !u.pous.isEmpty()) libs.add(u);
                } catch (StError ignored) {
                    // a library block with a syntax error offers nothing; its own editor shows the error
                }
            }
            Compiler c = new Compiler(p.io);
            c.run(own, libs);
            p.comp = c;
            p.errors.addAll(c.errors);
            p.name = c.programName;
            if (c.errors.isEmpty()) p.build(c);
        } catch (StError e) {
            p.errors.add(e);
        }
        p.errors.sort((a, b) -> a.line != b.line ? Integer.compare(a.line, b.line) : Integer.compare(a.col, b.col));
        if (p.rt == null) {
            p.rt = new Rt(0, false);
            p.imgW = new long[0];
            p.imgO = new Object[0];
            p.retain = new boolean[0];
            p.body = new Code.Nop();
        }
        return p;
    }

    private void build(Compiler c) {
        int n = c.g.n;
        rt = new Rt(n, c.anyString);
        imgW = java.util.Arrays.copyOf(c.g.w, n);
        imgO = c.anyString ? java.util.Arrays.copyOf(c.g.o, n) : null;
        retain = java.util.Arrays.copyOf(c.g.ret, n);
        System.arraycopy(imgW, 0, rt.w, 0, n);
        if (rt.o != null) System.arraycopy(imgO, 0, rt.o, 0, n);
        rt.io = io;
        rt.first = true;
        body = c.programBody;
        for (Compiler.VarSym v : c.progVars) {
            if (v.type.k == Type.K.FB) insts.add(new Inst(v.name, v.type.name, false));
            else vars.add(new Var(v.name, v.type, v.address, v.retain, v.constant));
        }
        for (Compiler.VarSym v : c.hidden) insts.add(new Inst(v.name, v.type.name, true));
    }

    public String name() { return name; }

    public List<StError> errors() { return errors; }

    public boolean ok() { return errors.isEmpty(); }

    public StError fault() { return fault; }

    public void clearFault() { fault = null; }

    public long scans() { return scans; }

    /** Statements run in the last scan (the scan time, in steps). */
    public int lastSteps() { return lastSteps; }

    public List<Var> vars() { return vars; }

    public List<Inst> instances() { return insts; }

    // ------------------------------------------------------------------ run

    /** One scan; dtMs = time since the previous one (50 for one game tick). Does nothing with errors or a fault. */
    public void scan(long dtMs) {
        if (!ok() || fault != null) return;
        rt.dt = dtMs;
        rt.steps = 0;
        rt.ctl = 0;
        rt.depth = 0;
        rt.base = 0;
        rt.where = name;
        rt.io = io;
        rt.stepLimit = STEP_LIMIT;
        rt.deadline = System.nanoTime() + TIME_LIMIT_NS;
        try {
            body.exec(rt);
        } catch (StError e) {
            if (e.where == null || e.where.equals(name)) e.where = null;
            fault = e;
        } catch (RuntimeException e) {
            fault = new StError(0, 0, "internal", e.toString());
        }
        lastSteps = rt.steps;
        rt.first = false;
        scans++;
    }

    /** Cold start: every variable (retentive ones too) gets its start value. */
    public void coldStart() {
        if (rt.w.length == 0) return;
        System.arraycopy(imgW, 0, rt.w, 0, imgW.length);
        if (rt.o != null) System.arraycopy(imgO, 0, rt.o, 0, imgO.length);
        rt.first = true;
        fault = null;
        scans = 0;
    }

    /** Warm start: retentive variables (RETAIN) keep their value, the others get their start value. */
    public void warmStart() {
        for (int i = 0; i < imgW.length; i++)
            if (!retain[i]) {
                rt.w[i] = imgW[i];
                if (rt.o != null) rt.o[i] = imgO[i];
            }
        rt.first = true;
        fault = null;
    }

    // ------------------------------------------------------------------ variables

    private Map<String, Leaf> leaves() {
        if (leaves != null) return leaves;
        Map<String, Leaf> m = new LinkedHashMap<>();
        if (comp != null && ok()) {
            for (Compiler.VarSym v : comp.progVars) {
                String key = v.name.toUpperCase(Locale.ROOT);
                if (v.constant && v.at == null && v.cval != null) continue;
                if (v.at != null) m.put(key, new Leaf(key, v.type, -1, v.at));
                else collect(m, key, v.type, v.off);
            }
            for (Compiler.VarSym v : comp.hidden) collect(m, v.name.toUpperCase(Locale.ROOT), v.type, v.off);
        }
        leaves = m;
        return m;
    }

    private void collect(Map<String, Leaf> m, String path, Type t, int off) {
        switch (t.k) {
            case ARRAY -> {
                int es = t.elem.size(), n = t.count();
                int[] idx = new int[t.lo.length];
                for (int d = 0; d < idx.length; d++) idx[d] = t.lo[d];
                for (int i = 0; i < n; i++) {
                    StringBuilder b = new StringBuilder(path).append('[');
                    for (int d = 0; d < idx.length; d++) b.append(d > 0 ? "," : "").append(idx[d]);
                    collect(m, b.append(']').toString(), t.elem, off + i * es);
                    for (int d = idx.length - 1; d >= 0; d--) {
                        if (++idx[d] <= t.hi[d]) break;
                        idx[d] = t.lo[d];
                    }
                }
            }
            case STRUCT -> {
                for (int i = 0; i < t.fname.length; i++) collect(m, path + "." + t.fname[i].toUpperCase(Locale.ROOT), t.ftype[i], off + t.foff[i]);
            }
            case FB -> {
                Compiler.Pou p = (Compiler.Pou) t.pou;
                for (Compiler.VarSym v : p.members) {
                    if (v.role == 'B' || v.role == 'R') continue;
                    collect(m, path + "." + v.name.toUpperCase(Locale.ROOT), v.type, off + v.relOff);
                }
                if (p.nat != null) {
                    int base = p.nat.in().length + p.nat.out().length;
                    for (int i = 0; i < p.nat.memNames().length; i++)
                        collect(m, path + "." + p.nat.memNames()[i].toUpperCase(Locale.ROOT), p.nat.memT()[i], off + base + i);
                }
            }
            default -> m.put(path, new Leaf(path, t, off, null));
        }
    }

    private Leaf leaf(String var) {
        Leaf l = leaves().get(var.toUpperCase(Locale.ROOT).replace(" ", ""));
        if (l == null) throw new IllegalArgumentException("no variable " + var);
        return l;
    }

    /** The value of a variable (a path like arr[2], rec.x, timer.Q works too) as a number; BOOL is 0 / 1. */
    public double get(String var) {
        Leaf l = leaf(var);
        char k = l.type.kind();
        if (k == 'S') throw new IllegalArgumentException(var + " is a string: use getString");
        if (l.ref != null) return k == 'D' ? l.ref.get() : l.type.toDouble(l.type.norm(l.ref.getL()));
        return k == 'D' ? Double.longBitsToDouble(rt.w[l.off]) : l.type.toDouble(rt.w[l.off]);
    }

    /** An integer, BOOL, bit string, time (ms)... variable exactly (64 bits). */
    public long getLong(String var) {
        Leaf l = leaf(var);
        if (l.type.kind() == 'D') return (long) get(var);
        return l.ref != null ? l.type.norm(l.ref.getL()) : rt.w[l.off];
    }

    public String getString(String var) {
        Leaf l = leaf(var);
        if (l.type.kind() != 'S') throw new IllegalArgumentException(var + " is no string");
        return (String) rt.o[l.off];
    }

    public boolean getBool(String var) { return getLong(var) != 0; }

    /** Forces a variable (debugging, tests): the value is wrapped into the range of its type. */
    public void set(String var, double value) {
        Leaf l = leaf(var);
        switch (l.type.kind()) {
            case 'D' -> {
                if (l.ref != null) l.ref.set(l.type.normD(value));
                else rt.w[l.off] = Double.doubleToRawLongBits(l.type.normD(value));
            }
            case 'S' -> throw new IllegalArgumentException(var + " is a string");
            default -> setLong(var, (long) value);
        }
    }

    public void set(String var, boolean value) { setLong(var, value ? 1 : 0); }

    public void setLong(String var, long value) {
        Leaf l = leaf(var);
        if (l.type.kind() == 'D') {
            set(var, (double) value);
            return;
        }
        if (l.type.kind() == 'S') throw new IllegalArgumentException(var + " is a string");
        long v = l.type.norm(value);
        if (l.ref != null) l.ref.setL(v);
        else rt.w[l.off] = v;
    }

    public void setString(String var, String value) {
        Leaf l = leaf(var);
        if (l.type.kind() != 'S') throw new IllegalArgumentException(var + " is no string");
        rt.o[l.off] = value.length() > l.type.len ? value.substring(0, l.type.len) : value;
    }

    // ------------------------------------------------------------------ state of the program (saved with the controller)

    /** Variables (without AT: those live in the controller) and block instances, by name. Values: Long, Double or String. */
    public Map<String, Object> saveState() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (Leaf l : leaves().values()) {
            if (l.ref != null) continue;
            switch (l.type.kind()) {
                case 'D' -> m.put("v." + l.path, Double.longBitsToDouble(rt.w[l.off]));
                case 'S' -> m.put("v." + l.path, rt.o[l.off]);
                default -> m.put("v." + l.path, rt.w[l.off]);
            }
        }
        m.put("scans", scans);
        return m;
    }

    /** Restores what {@link #saveState()} wrote, even from an older version of the program (by name) or of the mod. */
    public void loadState(Map<String, ?> m) {
        for (Leaf l : leaves().values()) {
            if (l.ref != null) continue;
            Object o = m.get("v." + l.path);
            if (o == null) o = legacyKey(m, l.path);
            if (o == null) continue;
            switch (l.type.kind()) {
                case 'D' -> {
                    if (o instanceof Number x) rt.w[l.off] = Double.doubleToRawLongBits(l.type.normD(x.doubleValue()));
                }
                case 'S' -> {
                    if (o instanceof String s) rt.o[l.off] = s.length() > l.type.len ? s.substring(0, l.type.len) : s;
                }
                default -> {
                    if (o instanceof Number x) rt.w[l.off] = l.type.norm(o instanceof Double d ? (long) d.doubleValue() : x.longValue());
                }
            }
        }
        Object sc = m.get("scans");
        scans = sc instanceof Number x ? x.longValue() : 0;
        rt.first = false;
    }

    /** Saves of the first versions kept block pins as fb.NAME.in.PIN / fb.NAME.out.PIN. */
    private static Object legacyKey(Map<String, ?> m, String path) {
        int dot = path.indexOf('.');
        if (dot < 0) return null;
        String inst = path.substring(0, dot), pin = path.substring(dot + 1);
        Object o = m.get("fb." + inst + ".in." + pin);
        return o != null ? o : m.get("fb." + inst + ".out." + pin);
    }

    // ------------------------------------------------------------------ debug view

    /** Debug view: name, type, current value or block state. */
    public List<String[]> watch() {
        List<String[]> out = new ArrayList<>();
        if (comp == null || !ok()) return out;
        for (Compiler.VarSym v : comp.progVars) {
            if (v.constant && v.cval != null) {
                out.add(new String[] {v.name + " (CONSTANT)", v.type.toString(), showAt(v.type, -1, null, v.cval)});
                continue;
            }
            out.add(new String[] {v.name + (v.address != null ? " AT %" + v.address : "") + (v.retain ? " (RETAIN)" : ""), v.type.toString(),
                    v.type.k == Type.K.FB ? describe(v.type, v.off) : show(v.type, v.off, v.at)});
        }
        for (Compiler.VarSym v : comp.hidden) out.add(new String[] {v.name, v.type.toString(), describe(v.type, v.off)});
        return out;
    }

    /** Values by name (upper case): every variable, every element / field / pin, and the outputs of each instance for the editor. */
    public Map<String, String> liveMap() {
        Map<String, String> m = new LinkedHashMap<>();
        if (comp == null || !ok()) return m;
        int count = 0;
        for (Leaf l : leaves().values()) {
            if (++count > 600) break;
            m.put(l.path, show(l.type, l.off, l.ref));
        }
        for (Compiler.VarSym v : comp.progVars)
            if (v.type.k == Type.K.FB) m.put(v.name.toUpperCase(Locale.ROOT), describeShort(v.type, v.off));
        return m;
    }

    private String show(Type t, int off, IoBridge.Ref ref) {
        switch (t.kind()) {
            case 'D':
                return t.showD(ref != null ? ref.get() : Double.longBitsToDouble(rt.w[off]));
            case 'S':
                return "'" + rt.o[off] + "'";
            case 'A': {
                if (t.k == Type.K.ARRAY) {
                    StringBuilder b = new StringBuilder("[");
                    int es = t.elem.size(), n = t.count();
                    for (int i = 0; i < n && i < 8; i++) b.append(i > 0 ? ", " : "").append(show(t.elem, off + i * es, null));
                    return b.append(n > 8 ? ", ... (" + n + ")" : "").append(']').toString();
                }
                if (t.k == Type.K.STRUCT) {
                    StringBuilder b = new StringBuilder("(");
                    for (int i = 0; i < t.fname.length; i++) b.append(i > 0 ? ", " : "").append(t.fname[i]).append('=').append(show(t.ftype[i], off + t.foff[i], null));
                    return b.append(')').toString();
                }
                return describe(t, off);
            }
            default:
                return t.show(ref != null ? t.norm(ref.getL()) : rt.w[off]);
        }
    }

    private String showAt(Type t, int off, IoBridge.Ref ref, Code.Const c) {
        return switch (t.kind()) {
            case 'D' -> t.showD(c.dv);
            case 'S' -> "'" + c.sv + "'";
            default -> t.show(c.lv);
        };
    }

    /** "Q=FALSE ET=T#0ms M=1": outputs, then the inner memory of a standard block. */
    private String describe(Type t, int off) {
        Compiler.Pou p = (Compiler.Pou) t.pou;
        StringBuilder b = new StringBuilder();
        for (Compiler.VarSym v : p.members)
            if (v.role == 'O') b.append(b.length() > 0 ? " " : "").append(v.name).append('=').append(show(v.type, off + v.relOff, null));
        if (p.nat != null) {
            int base = p.nat.in().length + p.nat.out().length;
            for (int i = 0; i < p.nat.memNames().length; i++) {
                Type mt = p.nat.memT()[i];
                String v = mt.kind() == 'D' ? fmt(Double.longBitsToDouble(rt.w[off + base + i])) : fmt(rt.w[off + base + i]);
                b.append(b.length() > 0 ? " " : "").append(p.nat.memNames()[i]).append('=').append(v);
            }
        } else {
            for (Compiler.VarSym v : p.members)
                if (v.role == 'V' && !v.type.isAggregate()) b.append(b.length() > 0 ? " " : "").append(v.name).append('=').append(show(v.type, off + v.relOff, null));
        }
        return b.toString();
    }

    private String describeShort(Type t, int off) {
        Compiler.Pou p = (Compiler.Pou) t.pou;
        for (Compiler.VarSym v : p.members) if (v.role == 'O') return v.name + "=" + show(v.type, off + v.relOff, null);
        return p.name;
    }

    private static String fmt(double v) { return v == Math.rint(v) ? Long.toString((long) v) : String.format(Locale.ROOT, "%.2f", v); }

    private static String fmt(long v) { return Long.toString(v); }
}
