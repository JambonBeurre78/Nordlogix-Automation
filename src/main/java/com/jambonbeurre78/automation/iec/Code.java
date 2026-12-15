package com.jambonbeurre78.automation.iec;

import java.util.List;

/** The executable tree the compiler builds: typed expressions and statements run on an {@link Rt}. */
final class Code {
    private Code() {}

    // ================================================================== expressions

    abstract static class Ex {
        Type type;
        int line, col;

        long l(Rt r) { throw new IllegalStateException("not an integer value: " + getClass().getSimpleName()); }

        double d(Rt r) { throw new IllegalStateException("not a real value: " + getClass().getSimpleName()); }

        String s(Rt r) { throw new IllegalStateException("not a string value: " + getClass().getSimpleName()); }

        /** Memory address of an aggregate or of a variable. */
        int addr(Rt r) { throw new IllegalStateException("not a place: " + getClass().getSimpleName()); }

        boolean isConst() { return false; }

        boolean isPlace() { return false; }

        <T extends Ex> T at(int line, int col) {
            this.line = line;
            this.col = col;
            @SuppressWarnings("unchecked") T self = (T) this;
            return self;
        }

        <T extends Ex> T typed(Type t) {
            type = t;
            @SuppressWarnings("unchecked") T self = (T) this;
            return self;
        }
    }

    static final class Const extends Ex {
        final long lv;
        final double dv;
        final String sv;

        Const(Type t, long lv, double dv, String sv) {
            type = t;
            this.lv = lv;
            this.dv = dv;
            this.sv = sv;
        }

        static Const l(Type t, long v) { return new Const(t, v, 0, null); }

        static Const d(Type t, double v) { return new Const(t, 0, v, null); }

        static Const s(Type t, String v) { return new Const(t, 0, 0, v); }

        @Override long l(Rt r) { return lv; }

        @Override double d(Rt r) { return dv; }

        @Override String s(Rt r) { return sv; }

        @Override boolean isConst() { return true; }
    }

    /** A place in memory: a variable, an array element, a field. */
    abstract static class Place extends Ex {
        @Override abstract int addr(Rt r);

        @Override long l(Rt r) { return r.w[addr(r)]; }

        @Override double d(Rt r) { return Double.longBitsToDouble(r.w[addr(r)]); }

        @Override String s(Rt r) { return (String) r.o[addr(r)]; }

        @Override boolean isPlace() { return true; }
    }

    static final class Abs extends Place {
        final int off;

        Abs(int off) { this.off = off; }

        @Override int addr(Rt r) { return off; }

        @Override long l(Rt r) { return r.w[off]; }
    }

    /** A variable of a function block: relative to the instance being run. */
    static final class Rel extends Place {
        final int off;

        Rel(int off) { this.off = off; }

        @Override int addr(Rt r) { return r.base + off; }
    }

    /** A VAR_IN_OUT: the slot holds the address of the variable passed. */
    static final class Ptr extends Place {
        final Place slot;

        Ptr(Place slot) { this.slot = slot; }

        @Override int addr(Rt r) { return (int) r.w[slot.addr(r)]; }
    }

    static final class Fld extends Place {
        final Ex base;
        final int off;

        Fld(Ex base, int off) {
            this.base = base;
            this.off = off;
        }

        @Override int addr(Rt r) { return base.addr(r) + off; }
    }

    /** array[i, j]: row-major, every index checked against its bounds. */
    static final class Idx extends Place {
        final Ex base;
        final Ex[] idx;
        final Type arr;
        final int elemSize;

        Idx(Ex base, Ex[] idx, Type arr) {
            this.base = base;
            this.idx = idx;
            this.arr = arr;
            this.elemSize = arr.elem.size();
        }

        @Override int addr(Rt r) {
            int off = 0;
            for (int d = 0; d < idx.length; d++) {
                long i = idx[d].l(r);
                if (i < arr.lo[d] || i > arr.hi[d]) throw r.fault(line, col, "index_range", i, arr.lo[d], arr.hi[d]);
                off = off * (arr.hi[d] - arr.lo[d] + 1) + (int) (i - arr.lo[d]);
            }
            return base.addr(r) + off * elemSize;
        }
    }

