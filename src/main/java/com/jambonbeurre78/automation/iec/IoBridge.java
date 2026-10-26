package com.jambonbeurre78.automation.iec;

import java.util.List;

/**
 * What a program sees outside its own variables: the controller's I/O and memory (%I0.0, %Q0.1, %MW3, ...) and its
 * tags (by name). Resolved once when the program compiles, read / written on every access.
 */
public interface IoBridge {
    interface Ref {
        Type type();

        double get();

        /** The value of an integer or BOOL reference (the numeric value, truncated by default). */
        default long getL() { return (long) get(); }

        default boolean writable() { return true; }

        default void set(double v) {}

        default void setL(long v) { set((double) v); }
    }

    /** A direct address without the %, e.g. "I0.0", "MW3", or null when it does not exist. */
    Ref address(String addr);

    /** The same, for a variable declared with that type (x AT %MW3 : REAL): the controller may offer another view of the cell. */
    default Ref address(String addr, Type want) { return address(addr); }

    /** A tag of the controller by name (case-insensitive), or null. */
    default Ref tag(String name) { return null; }

    /** A program written for the first versions of the language: INT is 32 bits wide, word addresses (%MW, %IW, %QW) are REAL. */
    default boolean legacy() { return false; }

    /** Sources of the other Structured Text blocks of the controller: their types, functions and function blocks can be used. */
    default List<String> library() { return List.of(); }

    /** Clocks: 0 real time (UTC, ms since 1970), 1 game time of day (ms since 06:00... of the world day), 2 game day number. */
    default long clock(int which) { return which == 0 ? System.currentTimeMillis() : 0; }

    /** No I/O at all (tests, a program on its own). */
    IoBridge NONE = addr -> null;
}
