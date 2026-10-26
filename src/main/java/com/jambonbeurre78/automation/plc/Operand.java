package com.jambonbeurre78.automation.plc;

/**
 * A bit address of the controller, as one int: area x 32 + index. I = inputs (redstone input modules), Q = outputs
 * (redstone output modules), M = memory bits, T = timer done bits, C = counter done bits, D = drive run (contact: running),
 * S = drive speed 2.
 */
public final class Operand {
    private Operand() {}

    /** D = drive run command (contact: drive running), S = drive speed 2 select. */
    public static final int I = 0, Q = 1, M = 2, T = 3, C = 4, D = 5, S = 6;
    /** Numeric (real) words: MW = memory words (also written from outside: ComputerCraft, files), IW = analog inputs,
     *  QW = analog outputs; X = results of the comparisons (bits, read only). */
    public static final int MW = 7, IW = 8, QW = 9, X = 10;
    public static final String[] AREA = {"I", "Q", "M", "T", "C", "D", "S", "MW", "IW", "QW", "X"};
    public static final int[] SIZE = {32, 32, 32, 16, 8, 8, 8, 32, 32, 32, 16};
    /** Every operand in display order, used to cycle through them in the editor. */
    public static final int[] ALL;

    static {
        int n = 0;
        for (int s : SIZE) n += s;
        ALL = new int[n];
        int k = 0;
        for (int a = 0; a < SIZE.length; a++)
            for (int i = 0; i < SIZE[a]; i++) ALL[k++] = of(a, i);
    }

    public static int of(int area, int index) { return area * 32 + index; }

    public static int area(int op) { return op / 32; }

    public static int index(int op) { return op % 32; }

    public static boolean valid(int op) {
        int a = area(op);
        return a >= 0 && a < SIZE.length && index(op) < SIZE[a];
    }

    public static String name(int op) {
        return valid(op) ? AREA[area(op)] + index(op) : "?";
    }

    /** Absolute address in the engineering tool's style: %I0.3 (byte.bit) for bits, %T3, %C1, %D0 for the rest. */
    public static String address(int op) {
        if (!valid(op)) return "?";
        int a = area(op), i = index(op);
        return a <= M ? "%" + AREA[a] + (i / 8) + "." + (i % 8) : "%" + AREA[a] + i;
    }

    /** The data type shown in the tag table. */
    public static boolean numeric(int op) {
        int a = area(op);
        return a == MW || a == IW || a == QW;
    }

    public static String type(int op) {
        return switch (area(op)) {
            case MW, IW, QW -> "Real";
            case T -> "IEC_TIMER";
            case C -> "IEC_COUNTER";
            default -> "Bool";
        };
    }

    /** The next (or previous) index in the same area, wrapping. */
    public static int stepIndex(int op, int dir) {
        int a = area(op);
        return of(a, Math.floorMod(index(op) + dir, SIZE[a]));
    }

    /** The first address of the next (or previous) area among `allowed`. */
    public static int stepArea(int op, int dir, int... allowed) {
        int a = area(op);
        for (int n = 0; n < SIZE.length; n++) {
            a = Math.floorMod(a + dir, SIZE.length);
            for (int x : allowed) if (x == a) return of(a, 0);
        }
        return op;
    }

    /** The next (or previous) operand among `allowed` areas. */
    public static int step(int op, int dir, int... allowed) {
        int pos = 0;
        for (int i = 0; i < ALL.length; i++) if (ALL[i] == op) pos = i;
        for (int n = 0; n < ALL.length; n++) {
            pos = Math.floorMod(pos + dir, ALL.length);
            int a = area(ALL[pos]);
            for (int x : allowed) if (x == a) return ALL[pos];
        }
        return op;
    }
}
