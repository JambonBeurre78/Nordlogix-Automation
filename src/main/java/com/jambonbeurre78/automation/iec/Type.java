package com.jambonbeurre78.automation.iec;

/** Elementary data types of the ST language. Every value is held as a double: BOOL 0 / 1, INT a 32-bit integer
 *  (like DINT), REAL a 32-bit float, TIME milliseconds. */
public enum Type {
    BOOL, INT, REAL, TIME;

    public boolean numeric() { return this == INT || this == REAL; }

    /** Puts a raw result into the type's range (INT wraps on 32 bits, REAL is rounded to a float). */
    public double norm(double v) {
        return switch (this) {
            case BOOL -> v != 0 ? 1 : 0;
            case INT, TIME -> Double.isNaN(v) ? 0 : (double) (int) (long) v;
            case REAL -> (float) v;
        };
    }

    public String show(double v) {
        return switch (this) {
            case BOOL -> v != 0 ? "TRUE" : "FALSE";
            case INT -> Integer.toString((int) v);
            case REAL -> {
                float f = (float) v;
                yield f == Math.rint(f) && Math.abs(f) < 1e7 ? (int) f + ".0" : Float.toString(f);
            }
            case TIME -> "T#" + (int) v + "ms";
        };
    }

    public static Type parse(String name) {
        return switch (name.toUpperCase(java.util.Locale.ROOT)) {
            case "BOOL" -> BOOL;
            case "INT", "DINT", "SINT", "LINT", "UINT", "UDINT", "WORD", "DWORD", "BYTE" -> INT;
            case "REAL", "LREAL" -> REAL;
            case "TIME" -> TIME;
            default -> null;
        };
    }
}
