package com.jambonbeurre78.automation.electrotech.core;

/**
 * The seam to the Nordlogix PLC: the cabinet's cards hand their terminals' states in, the controller's scan gives the outputs back.
 * Implemented by electrotech.PlcBridge (the only class that knows the PLC), faked in unit tests.
 */
public interface PlcPort {
    /**
     * One scan. cpu = the CPU device (its stack holds the program), powered = its L+ / M are wired to a live supply.
     * in = the 32 digital inputs, iw = the 8 analog inputs; the results go to out (32 bits) and qw (8 words).
     * Returns whether the program runs.
     */
    boolean scan(Comp cpu, boolean powered, boolean[] in, float[] iw, boolean[] out, float[] qw);

    /** Cards that count: how many of each the controller takes (the extra ones stay dead). */
    int MAX_DI = 4, MAX_DQ = 4, MAX_AI = 2, MAX_AQ = 2;
}
