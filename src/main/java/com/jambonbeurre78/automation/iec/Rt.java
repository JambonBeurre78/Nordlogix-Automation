package com.jambonbeurre78.automation.iec;

/** The run-time state of a program: its memory (every variable of the program, of its block instances and of the function
 *  frames), the block being run, and the scan watchdog. Slots are 64 bits; o holds the text of the STRING slots. */
final class Rt {
    static final int MAX_DEPTH = 64;

    long[] w;
    Object[] o;
    /** Memory address of the function block instance being run (its variables are relative to it). */
    int base;
    /** Time since the previous scan, in ms. */
    long dt;
    /** 0 run, 1 EXIT, 2 RETURN, 3 CONTINUE. */
    int ctl;
    int steps, stepLimit = StProgram.STEP_LIMIT;
    long deadline = Long.MAX_VALUE;
    int depth;
    String where = "";
    IoBridge io = IoBridge.NONE;
    /** First scan after a (re)start. */
    boolean first;

    Rt(int size, boolean strings) {
        w = new long[size];
        o = strings ? new Object[size] : null;
    }

    StError fault(int line, int col, String key, Object... args) {
        StError e = new StError(line, col, key, args);
        e.where = where;
        return e;
    }

    void step(int line, int col) {
        if (++steps > stepLimit || (steps & 1023) == 0 && System.nanoTime() > deadline) throw fault(line, col, "watchdog");
    }

    double d(int a) { return Double.longBitsToDouble(w[a]); }

    void d(int a, double v) { w[a] = Double.doubleToRawLongBits(v); }
}
