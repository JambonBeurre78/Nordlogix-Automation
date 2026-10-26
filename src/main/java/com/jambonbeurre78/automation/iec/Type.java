package com.jambonbeurre78.automation.iec;

import java.util.Locale;

/**
 * A data type of the ST language: the IEC 61131-3 elementary types and the derived ones (arrays, structures,
 * enumerations, subranges, strings, function block instances). Values live in memory slots of 64 bits (a REAL as the bits of
 * a double, a string in a parallel object slot); a type knows how many slots it takes and how to wrap a value into its
 * range, like a real PLC does.
 */
public final class Type {
    public enum K {
        BOOL, SINT, INT, DINT, LINT, USINT, UINT, UDINT, ULINT, BYTE, WORD, DWORD, LWORD, REAL, LREAL,
        TIME, LTIME, DATE, TOD, DT, CHAR, STRING, WSTRING, ARRAY, STRUCT, ENUM, RANGE, FB, LITINT, LITREAL
    }

    public final K k;
    public final String name;
    public final int bits;
    public final boolean signed;

    // ---- derived
    /** STRING / WSTRING: the longest text. */
    public int len;
    /** ARRAY: element type, bounds of each dimension. */
    public Type elem;
    public int[] lo, hi;
    /** STRUCT: fields. */
    public String[] fname;
    public Type[] ftype;
    public int[] foff;
    /** ENUM: names and values. RANGE: the integer type and the bounds. */
    public String[] ename;
    public long[] evals;
    public Type base;
    public long rlo, rhi;
    /** FB: the block (a Compiler.Pou). */
    public Object pou;
    private int size = -1;

    private Type(K k, String name, int bits, boolean signed) {
        this.k = k;
        this.name = name;
        this.bits = bits;
        this.signed = signed;
    }

    private static Type e(K k, int bits, boolean signed) { return new Type(k, k.name(), bits, signed); }

    public static final Type BOOL = e(K.BOOL, 1, false), SINT = e(K.SINT, 8, true), INT = e(K.INT, 16, true),
            DINT = e(K.DINT, 32, true), LINT = e(K.LINT, 64, true), USINT = e(K.USINT, 8, false), UINT = e(K.UINT, 16, false),
            UDINT = e(K.UDINT, 32, false), ULINT = e(K.ULINT, 64, false), BYTE = e(K.BYTE, 8, false), WORD = e(K.WORD, 16, false),
            DWORD = e(K.DWORD, 32, false), LWORD = e(K.LWORD, 64, false), REAL = e(K.REAL, 32, true), LREAL = e(K.LREAL, 64, true),
            TIME = e(K.TIME, 32, true), LTIME = e(K.LTIME, 64, true), DATE = e(K.DATE, 64, true), TOD = e(K.TOD, 64, true),
            DT = e(K.DT, 64, true), CHAR = e(K.CHAR, 8, false), LITINT = e(K.LITINT, 64, true), LITREAL = e(K.LITREAL, 64, true);
    public static final Type STRING = str(K.STRING, 80), WSTRING = str(K.WSTRING, 80);

    public static final Type[] ELEMENTARY = {BOOL, SINT, INT, DINT, LINT, USINT, UINT, UDINT, ULINT, BYTE, WORD, DWORD, LWORD, REAL,
            LREAL, TIME, LTIME, DATE, TOD, DT, CHAR, STRING, WSTRING};

    public static Type str(K k, int len) {
        Type t = new Type(k, k.name(), 0, false);
        t.len = len;
        return t;
    }

    public static Type array(Type elem, int[] lo, int[] hi) {
        Type t = new Type(K.ARRAY, "ARRAY", 0, false);
        t.elem = elem;
        t.lo = lo;
        t.hi = hi;
        return t;
    }

