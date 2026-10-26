package com.jambonbeurre78.automation.io;

/**
 * How an analog module maps the redstone strength 0..15 to the PLC value: RAW (as it is), PERCENT (0..100) or RANGE
 * (lo..hi, engineering units). Output is the inverse, clamped and rounded. No Minecraft here (unit tests).
 */
public final class AnalogScale {
    private AnalogScale() {}

    public static final int RAW = 0, PERCENT = 1, RANGE = 2;

    public static float in(int mode, float lo, float hi, int power) {
        float p = Math.max(0, Math.min(15, power));
        return switch (mode) {
            case PERCENT -> p * 100f / 15f;
            case RANGE -> lo + p * (hi - lo) / 15f;
            default -> p;
        };
    }

    public static int out(int mode, float lo, float hi, float v) {
        if (!Float.isFinite(v)) return 0;
        float f = switch (mode) {
            case PERCENT -> v * 15f / 100f;
            case RANGE -> hi == lo ? 0f : (v - lo) * 15f / (hi - lo);
            default -> v;
        };
        return Math.max(0, Math.min(15, Math.round(f)));
    }
}
