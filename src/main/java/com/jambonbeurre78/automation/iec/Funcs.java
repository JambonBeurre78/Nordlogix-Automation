package com.jambonbeurre78.automation.iec;

import java.util.List;

/** Standard functions (no memory): math, selection, bit shifts, conversions. */
final class Funcs {
    private Funcs() {}

    interface Eval { double apply(double[] a); }

    /** params: names for named calls; variadic: the last parameter repeats (MIN, MAX, MUX). result: null = common type of the
     *  numeric arguments (from index `commonFrom`). */
    record Fn(String name, String[] params, Type[] types, boolean variadic, Type result, int commonFrom, Eval eval) {}

    private static final Type B = Type.BOOL, I = Type.INT, R = Type.REAL, T = Type.TIME;

    private static int toInt(double v) { return (int) (long) v; }

    static final List<Fn> ALL = List.of(
            new Fn("ABS", new String[] {"IN"}, new Type[] {null}, false, null, 0, a -> Math.abs(a[0])),
            new Fn("SQRT", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.sqrt(a[0])),
            new Fn("LN", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.log(a[0])),
            new Fn("LOG", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.log10(a[0])),
            new Fn("EXP", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.exp(a[0])),
            new Fn("SIN", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.sin(a[0])),
            new Fn("COS", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.cos(a[0])),
            new Fn("TAN", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.tan(a[0])),
            new Fn("ASIN", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.asin(a[0])),
            new Fn("ACOS", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.acos(a[0])),
            new Fn("ATAN", new String[] {"IN"}, new Type[] {R}, false, R, 0, a -> Math.atan(a[0])),
            new Fn("EXPT", new String[] {"IN1", "IN2"}, new Type[] {R, R}, false, R, 0, a -> Math.pow(a[0], a[1])),
            new Fn("MIN", new String[] {"IN"}, new Type[] {null}, true, null, 0, a -> {
                double m = a[0];
                for (double v : a) m = Math.min(m, v);
                return m;
            }),
            new Fn("MAX", new String[] {"IN"}, new Type[] {null}, true, null, 0, a -> {
                double m = a[0];
                for (double v : a) m = Math.max(m, v);
                return m;
            }),
            new Fn("LIMIT", new String[] {"MN", "IN", "MX"}, new Type[] {null, null, null}, false, null, 0, a -> Math.max(a[0], Math.min(a[1], a[2]))),
            new Fn("SEL", new String[] {"G", "IN0", "IN1"}, new Type[] {B, null, null}, false, null, 1, a -> a[0] != 0 ? a[2] : a[1]),
            new Fn("MUX", new String[] {"K", "IN"}, new Type[] {I, null}, true, null, 1, a -> {
                int k = toInt(a[0]);
                return a[1 + Math.max(0, Math.min(a.length - 2, k))];
            }),
            new Fn("SHL", new String[] {"IN", "N"}, new Type[] {I, I}, false, I, 0, a -> toInt(a[0]) << (toInt(a[1]) & 31)),
            new Fn("SHR", new String[] {"IN", "N"}, new Type[] {I, I}, false, I, 0, a -> toInt(a[0]) >>> (toInt(a[1]) & 31)),
            new Fn("ROL", new String[] {"IN", "N"}, new Type[] {I, I}, false, I, 0, a -> Integer.rotateLeft(toInt(a[0]), toInt(a[1]))),
            new Fn("ROR", new String[] {"IN", "N"}, new Type[] {I, I}, false, I, 0, a -> Integer.rotateRight(toInt(a[0]), toInt(a[1]))),
            new Fn("INT_TO_REAL", new String[] {"IN"}, new Type[] {I}, false, R, 0, a -> a[0]),
            new Fn("REAL_TO_INT", new String[] {"IN"}, new Type[] {R}, false, I, 0, a -> Math.rint(a[0])),
            new Fn("TRUNC", new String[] {"IN"}, new Type[] {R}, false, I, 0, a -> a[0] < 0 ? Math.ceil(a[0]) : Math.floor(a[0])),
            new Fn("BOOL_TO_INT", new String[] {"IN"}, new Type[] {B}, false, I, 0, a -> a[0]),
            new Fn("INT_TO_BOOL", new String[] {"IN"}, new Type[] {I}, false, B, 0, a -> a[0] != 0 ? 1 : 0),
            new Fn("BOOL_TO_REAL", new String[] {"IN"}, new Type[] {B}, false, R, 0, a -> a[0]),
            new Fn("REAL_TO_BOOL", new String[] {"IN"}, new Type[] {R}, false, B, 0, a -> a[0] != 0 ? 1 : 0),
            new Fn("TIME_TO_INT", new String[] {"IN"}, new Type[] {T}, false, I, 0, a -> a[0]),
            new Fn("INT_TO_TIME", new String[] {"IN"}, new Type[] {I}, false, T, 0, a -> a[0]),
            new Fn("TIME_TO_REAL", new String[] {"IN"}, new Type[] {T}, false, R, 0, a -> a[0]),
            new Fn("REAL_TO_TIME", new String[] {"IN"}, new Type[] {R}, false, T, 0, a -> Math.rint(a[0])));

    static Fn find(String name) {
        for (Fn f : ALL) if (f.name.equalsIgnoreCase(name)) return f;
        return null;
    }
}