    /** The slot of a call's frame (its outputs, once the call ran). */
    static final class Slot extends Place {
        final CallPou call;
        final int off;

        Slot(CallPou call, int off) {
            this.call = call;
            this.off = off;
        }

        @Override int addr(Rt r) { return call.cur + off; }
    }

    /** A value outside the program: an address (%I0.0) or a tag of the controller. */
    static final class Ext extends Ex {
        final IoBridge.Ref ref;

        Ext(IoBridge.Ref ref, Type t) {
            this.ref = ref;
            type = t;
        }

        @Override long l(Rt r) { return type.norm(ref.getL()); }

        @Override double d(Rt r) { return type.normD(ref.get()); }
    }

    /** The same value seen as another type (a widening that changes nothing in memory). */
    static final class Retag extends Ex {
        final Ex src;

        Retag(Ex src, Type t) {
            this.src = src;
            type = t;
        }

        @Override long l(Rt r) { return src.l(r); }

        @Override double d(Rt r) { return src.d(r); }

        @Override String s(Rt r) { return src.s(r); }

        @Override int addr(Rt r) { return src.addr(r); }
    }

    /** An integer as a real. */
    static final class ToReal extends Ex {
        final Ex src;

        ToReal(Ex src, Type t) {
            this.src = src;
            type = t;
        }

        @Override double d(Rt r) { return type.normD(src.type.toDouble(src.l(r))); }
    }

    /** A character as a one character string. */
    static final class CharToStr extends Ex {
        final Ex src;

        CharToStr(Ex src, Type t) {
            this.src = src;
            type = t;
        }

        @Override String s(Rt r) { return String.valueOf((char) (src.l(r) & 0xFF)); }
    }

    /** An untyped integer (not a constant) used as a typed one: it must fit. */
    static final class FitChk extends Ex {
        final Ex src;

        FitChk(Ex src, Type t) {
            this.src = src;
            type = t;
        }

        @Override long l(Rt r) {
            long v = src.l(r);
            if (!type.fits(v)) throw r.fault(line, col, "const_range", v, type);
            return v;
        }
    }

    /** Subrange check on assignment. */
    static final class RangeChk extends Ex {
        final Ex src;

        RangeChk(Ex src, Type t) {
            this.src = src;
            type = t;
        }

        @Override long l(Rt r) {
            long v = src.l(r);
            if (v < type.rlo || v > type.rhi) throw r.fault(line, col, "range_fault", v, type.rlo, type.rhi);
            return v;
        }
    }

    static final int ADD = 0, SUB = 1, MUL = 2, DIV = 3, MOD = 4, AND = 5, OR = 6, XOR = 7, POW = 8, EQ = 9, NE = 10, LT = 11, GT = 12, LE = 13, GE = 14;
    static final String[] OPS = {"+", "-", "*", "/", "MOD", "AND", "OR", "XOR", "**", "=", "<>", "<", ">", "<=", ">="};

    static final class BinL extends Ex {
        final int op;
        final Ex a, b;
        final boolean uns;

        BinL(int op, Ex a, Ex b, Type t) {
            this.op = op;
            this.a = a;
            this.b = b;
            type = t;
            uns = t.unsigned64();
        }

        @Override long l(Rt r) {
            long x = a.l(r), y = b.l(r);
            switch (op) {
                case ADD: return type.norm(x + y);
                case SUB: return type.norm(x - y);
                case MUL: return type.norm(x * y);
                case DIV:
                    if (y == 0) throw r.fault(line, col, "div0");
                    return type.norm(uns ? Long.divideUnsigned(x, y) : x / y);
                case MOD:
                    if (y == 0) throw r.fault(line, col, "mod0");
                    return type.norm(uns ? Long.remainderUnsigned(x, y) : x % y);
                case AND: return x & y;
                case OR: return x | y;
                default: return x ^ y;
            }
        }
    }

    static final class BinD extends Ex {
        final int op;
        final Ex a, b;

        BinD(int op, Ex a, Ex b, Type t) {
            this.op = op;
            this.a = a;
            this.b = b;
            type = t;
        }

