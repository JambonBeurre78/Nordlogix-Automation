package com.jambonbeurre78.automation.sensor;

/**
 * The position of a shaft, integrated from its speed: the encoders and the angle sensor read the speed of the Create shaft (or MDG
 * motor) they sit on and keep its angle, like an incremental encoder that counts from where it was powered. Counts, not degrees:
 * a full turn is `ppr` counts.
 */
public final class ShaftTracker {
    /** Continuous position in counts (negative when it turned backwards). */
    public double pos;

    public long counts() { return (long) Math.floor(pos); }

    /** One tick at rpm with ppr counts per revolution; returns the whole counts it moved. */
    public long advance(double rpm, int ppr) {
        long before = counts();
        pos += rpm / 1200.0 * ppr;
        return counts() - before;
    }

    /** Absolute angle 0..360 (exclusive), degrees. */
    public double degrees(int ppr) {
        double a = pos / Math.max(1, ppr) * 360.0;
        a %= 360.0;
        return a < 0 ? a + 360.0 : a;
    }

    /** Position as a fraction of a turn 0..1. */
    public double turn(int ppr) { return degrees(ppr) / 360.0; }
}
