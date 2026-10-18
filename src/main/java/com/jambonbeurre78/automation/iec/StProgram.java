package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A compiled Structured Text program and its runtime: variables, block instances, one scan at a time. Nothing in here
 * touches Minecraft, so it runs in plain unit tests. Compiling never throws: errors are listed by {@link #errors()};
 * a run-time error (division by zero, endless loop) stops the program and is kept in {@link #fault()}.
 */
public final class StProgram {
    /** Watchdog: at most this many statements / loop turns in one scan, and this much wall time. */
    public static int STEP_LIMIT = 50_000;
    public static long TIME_LIMIT_NS = 5_000_000;

    /** A declared variable. */
    public static final class Var {
        public final String name;
        public final Type type;
        final int slot;
        final IoBridge.Ref at;
        final String address;

        Var(String name, Type type, int slot, IoBridge.Ref at, String address) {
            this.name = name;
            this.type = type;
            this.slot = slot;
            this.at = at;
            this.address = address;
        }
    }

    /** A block instance; hidden ones come from inline calls like R_TRIG(CLK := x). */
    public static final class Inst {
        public final String name;
        public final Fb fb;
        public final boolean hidden;

        Inst(String name, Fb fb, boolean hidden) {
            this.name = name;
            this.fb = fb;
            this.hidden = hidden;
        }
    }

    public final String source;
    private final IoBridge io;
    private String name = "Main";
    private final List<StError> errors = new ArrayList<>();
    private final List<Var> vars = new ArrayList<>();
    private final List<Inst> insts = new ArrayList<>();
    private final Map<String, Object> symbols = new HashMap<>();   // upper-case name -> Var or Inst
    private double[] values = new double[0];
    private double[] initial = new double[0];
    private List<Ast.Stmt> body = List.of();
    private StError fault;
    private long scans;
    private int steps, lastSteps;
    private long deadline, dt;
    private int ctl;   // 0 run, 1 EXIT, 2 RETURN

    private StProgram(String source, IoBridge io) {
        this.source = source == null ? "" : source;
        this.io = io == null ? IoBridge.NONE : io;
    }

    public static StProgram compile(String source, IoBridge io) {
        StProgram p = new StProgram(source, io);
        try {
            Ast.Unit u = Parser.parse(p.source);
            p.name = u.name();
            p.declare(u.decls());
            p.body = u.body();
            p.checkBlock(p.body, false);
        } catch (StError e) {
            p.errors.add(e);
        }
        p.errors.sort((a, b) -> a.line != b.line ? Integer.compare(a.line, b.line) : Integer.compare(a.col, b.col));
        p.values = p.initial.clone();
        return p;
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
        dt = dtMs;
        steps = 0;
        ctl = 0;
        deadline = System.nanoTime() + TIME_LIMIT_NS;
        try {
            exec(body);
        } catch (StError e) {
            fault = e;
        } catch (RuntimeException e) {
            fault = new StError(0, 0, "internal error: " + e);
        }
        lastSteps = steps;
        scans++;
    }

    public double get(String var) {
        Object s = symbols.get(var.toUpperCase(Locale.ROOT));
        if (s instanceof Var v) return v.at != null ? v.at.get() : values[v.slot];
        throw new IllegalArgumentException("no variable " + var);
    }

    public boolean getBool(String var) { return get(var) != 0; }

    /** Forces a variable (debugging, tests). */
    public void set(String var, double value) {
        Object s = symbols.get(var.toUpperCase(Locale.ROOT));
        if (!(s instanceof Var v)) throw new IllegalArgumentException("no variable " + var);
        if (v.at != null) v.at.set(v.type.norm(value));
        else values[v.slot] = v.type.norm(value);
    }

    public void set(String var, boolean value) { set(var, value ? 1 : 0); }

    public Inst instance(String n) {
        return symbols.get(n.toUpperCase(Locale.ROOT)) instanceof Inst i ? i : null;
    }

    /** Variables (without AT: those live in the controller) and block instances, by name. */
    public Map<String, Double> saveState() {
        Map<String, Double> m = new LinkedHashMap<>();
        for (Var v : vars) if (v.at == null) m.put("v." + v.name.toUpperCase(Locale.ROOT), values[v.slot]);
        for (Inst i : insts) i.fb.save("fb." + i.name.toUpperCase(Locale.ROOT), m);
        m.put("scans", (double) scans);
        return m;
    }

    /** Restores what {@link #saveState()} wrote, even from an older version of the program (by name). */
    public void loadState(Map<String, Double> m) {
        for (Var v : vars) {
            Double d = v.at == null ? m.get("v." + v.name.toUpperCase(Locale.ROOT)) : null;
            if (d != null) values[v.slot] = v.type.norm(d);
        }
        for (Inst i : insts) i.fb.load("fb." + i.name.toUpperCase(Locale.ROOT), m);
        scans = m.getOrDefault("scans", 0.0).longValue();
    }

    /** Debug view: name, type, current value or block state. */
    public List<String[]> watch() {
        List<String[]> out = new ArrayList<>();
        for (Var v : vars) out.add(new String[] {v.name + (v.address != null ? " AT %" + v.address : ""), v.type.name(),
                v.type.show(v.at != null ? v.at.get() : values[v.slot])});
        for (Inst i : insts) out.add(new String[] {i.name, i.fb.def.name(), i.fb.describe()});
        return out;
    }

    private void step(Ast.Node n) {
        if (++steps > STEP_LIMIT || (steps & 1023) == 0 && System.nanoTime() > deadline)
            throw new StError(n.line, n.col, "watchdog: the scan took too long (endless loop?) - program stopped");
    }

    private void exec(List<Ast.Stmt> list) {
        for (Ast.Stmt s : list) {
            if (ctl != 0) return;
            step(s);
            exec(s);
        }
    }

    private void exec(Ast.Stmt s) {
        if (s instanceof Ast.Assign a) store(a.target, eval(a.value));
        else if (s instanceof Ast.CallStmt c) eval(c.call);
        else if (s instanceof Ast.If f) {
            for (int i = 0; i < f.conds.size(); i++)
                if (eval(f.conds.get(i)) != 0) {
                    exec(f.bodies.get(i));
                    return;
                }
            exec(f.els);
        } else if (s instanceof Ast.While w) {
            while (eval(w.cond) != 0) {
                step(w);
                exec(w.body);
                if (loopEnd()) break;
            }
        } else if (s instanceof Ast.Repeat r) {
            do {
                step(r);
                exec(r.body);
                if (loopEnd()) break;
            } while (eval(r.until) == 0);
        } else if (s instanceof Ast.For f) {
            double from = eval(f.from), to = eval(f.to), by = f.by == null ? 1 : eval(f.by);
            if (by == 0) throw new StError(f.line, f.col, "FOR ... BY 0 never ends");
            store(f.var, from);
            while (by > 0 ? eval(f.var) <= to : eval(f.var) >= to) {
                step(f);
                exec(f.body);
                if (loopEnd()) break;
                store(f.var, eval(f.var) + by);
            }
        } else if (s instanceof Ast.Case c) {
            double v = eval(c.sel);
            for (int i = 0; i < c.arms.size(); i++)
                for (double[] r : c.ranges[i])
                    if (v >= r[0] && v <= r[1]) {
                        exec(c.arms.get(i).body());
                        return;
                    }
            exec(c.els);
        } else if (s instanceof Ast.Exit) ctl = 1;
        else if (s instanceof Ast.Return) ctl = 2;
    }

    /** After a loop turn: EXIT leaves the loop (and is consumed), RETURN leaves everything. */
    private boolean loopEnd() {
        if (ctl == 1) {
            ctl = 0;
            return true;
        }
        return ctl == 2;
    }

    private void store(Ast.Expr target, double v) {
        if (target instanceof Ast.Name n) {
            v = n.type.norm(v);
            if (n.ref != null) n.ref.set(v);
            else values[n.slot] = v;
        } else if (target instanceof Ast.Member m && m.ref != null) {
            m.ref.set(m.type.norm(v));
        } else if (target instanceof Ast.Member m) {
            Fb fb = insts.get(m.fb).fb;
            (m.output ? fb.out : fb.in)[m.pin] = m.type.norm(v);
        }
    }

    private double eval(Ast.Expr e) {
        if (e instanceof Ast.Lit l) return l.v;
        if (e instanceof Ast.Name n) return n.ref != null ? n.type.norm(n.ref.get()) : values[n.slot];
        if (e instanceof Ast.Member m) {
            if (m.ref != null) return m.type.norm(m.ref.get());
            Fb fb = insts.get(m.fb).fb;
            return (m.output ? fb.out : fb.in)[m.pin];
        }
        if (e instanceof Ast.Unary u) {
            double x = eval(u.e);
            if (u.op.equals("-")) return u.type.norm(-x);
            return u.type == Type.BOOL ? (x != 0 ? 0 : 1) : ~(int) x;
        }
        if (e instanceof Ast.Binary b) return binary(b);
        if (e instanceof Ast.Call c) return call(c);
        throw new StError(e.line, e.col, "cannot evaluate");
    }

    private double binary(Ast.Binary b) {
        // short-circuit is not IEC, but the result is the same for BOOL
        double x = eval(b.a), y = eval(b.b);
        Type t = b.type;
        boolean ints = b.a.type == Type.INT && b.b.type == Type.INT;
        return switch (b.op) {
            case "AND" -> t == Type.BOOL ? (x != 0 && y != 0 ? 1 : 0) : (int) x & (int) y;
            case "OR" -> t == Type.BOOL ? (x != 0 || y != 0 ? 1 : 0) : (int) x | (int) y;
            case "XOR" -> t == Type.BOOL ? ((x != 0) ^ (y != 0) ? 1 : 0) : (int) x ^ (int) y;
            case "=" -> x == y ? 1 : 0;
            case "<>" -> x != y ? 1 : 0;
            case "<" -> x < y ? 1 : 0;
            case ">" -> x > y ? 1 : 0;
            case "<=" -> x <= y ? 1 : 0;
            case ">=" -> x >= y ? 1 : 0;
            case "+" -> t.norm(x + y);
            case "-" -> t.norm(x - y);
            case "*" -> t.norm(x * y);
            case "/" -> {
                if (y == 0) throw new StError(b.line, b.col, "division by zero - program stopped");
                yield ints ? (int) x / (int) y : t.norm(x / y);
            }
            case "MOD" -> {
                if (y == 0) throw new StError(b.line, b.col, "MOD by zero - program stopped");
                yield (int) x % (int) y;
            }
            case "**" -> t.norm(Math.pow(x, y));
            default -> throw new StError(b.line, b.col, "unknown operator " + b.op);
        };
    }

    private double call(Ast.Call c) {
        if (c.fn != null) {
            double[] a = new double[c.args.size()];
            for (int i = 0; i < a.length; i++) a[i] = eval(c.args.get(c.pins[i]).e());
            double r = c.fn.eval().apply(a);
            if (Double.isNaN(r)) throw new StError(c.line, c.col, c.fn.name() + ": result is not a number (bad argument) - program stopped");
            return c.type.norm(r);
        }
        Fb fb = insts.get(c.fb).fb;
        for (int i = 0; i < c.args.size(); i++) {
            Ast.Arg a = c.args.get(i);
            if (!a.out()) fb.in[c.pins[i]] = fb.def.inT()[c.pins[i]].norm(eval(a.e()));
        }
        fb.exec(dt);
        for (int i = 0; i < c.args.size(); i++) {
            Ast.Arg a = c.args.get(i);
            if (a.out()) store(a.e(), fb.out[c.pins[i]]);
        }
        return fb.out[0];
    }

    // ------------------------------------------------------------------ check

    private void error(Ast.Node n, String m) { errors.add(new StError(n.line, n.col, m)); }

    private void declare(List<Ast.Decl> decls) {
        List<Double> init = new ArrayList<>();
        for (Ast.Decl d : decls) {
            String key = d.name.toUpperCase(Locale.ROOT);
            if (symbols.containsKey(key)) {
                error(d, d.name + " is declared twice");
                continue;
            }
            if (Fb.def(d.name) != null || Funcs.find(d.name) != null) {
                error(d, d.name + " is the name of a standard block or function");
                continue;
            }
            Fb.Def fd = Fb.def(d.typeName);
            if (fd != null) {
                if (d.at != null || d.init != null) error(d, "a " + fd.name() + " instance takes no AT or := value");
                Inst i = new Inst(d.name, fd.make().get(), false);
                insts.add(i);
                symbols.put(key, i);
                continue;
            }
            Type t = Type.parse(d.typeName);
            if (t == null) {
                error(d, "unknown type " + d.typeName + " (BOOL, INT, REAL, TIME or a block: TON, TOF, TP, CTU, CTD, CTUD, R_TRIG, F_TRIG, SR, RS)");
                continue;
            }
            IoBridge.Ref ref = null;
            if (d.at != null) {
                ref = io.address(d.at);
                if (ref == null) {
                    error(d, "address %" + d.at + " does not exist on this controller");
                    continue;
                }
                if ((ref.type() == Type.BOOL) != (t == Type.BOOL)) error(d, "%" + d.at + " is " + ref.type() + ", not " + t);
                if (d.init != null) error(d, "a variable AT an address takes its value from there: no := value");
            }
            double v = 0;
            if (d.init != null && ref == null) {
                Double c = constant(d.init);
                if (c == null) error(d.init, "the start value must be a constant");
                else {
                    if (!assignable(t, d.init.type)) error(d.init, typeMismatch(t, d.init.type));
                    v = t.norm(c);
                }
            }
            Var var = new Var(d.name, t, ref == null ? init.size() : -1, ref, d.at);
            if (ref == null) init.add(v);
            vars.add(var);
            symbols.put(key, var);
        }
        initial = new double[init.size()];
        for (int i = 0; i < initial.length; i++) initial[i] = init.get(i);
    }

    /** Folds a constant expression (literals and operators), or null. Also types it. */
    private Double constant(Ast.Expr e) {
        if (e instanceof Ast.Lit l) return l.v;
        if (e instanceof Ast.Unary u) {
            Double x = constant(u.e);
            if (x == null) return null;
            check(u);
            return u.op.equals("-") ? u.type.norm(-x) : u.type == Type.BOOL ? (x != 0 ? 0.0 : 1.0) : ~x.intValue();
        }
        if (e instanceof Ast.Binary b) {
            if (constant(b.a) == null || constant(b.b) == null) return null;
            int before = errors.size();
            check(b);
            if (errors.size() != before || b.type == null) return null;
            return binary(b);
        }
        return null;
    }

    private static boolean assignable(Type to, Type from) { return to == from || to == Type.REAL && from == Type.INT; }

    private static String typeMismatch(Type to, Type from) {
        String hint = to == Type.INT && from == Type.REAL ? " (use REAL_TO_INT)" : to == Type.INT && from == Type.BOOL ? " (use BOOL_TO_INT)"
                : to == Type.BOOL && from == Type.INT ? " (compare it, e.g. x <> 0, or INT_TO_BOOL)" : to == Type.TIME ? " (write a time like T#5s)" : "";
        return "cannot put a " + from + " into a " + to + hint;
    }

    private void checkBlock(List<Ast.Stmt> list, boolean inLoop) {
        for (Ast.Stmt s : list) checkStmt(s, inLoop);
    }

    private void checkStmt(Ast.Stmt s, boolean inLoop) {
        if (s instanceof Ast.Assign a) {
            Type t = check(a.target);
            Type v = check(a.value);
            if (t != null && v != null && !assignable(t, v)) error(a, typeMismatch(t, v));
            writable(a.target);
        } else if (s instanceof Ast.CallStmt c) {
            check(c.call);
            if (c.call.fn != null) error(c.call, c.call.fn.name() + " returns a value: assign it, e.g. x := " + c.call.fn.name() + "(...);");
        } else if (s instanceof Ast.If f) {
            for (Ast.Expr c : f.conds) bool(c, "IF");
            for (List<Ast.Stmt> b : f.bodies) checkBlock(b, inLoop);
            checkBlock(f.els, inLoop);
        } else if (s instanceof Ast.While w) {
            bool(w.cond, "WHILE");
            checkBlock(w.body, true);
        } else if (s instanceof Ast.Repeat r) {
            checkBlock(r.body, true);
            bool(r.until, "UNTIL");
        } else if (s instanceof Ast.For f) {
            Type t = check(f.var);
            if (t != null && t != Type.INT) error(f.var, "a FOR counter must be an INT");
            writable(f.var);
            for (Ast.Expr e : new Ast.Expr[] {f.from, f.to, f.by})
                if (e != null && check(e) != null && e.type != Type.INT) error(e, "FOR bounds must be INT");
            checkBlock(f.body, true);
        } else if (s instanceof Ast.Case c) {
            Type t = check(c.sel);
            if (t != null && t != Type.INT) error(c.sel, "CASE needs an INT selector");
            c.ranges = new double[c.arms.size()][][];
            for (int i = 0; i < c.arms.size(); i++) {
                Ast.Arm arm = c.arms.get(i);
                c.ranges[i] = new double[arm.labels().size()][];
                for (int k = 0; k < arm.labels().size(); k++) {
                    Ast.Expr[] lab = arm.labels().get(k);
                    Double lo = constant(lab[0]), hi = constant(lab[1]);
                    if (lo == null || hi == null) {
                        error(lab[0], "CASE labels must be constants");
                        lo = hi = 0.0;
                    }
                    c.ranges[i][k] = new double[] {lo, hi};
                }
                checkBlock(arm.body(), inLoop);
            }
            checkBlock(c.els, inLoop);
        } else if (s instanceof Ast.Exit && !inLoop) error(s, "EXIT outside a loop");
    }

    private void bool(Ast.Expr e, String what) {
        Type t = check(e);
        if (t != null && t != Type.BOOL) error(e, what + " needs a BOOL condition, not " + t);
    }

    private void writable(Ast.Expr target) {
        if (target instanceof Ast.Name n && n.ref != null && !n.ref.writable()) error(n, n.name + " is read-only (an input)");
        if (target instanceof Ast.Member m && m.ref != null && !m.ref.writable()) error(m, m.inst + "." + m.field + " is a measure: read it, do not write it");
        if (target instanceof Ast.Member m && m.ref == null && m.output) error(m, m.inst + "." + m.field + " is an output of the block: read it, do not write it");
    }

    /** Types an expression (and resolves its names); null after an error. */
    private Type check(Ast.Expr e) {
        Type t = typeOf(e);
        e.type = t;
        return t;
    }

    private Type typeOf(Ast.Expr e) {
        if (e instanceof Ast.Lit l) return l.type;
        if (e instanceof Ast.Name n) {
            if (n.address) {
                n.ref = io.address(n.name);
                if (n.ref == null) {
                    error(n, "address %" + n.name + " does not exist on this controller");
                    return null;
                }
                return n.ref.type();
            }
            Object s = n.tag ? null : symbols.get(n.name.toUpperCase(Locale.ROOT));
            if (s instanceof Var v) {
                n.slot = v.slot;
                n.ref = v.at;
                return v.type;
            }
            if (s instanceof Inst i) {
                error(n, n.name + " is a " + i.fb.def.name() + " block: use " + n.name + "." + i.fb.def.out()[0]);
                return null;
            }
            n.ref = io.tag(n.name);
            if (n.ref != null) return n.ref.type();
            error(n, n.tag ? "no PLC tag \"" + n.name + "\" (add it to the tag table)" : "unknown variable " + n.name + " (declare it between VAR and END_VAR, or name a PLC tag)");
            return null;
        }
        if (e instanceof Ast.Member m) {
            Object s = symbols.get(m.inst.toUpperCase(Locale.ROOT));
            if (!(s instanceof Inst i)) {
                m.ref = s == null ? io.tag(m.inst + "." + m.field) : null;
                if (m.ref != null) return m.ref.type();
                error(m, m.inst + " is not a block instance" + (s == null ? " nor a named machine" : ""));
                return null;
            }
            m.fb = insts.indexOf(i);
            int o = i.fb.def.outPin(m.field);
            if (o >= 0) {
                m.output = true;
                m.pin = o;
                return i.fb.def.outT()[o];
            }
            int in = i.fb.def.inPin(m.field);
            if (in >= 0) {
                m.pin = in;
                return i.fb.def.inT()[in];
            }
            error(m, i.fb.def.name() + " has no pin " + m.field + " (inputs " + String.join(", ", i.fb.def.in()) + "; outputs "
                    + String.join(", ", i.fb.def.out()) + ")");
            return null;
        }
        if (e instanceof Ast.Unary u) {
            Type x = check(u.e);
            if (x == null) return null;
            if (u.op.equals("-")) {
                if (x == Type.BOOL) error(u, "cannot negate a BOOL (use NOT)");
                return x == Type.BOOL ? null : x;
            }
            if (x == Type.REAL || x == Type.TIME) {
                error(u, "NOT works on BOOL (or INT bits)");
                return null;
            }
            return x;
        }
        if (e instanceof Ast.Binary b) return binaryType(b);
        if (e instanceof Ast.Call c) return callType(c);
        return null;
    }

    private Type binaryType(Ast.Binary b) {
        Type x = check(b.a), y = check(b.b);
        if (x == null || y == null) return null;
        String op = b.op;
        switch (op) {
            case "AND", "OR", "XOR" -> {
                if (x == Type.BOOL && y == Type.BOOL) return Type.BOOL;
                if (x == Type.INT && y == Type.INT) return Type.INT;
            }
            case "=", "<>" -> {
                if (x == y || x.numeric() && y.numeric()) return Type.BOOL;
            }
            case "<", ">", "<=", ">=" -> {
                if (x.numeric() && y.numeric() || x == Type.TIME && y == Type.TIME) return Type.BOOL;
            }
            case "+", "-" -> {
                if (x == Type.TIME && y == Type.TIME) return Type.TIME;
                if (x.numeric() && y.numeric()) return x == Type.REAL || y == Type.REAL ? Type.REAL : Type.INT;
            }
            case "*", "/" -> {
                if (x == Type.TIME && y.numeric() || op.equals("*") && y == Type.TIME && x.numeric()) return Type.TIME;
                if (x.numeric() && y.numeric()) return x == Type.REAL || y == Type.REAL ? Type.REAL : Type.INT;
            }
            case "MOD" -> {
                if (x == Type.INT && y == Type.INT) return Type.INT;
            }
            case "**" -> {
                if (x.numeric() && y.numeric()) return Type.REAL;
            }
            default -> { }
        }
        error(b, "cannot use " + op + " between " + x + " and " + y);
        return null;
    }

    private Type callType(Ast.Call c) {
        Funcs.Fn fn = Funcs.find(c.name);
        if (fn != null) return functionType(c, fn);
        Object s = symbols.get(c.name.toUpperCase(Locale.ROOT));
        Inst inst = s instanceof Inst i ? i : null;
        if (inst == null) {
            Fb.Def def = Fb.def(c.name);
            if (def == null) {
                error(c, (s instanceof Var ? c.name + " is a variable, not a block" : "unknown function or block " + c.name));
                return null;
            }
            // an inline call: its own hidden instance for this place in the program
            inst = new Inst(def.name() + "@" + c.line + ":" + c.col, def.make().get(), true);
            insts.add(inst);
            symbols.put(inst.name.toUpperCase(Locale.ROOT), inst);
        }
        c.fb = insts.indexOf(inst);
        Fb.Def def = inst.fb.def;
        c.pins = new int[c.args.size()];
        boolean named = false;
        for (int i = 0; i < c.args.size(); i++) {
            Ast.Arg a = c.args.get(i);
            Type at = a.out() ? null : check(a.e());
            if (a.name() == null) {
                if (named || i >= def.in().length) {
                    error(a.e(), "too many inputs for " + def.name() + " (" + String.join(", ", def.in()) + ")");
                    continue;
                }
                c.pins[i] = i;
            } else {
                named = true;
                int pin = a.out() ? def.outPin(a.name()) : def.inPin(a.name());
                if (pin < 0) {
                    error(a.e(), def.name() + " has no " + (a.out() ? "output " : "input ") + a.name() + " ("
                            + String.join(", ", a.out() ? def.out() : def.in()) + ")");
                    continue;
                }
                c.pins[i] = pin;
                if (a.out()) {
                    Type tt = check(a.e());
                    if (!(a.e() instanceof Ast.Name) && !(a.e() instanceof Ast.Member)) error(a.e(), "=> needs a variable");
                    else if (tt != null && !assignable(tt, def.outT()[pin])) error(a.e(), typeMismatch(tt, def.outT()[pin]));
                    writable(a.e());
                    continue;
                }
            }
            Type want = def.inT()[c.pins[i]];
            if (at != null && !assignable(want, at)) error(a.e(), def.name() + "." + def.in()[c.pins[i]] + ": " + typeMismatch(want, at));
        }
        return def.outT()[0];
    }

    private Type functionType(Ast.Call c, Funcs.Fn fn) {
        int n = c.args.size();
        if (n == 0 || !fn.variadic() && n != fn.params().length || fn.variadic() && n < fn.params().length) {
            error(c, fn.name() + " takes " + (fn.variadic() ? "at least " : "") + fn.params().length + " argument(s): "
                    + fn.name() + "(" + String.join(", ", fn.params()) + (fn.variadic() ? ", ..." : "") + ")");
            for (Ast.Arg a : c.args) check(a.e());
            return null;
        }
        c.fn = fn;
        c.pins = new int[n];
        for (int i = 0; i < n; i++) c.pins[i] = i;
        // named arguments (LIMIT(MN := 0, IN := x, MX := 10)): put them in parameter order
        if (c.args.get(0).name() != null && !fn.variadic()) {
            for (int i = 0; i < n; i++) {
                int found = -1;
                for (int k = 0; k < n; k++) if (fn.params()[i].equalsIgnoreCase(String.valueOf(c.args.get(k).name()))) found = k;
                if (found < 0) {
                    error(c, fn.name() + " needs " + fn.params()[i]);
                    return null;
                }
                c.pins[i] = found;
            }
        }
        Type common = null;
        boolean bad = false;
        for (int i = 0; i < n; i++) {
            Ast.Expr e = c.args.get(c.pins[i]).e();
            Type t = check(e);
            if (t == null) {
                bad = true;
                continue;
            }
            Type want = fn.types()[Math.min(i, fn.types().length - 1)];
            if (want != null) {
                if (!assignable(want, t)) {
                    error(e, fn.name() + ": " + typeMismatch(want, t));
                    bad = true;
                }
            } else if (i >= fn.commonFrom()) {
                if (common == null) common = t;
                else if (common != t) {
                    if (common.numeric() && t.numeric()) common = Type.REAL;
                    else {
                        error(e, fn.name() + ": cannot mix " + common + " and " + t);
                        bad = true;
                    }
                }
            }
        }
        if (bad) return null;
        Type r = fn.result() != null ? fn.result() : common;
        if (fn.result() == null && r == Type.BOOL && !fn.name().equals("SEL") && !fn.name().equals("MUX")) {
            error(c, fn.name() + " needs numbers");
            return null;
        }
        return r;
    }
}
