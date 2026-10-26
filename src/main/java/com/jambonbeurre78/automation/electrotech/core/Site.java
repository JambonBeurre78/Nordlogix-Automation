package com.jambonbeurre78.automation.electrotech.core;

import javax.annotation.Nullable;
import java.util.List;

/** A place that holds devices and wire ends (a cabinet): what the solver needs of it, so it runs without a level in tests. */
public interface Site {
    long id();

    List<Comp> comps();

    List<Wire> wires();

    /** FE stored here (it feeds the supplies and the mains infeed). */
    int energy();

    /** Takes up to max FE out of the store, returns what it took. */
    int extract(int max);

    /** Offers up to max FE out of the motor output `comp` (to the faces set to FE out), returns what was taken. */
    int push(int comp, int max);

    /** The control cable networks a cable gland strip is plugged in (ids; strips of cabinets on the same network share their cores). */
    default long[] coreNets(int comp) { return new long[0]; }

    /** Faces set to redstone in: {device, terminal, strength 0..15} of each one: 24 V on the terminal from strength 1, and the strength as analog level. */
    default int[][] redstoneIn() { return new int[0][]; }

    /** Faces set to redstone out: {face, device, terminal}. */
    default int[][] redstoneOutTargets() { return new int[0][]; }

    /** Sets the redstone power given out on a face (a Face ordinal). */
    default void redstoneOut(int face, boolean on) {}

    /** What a motor next to this site's motor outputs reports: {rpm, winding degC, tripped 0/1}, or null (no readable motor). */
    @Nullable
    default float[] senseMotor() { return null; }

    /** The PLC of the rack modules of this site, or null. */
    @Nullable
    PlcPort plc();
}
