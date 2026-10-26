package com.jambonbeurre78.automation.electrotech;

/** What an outer face of a cabinet is wired to inside. The colour is the one of the overlay and the screen. */
public enum FaceMode {
    /** Nothing: the face is a wall. */
    NONE(0x707070),
    /** FE comes in here into the cabinet's buffer (the mains infeed and the supplies draw from it). */
    FE_IN(0xE04848),
    /** The motor outputs push FE out through this face (target: one motor output, or all). */
    FE_OUT(0x4878F0),
    /** A multicore control cable enters here: core k meets terminal k of the cable gland strip (target: one strip, or all). */
    CONTROL(0x40C060),
    /** Redstone power on this face puts 24 V on a terminal (target device and terminal) and its strength 0-15 as the analog level of that net (a speed setpoint for a drive, later). */
    RS_IN(0xE0B030),
    /** A terminal that is on 24 V gives redstone power 15 on this face (target device and terminal). */
    RS_OUT(0xC050D0);

    public final int color;

    FaceMode(int color) {
        this.color = color;
    }

    public boolean needsTerminal() {
        return this == RS_IN || this == RS_OUT;
    }

    public FaceMode next(int by) {
        return values()[Math.floorMod(ordinal() + by, values().length)];
    }
}
