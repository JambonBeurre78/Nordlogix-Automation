package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The standard functions: type conversions, numeric, bit strings, selection, comparison, strings, time and a few useful
 * extras (scaling, clocks). A function is compiled with its arguments already compiled; constants fold.
 */
final class Lib {
    private Lib() {}

    interface H { Code.Ex make(Compiler c, Ast.Call n, List<Code.Ex> a); }

    /** params: formal names (the last one repeats, numbered, when variadic); min: fewest arguments. */
    record Bi(String[] params, boolean variadic, int min, H h) {}

    private static final Map<String, Bi> M = new HashMap<>();

    private static void reg(String name, int n, H h, String... params) { M.put(name, new Bi(params, false, n, h)); }

    private static void vreg(String name, int min, H h, String param) { M.put(name, new Bi(new String[] {param}, true, min, h)); }

    private static final Type B = Type.BOOL, R = Type.REAL, STR = Type.str(Type.K.STRING, 8192);

    // ================================================================== entry

    static boolean has(String name) {
        String u = name.toUpperCase(Locale.ROOT);
        return M.containsKey(u) || convTarget(u) != null;
    }

    static Code.Ex call(Compiler c, Ast.Call n, String name, Compiler.Scope sc) {
        String u = name.toUpperCase(Locale.ROOT);
        Bi bi = M.get(u);
        List<Ast.Arg> args = n.args;
        for (Ast.Arg a : args) if (a.out()) {
            c.err(a.e(), "fn_no_outputs", name);
            return null;
        }
        boolean named = !args.isEmpty() && args.get(0).name() != null;
        if (bi == null) {   // X_TO_Y
            ConvName cn = convTarget(u);
            if (args.size() != 1) {
                c.err(n, "fn_args", name, 1, name, "IN");
                for (Ast.Arg a : args) c.ex(a.e(), sc);
                return null;
            }
            Code.Ex x = c.ex(args.get(0).e(), sc);
            return x == null ? null : convert(c, n, x, cn);
        }
        int cnt = args.size();
        if (cnt < bi.min || !bi.variadic && cnt != bi.params.length) {
            c.err(n, bi.variadic ? "fn_args_min" : "fn_args", name, bi.variadic ? bi.min : bi.params.length, name, String.join(", ", bi.params));
            for (Ast.Arg a : args) c.ex(a.e(), sc);
            return null;
        }
        Ast.Expr[] order = new Ast.Expr[cnt];
        if (named) {
            for (Ast.Arg a : args) {
                int k = -1;
                for (int i = 0; i < cnt; i++) {
                    String pn = bi.variadic ? (i < bi.params.length - 1 ? bi.params[i] : bi.params[bi.params.length - 1] + (i - bi.params.length + 2)) : bi.params[i];
                    if (pn.equalsIgnoreCase(String.valueOf(a.name())) || bi.variadic && i == 0 && bi.params.length == 1 && a.name().equalsIgnoreCase(bi.params[0] + "1")) k = i;
                }
                if (a.name() == null || k < 0 || order[k] != null) {
                    c.err(a.e(), "fn_needs", name, a.name() == null ? "?" : a.name());
                    return null;
                }
                order[k] = a.e();
            }
        } else for (int i = 0; i < cnt; i++) order[i] = args.get(i).e();
        List<Code.Ex> xs = new ArrayList<>();
        boolean bad = false;
        for (Ast.Expr e : order) {
            Code.Ex x = e == null ? null : c.ex(e, sc);
            if (x == null) bad = true;
            else xs.add(x);
        }
        if (bad) return null;
        for (Code.Ex x : xs)
            if (x.type == null || x.type.isAggregate() && !(x.type.k == Type.K.ARRAY && (u.equals("LOWER_BOUND") || u.equals("UPPER_BOUND")))) {
                c.err(n, "fn_scalar", name);
                return null;
            }
        return bi.h.make(c, n, xs);
    }

    // ================================================================== helpers

    private static Code.Ex lam(Compiler c, Ast.Node at, Type t, Code.LF f, Code.Ex... a) { return c.fin(c.pos(new Code.LamL(t, a, f), at), at, a); }

    private static Code.Ex lamD(Compiler c, Ast.Node at, Type t, String name, Code.DF f, Code.Ex... a) { return c.fin(c.pos(new Code.LamD(t, a, f, name), at), at, a); }

    private static Code.Ex lamS(Compiler c, Ast.Node at, Type t, Code.SF f, Code.Ex... a) { return c.fin(c.pos(new Code.LamS(t, a, f), at), at, a); }

    /** The type an untyped integer constant takes when a function does not say. */
    private static Type dflt(Type t, Code.Ex e) {
        if (t != Type.LITINT || !e.isConst()) return t;
        long v = ((Code.Const) e).lv;
        return Type.DINT.fits(v) ? Type.DINT : Type.UDINT.fits(v) ? Type.UDINT : Type.LINT;
    }