        @Override double d(Rt r) {
            double x = a.d(r), y = b.d(r), v;
            switch (op) {
                case ADD -> v = x + y;
                case SUB -> v = x - y;
                case MUL -> v = x * y;
                case DIV -> {
                    if (y == 0) throw r.fault(line, col, "div0");
                    v = x / y;
                }
                default -> v = Math.pow(x, y);
            }
            if (v != v) throw r.fault(line, col, "nan", OPS[op]);
            return type.normD(v);
        }
    }

    /** Comparison of integers, bits, times, enumerations. */
    static final class CmpL extends Ex {
        final int op;
        final Ex a, b;
        final boolean uns;

        CmpL(int op, Ex a, Ex b, boolean uns) {
            this.op = op;
            this.a = a;
            this.b = b;
            this.uns = uns;
            type = Type.BOOL;
        }

        @Override long l(Rt r) {
            long x = a.l(r), y = b.l(r);
            int c = uns ? Long.compareUnsigned(x, y) : Long.compare(x, y);
            return cmp(op, c) ? 1 : 0;
        }
    }

    static boolean cmp(int op, int c) {
        return switch (op) {
            case EQ -> c == 0;
            case NE -> c != 0;
            case LT -> c < 0;
            case GT -> c > 0;
            case LE -> c <= 0;
            default -> c >= 0;
        };
    }

    static final class CmpD extends Ex {
        final int op;
        final Ex a, b;

        CmpD(int op, Ex a, Ex b) {
            this.op = op;
            this.a = a;
            this.b = b;
            type = Type.BOOL;
        }

        @Override long l(Rt r) {
            double x = a.d(r), y = b.d(r);
            return (switch (op) {
                case EQ -> x == y;
                case NE -> x != y;
                case LT -> x < y;
                case GT -> x > y;
                case LE -> x <= y;
                default -> x >= y;
            }) ? 1 : 0;
        }
    }

    static final class CmpS extends Ex {
        final int op;
        final Ex a, b;

        CmpS(int op, Ex a, Ex b) {
            this.op = op;
            this.a = a;
            this.b = b;
            type = Type.BOOL;
        }

        @Override long l(Rt r) { return cmp(op, a.s(r).compareTo(b.s(r))) ? 1 : 0; }
    }

    static final class NotL extends Ex {
        final Ex e;

        NotL(Ex e, Type t) {
            this.e = e;
            type = t;
        }

        @Override long l(Rt r) { return type == Type.BOOL ? (e.l(r) != 0 ? 0 : 1) : type.norm(~e.l(r)); }
    }

    static final class NegL extends Ex {
        final Ex e;

        NegL(Ex e, Type t) {
            this.e = e;
            type = t;
        }

        @Override long l(Rt r) { return type.norm(-e.l(r)); }
    }

    static final class NegD extends Ex {
        final Ex e;

        NegD(Ex e, Type t) {
            this.e = e;
            type = t;
        }

        @Override double d(Rt r) { return -e.d(r); }
    }

    /** A function written as a lambda over its argument expressions (the standard library). */
    interface LF { long ev(Rt r, Ex[] a); }

    interface DF { double ev(Rt r, Ex[] a); }

    interface SF { String ev(Rt r, Ex[] a); }

    static final class LamL extends Ex {
        final Ex[] a;
        final LF f;
        boolean pure = true;

        LamL(Type t, Ex[] a, LF f) {
            type = t;
            this.a = a;
            this.f = f;
        }

        @Override long l(Rt r) { return f.ev(r, a); }
    }

    static final class LamD extends Ex {
        final Ex[] a;
        final DF f;
        final String name;

        LamD(Type t, Ex[] a, DF f, String name) {
            type = t;
            this.a = a;
            this.f = f;
            this.name = name;
        }

        @Override double d(Rt r) {
            double v = f.ev(r, a);
            if (v != v) throw r.fault(line, col, "nan", name);
            return type.normD(v);
        }
    }

    static final class LamS extends Ex {
        final Ex[] a;
        final SF f;

        LamS(Type t, Ex[] a, SF f) {
            type = t;
            this.a = a;
            this.f = f;
        }

        @Override String s(Rt r) { return f.ev(r, a); }
    }

    /** An argument of a call. kind: L, D, S (a scalar), A (an aggregate copied in), P (a VAR_IN_OUT: the address). */
    static final class PortBind {
        final int off;
        final char kind;
        final Ex src;
        final int size;
        final int strLen;