    public static Type struct(String name, String[] fn, Type[] ft) {
        Type t = new Type(K.STRUCT, name, 0, false);
        t.fname = fn;
        t.ftype = ft;
        t.foff = new int[fn.length];
        int off = 0;
        for (int i = 0; i < fn.length; i++) {
            t.foff[i] = off;
            off += ft[i].size();
        }
        t.size = Math.max(off, 0);
        return t;
    }

    public static Type enumeration(String name, String[] names, long[] vals) {
        Type t = new Type(K.ENUM, name, 16, true);
        t.ename = names;
        t.evals = vals;
        return t;
    }

    public static Type range(String name, Type base, long lo, long hi) {
        Type t = new Type(K.RANGE, name, base.bits, base.signed);
        t.base = base;
        t.rlo = lo;
        t.rhi = hi;
        return t;
    }

    public static Type fb(String name, Object pou, int size) {
        Type t = new Type(K.FB, name, 0, false);
        t.pou = pou;
        t.size = size;
        return t;
    }

    /** An elementary type by its name (INT, REAL, TIME...), null if it is none. */
    public static Type parse(String name) {
        String u = name.toUpperCase(Locale.ROOT);
        for (Type t : ELEMENTARY) if (t.name.equals(u)) return t;
        return switch (u) {
            case "TIME_OF_DAY" -> TOD;
            case "DATE_AND_TIME" -> DT;
            default -> null;
        };
    }

    // ---- classes
    public boolean isInt() { return k.ordinal() >= K.SINT.ordinal() && k.ordinal() <= K.ULINT.ordinal() || k == K.LITINT; }

    public boolean isBit() { return k.ordinal() >= K.BYTE.ordinal() && k.ordinal() <= K.LWORD.ordinal(); }

    public boolean isReal() { return k == K.REAL || k == K.LREAL || k == K.LITREAL; }

    public boolean isNum() { return isInt() || isReal(); }

    /** Time-like: TIME, LTIME, DATE, TOD, DT. */
    public boolean isTimeLike() { return k.ordinal() >= K.TIME.ordinal() && k.ordinal() <= K.DT.ordinal(); }

    public boolean isStr() { return k == K.STRING || k == K.WSTRING; }

    public boolean isAggregate() { return k == K.ARRAY || k == K.STRUCT || k == K.FB; }

    /** Subranges behave as their integer type in expressions. */
    public Type basic() { return k == K.RANGE ? base.basic() : this; }

    public boolean unsigned64() { return basic().k == K.ULINT || basic().k == K.LWORD; }

    /** 'L' held as a long, 'D' as a double, 'S' as a string, 'A' an aggregate (an address). */
    public char kind() {
        return switch (k) {
            case REAL, LREAL, LITREAL -> 'D';
            case STRING, WSTRING -> 'S';
            case ARRAY, STRUCT, FB -> 'A';
            case RANGE -> base.kind();
            default -> 'L';
        };
    }

    /** Memory slots taken by a value of this type. */
    public int size() {
        if (size >= 0) return size;
        if (k == K.ARRAY) size = count() * elem.size();
        else size = 1;
        return size;
    }

    /** ARRAY: number of elements. */
    public int count() {
        int n = 1;
        for (int i = 0; i < lo.length; i++) n *= hi[i] - lo[i] + 1;
        return n;
    }

    public boolean sameAs(Type o) {
        if (o == this) return true;
        if (o == null || k != o.k) return false;
        return switch (k) {
            case ARRAY -> {
                if (lo.length != o.lo.length || !elem.sameAs(o.elem)) yield false;
                for (int i = 0; i < lo.length; i++) if (lo[i] != o.lo[i] || hi[i] != o.hi[i]) yield false;
                yield true;
            }
            case STRING, WSTRING -> len == o.len;
            case STRUCT, ENUM, RANGE, FB -> false;
            default -> true;
        };
    }

    // ---- values
    public long min() {
        return switch (basic().k) {
            case SINT -> Byte.MIN_VALUE;
            case INT -> Short.MIN_VALUE;
            case DINT, TIME -> Integer.MIN_VALUE;
            case LINT, LITINT, LTIME, DATE, TOD, DT -> Long.MIN_VALUE;
            default -> 0;
        };
    }