    /** The common type of all the arguments from index `from`, or null after an error. */
    private static Type commonOf(Compiler c, Ast.Call n, List<Code.Ex> a, int from, String what, boolean allowNonNum) {
        Type t = null;
        for (int i = from; i < a.size(); i++) {
            Type x = a.get(i).type.basic();
            if (t == null) {
                t = x;
                continue;
            }
            Type k = c.common(t, x);
            if (k == null && allowNonNum && (t == x || t.sameAs(x))) k = t;
            if (k == null && allowNonNum && t.isStr() && x.isStr()) k = t;
            if (k == null) {
                c.err(n, "fn_mix", what, t, x);
                return null;
            }
            t = k;
        }
        return t;
    }

    private static List<Code.Ex> coerceAll(Compiler c, Ast.Call n, List<Code.Ex> a, int from, Type t) {
        List<Code.Ex> out = new ArrayList<>();
        for (int i = 0; i < a.size(); i++) {
            if (i < from) {
                out.add(a.get(i));
                continue;
            }
            Code.Ex x = c.coerce(a.get(i), t, n.args.size() > i ? n.args.get(i).e() : n);
            if (x == null) return null;
            out.add(x);
        }
        return out;
    }

    private static Code.Ex[] arr(List<Code.Ex> l) { return l.toArray(new Code.Ex[0]); }

    private static Code.Ex asReal(Compiler c, Ast.Call n, Code.Ex x, String fn) {
        Type t = x.type.basic();
        if (!t.isNum()) {
            c.err(n, "fn_numbers", fn);
            return null;
        }
        Type rt = t == Type.LREAL ? Type.LREAL : t == Type.REAL ? Type.REAL : t == Type.LITREAL || t == Type.LITINT ? Type.LITREAL : Type.REAL;
        return c.forceReal(x, rt, n);
    }

    private static Code.Ex intArg(Compiler c, Ast.Call n, Code.Ex x, String fn) {
        if (!x.type.basic().isInt()) {
            c.err(n, "fn_ints", fn);
            return null;
        }
        return x;
    }

    private static Code.Ex strArg(Compiler c, Ast.Call n, Code.Ex x, String fn) {
        Code.Ex r = c.conv(x, STR, n);
        if (r == null) {
            c.err(n, "fn_strings", fn);
            return null;
        }
        return r == Compiler.ERR_NODE ? null : r;
    }

    // ================================================================== registry

