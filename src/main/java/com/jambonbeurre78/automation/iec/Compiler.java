package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns the syntax trees of a source (and of the library blocks it may use) into executable code: resolves names, checks
 * types (implicit widening only, like IEC 61131-3), lays out the memory of the program, of its function block instances
 * and of the function frames, and folds constants. Errors are collected, never thrown out of {@link #run}.
 */
final class Compiler {
    static final int MAX_SLOTS = 400_000;

    // ================================================================== symbols

    abstract static class Sym {}

    static final class VarSym extends Sym {
        final String name;
        final Type type;
        /** V variable, I input, O output, B in/out, T temp, R function result, G global. */
        final char role;
        int off, relOff;
        boolean rel, ptr, constant, retain;
        Code.Const cval;
        IoBridge.Ref at;
        String address;

        VarSym(String name, Type type, char role) {
            this.name = name;
            this.type = type;
            this.role = role;
        }
    }

    static final class TypeSym extends Sym {
        final String name;
        final Ast.TypeDecl decl;
        final boolean lib;
        Type type;
        int state;

        TypeSym(String name, Ast.TypeDecl decl, boolean lib) {
            this.name = name;
            this.decl = decl;
            this.lib = lib;
        }
    }

    static final class EnumSym extends Sym {
        final Type type;
        final long v;
        boolean dup;

        EnumSym(Type type, long v) {
            this.type = type;
            this.v = v;
        }
    }

    static final class Scope {
        final Scope parent;
        final Map<String, Sym> m = new HashMap<>();
        final Pou pou;

        Scope(Scope parent, Pou pou) {
            this.parent = parent;
            this.pou = pou;
        }

        Sym find(String up) {
            for (Scope s = this; s != null; s = s.parent) {
                Sym x = s.m.get(up);
                if (x != null) return x;
            }
            return null;
        }
    }

    /** A block of memory: values, texts, retain flags. Templates of blocks and the image of the program are Mems. */
    static final class Mem {
        long[] w = new long[32];
        Object[] o = new Object[32];
        boolean[] ret = new boolean[32];
        int n;

        int alloc(int size) {
            int a = n;
            ensure(n + size);
            n += size;
            return a;
        }

        void ensure(int c) {
            if (c > MAX_SLOTS) throw new StError(0, 0, "too_big", MAX_SLOTS);
            if (c > w.length) {
                int nl = Math.max(c, w.length * 2);
                w = java.util.Arrays.copyOf(w, nl);
                o = java.util.Arrays.copyOf(o, nl);
                ret = java.util.Arrays.copyOf(ret, nl);
            }
        }

        void copy(Mem src, int to) {
            ensure(to + src.n);
            System.arraycopy(src.w, 0, w, to, src.n);
            System.arraycopy(src.o, 0, o, to, src.n);
            System.arraycopy(src.ret, 0, ret, to, src.n);
        }

        void markRetain(int off, int size) { for (int i = 0; i < size; i++) ret[off + i] = true; }
    }

    static final class Param {
        final String name;
        final Type type;
        /** I input, O output, B in/out. */
        final char dir;
        final int off;

        Param(String name, Type type, char dir, int off) {
            this.name = name;
            this.type = type;
            this.dir = dir;
            this.off = off;
        }
    }

    /** A function, a function block (user or standard) or the program. */
    static final class Pou extends Sym {
        final String name;
        /** F function, B function block, N standard (native) block. */
        final char kind;
        final Ast.Pou ast;
        final boolean lib;
        final Std.Def nat;
        Type ret;
        int retOff, size, base;
        Type type;
        Scope scope;
        Mem tpl;
        final List<Param> params = new ArrayList<>();
        final List<VarSym> members = new ArrayList<>();
        Code.St body;
        int state, bodyState;
        boolean errors;

        Pou(String name, char kind, Ast.Pou ast, boolean lib, Std.Def nat) {
            this.name = name;
            this.kind = kind;
            this.ast = ast;
            this.lib = lib;
            this.nat = nat;
        }

        /** A function frame gets its start values before every call. */
        void reinit(Rt r) {
            System.arraycopy(tpl.w, 0, r.w, base, size);
            if (r.o != null) System.arraycopy(tpl.o, 0, r.o, base, size);
        }

        void exec(Rt r, int fb, Code.CallPou call) {
            if (nat != null) {
                nat.run().run(r, fb);
                return;
            }
            if (++r.depth > Rt.MAX_DEPTH) throw r.fault(call.line, call.col, "too_deep");
            int sb = r.base;
            String sw = r.where;
            r.base = fb;
            r.where = name;
            body.exec(r);
            r.ctl = 0;
            r.base = sb;
            r.where = sw;
            r.depth--;
        }

        Param param(String n, char dir) {
            for (Param p : params) if (p.name.equalsIgnoreCase(n) && (dir == 'I' ? p.dir != 'O' : p.dir == 'O')) return p;
            return null;
        }
    }

    // ================================================================== state

    final IoBridge io;
    final boolean legacy;
    final List<StError> errors = new ArrayList<>();
    final Mem g = new Mem();
    final Scope top = new Scope(null, null);
    Scope progScope = top;
    String programName = "Main";
    Code.St programBody;
    /** The variables a user sees: globals, then the program's, in order. */
    final List<VarSym> progVars = new ArrayList<>();
    /** Instances made by inline calls: R_TRIG(CLK := x). */
    final List<VarSym> hidden = new ArrayList<>();
    final Map<String, Pou> nativeCache = new HashMap<>();
    private final IdentityHashMap<Type, Mem> structTpl = new IdentityHashMap<>();
    private final Map<String, Code.Ex> inlineAt = new HashMap<>();
    boolean anyString;
    /** The block whose body is being compiled (null: the program). */
    private Pou cur;
    private int loopDepth;
    private static final Rt FOLD = new Rt(0, false);
    private final List<Pou> ownPous = new ArrayList<>();
    private final List<TypeSym> ownTypes = new ArrayList<>();

    Compiler(IoBridge io) {
        this.io = io;
        this.legacy = io.legacy();
    }

    // ================================================================== errors

    void err(Ast.Node n, String key, Object... args) {
        int l = n == null ? 0 : n.line, c = n == null ? 0 : n.col;
        for (StError e : errors) if (e.line == l && e.col == c && e.key.equals(key)) return;
        errors.add(new StError(l, c, key, args));
    }

    void err(Ast.Node n, StError.Msg m) { err(n, m.key(), m.args()); }

    private void err(int line, int col, String key, Object... args) { errors.add(new StError(line, col, key, args)); }

    // ================================================================== the run

    /** Compiles `own` with the blocks of `libs` available (their types, functions and function blocks). */
    void run(Ast.Unit own, List<Ast.Unit> libs) {
        try {
            for (Std.Def d : Std.ALL) top.m.put(d.name().toUpperCase(Locale.ROOT), nativePou(d));
            for (Ast.Unit u : libs) register(u, true);
            register(own, false);
            for (TypeSym t : ownTypes) resolveType(t);
            for (Pou p : ownPous) layout(p);
            // globals and the program's variables
            Scope gs = top;
            for (Ast.Decl d : own.globals) declareProgramVar(d, gs, true);
            Ast.Pou prog = own.program;
            if (prog != null) {
                programName = prog.name;
                progScope = new Scope(top, null);
                for (Ast.Decl d : prog.decls) declareProgramVar(d, progScope, false);
            }
            for (Pou p : ownPous) compileBody(p);
            if (prog != null) {
                cur = null;
                programBody = block(prog.body, progScope);
            }
            if (programBody == null) programBody = new Code.Nop();
            detectRecursion();
        } catch (StError e) {
            errors.add(e);
        }
    }

    private void register(Ast.Unit u, boolean lib) {
        for (Ast.TypeDecl td : u.types) {
            String key = td.name().toUpperCase(Locale.ROOT);
            Sym old = top.m.get(key);
            if (old != null && !(old instanceof TypeSym ts && ts.lib && !lib)) {
                if (!lib) errors.add(new StError(td.line(), td.col(), "declared_twice", td.name()));
                continue;
            }
            TypeSym ts = new TypeSym(td.name(), td, lib);
            top.m.put(key, ts);
            if (!lib) ownTypes.add(ts);
        }
        for (Ast.Pou ap : u.pous) {
            String key = ap.name.toUpperCase(Locale.ROOT);
            Sym old = top.m.get(key);
            boolean overridable = old instanceof Pou op && (op.lib || op.nat != null) && !lib;
            if (old != null && !overridable) {
                if (!lib) err(ap, "declared_twice", ap.name);
                continue;
            }
            Pou p = new Pou(ap.name, ap.kind.equals("FUNCTION") ? 'F' : 'B', ap, lib, null);
            top.m.put(key, p);
            if (!lib) ownPous.add(p);
        }
    }

    private Pou nativePou(Std.Def d) {
        Pou p = new Pou(d.name(), 'N', null, false, d);
        p.state = 2;
        p.tpl = new Mem();
        p.tpl.alloc(d.size());
        p.scope = new Scope(null, p);
        int off = 0;
        for (int i = 0; i < d.in().length; i++, off++) {
            VarSym v = new VarSym(d.in()[i], d.inT()[i], 'I');
            v.rel = true;
            v.off = v.relOff = off;
            p.scope.m.put(d.in()[i].toUpperCase(Locale.ROOT), v);
            p.members.add(v);
            p.params.add(new Param(d.in()[i], d.inT()[i], 'I', off));
            if (d.inDefault() != null && i < d.inDefault().length) p.tpl.w[off] = d.inDefault()[i];
        }
        for (int i = 0; i < d.out().length; i++, off++) {
            VarSym v = new VarSym(d.out()[i], d.outT()[i], 'O');
            v.rel = true;
            v.off = v.relOff = off;
            p.scope.m.put(d.out()[i].toUpperCase(Locale.ROOT), v);
            p.members.add(v);
            p.params.add(new Param(d.out()[i], d.outT()[i], 'O', off));
        }
        p.size = d.size();
        p.type = Type.fb(d.name(), p, p.size);
        return p;
    }

    // ================================================================== types

    /** A type or block by name: variables of the same name do not hide it in a declaration. */
    private static Sym findType(Scope sc, String up) {
        for (Scope s = sc; s != null; s = s.parent) {
            Sym x = s.m.get(up);
            if (x instanceof TypeSym || x instanceof Pou) return x;
        }
        return null;
    }

    Type typeOfPublic(TypeSym ts) { return typeOf(ts); }

    private Type typeOf(TypeSym ts) {
        resolveType(ts);
        return ts.type;
    }

    private void resolveType(TypeSym ts) {
        if (ts.state == 2) return;
        Ast.TypeDecl d = ts.decl;
        if (ts.state == 1) {
            errors.add(new StError(d.line(), d.col(), "type_cycle", ts.name));
            return;
        }
        ts.state = 1;
        int before = errors.size();
        Type t = type(d.spec(), top, ts.name);
        if (ts.lib && errors.size() > before) {   // errors in a library type are the library block's business
            while (errors.size() > before) errors.remove(errors.size() - 1);
        }
        ts.type = t;
        ts.state = 2;
    }

    /** The type a spec names, null after an error. */
    Type type(Ast.TypeSpec s, Scope sc, String name) {
        if (s instanceof Ast.TypeRef r) {
            String u = r.name.toUpperCase(Locale.ROOT);
            if (legacy && u.equals("INT")) return Type.DINT;
            Sym sym = findType(sc, u);
            if (sym instanceof TypeSym ts) return typeOf(ts);
            if (sym instanceof Pou p) {
                if (p.kind == 'F') {
                    err(s, "function_as_type", p.name);
                    return null;
                }
                layout(p);
                return p.type;
            }
            Type e = Type.parse(r.name);
            if (e == null) {
                err(s, "unknown_type", r.name);
                return null;
            }
            return e;
        }
        if (s instanceof Ast.StringSpec ss) {
            int len = 80;
            if (ss.len != null) {
                Long n = constInt(ss.len, sc);
                if (n == null) return null;
                if (n < 1 || n > 8192) {
                    err(ss.len, "string_len");
                    return null;
                }
                len = (int) (long) n;
            }
            return Type.str(ss.wide ? Type.K.WSTRING : Type.K.STRING, len);
        }
        if (s instanceof Ast.ArraySpec as) {
            Type elem = type(as.elem, sc, null);
            int n = as.dims.size();
            int[] lo = new int[n], hi = new int[n];
            boolean ok = elem != null;
            long total = 1;
            for (int i = 0; i < n; i++) {
                Long a = constInt(as.dims.get(i)[0], sc), b = constInt(as.dims.get(i)[1], sc);
                if (a == null || b == null) {
                    ok = false;
                    continue;
                }
                if (a > b || a < Integer.MIN_VALUE / 2 || b > Integer.MAX_VALUE / 2) {
                    err(as.dims.get(i)[0], "array_bounds", a, b);
                    ok = false;
                    continue;
                }
                lo[i] = (int) (long) a;
                hi[i] = (int) (long) b;
                total *= (b - a + 1);
                if (total > MAX_SLOTS) {
                    err(as, "array_too_big", MAX_SLOTS);
                    return null;
                }
            }
            if (!ok) return null;
            if (total * Math.max(1, elem.size()) > MAX_SLOTS) {
                err(as, "array_too_big", MAX_SLOTS);
                return null;
            }
            return Type.array(elem, lo, hi);
        }
        if (s instanceof Ast.StructSpec st) {
            List<String> names = new ArrayList<>();
            List<Type> types = new ArrayList<>();
            List<Ast.Decl> decls = new ArrayList<>();
            for (Ast.Decl f : st.fields) {
                Type ft = type(f.type, sc, null);
                if (names.contains(f.name.toUpperCase(Locale.ROOT))) {
                    err(f, "struct_dup_field", f.name);
                    continue;
                }
                if (ft == null) continue;
                names.add(f.name.toUpperCase(Locale.ROOT));
                types.add(ft);
                decls.add(f);
            }
            String[] fn = new String[decls.size()];
            for (int i = 0; i < fn.length; i++) fn[i] = decls.get(i).name;
            Type t = Type.struct(name == null ? "STRUCT" : name, fn, types.toArray(new Type[0]));
            Mem m = new Mem();
            m.alloc(t.size());
            for (int i = 0; i < fn.length; i++) fill(m, t.ftype[i], t.foff[i]);
            for (int i = 0; i < fn.length; i++) if (decls.get(i).init != null) applyInit(m, t.ftype[i], t.foff[i], decls.get(i).init, sc);
            structTpl.put(t, m);
            return t;
        }
        if (s instanceof Ast.EnumSpec es) {
            int n = es.names.size();
            String[] names = es.names.toArray(new String[0]);
            long[] vals = new long[n];
            long next = 0;
            boolean ok = true;
            for (int i = 0; i < n; i++) {
                if (es.values.get(i) != null) {
                    Long v = constInt(es.values.get(i), sc);
                    if (v == null) {
                        ok = false;
                        continue;
                    }
                    next = v;
                }
                vals[i] = next++;
                if (vals[i] < Short.MIN_VALUE || vals[i] > Short.MAX_VALUE) {
                    err(es, "enum_value", names[i]);
                    ok = false;
                }
                for (int k = 0; k < i; k++)
                    if (names[k].equalsIgnoreCase(names[i])) {
                        err(es, "enum_dup", names[i]);
                        ok = false;
                    }
            }
            if (!ok) return null;
            Type t = Type.enumeration(name == null ? "ENUM" : name, names, vals);
            for (int i = 0; i < n; i++) {
                String key = names[i].toUpperCase(Locale.ROOT);
                Sym old = top.m.get(key);
                if (old instanceof EnumSym oe) oe.dup = true;
                else if (old == null) top.m.put(key, new EnumSym(t, vals[i]));
            }
            return t;
        }
        if (s instanceof Ast.RangeSpec rs) {
            Type b = Type.parse(rs.base);
            if (b == null) {
                Sym sym = findType(sc, rs.base.toUpperCase(Locale.ROOT));
                if (sym instanceof TypeSym ts) b = typeOf(ts);
            }
            if (legacy && rs.base.equalsIgnoreCase("INT")) b = Type.DINT;
            if (b == null || !b.basic().isInt() || b.unsigned64()) {
                err(s, "range_base", rs.base);
                return null;
            }
            Long lo = constInt(rs.lo, sc), hi = constInt(rs.hi, sc);
            if (lo == null || hi == null) return null;
            if (lo > hi || !b.fits(lo) || !b.fits(hi)) {
                err(rs, "range_bounds", lo, hi, b);
                return null;
            }
            return Type.range(name == null ? "RANGE" : name, b, lo, hi);
        }
        return null;
    }

    /** A constant integer expression (array bounds, string lengths, enumeration values). */
    private Long constInt(Ast.Expr e, Scope sc) {
        Code.Ex x = ex(e, sc);
        if (x == null) return null;
        if (!x.isConst() || !x.type.basic().isInt() && x.type.kind() != 'L') {
            err(e, "need_const");
            return null;
        }
        return ((Code.Const) x).lv;
    }

    // ================================================================== memory defaults and start values

    /** Puts the default value of a type at off. */
    void fill(Mem m, Type t, int off) {
        switch (t.kind()) {
            case 'S' -> {
                m.o[off] = "";
                anyString = true;
            }
            case 'D' -> m.w[off] = 0;
            case 'A' -> {
                if (t.k == Type.K.ARRAY) {
                    int es = t.elem.size();
                    for (int i = 0, n = t.count(); i < n; i++) fill(m, t.elem, off + i * es);
                } else if (t.k == Type.K.STRUCT) {
                    Mem tp = structTpl.get(t);
                    if (tp != null) m.copy(tp, off);
                } else {
                    Pou p = (Pou) t.pou;
                    m.copy(p.tpl, off);
                }
            }
            default -> {
                Type b = t.basic();
                if (b.k == Type.K.ENUM) m.w[off] = b.evals[0];
                else if (t.k == Type.K.RANGE && (t.rlo > 0 || t.rhi < 0)) m.w[off] = t.rlo;
                else m.w[off] = 0;
            }
        }
    }

    /** Writes a start value ( := 5, := [1, 2, 3], := (a := 1) ) for the type at off. */
    private void applyInit(Mem m, Type t, int off, Ast.Init init, Scope sc) {
        if (init instanceof Ast.ExprInit ei) {
            if (t.isAggregate()) {
                err(init, "init_shape", t);
                return;
            }
            Code.Ex x = ex(ei.e, sc);
            if (x == null) return;
            x = coerce(x, t, ei.e);
            if (x == null) return;
            if (!x.isConst()) {
                err(ei.e, "init_const");
                return;
            }
            Code.Const c = (Code.Const) x;
            switch (t.kind()) {
                case 'D' -> m.w[off] = Double.doubleToRawLongBits(c.dv);
                case 'S' -> m.o[off] = c.sv.length() > t.len ? c.sv.substring(0, t.len) : c.sv;
                default -> m.w[off] = c.lv;
            }
        } else if (init instanceof Ast.ArrayInit ai) {
            if (t.k != Type.K.ARRAY) {
                err(init, "init_shape", t);
                return;
            }
            int es = t.elem.size(), pos = 0, total = t.count();
            for (int i = 0; i < ai.items.size(); i++) {
                int times = 1;
                if (ai.repeat.get(i) != null) {
                    Long n = constInt(ai.repeat.get(i), sc);
                    if (n == null) return;
                    times = (int) Math.max(0, Math.min(n, total));
                }
                for (int k = 0; k < times; k++) {
                    if (pos >= total) {
                        err(init, "init_too_many", total);
                        return;
                    }
                    applyInit(m, t.elem, off + pos * es, ai.items.get(i), sc);
                    pos++;
                }
            }
        } else if (init instanceof Ast.StructInit si) {
            if (t.k != Type.K.STRUCT) {
                err(init, "init_shape", t);
                return;
            }
            for (int i = 0; i < si.names.size(); i++) {
                int f = -1;
                for (int k = 0; k < t.fname.length; k++) if (t.fname[k].equalsIgnoreCase(si.names.get(i))) f = k;
                if (f < 0) {
                    err(init, "no_field", t, si.names.get(i));
                    continue;
                }
                applyInit(m, t.ftype[f], off + t.foff[f], si.values.get(i), sc);
            }
        }
    }

    // ================================================================== blocks: layout of a function / function block

    private static char roleOf(String section) {
        return switch (section) {
            case "VAR_INPUT" -> 'I';
            case "VAR_OUTPUT" -> 'O';
            case "VAR_IN_OUT" -> 'B';
            case "VAR_TEMP" -> 'T';
            case "VAR_EXTERNAL" -> 'E';
            default -> 'V';
        };
    }

    void layout(Pou p) {
        if (p.state >= 2 || p.kind == 'N') return;
        if (p.state == 1) {
            err(p.ast, "recursive_block", p.name);
            return;
        }
        p.state = 1;
        int before = errors.size();
        Scope sc = new Scope(top, p);
        p.scope = sc;
        p.tpl = new Mem();
        boolean fn = p.kind == 'F';
        if (fn && p.ast.ret != null) {
            Type rt = type(p.ast.ret, sc, null);
            if (rt != null) {
                p.ret = rt;
                p.retOff = p.tpl.alloc(rt.size());
                fill(p.tpl, rt, p.retOff);
                VarSym rv = new VarSym(p.name, rt, 'R');
                rv.relOff = p.retOff;
                rv.rel = !fn;
                p.members.add(rv);
                sc.m.put(p.name.toUpperCase(Locale.ROOT), rv);
            }
        }
        for (Ast.Decl d : p.ast.decls) {
            char role = roleOf(d.section);
            if (role == 'E') {
                Sym gv = top.m.get(d.name.toUpperCase(Locale.ROOT));
                if (gv instanceof VarSym) sc.m.put(d.name.toUpperCase(Locale.ROOT), gv);
                else err(d, "unknown_var", d.name);
                continue;
            }
            if (d.at != null) {
                err(d, "at_not_here");
                continue;
            }
            Type t = type(d.type, sc, null);
            if (t == null) continue;
            if (fn && t.k == Type.K.FB && role != 'B') {
                err(d, "fb_in_function", d.name);
                continue;
            }
            String key = d.name.toUpperCase(Locale.ROOT);
            if (sc.m.containsKey(key)) {
                err(d, "declared_twice", d.name);
                continue;
            }
            VarSym v = new VarSym(d.name, t, role);
            v.ptr = role == 'B';
            v.constant = d.constant;
            v.retain = d.retain;
            v.relOff = p.tpl.alloc(v.ptr ? 1 : t.size());
            v.rel = !fn;
            if (!v.ptr) {
                fill(p.tpl, t, v.relOff);
                if (d.init != null) applyInit(p.tpl, t, v.relOff, d.init, sc);
                if (d.retain && !fn) p.tpl.markRetain(v.relOff, t.size());
                if (d.constant) {
                    if (d.init == null || t.isAggregate()) err(d, "const_init", d.name);
                    else v.cval = constOf(t, p.tpl, v.relOff);
                }
            }
            sc.m.put(key, v);
            p.members.add(v);
            if (role == 'I' || role == 'O' || role == 'B') p.params.add(new Param(d.name, t, role, v.relOff));
        }
        p.size = p.tpl.n;
        if (fn) {
            p.base = g.alloc(p.size);
            for (VarSym v : p.members) v.off = p.base + v.relOff;
        } else {
            for (VarSym v : p.members) v.off = v.relOff;
            p.type = Type.fb(p.name, p, p.size);
        }
        p.state = 2;
        p.errors = errors.size() > before;
    }

    private Code.Const constOf(Type t, Mem m, int off) {
        return switch (t.kind()) {
            case 'D' -> Code.Const.d(t, Double.longBitsToDouble(m.w[off]));
            case 'S' -> Code.Const.s(t, (String) m.o[off]);
            default -> Code.Const.l(t, m.w[off]);
        };
    }

    /** Compiles the body of a block once (a library block when something uses it). */
    void compileBody(Pou p) {
        if (p.kind == 'N' || p.bodyState != 0) return;
        layout(p);
        p.bodyState = 1;
        Pou saved = cur;
        int savedLoop = loopDepth;
        cur = p;
        loopDepth = 0;
        int before = errors.size();
        try {
            p.body = block(p.ast.body, p.scope);
        } finally {
            cur = saved;
            loopDepth = savedLoop;
        }
        if (p.lib && errors.size() > before) {
            // errors inside a library block belong to the block that defines it: one message at the use
            while (errors.size() > before) errors.remove(errors.size() - 1);
            p.errors = true;
        }
        if (p.body == null) p.body = new Code.Nop();
        p.bodyState = 2;
    }

    /** Calls between functions noted while compiling: a cycle is an error (the frames of functions are static). */
    private final Map<Pou, List<Pou>> calls = new LinkedHashMap<>();

    private void noteCall(Pou callee) {
        if (cur != null && callee.kind == 'F') calls.computeIfAbsent(cur, k -> new ArrayList<>()).add(callee);
    }

    private void detectRecursion() {
        Map<Pou, Integer> state = new HashMap<>();
        for (Pou p : calls.keySet()) dfs(p, state);
    }

    private void dfs(Pou p, Map<Pou, Integer> state) {
        Integer st = state.get(p);
        if (st != null) {
            if (st == 1 && p.ast != null) err(p.ast, "recursion", p.name);
            return;
        }
        state.put(p, 1);
        for (Pou q : calls.getOrDefault(p, List.of())) dfs(q, state);
        state.put(p, 2);
    }

    private void declareProgramVar(Ast.Decl d, Scope sc, boolean global) {
        String key = d.name.toUpperCase(Locale.ROOT);
        Type t;
        {
            if (sc.m.containsKey(key) && sc.m.get(key) instanceof VarSym) {
                err(d, "declared_twice", d.name);
                return;
            }
            if (global && top.m.get(key) != null) {
                err(d, "reserved_name", d.name);
                return;
            }
            t = type(d.type, sc, null);
            if (t == null) return;
        }
        VarSym v = new VarSym(d.name, t, global ? 'G' : 'V');
        v.constant = d.constant;
        v.retain = d.retain;
        if (d.at != null) {
            if (t.isAggregate() || t.isStr()) {
                err(d, "at_type", d.at, t);
                return;
            }
            IoBridge.Ref ref = io.address(d.at, t);
            if (ref == null) {
                err(d, "no_address", d.at);
                return;
            }
            if (!refMatches(ref.type(), t)) err(d, "addr_type", d.at, ref.type(), t);
            if (d.init != null) err(d, "addr_no_init");
            v.at = ref;
            v.address = d.at;
        } else {
            v.off = g.alloc(t.size());
            fill(g, t, v.off);
            if (d.init != null) applyInit(g, t, v.off, d.init, sc);
            if (d.retain) g.markRetain(v.off, t.size());
            if (d.constant) {
                if (d.init == null || t.isAggregate()) err(d, "const_init", d.name);
                else v.cval = constOf(t, g, v.off);
            }
        }
        sc.m.put(key, v);
        progVars.add(v);
    }

    private boolean refMatches(Type r, Type t) {
        Type b = t.basic();
        if (r == Type.BOOL || b == Type.BOOL) return r == b;
        if (legacy) return true;
        if (r.isReal() || b.isReal()) return r.isReal() && b.isReal();
        return r.bits == b.bits && (r.isInt() || r.isBit()) && (b.isInt() || b.isBit());
    }

    // ================================================================== statements

    Code.St block(List<Ast.Stmt> list, Scope sc) {
        List<Code.St> out = new ArrayList<>();
        for (Ast.Stmt s : list) {
            Code.St x = stmt(s, sc);
            if (x != null) {
                if (x.line == 0) x.at(s.line, s.col);
                out.add(x);
            }
        }
        return new Code.Seq(out);
    }

    private Code.St stmt(Ast.Stmt s, Scope sc) {
        if (s instanceof Ast.Assign a) {
            Code.Ex t = place(a.target, sc, true);
            Code.Ex v = ex(a.value, sc);
            if (t == null || v == null) return null;
            return assign(t, v, a);
        }
        if (s instanceof Ast.CallStmt c) {
            Code.Ex e = call(c.call, sc);
            if (e == null) return null;
            if (!(e instanceof Code.CallPou)) {
                err(c.call, "fn_returns", c.call.callee instanceof Ast.Name n ? n.name : "?", c.call.callee instanceof Ast.Name n2 ? n2.name : "?");
                return null;
            }
            return new Code.Eval(e);
        }
        if (s instanceof Ast.If f) {
            List<Code.Ex> conds = new ArrayList<>();
            List<Code.St> bodies = new ArrayList<>();
            boolean ok = true;
            for (int i = 0; i < f.conds.size(); i++) {
                Code.Ex c = bool(f.conds.get(i), sc, "IF");
                ok &= c != null;
                conds.add(c);
                bodies.add(block(f.bodies.get(i), sc));
            }
            Code.St els = block(f.els, sc);
            return ok ? new Code.If(conds, bodies, els) : null;
        }
        if (s instanceof Ast.While w) {
            Code.Ex c = bool(w.cond, sc, "WHILE");
            loopDepth++;
            Code.St b = block(w.body, sc);
            loopDepth--;
            return c == null ? null : new Code.While(c, b);
        }
        if (s instanceof Ast.Repeat r) {
            loopDepth++;
            Code.St b = block(r.body, sc);
            loopDepth--;
            Code.Ex c = bool(r.until, sc, "UNTIL");
            return c == null ? null : new Code.Repeat(b, c);
        }
        if (s instanceof Ast.For f) return forLoop(f, sc);
        if (s instanceof Ast.Case c) return caseStmt(c, sc);
        if (s instanceof Ast.Exit) {
            if (loopDepth == 0) {
                err(s, "exit_outside");
                return null;
            }
            return new Code.Exit();
        }
        if (s instanceof Ast.Continue) {
            if (loopDepth == 0) {
                err(s, "continue_outside");
                return null;
            }
            return new Code.Continue();
        }
        if (s instanceof Ast.Return) return new Code.Return();
        return null;
    }

    private Code.Ex bool(Ast.Expr e, Scope sc, String what) {
        Code.Ex x = ex(e, sc);
        if (x == null) return null;
        if (x.type.basic() != Type.BOOL) {
            err(e, "needs_bool", what, x.type);
            return null;
        }
        return x;
    }

    /** Stores a value into a place (or a tag / address): the type must widen implicitly. */
    Code.St assign(Code.Ex t, Code.Ex v, Ast.Node at) {
        Type tt = t.type;
        if (tt.isAggregate()) {
            if (v.type == null || !v.type.sameAs(tt)) {
                err(at, mismatch(tt, v.type));
                return null;
            }
            return new Code.AssignA(t, v, tt.size());
        }
        Code.Ex c = coerce(v, tt, at);
        if (c == null) return null;
        if (t instanceof Code.Ext e) return new Code.AssignExt(e, c);
        return switch (tt.kind()) {
            case 'D' -> new Code.AssignD(t, c);
            case 'S' -> new Code.AssignS(t, c, tt.len);
            default -> new Code.AssignL(t, c);
        };
    }

    private Code.St forLoop(Ast.For f, Scope sc) {
        Code.Ex v = place(f.var, sc, true);
        Code.Ex from = ex(f.from, sc), to = ex(f.to, sc), by = f.by == null ? null : ex(f.by, sc);
        loopDepth++;
        Code.St body = block(f.body, sc);
        loopDepth--;
        if (v == null || from == null || to == null || f.by != null && by == null) return null;
        Type vt = v.type;
        if (!(v instanceof Code.Place) || !vt.basic().isInt() || vt.unsigned64()) {
            err(f.var, "for_counter");
            return null;
        }
        Code.Ex a = coerce(from, vt, f.from), b = coerce(to, vt, f.to), c = by == null ? null : coerce(by, vt, f.by);
        if (a == null || b == null || f.by != null && c == null) return null;
        if (c != null && c.isConst() && ((Code.Const) c).lv == 0) {
            err(f.by, "for_by0");
            return null;
        }
        return new Code.For(v, a, b, c, body);
    }

    private Code.St caseStmt(Ast.Case c, Scope sc) {
        Code.Ex sel = ex(c.sel, sc);
        boolean ok = sel != null;
        if (ok && (sel.type.kind() != 'L' || sel.type.basic() == Type.BOOL || sel.type.isTimeLike())) {
            err(c.sel, "case_sel");
            ok = false;
        }
        long[][][] ranges = new long[c.arms.size()][][];
        List<Code.St> bodies = new ArrayList<>();
        for (int i = 0; i < c.arms.size(); i++) {
            Ast.Arm arm = c.arms.get(i);
            ranges[i] = new long[arm.labels().size()][];
            for (int k = 0; k < arm.labels().size(); k++) {
                Ast.Expr[] lab = arm.labels().get(k);
                long[] r = {0, 0};
                if (ok) {
                    for (int e = 0; e < 2; e++) {
                        Code.Ex x = ex(lab[e], sc);
                        x = x == null ? null : coerce(x, sel.type.basic().isInt() && sel.type.basic() != Type.LITINT ? sel.type : sel.type, lab[e]);
                        if (x == null) continue;
                        if (!x.isConst()) {
                            err(lab[e], "case_labels");
                            continue;
                        }
                        r[e] = ((Code.Const) x).lv;
                    }
                    if (lab[0] == lab[1]) r[1] = r[0];
                    if (r[0] > r[1]) err(lab[0], "case_range");
                }
                ranges[i][k] = r;
            }
            bodies.add(block(arm.body(), sc));
        }
        Code.St els = block(c.els, sc);
        return ok ? new Code.Case(sel, ranges, bodies, els) : null;
    }

    // ================================================================== expressions

    static final Code.Ex ERR_NODE = Code.Const.l(Type.BOOL, 0);

    /** A value. */
    Code.Ex ex(Ast.Expr e, Scope sc) {
        Code.Ex r = ex0(e, sc);
        if (r != null) {
            if (r.line == 0) r.at(e.line, e.col);
            if (r.type != null && r.type.k == Type.K.FB && !(e instanceof Ast.Call)) {
                Pou p = (Pou) r.type.pou;
                String first = "";
                for (Param q : p.params) if (q.dir == 'O') {
                    first = q.name;
                    break;
                }
                String nm = e instanceof Ast.Name n ? n.name : p.name;
                err(e, "block_use", nm, p.name, nm, first);
                return null;
            }
        }
        return r;
    }

    private Code.Ex ex0(Ast.Expr e, Scope sc) {
        if (e instanceof Ast.Lit l) {
            Type t = l.type;
            if (l.s != null) return new Code.Const(Type.str(t.k, Math.max(1, l.s.length())), 0, 0, l.s);
            if (t.kind() == 'D') return Code.Const.d(t, l.d);
            return Code.Const.l(t, l.v);
        }
        if (e instanceof Ast.Name || e instanceof Ast.Addr || e instanceof Ast.Member || e instanceof Ast.Index) return place(e, sc, false);
        if (e instanceof Ast.EnumLit el) return enumLit(el);
        if (e instanceof Ast.Unary u) return unary(u, sc);
        if (e instanceof Ast.Binary b) return binary(b, sc);
        if (e instanceof Ast.Call c) return call(c, sc);
        return null;
    }

    private Code.Ex enumLit(Ast.EnumLit el) {
        Sym s = top.m.get(el.type.toUpperCase(Locale.ROOT));
        Type t = s instanceof TypeSym ts ? typeOf(ts) : null;
        if (t == null || t.basic().k != Type.K.ENUM) {
            err(el, "enum_unknown", el.type);
            return null;
        }
        Type b = t.basic();
        for (int i = 0; i < b.ename.length; i++) if (b.ename[i].equalsIgnoreCase(el.name)) return Code.Const.l(b, b.evals[i]);
        err(el, "no_enum_value", el.type, el.name);
        return null;
    }

    /** A variable, an element, a field, a tag: for reading or (write) for assigning. */
    /** The type an address gets by the output pin it is bound to (see io.address(addr, want)). */
    private Type addrWant;

    Code.Ex place(Ast.Expr e, Scope sc, boolean write) {
        Code.Ex r = place0(e, sc, write);
        if (r != null && r.line == 0) r.at(e.line, e.col);
        return r;
    }

    private Code.Ex place0(Ast.Expr e, Scope sc, boolean write) {
        if (e instanceof Ast.Name n) {
            Sym s = n.tag ? null : sc.find(n.name.toUpperCase(Locale.ROOT));
            if (s instanceof VarSym v) return varEx(v, e, sc, write);
            if (s instanceof EnumSym es) {
                if (write) {
                    err(e, "assign_var");
                    return null;
                }
                if (es.dup) err(e, "enum_ambiguous", n.name);
                return Code.Const.l(es.type, es.v);
            }
            if (s != null) {
                err(e, write ? "assign_var" : "unknown_var", n.name);
                return null;
            }
            IoBridge.Ref ref = io.tag(n.name);
            if (ref == null) {
                err(e, n.tag ? "no_tag" : "unknown_var", n.name);
                return null;
            }
            return ext(ref, ref.type(), e, write, n.name);
        }
        if (e instanceof Ast.Addr a) {
            IoBridge.Ref ref = io.address(a.text, addrWant);
            if (ref == null) {
                err(e, "no_address", a.text);
                return null;
            }
            return ext(ref, ref.type(), e, write, "%" + a.text);
        }
        if (e instanceof Ast.Member m) return member(m, sc, write);
        if (e instanceof Ast.Index ix) return index(ix, sc, write);
        if (write) {
            err(e, "assign_var");
            return null;
        }
        return ex(e, sc);
    }

    private Code.Ex ext(IoBridge.Ref ref, Type t, Ast.Expr at, boolean write, String name) {
        if (write && !ref.writable()) {
            err(at, "read_only", name);
            return null;
        }
        return new Code.Ext(ref, t);
    }

    private Code.Ex varEx(VarSym v, Ast.Expr at, Scope sc, boolean write) {
        if (write) {
            if (v.constant) {
                err(at, "const_write", v.name);
                return null;
            }
            if (v.role == 'I' && cur != null) {
                err(at, "input_write", v.name);
                return null;
            }
        }
        if (!write && v.constant && v.cval != null) {
            Code.Const c = v.cval;
            return new Code.Const(v.type, c.lv, c.dv, c.sv);
        }
        if (v.at != null) {
            if (write && !v.at.writable()) {
                err(at, "read_only", v.name);
                return null;
            }
            return new Code.Ext(v.at, v.type);
        }
        Code.Place p = v.rel ? new Code.Rel(v.off) : new Code.Abs(v.off);
        p.type = v.type;
        if (v.ptr) {
            Code.Ptr q = new Code.Ptr(p);
            q.type = v.type;
            return q;
        }
        return p;
    }

    private Code.Ex member(Ast.Member m, Scope sc, boolean write) {
        if (m.base instanceof Ast.Name bn && !bn.tag) {
            Sym s = sc.find(bn.name.toUpperCase(Locale.ROOT));
            if (s == null) {   // UNIT.SIGNAL: a named machine (or another PLC's tag)
                IoBridge.Ref ref = io.tag(bn.name + "." + m.field);
                if (ref == null) {
                    err(m, "not_instance_machine", bn.name);
                    return null;
                }
                if (write && !ref.writable()) {
                    err(m, "measure", bn.name, m.field);
                    return null;
                }
                return new Code.Ext(ref, ref.type());
            }
            if (s instanceof TypeSym) return enumLit(new Ast.EnumLit(bn.name, m.field).at(m));
        }
        Code.Ex b = place(m.base, sc, write);
        if (b == null) return null;
        Type bt = b.type;
        if (bt.k == Type.K.STRUCT) {
            for (int i = 0; i < bt.fname.length; i++)
                if (bt.fname[i].equalsIgnoreCase(m.field)) {
                    Code.Fld f = new Code.Fld(b, bt.foff[i]);
                    f.type = bt.ftype[i];
                    return f;
                }
            err(m, "no_field", bt, m.field);
            return null;
        }
        if (bt.k == Type.K.FB) {
            Pou p = (Pou) bt.pou;
            Sym pin = p.scope.m.get(m.field.toUpperCase(Locale.ROOT));
            if (!(pin instanceof VarSym v) || v.role != 'I' && v.role != 'O') {
                StringBuilder in = new StringBuilder(), out = new StringBuilder();
                for (Param q : p.params) {
                    StringBuilder sb = q.dir == 'O' ? out : in;
                    sb.append(sb.length() > 0 ? ", " : "").append(q.name);
                }
                err(m, "no_pin", p.name, m.field, in.toString(), out.toString());
                return null;
            }
            if (write && v.role == 'O') {
                err(m, "block_output", m.base instanceof Ast.Name nn ? nn.name : p.name, m.field);
                return null;
            }
            Code.Fld f = new Code.Fld(b, v.relOff);
            f.type = v.type;
            return f;
        }
        err(m, m.base instanceof Ast.Name ? "not_instance" : "not_struct", m.base instanceof Ast.Name nn ? nn.name : String.valueOf(bt));
        return null;
    }

    private Code.Ex index(Ast.Index ix, Scope sc, boolean write) {
        Code.Ex b = place(ix.base, sc, write);
        List<Code.Ex> idx = new ArrayList<>();
        boolean ok = b != null;
        for (Ast.Expr i : ix.idx) {
            Code.Ex x = ex(i, sc);
            if (x == null) {
                ok = false;
                continue;
            }
            if (!x.type.basic().isInt()) {
                err(i, "index_type", x.type);
                ok = false;
                continue;
            }
            idx.add(x);
        }
        if (!ok) return null;
        Type at = b.type;
        if (at.k != Type.K.ARRAY) {
            err(ix, "not_array", at);
            return null;
        }
        if (idx.size() != at.lo.length) {
            err(ix, "index_dims", at, at.lo.length, idx.size());
            return null;
        }
        for (int d = 0; d < idx.size(); d++) {
            Code.Ex x = idx.get(d);
            if (x.isConst()) {
                long v = ((Code.Const) x).lv;
                if (v < at.lo[d] || v > at.hi[d]) {
                    err(ix.idx.get(d), "index_const", v, at.lo[d], at.hi[d]);
                    return null;
                }
            }
        }
        Code.Idx r = new Code.Idx(b, idx.toArray(new Code.Ex[0]), at);
        r.type = at.elem;
        return r;
    }

    // ------------------------------------------------------------------ operators

    <T extends Code.Ex> T pos(T n, Ast.Node at) {
        n.line = at.line;
        n.col = at.col;
        return n;
    }

    /** Folds a node whose operands are all constants (a constant expression is a constant). */
    Code.Ex fin(Code.Ex n, Ast.Node at, Code.Ex... kids) {
        if (kids.length == 0) return n;
        for (Code.Ex k : kids) if (!k.isConst()) return n;
        if (n.line == 0 && at != null) pos(n, at);
        try {
            Code.Const c = switch (n.type.kind()) {
                case 'L' -> Code.Const.l(n.type, n.l(FOLD));
                case 'D' -> Code.Const.d(n.type, n.d(FOLD));
                case 'S' -> Code.Const.s(n.type, n.s(FOLD));
                default -> null;
            };
            if (c == null) return n;
            c.line = n.line;
            c.col = n.col;
            return c;
        } catch (StError e) {
            errors.add(new StError(n.line, n.col, e.key, e.args));
            return n;
        }
    }

    private Code.Ex base(Code.Ex x) {
        if (x.type.k != Type.K.RANGE) return x;
        if (x.isConst()) return Code.Const.l(x.type.basic(), ((Code.Const) x).lv);
        return new Code.Retag(x, x.type.basic()).at(x.line, x.col);
    }

    private Code.Ex unary(Ast.Unary u, Scope sc) {
        Code.Ex x = ex(u.e, sc);
        if (x == null) return null;
        x = base(x);
        Type t = x.type;
        if (u.op.equals("-")) {
            if (t == Type.BOOL) {
                err(u, "negate_bool");
                return null;
            }
            if (t.isReal()) return fin(pos(new Code.NegD(x, t), u), u, x);
            if (t.isInt() && !(t.unsigned64() && false) || t == Type.TIME || t == Type.LTIME) return fin(pos(new Code.NegL(x, t), u), u, x);
            err(u, "op_unary", "-", t);
            return null;
        }
        if (t == Type.BOOL || t.isBit() || t.isInt() && t != Type.LITINT) return fin(pos(new Code.NotL(x, t), u), u, x);
        if (t == Type.LITINT) return fin(pos(new Code.NotL(x, t), u), u, x);
        err(u, "not_type");
        return null;
    }

    private static boolean intLike(Type t) { return t.isInt() || t.isBit(); }

    static boolean widens(Type f, Type t) {
        if (f.isInt() && f != Type.LITINT && t.isInt() && t != Type.LITINT) return f.signed == t.signed || !f.signed ? t.bits > f.bits : false;
        return f.isBit() && t.isBit() && t.bits > f.bits;
    }

    private boolean realWidens(Type f, Type t) {
        if (f.isInt() && f != Type.LITINT) return t == Type.LREAL || t == Type.REAL && (legacy || f.bits <= 16);
        return f == Type.REAL && t == Type.LREAL;
    }

    /** The type both operands are brought to (implicit widening), null if there is none. */
    Type common(Type a, Type b) {
        a = a.basic();
        b = b.basic();
        if (a == b) return a;
        boolean la = a == Type.LITINT || a == Type.LITREAL, lb = b == Type.LITINT || b == Type.LITREAL;
        if (la && lb) return a == Type.LITREAL || b == Type.LITREAL ? Type.LITREAL : Type.LITINT;
        if (la) return litCommon(a, b);
        if (lb) return litCommon(b, a);
        if (widens(a, b) || realWidens(a, b)) return b;
        if (widens(b, a) || realWidens(b, a)) return a;
        if (a.isInt() && b.isInt()) {   // INT and UINT: the next signed type
            int need = Math.max(a.signed ? a.bits : a.bits * 2, b.signed ? b.bits : b.bits * 2);
            if (need <= 8) return Type.SINT;
            if (need <= 16) return Type.INT;
            if (need <= 32) return Type.DINT;
            if (need <= 64 && (a.signed ? a.bits : 0) < 64 && (b.signed ? b.bits : 0) < 64 && a.bits < 64 && b.bits < 64) return Type.LINT;
        }
        return null;
    }

    private Type litCommon(Type lit, Type t) {
        if (lit == Type.LITINT) return t.isInt() || t.isBit() || t.isReal() ? t : null;
        if (t.isReal()) return t;
        if (t.isInt() && (legacy || t.bits <= 16)) return Type.REAL;
        return null;
    }

    private Code.Ex binary(Ast.Binary b, Scope sc) {
        Code.Ex x = ex(b.a, sc), y = ex(b.b, sc);
        if (x == null || y == null) return null;
        return bin(b.op, x, y, b);
    }

    /** x op y for compiled operands (also the function forms ADD, GT, ...); at: where errors point. */
    Code.Ex bin(String op, Code.Ex x, Code.Ex y, Ast.Node b) {
        x = base(x);
        y = base(y);
        Type tx = x.type, ty = y.type;
        int code = switch (op) {
            case "+" -> Code.ADD;
            case "-" -> Code.SUB;
            case "*" -> Code.MUL;
            case "/" -> Code.DIV;
            case "MOD" -> Code.MOD;
            case "AND" -> Code.AND;
            case "OR" -> Code.OR;
            case "XOR" -> Code.XOR;
            case "**" -> Code.POW;
            case "=" -> Code.EQ;
            case "<>" -> Code.NE;
            case "<" -> Code.LT;
            case ">" -> Code.GT;
            case "<=" -> Code.LE;
            default -> Code.GE;
        };
        switch (code) {
            case Code.AND, Code.OR, Code.XOR -> {
                if (tx == Type.BOOL && ty == Type.BOOL) return fin(pos(new Code.BinL(code, x, y, Type.BOOL), b), b, x, y);
                Type c = common(tx, ty);
                if (c != null && intLike(c)) {
                    Code.Ex p = coerce(x, c, b), q = coerce(y, c, b);
                    if (p != null && q != null) return fin(pos(new Code.BinL(code, p, q, c), b), b, p, q);
                    return null;
                }
            }
            case Code.EQ, Code.NE, Code.LT, Code.GT, Code.LE, Code.GE -> {
                Code.Ex r = compare(code, x, y, b);
                if (r != null) return r;
            }
            case Code.ADD, Code.SUB, Code.MUL, Code.DIV -> {
                Code.Ex r = timeOp(code, x, y, b);
                if (r != null) return r;
                if (code == Code.ADD && tx.isStr() && ty.isStr()) {
                    Type rt = Type.str(tx.k == Type.K.WSTRING || ty.k == Type.K.WSTRING ? Type.K.WSTRING : Type.K.STRING, Math.min(8192, tx.len + ty.len));
                    return fin(pos(new Code.LamS(rt, new Code.Ex[] {x, y}, (rt2, a) -> a[0].s(rt2) + a[1].s(rt2)), b), b, x, y);
                }
                Type c = common(tx, ty);
                if (c != null && c.isNum()) {
                    Code.Ex p = coerce(x, c, b), q = coerce(y, c, b);
                    if (p == null || q == null) return null;
                    if (c.isReal()) return fin(pos(new Code.BinD(code, p, q, c), b), b, p, q);
                    return fin(pos(new Code.BinL(code, p, q, c), b), b, p, q);
                }
            }
            case Code.MOD -> {
                Type c = common(tx, ty);
                if (c != null && c.isInt()) {
                    Code.Ex p = coerce(x, c, b), q = coerce(y, c, b);
                    if (p == null || q == null) return null;
                    return fin(pos(new Code.BinL(code, p, q, c), b), b, p, q);
                }
            }
            default -> {   // **
                if (tx.isNum() && ty.isNum()) {
                    Type rt = tx == Type.LREAL || ty == Type.LREAL ? Type.LREAL : tx == Type.LITREAL || ty == Type.LITREAL || tx == Type.LITINT && ty == Type.LITINT
                            ? (tx == Type.LITINT && ty == Type.LITINT ? Type.REAL : Type.LITREAL) : Type.REAL;
                    return fin(pos(new Code.BinD(Code.POW, forceReal(x, rt, b), forceReal(y, rt, b), rt), b), b, x, y);
                }
            }
        }
        err(b, "op_between", op, tx, ty);
        return null;
    }

    /** Any number as a real of the given type (no widening rules: exponentiation and the like). */
    Code.Ex forceReal(Code.Ex x, Type rt, Ast.Node at) {
        if (x.type.isReal()) {
            if (x.isConst()) return Code.Const.d(rt, rt.normD(((Code.Const) x).dv));
            if (x.type.basic() == rt) return x;
            if (rt == Type.REAL) return pos(new Code.LamD(rt, new Code.Ex[] {x}, (r, q) -> q[0].d(r), "REAL"), at);   // LREAL -> REAL rounds
            return pos(new Code.Retag(x, rt), at);
        }
        if (x.isConst()) return Code.Const.d(rt, rt.normD(x.type.toDouble(((Code.Const) x).lv)));
        return pos(new Code.ToReal(x, rt), at);
    }

    Code.Ex compare(int code, Code.Ex x, Code.Ex y, Ast.Node b) {
        Type tx = x.type, ty = y.type;
        boolean ordered = code != Code.EQ && code != Code.NE;
        if (tx.isStr() && ty.isStr()) return fin(pos(new Code.CmpS(code, x, y), b), b, x, y);
        if (tx == Type.CHAR && ty.isStr() && y.isConst()) {
            Code.Ex c = conv(y, Type.CHAR, b);
            if (c == null || c == ERR_NODE) return null;
            y = c;
            ty = Type.CHAR;
        } else if (ty == Type.CHAR && tx.isStr() && x.isConst()) {
            Code.Ex c = conv(x, Type.CHAR, b);
            if (c == null || c == ERR_NODE) return null;
            x = c;
            tx = Type.CHAR;
        }
        if (tx == Type.BOOL && ty == Type.BOOL || tx == Type.CHAR && ty == Type.CHAR) return fin(pos(new Code.CmpL(code, x, y, false), b), b, x, y);
        if (tx.k == Type.K.ENUM && tx == ty && !ordered) return fin(pos(new Code.CmpL(code, x, y, false), b), b, x, y);
        if (tx.isTimeLike() && tx == ty) return fin(pos(new Code.CmpL(code, x, y, false), b), b, x, y);
        Type c = common(tx, ty);
        if (c != null && (c.isNum() || c.isBit())) {
            Code.Ex p = coerce(x, c, b), q = coerce(y, c, b);
            if (p == null || q == null) return null;
            if (c.isReal()) return fin(pos(new Code.CmpD(code, p, q), b), b, p, q);
            return fin(pos(new Code.CmpL(code, p, q, c.unsigned64()), b), b, p, q);
        }
        return null;
    }

    /** Arithmetic on durations and dates; null if the operands are not that. */
    private Code.Ex timeOp(int code, Code.Ex x, Code.Ex y, Ast.Node b) {
        Type tx = x.type, ty = y.type;
        boolean dur = tx == Type.TIME || tx == Type.LTIME;
        if (!tx.isTimeLike() && !ty.isTimeLike()) return null;
        Type rt = null;
        if (code == Code.ADD) {
            if (dur && ty == tx) rt = tx;
            else if ((tx == Type.DT || tx == Type.TOD || tx == Type.DATE && false) && ty == Type.TIME) rt = tx;
        } else if (code == Code.SUB) {
            if (dur && ty == tx) rt = tx;
            else if ((tx == Type.DT || tx == Type.TOD) && ty == Type.TIME) rt = tx;
            else if ((tx == Type.DT || tx == Type.TOD || tx == Type.DATE) && ty == tx) rt = Type.TIME;
        } else if (code == Code.MUL || code == Code.DIV) {
            Code.Ex n = null;
            Type dt = null;
            if (dur && ty.isNum()) {
                n = y;
                dt = tx;
            } else if (code == Code.MUL && (ty == Type.TIME || ty == Type.LTIME) && tx.isNum()) {
                n = x;
                dt = ty;
                x = y;
            }
            if (dt == null) return null;
            final Type rtf = dt;
            final boolean mul = code == Code.MUL;
            if (n.type.isReal()) {
                Code.Ex nn = forceReal(n, Type.LREAL, b);
                Code.Ex r = pos(new Code.LamL(rtf, new Code.Ex[] {x, nn}, (rr, a) -> {
                    double f = a[1].d(rr);
                    if (!mul && f == 0) throw rr.fault(b.line, b.col, "div0");
                    return rtf.norm(Math.round(mul ? a[0].l(rr) * f : a[0].l(rr) / f));
                }), b);
                return fin(r, b, x, nn);
            }
            if (!n.type.basic().isInt()) return null;
            Code.Ex nn = n.isConst() ? Code.Const.l(rtf, ((Code.Const) n).lv) : pos(new Code.Retag(n, rtf), b);
            return fin(pos(new Code.BinL(code, x, nn, rtf), b), b, x, nn);
        }
        if (rt == null) return null;
        return fin(pos(new Code.BinL(code, x, y, rt), b), b, x, y);
    }

    // ------------------------------------------------------------------ implicit conversion

    static StError.Msg mismatch(Type to, Type from) {
        String hint = to == null || from == null ? "hint_none" : to.basic().isInt() && from.isReal() ? "hint_real_int"
                : to.basic().isInt() && from == Type.BOOL ? "hint_bool_int" : to == Type.BOOL && (from.isInt() || from.isBit()) ? "hint_int_bool"
                : to.isTimeLike() && (from.isInt() || from.isReal()) ? "hint_time" : "hint_none";
        if (hint.equals("hint_none") && to != null && from != null && !to.isAggregate() && !from.isAggregate() && to.name() != null) {
            return new StError.Msg("mismatch", from, to, new StError.Msg("hint_conv", from, to));
        }
        return new StError.Msg("mismatch", from, to, new StError.Msg(hint));
    }

    /** Converts for an assignment / argument; reports a mismatch and returns null if the type does not widen. */
    Code.Ex coerce(Code.Ex e, Type to, Ast.Node at) {
        if (e == null || to == null) return null;
        Code.Ex r = conv(e, to, at);
        if (r == ERR_NODE) return null;
        if (r == null) {
            err(at, mismatch(to, e.type));
            return null;
        }
        return r;
    }

    /** The value as the wanted type by an implicit conversion; null if there is none, ERR after an error was reported. */
    Code.Ex conv(Code.Ex e, Type to, Ast.Node at) {
        Type f = e.type;
        if (f == null || to == null) return null;
        if (to.k == Type.K.RANGE) {
            Code.Ex b = conv(e, to.base, at);
            if (b == null || b == ERR_NODE) return b;
            if (b.isConst()) {
                long v = ((Code.Const) b).lv;
                if (v < to.rlo || v > to.rhi) {
                    err(at, "const_range", v, to);
                    return ERR_NODE;
                }
                return Code.Const.l(to, v);
            }
            if (f == to) return e;
            return pos(new Code.RangeChk(b, to), at);
        }
        if (f == to || f.sameAs(to)) return e;
        Type fb = f.basic(), tb = to.basic();
        if (f.k == Type.K.RANGE) return conv(pos(new Code.Retag(e, fb), at), to, at);
        if (fb == tb) return e;
        boolean isConst = e.isConst();
        if (fb == Type.ULINT && isConst && tb.unsigned64()) return Code.Const.l(to, ((Code.Const) e).lv);   // 16#FFFFFFFFFFFFFFFF
        if (fb == Type.LITINT && isConst) {
            long v = ((Code.Const) e).lv;
            if (tb.isInt() || tb.isBit()) {
                if (!tb.fits(v)) {
                    err(at, "const_range", v, to);
                    return ERR_NODE;
                }
                return Code.Const.l(to, v);
            }
            if (tb.isReal()) return Code.Const.d(to, tb.normD(v));
            return null;
        }
        if (fb == Type.LITREAL && isConst) return tb.isReal() ? Code.Const.d(to, tb.normD(((Code.Const) e).dv)) : null;
        // an untyped value that is not a constant (SEL(g, 0, 256)): converted when it is used
        if (fb == Type.LITINT) {
            if (tb.isInt() || tb.isBit()) return pos(new Code.FitChk(e, to), at);
            if (tb.isReal()) return pos(new Code.ToReal(e, to), at);
            return null;
        }
        if (fb == Type.LITREAL) return tb.isReal() ? forceReal(e, to, at) : null;
        if ((fb.isInt() || fb.isBit()) && widens(fb, tb)) return isConst ? Code.Const.l(to, ((Code.Const) e).lv) : pos(new Code.Retag(e, to), at);
        if (fb.isInt() && realWidens(fb, tb)) return isConst ? Code.Const.d(to, tb.normD(fb.toDouble(((Code.Const) e).lv))) : pos(new Code.ToReal(e, to), at);
        if (fb == Type.REAL && tb == Type.LREAL) return isConst ? Code.Const.d(to, ((Code.Const) e).dv) : pos(new Code.Retag(e, to), at);
        if (fb.isStr() && tb.isStr()) return isConst ? Code.Const.s(to, ((Code.Const) e).sv) : pos(new Code.Retag(e, to), at);
        if (fb.isStr() && tb == Type.CHAR && isConst) {
            String s = ((Code.Const) e).sv;
            return s.length() == 1 ? Code.Const.l(Type.CHAR, s.charAt(0) & 0xFF) : null;
        }
        if (fb == Type.CHAR && tb.isStr()) {
            if (isConst) return Code.Const.s(to, String.valueOf((char) ((Code.Const) e).lv));
            return pos(new Code.CharToStr(e, to), at);
        }
        return null;
    }

    // ================================================================== calls

    /** A call: a function, a function block instance (named, or in an array / structure), an inline block call, or a standard function. */
    Code.Ex call(Ast.Call c, Scope sc) {
        Ast.Expr cal = c.callee;
        if (cal instanceof Ast.Name n && !n.tag) {
            Sym s = sc.find(n.name.toUpperCase(Locale.ROOT));
            if (s instanceof VarSym v) {
                if (v.type.k != Type.K.FB) {
                    if (Lib.has(n.name)) return Lib.call(this, c, n.name, sc);   // a variable named like a standard function: the call is still the function
                    err(c, "var_not_block", n.name);
                    return null;
                }
                Code.Ex inst = place(cal, sc, false);
                return inst == null ? null : callInstance(c, inst, (Pou) v.type.pou, sc);
            }
            if (s instanceof Pou p) {
                layout(p);
                if (p.kind == 'F') return callFunction(c, p, sc);
                return callInline(c, p, sc);
            }
            if (s == null) {
                if (Lib.has(n.name)) return Lib.call(this, c, n.name, sc);
                err(c, "unknown_fn", n.name);
                return null;
            }
            err(c, "unknown_fn", n.name);
            return null;
        }
        if (cal instanceof Ast.Member || cal instanceof Ast.Index) {
            Code.Ex inst = place(cal, sc, false);
            if (inst == null) return null;
            if (inst.type.k != Type.K.FB) {
                err(c, "not_block", inst.type);
                return null;
            }
            return callInstance(c, inst, (Pou) inst.type.pou, sc);
        }
        err(c, "not_block", "?");
        return null;
    }

    private Code.Ex callFunction(Ast.Call c, Pou p, Scope sc) {
        useBody(p, c);
        noteCall(p);
        Code.CallPou cp = pos(new Code.CallPou(p, null), c);
        cp.type = p.ret;
        cp.resOff = p.retOff;
        bind(cp, c, p, sc);
        return cp;
    }

    private Code.Ex callInstance(Ast.Call c, Code.Ex inst, Pou p, Scope sc) {
        useBody(p, c);
        Code.CallPou cp = pos(new Code.CallPou(p, inst), c);
        for (Param q : p.params) if (q.dir == 'O') {
            cp.type = q.type;
            cp.resOff = q.off;
            break;
        }
        bind(cp, c, p, sc);
        return cp;
    }

    /** TYPE(...) used as a call: the instance is made for this place in the program. */
    private Code.Ex callInline(Ast.Call c, Pou p, Scope sc) {
        if (cur != null) {
            err(c, "inline_in_block", p.name);
            return null;
        }
        String key = p.name + "@" + c.line + ":" + c.col;
        Code.Ex inst = inlineAt.get(key);
        if (inst == null) {
            int off = g.alloc(p.size);
            g.copy(p.tpl, off);
            VarSym hv = new VarSym(key, p.type, 'V');
            hv.off = off;
            hidden.add(hv);
            Code.Abs a = new Code.Abs(off);
            a.type = p.type;
            inst = a;
            inlineAt.put(key, inst);
        }
        return callInstance(c, inst, p, sc);
    }

    /** A library block is compiled when something uses it; one with errors is an error where it is used. */
    private void useBody(Pou p, Ast.Node at) {
        if (p.kind == 'N') return;
        if (p.lib) {
            compileBody(p);
            if (p.errors) err(at, "lib_errors", p.name);
        }
    }

    private void bind(Code.CallPou cp, Ast.Call c, Pou p, Scope sc) {
        List<Param> positional = new ArrayList<>();
        for (Param q : p.params) if (q.dir != 'O') positional.add(q);
        List<Code.PortBind> ins = new ArrayList<>();
        List<Code.St> outs = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        boolean formal = false;
        int pos = 0;
        for (Ast.Arg a : c.args) {
            Param prm;
            if (a.name() == null) {
                if (formal) {
                    err(a.e(), "arg_positional_after_named");
                    ex(a.e(), sc);
                    continue;
                }
                if (pos >= positional.size()) {
                    err(a.e(), "too_many_inputs", p.name, names(positional));
                    continue;
                }
                prm = positional.get(pos++);
            } else {
                formal = true;
                prm = p.param(a.name(), a.out() ? 'O' : 'I');
                if (prm == null) {
                    List<Param> pool = new ArrayList<>();
                    for (Param q : p.params) if (a.out() == (q.dir == 'O')) pool.add(q);
                    err(a.e(), a.out() ? "no_output" : "no_input", p.name, a.name(), names(pool));
                    continue;
                }
            }
            if (!seen.add(prm.dir + prm.name.toUpperCase(Locale.ROOT))) {
                err(a.e(), "arg_dup", prm.name);
                continue;
            }
            if (prm.dir == 'O') {
                addrWant = prm.type;   // PID OUT => %QW8: a REAL output wants the float view of the cell
                Code.Ex dest = place(a.e(), sc, true);
                addrWant = null;
                if (dest == null) continue;
                if (!(dest instanceof Code.Place) && !(dest instanceof Code.Ext)) {
                    err(a.e(), "arrow_var");
                    continue;
                }
                Code.Slot slot = pos(new Code.Slot(cp, prm.off), a.e());
                slot.type = prm.type;
                Code.St st;
                if (dest.type.isAggregate()) {
                    if (!prm.type.sameAs(dest.type)) {
                        err(a.e(), mismatch(dest.type, prm.type));
                        continue;
                    }
                    st = new Code.AssignA(dest, slot, dest.type.size());
                } else {
                    Code.Ex v = coerce(slot, dest.type, a.e());
                    if (v == null) continue;
                    st = assign(dest, v, a.e());
                }
                if (st != null) outs.add(st);
            } else if (prm.dir == 'B') {
                Code.Ex v = place(a.e(), sc, true);
                if (v == null) continue;
                if (!(v instanceof Code.Place)) {
                    err(a.e(), "inout_var", prm.name);
                    continue;
                }
                if (!v.type.sameAs(prm.type) && v.type != prm.type) {
                    err(a.e(), "inout_type", prm.name, prm.type, v.type);
                    continue;
                }
                ins.add(new Code.PortBind(prm.off, 'P', v, 1, 0));
            } else {
                Code.Ex v = ex(a.e(), sc);
                if (v == null) continue;
                if (prm.type.isAggregate()) {
                    if (!v.type.sameAs(prm.type)) {
                        err(a.e(), "prefixed", p.name + "." + prm.name, mismatch(prm.type, v.type));
                        continue;
                    }
                    ins.add(new Code.PortBind(prm.off, 'A', v, prm.type.size(), 0));
                    continue;
                }
                Type before = v.type;
                int errs = errors.size();
                Code.Ex x = conv(v, prm.type, a.e());
                if (x == ERR_NODE) continue;
                if (x == null) {
                    err(a.e(), "prefixed", p.name + "." + prm.name, mismatch(prm.type, before));
                    continue;
                }
                ins.add(new Code.PortBind(prm.off, prm.type.kind(), x, 1, prm.type.len));
            }
        }
        cp.ins = ins.toArray(new Code.PortBind[0]);
        cp.outs = outs.toArray(new Code.St[0]);
        cp.ready();
    }

    private static String names(List<Param> l) {
        StringBuilder b = new StringBuilder();
        for (Param q : l) b.append(b.length() > 0 ? ", " : "").append(q.name);
        return b.toString();
    }
}