    public long max() {
        return switch (basic().k) {
            case SINT -> Byte.MAX_VALUE;
            case INT -> Short.MAX_VALUE;
            case DINT, TIME -> Integer.MAX_VALUE;
            case LINT, LITINT, LTIME, DATE, TOD, DT -> Long.MAX_VALUE;
            case USINT, BYTE, CHAR -> 0xFF;
            case UINT, WORD -> 0xFFFF;
            case UDINT, DWORD -> 0xFFFFFFFFL;
            case BOOL -> 1;
            default -> -1;   // ULINT, LWORD: every bit pattern
        };
    }

    /** Whether the value (a long, signed unless the type is a 64-bit unsigned one) is in range. */
    public boolean fits(long v) {
        Type b = basic();
        if (b.unsigned64()) return true;
        return v >= b.min() && v <= b.max();
    }

    /** Wraps into the range of the type, like the hardware does. */
    public long norm(long v) {
        return switch (basic().k) {
            case BOOL -> v != 0 ? 1 : 0;
            case SINT -> (byte) v;
            case INT, ENUM -> (short) v;
            case DINT, TIME -> (int) v;
            case USINT, BYTE, CHAR -> v & 0xFF;
            case UINT, WORD -> v & 0xFFFF;
            case UDINT, DWORD -> v & 0xFFFFFFFFL;
            case TOD -> Math.floorMod(v, 86_400_000L);
            default -> v;
        };
    }

    /** A REAL is held with the precision of a float, an LREAL of a double. */
    public double normD(double v) { return basic().k == K.REAL ? (double) (float) v : v; }

    /** The value as a double (unsigned 64-bit types are read as unsigned). */
    public double toDouble(long v) {
        if (unsigned64() && v < 0) return (double) (v >>> 1) * 2.0 + (v & 1);
        return v;
    }

    /** Text of a scalar for the debug view: TRUE, 12, T#1s, 'A'. */
    public String show(long v) {
        Type b = basic();
        return switch (b.k) {
            case BOOL -> v != 0 ? "TRUE" : "FALSE";
            case ULINT -> Long.toUnsignedString(v);
            case BYTE, WORD, DWORD, LWORD -> "16#" + Long.toHexString(v).toUpperCase(Locale.ROOT);
            case TIME -> IecTime.formatMs(v);
            case LTIME -> IecTime.formatNs(v);
            case DATE -> IecTime.formatDate(v);
            case TOD -> IecTime.formatTod(v);
            case DT -> IecTime.formatDt(v);
            case CHAR -> "'" + (v >= 32 && v < 127 ? String.valueOf((char) v) : "$" + String.format("%02X", v)) + "'";
            case ENUM -> {
                for (int i = 0; i < b.ename.length; i++) if (b.evals[i] == v) yield b.name + "#" + b.ename[i];
                yield Long.toString(v);
            }
            default -> Long.toString(v);
        };
    }

    public String showD(double v) {
        if (basic().k == K.REAL) {
            float f = (float) v;
            if (Float.isNaN(f) || Float.isInfinite(f)) return Float.toString(f);
            return f == Math.rint(f) && Math.abs(f) < 1e7 ? (long) f + ".0" : Float.toString(f);
        }
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? (long) v + ".0" : Double.toString(v);
    }

    public String name() { return toString(); }

    @Override
    public String toString() {
        return switch (k) {
            case ARRAY -> {
                StringBuilder b = new StringBuilder("ARRAY[");
                for (int i = 0; i < lo.length; i++) b.append(i > 0 ? "," : "").append(lo[i]).append("..").append(hi[i]);
                yield b.append("] OF ").append(elem).toString();
            }
            case STRING, WSTRING -> len == 80 ? name : name + "[" + len + "]";
            case LITINT -> "INT";
            case LITREAL -> "REAL";
            default -> name;
        };
    }
}