    static {
        // ---- numeric
        reg("ABS", 1, (c, n, a) -> {
            Type t = a.get(0).type.basic();
            if (!t.isNum()) {
                c.err(n, "fn_numbers", "ABS");
                return null;
            }
            Code.Ex x = a.get(0);
            if (t.isReal()) return lamD(c, n, t, "ABS", (r, q) -> Math.abs(q[0].d(r)), x);
            final Type tt = t;
            return lam(c, n, t, (r, q) -> tt.norm(Math.abs(q[0].l(r))), x);
        }, "IN");
        String[] f1 = {"SQRT", "LN", "LOG", "EXP", "SIN", "COS", "TAN", "ASIN", "ACOS", "ATAN"};
        for (String f : f1)
            reg(f, 1, (c, n, a) -> {
                Code.Ex x = asReal(c, n, a.get(0), f);
                if (x == null) return null;
                return lamD(c, n, x.type, f, (r, q) -> {
                    double v = q[0].d(r);
                    return switch (f) {
                        case "SQRT" -> Math.sqrt(v);
                        case "LN" -> Math.log(v);
                        case "LOG" -> Math.log10(v);
                        case "EXP" -> Math.exp(v);
                        case "SIN" -> Math.sin(v);
                        case "COS" -> Math.cos(v);
                        case "TAN" -> Math.tan(v);
                        case "ASIN" -> Math.asin(v);
                        case "ACOS" -> Math.acos(v);
                        default -> Math.atan(v);
                    };
                }, x);
            }, "IN");
        reg("ATAN2", 2, (c, n, a) -> {
            Code.Ex y = asReal(c, n, a.get(0), "ATAN2"), x = asReal(c, n, a.get(1), "ATAN2");
            if (x == null || y == null) return null;
            Type t = x.type == Type.LREAL || y.type == Type.LREAL ? Type.LREAL : x.type == Type.LITREAL && y.type == Type.LITREAL ? Type.LITREAL : R;
            return lamD(c, n, t, "ATAN2", (r, q) -> Math.atan2(q[0].d(r), q[1].d(r)), c.forceReal(y, t, n), c.forceReal(x, t, n));
        }, "Y", "X");
        reg("EXPT", 2, (c, n, a) -> {
            Code.Ex x = asReal(c, n, a.get(0), "EXPT"), y = asReal(c, n, a.get(1), "EXPT");
            if (x == null || y == null) return null;
            Type t = x.type;
            return lamD(c, n, t, "EXPT", (r, q) -> Math.pow(q[0].d(r), q[1].d(r)), x, c.forceReal(y, t, n));
        }, "IN1", "IN2");
        reg("TRUNC", 1, (c, n, a) -> realToInt(c, n, a.get(0), "TRUNC", 0), "IN");
        reg("FLOOR", 1, (c, n, a) -> realToInt(c, n, a.get(0), "FLOOR", 1), "IN");
        reg("CEIL", 1, (c, n, a) -> realToInt(c, n, a.get(0), "CEIL", 2), "IN");
        reg("ROUND", 1, (c, n, a) -> realToInt(c, n, a.get(0), "ROUND", 3), "IN");
        vreg("MIN", 2, (c, n, a) -> pick(c, n, a, false), "IN");
        vreg("MAX", 2, (c, n, a) -> pick(c, n, a, true), "IN");
        reg("LIMIT", 3, (c, n, a) -> {
            Type t = commonOf(c, n, a, 0, "LIMIT", false);
            if (t == null) return null;
            if (!t.isNum() && !t.isTimeLike() && t != Type.CHAR) {
                c.err(n, "fn_numbers", "LIMIT");
                return null;
            }
            List<Code.Ex> x = coerceAll(c, n, a, 0, t);
            if (x == null) return null;
            final boolean uns = t.unsigned64();
            if (t.isReal()) return lamD(c, n, t, "LIMIT", (r, q) -> Math.max(q[0].d(r), Math.min(q[1].d(r), q[2].d(r))), arr(x));
            return lam(c, n, t, (r, q) -> {
                long mn = q[0].l(r), in = q[1].l(r), mx = q[2].l(r);
                if (uns) return Long.compareUnsigned(in, mn) < 0 ? mn : Long.compareUnsigned(in, mx) > 0 ? mx : in;
                return Math.max(mn, Math.min(in, mx));
            }, arr(x));
        }, "MN", "IN", "MX");
        // ---- selection
        reg("SEL", 3, (c, n, a) -> {
            if (a.get(0).type.basic() != B) {
                c.err(n, "needs_bool", "SEL", a.get(0).type);
                return null;
            }
            Type t = commonOf(c, n, a, 1, "SEL", true);
            if (t == null) return null;
            List<Code.Ex> x = coerceAll(c, n, a, 1, t);
            if (x == null) return null;
            return select(c, n, t, arr(x), (r, q) -> q[0].l(r) != 0 ? 2 : 1);
        }, "G", "IN0", "IN1");
        vreg("MUX", 3, (c, n, a) -> {
            if (intArg(c, n, a.get(0), "MUX") == null) return null;
            Type t = commonOf(c, n, a, 1, "MUX", true);
            if (t == null) return null;
            List<Code.Ex> x = coerceAll(c, n, a, 1, t);
            if (x == null) return null;
            final int last = a.size() - 1;
            return select(c, n, t, arr(x), (r, q) -> (int) Math.max(1, Math.min(last, q[0].l(r) + 1)));
        }, "K");
        // ---- bit strings
        for (String f : new String[] {"SHL", "SHR", "ROL", "ROR"})
            reg(f, 2, (c, n, a) -> {
                Code.Ex x = a.get(0);
                Type t = x.type.basic();
                if (!t.isBit() && !t.isInt()) {
                    c.err(n, "fn_bits", f);
                    return null;
                }
                Code.Ex cx = x;
                Code.Ex k = intArg(c, n, a.get(1), f);
                if (cx == null || k == null) return null;
                final int w = t == Type.LITINT ? 32 : t.bits;   // an untyped constant shifts as 32 bits
                final long mask = w >= 64 ? -1L : (1L << w) - 1;
                final Type tt = t;
                return lam(c, n, t, (r, q) -> {
                    long v = q[0].l(r) & mask, s = q[1].l(r);
                    if (s < 0) s = 0;
                    long out;
                    switch (f) {
                        case "SHL" -> out = s >= w ? 0 : v << s;
                        case "SHR" -> out = s >= w ? 0 : v >>> s;
                        case "ROL" -> {
                            int k2 = (int) (s % w);
                            out = k2 == 0 ? v : (v << k2) | (v >>> (w - k2));
                        }
                        default -> {
                            int k2 = (int) (s % w);
                            out = k2 == 0 ? v : (v >>> k2) | (v << (w - k2));
                        }
                    }
                    return tt.norm(out & mask);
                }, cx, k);
            }, "IN", "N");
        // ---- comparison and arithmetic as functions
        String[] cmpNames = {"EQ", "NE", "LT", "GT", "LE", "GE"};
        int[] cmpCodes = {Code.EQ, Code.NE, Code.LT, Code.GT, Code.LE, Code.GE};
        for (int i = 0; i < cmpNames.length; i++) {
            final int code = cmpCodes[i];
            if (code == Code.NE) reg("NE", 2, (c, n, a) -> c.compare(code, a.get(0), a.get(1), n) == null ? cmpFail(c, n, a) : c.compare(code, a.get(0), a.get(1), n), "IN1", "IN2");
            else vreg(cmpNames[i], 2, (c, n, a) -> {
                Code.Ex acc = null;
                for (int k = 0; k + 1 < a.size(); k++) {
                    Code.Ex one = c.compare(code, a.get(k), a.get(k + 1), n);
                    if (one == null) return cmpFail(c, n, a);
                    acc = acc == null ? one : c.bin("AND", acc, one, n);
                }
                return acc;
            }, "IN");
        }
        vreg("ADD", 2, (c, n, a) -> chain(c, n, a, "+"), "IN");
        vreg("MUL", 2, (c, n, a) -> chain(c, n, a, "*"), "IN");
        reg("SUB", 2, (c, n, a) -> c.bin("-", a.get(0), a.get(1), n), "IN1", "IN2");
        reg("DIV", 2, (c, n, a) -> c.bin("/", a.get(0), a.get(1), n), "IN1", "IN2");
        reg("MOD", 2, (c, n, a) -> c.bin("MOD", a.get(0), a.get(1), n), "IN1", "IN2");
        vreg("AND", 2, (c, n, a) -> chain(c, n, a, "AND"), "IN");
        vreg("OR", 2, (c, n, a) -> chain(c, n, a, "OR"), "IN");
        vreg("XOR", 2, (c, n, a) -> chain(c, n, a, "XOR"), "IN");
        reg("MOVE", 1, (c, n, a) -> a.get(0), "IN");
        reg("ADD_TIME", 2, (c, n, a) -> c.bin("+", a.get(0), a.get(1), n), "IN1", "IN2");
        reg("SUB_TIME", 2, (c, n, a) -> c.bin("-", a.get(0), a.get(1), n), "IN1", "IN2");
        reg("MULTIME", 2, (c, n, a) -> c.bin("*", a.get(0), a.get(1), n), "IN1", "IN2");
        reg("DIVTIME", 2, (c, n, a) -> c.bin("/", a.get(0), a.get(1), n), "IN1", "IN2");
        // ---- strings
        reg("LEN", 1, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "LEN");
            return s == null ? null : lam(c, n, Type.INT, (r, q) -> q[0].s(r).length(), s);
        }, "IN");
        reg("LEFT", 2, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "LEFT"), k = intArg(c, n, a.get(1), "LEFT");
            if (s == null || k == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                return v.substring(0, (int) Math.max(0, Math.min(v.length(), q[1].l(r))));
            }, s, k);
        }, "IN", "L");
        reg("RIGHT", 2, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "RIGHT"), k = intArg(c, n, a.get(1), "RIGHT");
            if (s == null || k == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                return v.substring(v.length() - (int) Math.max(0, Math.min(v.length(), q[1].l(r))));
            }, s, k);
        }, "IN", "L");
        reg("MID", 3, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "MID"), l = intArg(c, n, a.get(1), "MID"), p = intArg(c, n, a.get(2), "MID");
            if (s == null || l == null || p == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                int from = (int) Math.max(1, Math.min(v.length() + 1, q[2].l(r))) - 1;
                int len = (int) Math.max(0, Math.min(v.length() - from, q[1].l(r)));
                return v.substring(from, from + len);
            }, s, l, p);
        }, "IN", "L", "P");
        vreg("CONCAT", 2, (c, n, a) -> {
            List<Code.Ex> x = new ArrayList<>();
            for (Code.Ex e : a) {
                Code.Ex s = strArg(c, n, e, "CONCAT");
                if (s == null) return null;
                x.add(s);
            }
            return lamS(c, n, STR, (r, q) -> {
                StringBuilder sb = new StringBuilder();
                for (Code.Ex e : q) sb.append(e.s(r));
                return sb.toString();
            }, arr(x));
        }, "IN");
        reg("INSERT", 3, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "INSERT"), t = strArg(c, n, a.get(1), "INSERT"), p = intArg(c, n, a.get(2), "INSERT");
            if (s == null || t == null || p == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                int at = (int) Math.max(0, Math.min(v.length(), q[2].l(r)));
                return v.substring(0, at) + q[1].s(r) + v.substring(at);
            }, s, t, p);
        }, "IN1", "IN2", "P");
        reg("DELETE", 3, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "DELETE"), l = intArg(c, n, a.get(1), "DELETE"), p = intArg(c, n, a.get(2), "DELETE");
            if (s == null || l == null || p == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                int from = (int) Math.max(1, Math.min(v.length() + 1, q[2].l(r))) - 1;
                int len = (int) Math.max(0, Math.min(v.length() - from, q[1].l(r)));
                return v.substring(0, from) + v.substring(from + len);
            }, s, l, p);
        }, "IN", "L", "P");
        reg("REPLACE", 4, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "REPLACE"), t = strArg(c, n, a.get(1), "REPLACE");
            Code.Ex l = intArg(c, n, a.get(2), "REPLACE"), p = intArg(c, n, a.get(3), "REPLACE");
            if (s == null || t == null || l == null || p == null) return null;
            return lamS(c, n, STR, (r, q) -> {
                String v = q[0].s(r);
                int from = (int) Math.max(1, Math.min(v.length() + 1, q[3].l(r))) - 1;
                int len = (int) Math.max(0, Math.min(v.length() - from, q[2].l(r)));
                return v.substring(0, from) + q[1].s(r) + v.substring(from + len);
            }, s, t, l, p);
        }, "IN1", "IN2", "L", "P");
        reg("FIND", 2, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "FIND"), t = strArg(c, n, a.get(1), "FIND");
            if (s == null || t == null) return null;
            return lam(c, n, Type.INT, (r, q) -> q[0].s(r).indexOf(q[1].s(r)) + 1, s, t);
        }, "IN1", "IN2");
        reg("UPPER", 1, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "UPPER");
            return s == null ? null : lamS(c, n, STR, (r, q) -> q[0].s(r).toUpperCase(Locale.ROOT), s);
        }, "IN");
        reg("LOWER", 1, (c, n, a) -> {
            Code.Ex s = strArg(c, n, a.get(0), "LOWER");
            return s == null ? null : lamS(c, n, STR, (r, q) -> q[0].s(r).toLowerCase(Locale.ROOT), s);
        }, "IN");
        // ---- time
        reg("CONCAT_DATE_TOD", 2, (c, n, a) -> {
            Code.Ex d = c.coerce(a.get(0), Type.DATE, n), t = c.coerce(a.get(1), Type.TOD, n);
            return d == null || t == null ? null : lam(c, n, Type.DT, (r, q) -> q[0].l(r) + q[1].l(r), d, t);
        }, "DATE_IN", "TOD_IN");
        reg("DAY_OF_WEEK", 1, (c, n, a) -> {
            Type t = a.get(0).type;
            if (t != Type.DATE && t != Type.DT) {
                c.err(n, "fn_dates", "DAY_OF_WEEK");
                return null;
            }
            return lam(c, n, Type.INT, (r, q) -> IecTime.dayOfWeek(q[0].l(r)), a.get(0));
        }, "IN");
        // ---- clocks and scan information (not constants)
        reg("DT_NOW", 0, (c, n, a) -> c.pos(new Code.LamL(Type.DT, new Code.Ex[0], (r, q) -> r.io.clock(0)), n), new String[0]);
        reg("GAME_TOD", 0, (c, n, a) -> c.pos(new Code.LamL(Type.TOD, new Code.Ex[0], (r, q) -> r.io.clock(1)), n), new String[0]);
        reg("GAME_DAY", 0, (c, n, a) -> c.pos(new Code.LamL(Type.DINT, new Code.Ex[0], (r, q) -> r.io.clock(2)), n), new String[0]);
        reg("FIRST_SCAN", 0, (c, n, a) -> c.pos(new Code.LamL(B, new Code.Ex[0], (r, q) -> r.first ? 1 : 0), n), new String[0]);
        reg("SCAN_TIME", 0, (c, n, a) -> c.pos(new Code.LamL(Type.TIME, new Code.Ex[0], (r, q) -> r.dt), n), new String[0]);
        // ---- arrays
        reg("LOWER_BOUND", 2, (c, n, a) -> bound(c, n, a, false), "ARR", "DIM");
        reg("UPPER_BOUND", 2, (c, n, a) -> bound(c, n, a, true), "ARR", "DIM");
        // ---- scaling (Siemens style)
        reg("NORM_X", 3, (c, n, a) -> {
            Type t = commonOf(c, n, new ArrayList<>(List.of(a.get(0), a.get(2))), 0, "NORM_X", false);
            if (t == null || !a.get(1).type.basic().isNum() || !t.isNum()) {
                c.err(n, "fn_numbers", "NORM_X");
                return null;
            }
            Type rt = t == Type.LREAL || a.get(1).type.basic() == Type.LREAL ? Type.LREAL : R;
            Code.Ex lo = c.forceReal(a.get(0), rt, n), v = c.forceReal(a.get(1), rt, n), hi = c.forceReal(a.get(2), rt, n);
            return lamD(c, n, rt, "NORM_X", (r, q) -> {
                double l = q[0].d(r), h = q[2].d(r);
                return h == l ? 0 : Math.max(0, Math.min(1, (q[1].d(r) - l) / (h - l)));
            }, lo, v, hi);
        }, "MIN", "VALUE", "MAX");
        reg("SCALE_X", 3, (c, n, a) -> {
            Type t = commonOf(c, n, new ArrayList<>(List.of(a.get(0), a.get(2))), 0, "SCALE_X", false);
            if (t == null || !t.isNum() || !a.get(1).type.basic().isReal() && a.get(1).type.basic() != Type.LITINT) {
                c.err(n, "fn_numbers", "SCALE_X");
                return null;
            }
            Code.Ex lo = c.coerce(a.get(0), t, n), hi = c.coerce(a.get(2), t, n);
            if (lo == null || hi == null) return null;
            Type vt = a.get(1).type.basic() == Type.LREAL || t == Type.LREAL ? Type.LREAL : R;
            Code.Ex v = c.forceReal(a.get(1), vt, n);
            if (t.isReal()) {
                Code.Ex lo2 = c.forceReal(lo, vt, n), hi2 = c.forceReal(hi, vt, n);
                return lamD(c, n, t, "SCALE_X", (r, q) -> {
                    double f = Math.max(0, Math.min(1, q[1].d(r)));
                    return q[0].d(r) + f * (q[2].d(r) - q[0].d(r));
                }, lo2, v, hi2);
            }
            final Type tt = t;
            return lam(c, n, t, (r, q) -> {
                double f = Math.max(0, Math.min(1, q[1].d(r)));
                double l = tt.toDouble(q[0].l(r)), h = tt.toDouble(q[2].l(r));
                return tt.norm(Math.round(l + f * (h - l)));
            }, lo, v, hi);
        }, "MIN", "VALUE", "MAX");
        reg("SCALE", 4, (c, n, a) -> {
            Code.Ex in = c.coerce(a.get(0), Type.INT, n);
            Code.Ex hi = asReal(c, n, a.get(1), "SCALE"), lo = asReal(c, n, a.get(2), "SCALE"), bi = c.coerce(a.get(3), B, n);
            if (in == null || hi == null || lo == null || bi == null) return null;
            return lamD(c, n, R, "SCALE", (r, q) -> {
                double x = q[0].l(r), h = q[1].d(r), l = q[2].d(r);
                boolean bipolar = q[3].l(r) != 0;
                double f = bipolar ? (Math.max(-27648, Math.min(27648, x)) + 27648) / 55296.0 : Math.max(0, Math.min(27648, x)) / 27648.0;
                return l + f * (h - l);
            }, in, c.forceReal(hi, R, n), c.forceReal(lo, R, n), bi);
        }, "IN", "HI_LIM", "LO_LIM", "BIPOLAR");
        reg("UNSCALE", 4, (c, n, a) -> {
            Code.Ex in = asReal(c, n, a.get(0), "UNSCALE"), hi = asReal(c, n, a.get(1), "UNSCALE"), lo = asReal(c, n, a.get(2), "UNSCALE");
            Code.Ex bi = c.coerce(a.get(3), B, n);
            if (in == null || hi == null || lo == null || bi == null) return null;
            return lam(c, n, Type.INT, (r, q) -> {
                double x = q[0].d(r), h = q[1].d(r), l = q[2].d(r);
                boolean bipolar = q[3].l(r) != 0;
                double f = h == l ? 0 : Math.max(0, Math.min(1, (x - l) / (h - l)));
                return Math.round(bipolar ? f * 55296.0 - 27648 : f * 27648.0);
            }, c.forceReal(in, R, n), c.forceReal(hi, R, n), c.forceReal(lo, R, n), bi);
        }, "IN", "HI_LIM", "LO_LIM", "BIPOLAR");
    }

    private static Code.Ex cmpFail(Compiler c, Ast.Call n, List<Code.Ex> a) {
        c.err(n, "op_between", n.callee instanceof Ast.Name nn ? nn.name : "?", a.get(0).type, a.get(1).type);
        return null;
    }

    private static Code.Ex chain(Compiler c, Ast.Call n, List<Code.Ex> a, String op) {
        Code.Ex acc = a.get(0);
        for (int i = 1; i < a.size() && acc != null; i++) acc = c.bin(op, acc, a.get(i), n);
        return acc;
    }

    private static Code.Ex bound(Compiler c, Ast.Call n, List<Code.Ex> a, boolean upper) {
        Type t = a.get(0).type;
        if (t.k != Type.K.ARRAY || !a.get(1).isConst()) {
            c.err(n, "fn_bound");
            return null;
        }
        long d = ((Code.Const) a.get(1)).lv;
        if (d < 1 || d > t.lo.length) {
            c.err(n, "fn_bound");
            return null;
        }
        return Code.Const.l(Type.DINT, upper ? t.hi[(int) d - 1] : t.lo[(int) d - 1]);
    }

    /** MIN / MAX over numbers, durations, texts. */
    private static Code.Ex pick(Compiler c, Ast.Call n, List<Code.Ex> a, boolean max) {
        String fn = max ? "MAX" : "MIN";
        Type t = commonOf(c, n, a, 0, fn, true);
        if (t == null) return null;
        if (!t.isNum() && !t.isTimeLike() && !t.isStr() && t != Type.CHAR) {
            c.err(n, "fn_numbers", fn);
            return null;
        }
        List<Code.Ex> x = coerceAll(c, n, a, 0, t);
        if (x == null) return null;
        final boolean uns = t.unsigned64();
        if (t.isReal())
            return lamD(c, n, t, fn, (r, q) -> {
                double m = q[0].d(r);
                for (Code.Ex e : q) m = max ? Math.max(m, e.d(r)) : Math.min(m, e.d(r));
                return m;
            }, arr(x));
        if (t.isStr())
            return lamS(c, n, t, (r, q) -> {
                String m = q[0].s(r);
                for (Code.Ex e : q) {
                    String v = e.s(r);
                    if (max ? v.compareTo(m) > 0 : v.compareTo(m) < 0) m = v;
                }
                return m;
            }, arr(x));
        return lam(c, n, t, (r, q) -> {
            long m = q[0].l(r);
            for (Code.Ex e : q) {
                long v = e.l(r);
                int cmp = uns ? Long.compareUnsigned(v, m) : Long.compare(v, m);
                if (max ? cmp > 0 : cmp < 0) m = v;
            }
            return m;
        }, arr(x));
    }

    interface Chooser { int pick(Rt r, Code.Ex[] a); }

    /** Result is argument `chooser` of the list (index 0 of the list is the selector). */
    private static Code.Ex select(Compiler c, Ast.Call n, Type t, Code.Ex[] x, Chooser ch) {
        switch (t.kind()) {
            case 'D':
                return c.fin(c.pos(new Code.LamD(t, x, (r, q) -> q[ch.pick(r, q)].d(r), "SEL"), n), n, x);
            case 'S':
                return c.fin(c.pos(new Code.LamS(t, x, (r, q) -> q[ch.pick(r, q)].s(r)), n), n, x);
            default:
                return c.fin(c.pos(new Code.LamL(t, x, (r, q) -> q[ch.pick(r, q)].l(r)), n), n, x);
        }
    }

    private static Code.Ex realToInt(Compiler c, Ast.Call n, Code.Ex x, String fn, int mode) {
        Type t = x.type.basic();
        if (!t.isReal() && t != Type.LITINT && !t.isInt()) {
            c.err(n, "fn_numbers", fn);
            return null;
        }
        Code.Ex d = c.forceReal(x, t.isReal() ? t : Type.LREAL, n);
        final Type rt = Type.DINT;
        return lam(c, n, rt, (r, q) -> {
            double v = q[0].d(r);
            double w = switch (mode) {
                case 0 -> v < 0 ? Math.ceil(v) : Math.floor(v);
                case 1 -> Math.floor(v);
                case 2 -> Math.ceil(v);
                default -> Math.rint(v);
            };
            return clampLong(w, rt);
        }, d);
    }

    static long clampLong(double w, Type t) {
        if (w != w) return 0;
        Type b = t.basic();
        if (b.unsigned64()) return w <= 0 ? 0 : w >= 1.8446744073709552E19 ? -1L : new java.math.BigDecimal(w).toBigInteger().longValue();
        long lo = b.min(), hi = b.max();
        if (w <= lo) return lo;
        if (w >= hi) return hi;
        return (long) w;
    }

    // ================================================================== conversions X_TO_Y

    record ConvName(Type from, Type to) {}

    /** Splits "REAL_TO_INT" / "TO_INT" / "ANY_TO_INT" at a _TO_ into known type names; null if it is no conversion. */
    private static ConvName convTarget(String u) {
        int i = 0;
        while ((i = u.indexOf("TO_", i)) >= 0) {
            int s = i;
            i += 3;
            if (s > 0 && u.charAt(s - 1) != '_') continue;
            String left = s == 0 ? "" : u.substring(0, s - 1), right = u.substring(i);
            Type to = Type.parse(right);
            if (to == null && !right.isEmpty()) to = USER_HINT;
            Type from = left.isEmpty() || left.equals("ANY") ? null : Type.parse(left);
            if (from == null && !(left.isEmpty() || left.equals("ANY"))) continue;
            if (to == null) continue;
            return new ConvName(from, to == USER_HINT ? null : to);
        }
        return null;
    }

    private static final Type USER_HINT = Type.str(Type.K.STRING, 1);

    private static Code.Ex convert(Compiler c, Ast.Call n, Code.Ex x, ConvName cn) {
        String name = n.callee instanceof Ast.Name nn ? nn.name : "?";
        Type to = cn.to;
        if (to == null) {   // INT_TO_Color: a type of the program
            String u = name.toUpperCase(Locale.ROOT);
            int k = u.lastIndexOf("_TO_");
            if (k < 0) k = u.startsWith("TO_") ? -1 : 0;
            String tn = u.substring(k < 0 ? 3 : k + 4);
            Compiler.Sym s = c.top.m.get(tn);
            Type ut = s instanceof Compiler.TypeSym ts ? c.typeOfPublic(ts) : null;
            if (ut == null || ut.k != Type.K.ENUM && ut.k != Type.K.RANGE) {
                c.err(n, "unknown_fn", name);
                return null;
            }
            to = ut;
        }
        Type from = cn.from;
        if (from != null) {   // the prefix is the type the argument must have
            Type want = c.legacy && from == Type.INT ? Type.DINT : from;
            Code.Ex y = c.coerce(x, want, n.args.get(0).e());
            if (y == null) return null;
            x = y;
        }
        Type s = x.type.basic();
        if (s == Type.LITINT) {
            Code.Ex d = c.coerce(x, dflt(s, x), n);
            if (d == null) return null;
            x = d;
            s = x.type;
        } else if (s == Type.LITREAL) {
            x = Code.Const.d(Type.LREAL, ((Code.Const) x).dv);
            s = Type.LREAL;
        }
        if (s.isAggregate()) {
            c.err(n, "fn_scalar", name);
            return null;
        }
        final Type fs = s, tt = to;
        Type tb = to.basic();
        char sk = s.kind();
        // ---- to a string
        if (tb.isStr()) {
            if (sk == 'S') return c.fin(c.pos(new Code.LamS(to, new Code.Ex[] {x}, (r, q) -> q[0].s(r)), n), n, x);
            if (sk == 'D') return c.fin(c.pos(new Code.LamS(to, new Code.Ex[] {x}, (r, q) -> fs.showD(q[0].d(r))), n), n, x);
            if (s == Type.CHAR) return c.fin(c.pos(new Code.LamS(to, new Code.Ex[] {x}, (r, q) -> String.valueOf((char) (q[0].l(r) & 0xFF))), n), n, x);
            return c.fin(c.pos(new Code.LamS(to, new Code.Ex[] {x}, (r, q) -> fs.isBit() ? Long.toUnsignedString(q[0].l(r)) : fs.show(q[0].l(r))), n), n, x);
        }
        // ---- from a string
        if (sk == 'S') {
            if (tb.isReal()) return c.fin(c.pos(new Code.LamD(to, new Code.Ex[] {x}, (r, q) -> parseReal(q[0].s(r)), name), n), n, x);
            if (tb == Type.BOOL) return c.fin(c.pos(new Code.LamL(to, new Code.Ex[] {x}, (r, q) -> {
                String v = q[0].s(r).trim();
                return v.equalsIgnoreCase("TRUE") || v.equals("1") ? 1 : 0;
            }), n), n, x);
            if (tb == Type.CHAR) return c.fin(c.pos(new Code.LamL(to, new Code.Ex[] {x}, (r, q) -> q[0].s(r).isEmpty() ? 0 : q[0].s(r).charAt(0) & 0xFF), n), n, x);
            if (tb.isTimeLike() && tb == Type.TIME) return c.fin(c.pos(new Code.LamL(to, new Code.Ex[] {x}, (r, q) -> {
                long ms = IecTime.parseMs(q[0].s(r));
                return ms == Long.MIN_VALUE ? 0 : Type.TIME.norm(ms);
            }), n), n, x);
            if (tb.isInt() || tb.isBit() || tb.k == Type.K.ENUM) return wrapRange(c, n, to, c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> tb.norm(parseLong(q[0].s(r)))), n), n, x));
            c.err(n, "fn_conv", name);
            return null;
        }
        // ---- from a real
        if (sk == 'D') {
            if (tb.isReal()) return c.forceReal(x, tb, n);
            if (tb == Type.BOOL) return c.fin(c.pos(new Code.LamL(to, new Code.Ex[] {x}, (r, q) -> q[0].d(r) != 0 ? 1 : 0), n), n, x);
            if (tb.isInt() || tb.isBit() || tb.isTimeLike() || tb.k == Type.K.ENUM)
                return wrapRange(c, n, to, c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> tb.isTimeLike() && tb != Type.TIME ? Math.round(q[0].d(r)) : clampLong(Math.rint(q[0].d(r)), tb)), n), n, x));
            c.err(n, "fn_conv", name);
            return null;
        }
        // ---- from an integer-like value
        if (tb.isReal()) return c.fin(c.pos(new Code.ToReal(x, tb), n), n, x);
        if (tb == Type.BOOL) return c.fin(c.pos(new Code.LamL(to, new Code.Ex[] {x}, (r, q) -> q[0].l(r) != 0 ? 1 : 0), n), n, x);
        if (tb.isTimeLike()) {
            // durations and dates between themselves
            if (tb == Type.TIME && s == Type.LTIME) return c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> Type.TIME.norm(q[0].l(r) / 1_000_000L)), n), n, x);
            if (tb == Type.LTIME && s == Type.TIME) return c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> q[0].l(r) * 1_000_000L), n), n, x);
            if (tb == Type.DATE && (s == Type.DT || s == Type.DATE)) return c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> Math.floorDiv(q[0].l(r), IecTime.DAY_MS) * IecTime.DAY_MS), n), n, x);
            if (tb == Type.TOD && (s == Type.DT || s == Type.TOD)) return c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> Math.floorMod(q[0].l(r), IecTime.DAY_MS)), n), n, x);
            if (tb == Type.DT && (s == Type.DATE || s == Type.TOD || s == Type.DT)) return c.fin(c.pos(new Code.Retag(x, tb), n), n, x);
            if (s.isTimeLike() && s != tb) {
                c.err(n, "fn_conv", name);
                return null;
            }
            return c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> tb.norm(q[0].l(r))), n), n, x);
        }
        if (tb.isInt() || tb.isBit() || tb == Type.CHAR || tb.k == Type.K.ENUM)
            return wrapRange(c, n, to, c.fin(c.pos(new Code.LamL(tb, new Code.Ex[] {x}, (r, q) -> tb.norm(q[0].l(r))), n), n, x));
        c.err(n, "fn_conv", name);
        return null;
    }

    private static Code.Ex wrapRange(Compiler c, Ast.Call n, Type to, Code.Ex v) {
        if (to.k != Type.K.RANGE || v == null) return v;
        if (v.isConst()) {
            long x = ((Code.Const) v).lv;
            if (x < to.rlo || x > to.rhi) {
                c.err(n, "const_range", x, to);
                return null;
            }
            return Code.Const.l(to, x);
        }
        return c.pos(new Code.RangeChk(v, to), n);
    }

    private static long parseLong(String s) {
        s = s.trim();
        try {
            int h = s.indexOf('#');
            if (h > 0) return Long.parseLong(s.substring(h + 1).replace("_", ""), Integer.parseInt(s.substring(0, h)));
            return Long.parseLong(s.startsWith("+") ? s.substring(1) : s);
        } catch (NumberFormatException e) {
            try {
                return (long) Double.parseDouble(s);
            } catch (NumberFormatException e2) {
                return 0;
            }
        }
    }

    private static double parseReal(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