        PortBind(int off, char kind, Ex src, int size, int strLen) {
            this.off = off;
            this.kind = kind;
            this.src = src;
            this.size = size;
            this.strLen = strLen;
        }
    }

    /** A call of a function, a function block instance (a standard or a user one). */
    static final class CallPou extends Ex {
        final Compiler.Pou pou;
        final Ex inst;
        PortBind[] ins = new PortBind[0];
        St[] outs = new St[0];
        /** Frame of the last run: the outputs are read from it. */
        int cur;
        /** Where the value of the call is, relative to the frame. */
        int resOff = -1;
        private long[] tl = new long[0];
        private Object[] to = new Object[0];

        CallPou(Compiler.Pou pou, Ex inst) {
            this.pou = pou;
            this.inst = inst;
        }

        void ready() {
            tl = new long[ins.length];
            to = new Object[ins.length];
        }

        int run(Rt r) {
            int fb = inst != null ? inst.addr(r) : pou.base;
            for (int i = 0; i < ins.length; i++) {
                PortBind b = ins[i];
                switch (b.kind) {
                    case 'L' -> tl[i] = b.src.l(r);
                    case 'D' -> tl[i] = Double.doubleToRawLongBits(b.src.d(r));
                    case 'S' -> to[i] = b.src.s(r);
                    default -> tl[i] = b.src.addr(r);
                }
            }
            if (inst == null) pou.reinit(r);
            for (int i = 0; i < ins.length; i++) {
                PortBind b = ins[i];
                int a = fb + b.off;
                switch (b.kind) {
                    case 'L', 'D', 'P' -> r.w[a] = tl[i];
                    case 'S' -> {
                        String s = (String) to[i];
                        r.o[a] = s.length() > b.strLen ? s.substring(0, b.strLen) : s;
                    }
                    default -> {
                        System.arraycopy(r.w, (int) tl[i], r.w, a, b.size);
                        if (r.o != null) System.arraycopy(r.o, (int) tl[i], r.o, a, b.size);
                    }
                }
            }
            cur = fb;
            pou.exec(r, fb, this);
            for (St s : outs) s.exec(r);
            return fb;
        }

        @Override long l(Rt r) { return r.w[run(r) + resOff]; }

        @Override double d(Rt r) { return Double.longBitsToDouble(r.w[run(r) + resOff]); }

        @Override String s(Rt r) { return (String) r.o[run(r) + resOff]; }

        @Override int addr(Rt r) { return run(r) + resOff; }
    }

    // ================================================================== statements

    abstract static class St {
        int line, col;

        abstract void exec(Rt r);

        <T extends St> T at(int line, int col) {
            this.line = line;
            this.col = col;
            @SuppressWarnings("unchecked") T self = (T) this;
            return self;
        }
    }

    static final class Seq extends St {
        final St[] list;

        Seq(List<St> l) { list = l.toArray(new St[0]); }

        @Override void exec(Rt r) {
            for (St s : list) {
                if (r.ctl != 0) return;
                r.step(s.line, s.col);
                s.exec(r);
            }
        }
    }

    static final class AssignL extends St {
        final Ex to, v;

        AssignL(Ex to, Ex v) {
            this.to = to;
            this.v = v;
        }

        @Override void exec(Rt r) {
            long x = v.l(r);
            r.w[to.addr(r)] = x;
        }
    }

    static final class AssignD extends St {
        final Ex to, v;

        AssignD(Ex to, Ex v) {
            this.to = to;
            this.v = v;
        }

        @Override void exec(Rt r) {
            double x = v.d(r);
            r.w[to.addr(r)] = Double.doubleToRawLongBits(x);
        }
    }

    static final class AssignS extends St {
        final Ex to, v;
        final int len;

        AssignS(Ex to, Ex v, int len) {
            this.to = to;
            this.v = v;
            this.len = len;
        }

        @Override void exec(Rt r) {
            String x = v.s(r);
            if (x.length() > len) x = x.substring(0, len);
            r.o[to.addr(r)] = x;
        }
    }

    static final class AssignA extends St {
        final Ex to, v;
        final int size;

        AssignA(Ex to, Ex v, int size) {
            this.to = to;
            this.v = v;
            this.size = size;
        }

