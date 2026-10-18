package com.jambonbeurre78.automation.iec;

/**
 * What a program sees outside its own variables: the controller's I/O and memory (%I0.0, %Q0.1, %MW3, ...) and its
 * tags (by name). Resolved once when the program compiles, read / written on every access.
 */
public interface IoBridge {
    interface Ref {
        Type type();
        double get();
        default boolean writable() { return true; }
        default void set(double v) {}
    }

    /** A direct address without the %, e.g. "I0.0", "MW3", or null when it does not exist. */
    Ref address(String addr);

    /** A tag of the controller by name (case-insensitive), or null. */
    default Ref tag(String name) { return null; }

    /** No I/O at all (tests, a program on its own). */
    IoBridge NONE = addr -> null;
}
