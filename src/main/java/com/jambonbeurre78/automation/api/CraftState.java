package com.jambonbeurre78.automation.api;

/** State of an autocraft request of a machine. {@link #code} is the value sent on the NET card (bits 16..18 of the status word). */
public enum CraftState {
    IDLE(0), CALCULATING(1), CRAFTING(2), MISSING(3), DONE(4),
    /** No free / big enough crafting CPU: ask again later. */
    BUSY(5),
    /** The machine is not on a network, or the item has no pattern. */
    ERROR(6);

    public final int code;

    CraftState(int code) { this.code = code; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }
}
