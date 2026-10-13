package com.jambonbeurre78.automation.plc;

/**
 * A bit address of the controller, as one int: area x 32 + index. I = inputs (redstone input modules), Q = outputs
 * (redstone output modules), M = memory bits, T = timer done bits, C = counter done bits.
 */
public final class Operand {
    private Operand() {}

    public static final int I = 0, Q = 1, M = 2, T = 3, C = 4;
    public static final String[] AREA = {"I", "Q", "M", "T", "C"};
    public static final int[] SIZE = {8, 8, 16, 8, 4};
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