        @Override void exec(Rt r) {
            int s = v.addr(r), d = to.addr(r);
            System.arraycopy(r.w, s, r.w, d, size);
            if (r.o != null) System.arraycopy(r.o, s, r.o, d, size);
        }
    }

    static final class AssignExt extends St {
        final Ext to;
        final Ex v;

        AssignExt(Ext to, Ex v) {
            this.to = to;
            this.v = v;
        }

        @Override void exec(Rt r) {
            if (v.type.kind() == 'D') to.ref.set(v.d(r));
            else to.ref.setL(v.l(r));
        }
    }

    static final class Eval extends St {
        final Ex e;

        Eval(Ex e) { this.e = e; }

        @Override void exec(Rt r) {
            if (e instanceof CallPou c) c.run(r);
            else if (e.type.kind() == 'D') e.d(r);
            else if (e.type.kind() == 'S') e.s(r);
            else if (e.type.kind() == 'A') e.addr(r);
            else e.l(r);
        }
    }

    static final class If extends St {
        final Ex[] conds;
        final St[] bodies;
        final St els;

        If(List<Ex> c, List<St> b, St els) {
            conds = c.toArray(new Ex[0]);
            bodies = b.toArray(new St[0]);
            this.els = els;
        }

        @Override void exec(Rt r) {
            for (int i = 0; i < conds.length; i++)
                if (conds[i].l(r) != 0) {
                    bodies[i].exec(r);
                    return;
                }
            els.exec(r);
        }
    }

    static final class Case extends St {
        final Ex sel;
        final long[][][] ranges;
        final St[] bodies;
        final St els;

        Case(Ex sel, long[][][] ranges, List<St> bodies, St els) {
            this.sel = sel;
            this.ranges = ranges;
            this.bodies = bodies.toArray(new St[0]);
            this.els = els;
        }

        @Override void exec(Rt r) {
            long v = sel.l(r);
            for (int i = 0; i < ranges.length; i++)
                for (long[] g : ranges[i])
                    if (v >= g[0] && v <= g[1]) {
                        bodies[i].exec(r);
                        return;
                    }
            els.exec(r);
        }
    }

    /** After a loop turn: EXIT leaves the loop (and is consumed), CONTINUE goes on, RETURN leaves everything. */
    static boolean loopEnd(Rt r) {
        if (r.ctl == 1) {
            r.ctl = 0;
            return true;
        }
        if (r.ctl == 3) r.ctl = 0;
        return r.ctl == 2;
    }

    static final class While extends St {
        final Ex cond;
        final St body;

        While(Ex cond, St body) {
            this.cond = cond;
            this.body = body;
        }

        @Override void exec(Rt r) {
            while (cond.l(r) != 0) {
                r.step(line, col);
                body.exec(r);
                if (loopEnd(r)) break;
            }
        }
    }

    static final class Repeat extends St {
        final Ex until;
        final St body;

        Repeat(St body, Ex until) {
            this.body = body;
            this.until = until;
        }

        @Override void exec(Rt r) {
            do {
                r.step(line, col);
                body.exec(r);
                if (loopEnd(r)) break;
            } while (until.l(r) == 0);
        }
    }

    static final class For extends St {
        final Ex var, from, to, by;
        final St body;

        For(Ex var, Ex from, Ex to, Ex by, St body) {
            this.var = var;
            this.from = from;
            this.to = to;
            this.by = by;
            this.body = body;
        }

        @Override void exec(Rt r) {
            long i = from.l(r), end = to.l(r), step = by == null ? 1 : by.l(r);
            if (step == 0) throw r.fault(line, col, "for_by0");
            Type t = var.type;
            while (step > 0 ? i <= end : i >= end) {
                r.w[var.addr(r)] = t.norm(i);
                r.step(line, col);
                body.exec(r);
                if (loopEnd(r)) return;
                i += step;
            }
            r.w[var.addr(r)] = t.norm(i);
        }
    }

    static final class Exit extends St {
        @Override void exec(Rt r) { r.ctl = 1; }
    }

    static final class Continue extends St {
        @Override void exec(Rt r) { r.ctl = 3; }
    }

    static final class Return extends St {
        @Override void exec(Rt r) { r.ctl = 2; }
    }

    static final class Nop extends St {
        @Override void exec(Rt r) { }
    }
}
