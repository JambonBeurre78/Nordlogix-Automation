package com.jambonbeurre78.automation.sensor;

/**
 * One channel of a high speed counter (HSC), without any Minecraft world: a DINT count that follows the encoder pulses while the
 * channel is enabled, with reset, preset (load on a rising edge) and two compare bits. {@link ShaftTracker} turns a shaft speed into
 * the pulses. Words of the slot on the network card: control word, preset value; status word, speed (rpm), count.
 */
public final class HscLogic {
    // ---- control word
    public static final int C_ENABLE = 1, C_RESET = 2, C_PRESET = 4, C_INVERT = 8;
    // ---- status word
    public static final int S_ENABLED = 1, S_EQ = 2, S_GE = 4, S_UP = 8, S_DOWN = 16, S_OVERFLOW = 32, S_CARD = 64;
    /** The count travels in a float word: this is the largest value it holds exactly. It wraps to the other end past it. */
    public static final long LIMIT = 16_777_215L;
    /** Ticks the speed is averaged over. */
    public static final int WINDOW = 10;

    public long count;
    public boolean overflow;
    private boolean presetPrev;
    private int dir;
    private final long[] recent = new long[WINDOW];
    private int at;

    /**
     * One tick. delta = signed pulses since the last tick; standalone = no PLC drives the channel (it just counts); cmp = compare value.
     * Returns the status word.
     */
    public int step(int ctrl, long presetValue, long cmp, long delta, boolean standalone) {
        boolean enabled = standalone || (ctrl & C_ENABLE) != 0;
        if ((ctrl & C_INVERT) != 0) delta = -delta;
        recent[at] = delta;
        at = (at + 1) % WINDOW;
        boolean preset = (ctrl & C_PRESET) != 0;
        if ((ctrl & C_RESET) != 0) {
            count = 0;
            overflow = false;
        } else if (preset && !presetPrev) {
            count = clamp(presetValue);
            overflow = false;
        } else if (enabled && delta != 0) {
            long n = count + delta;
            if (n > LIMIT) {
                n -= 2 * LIMIT + 1;
                overflow = true;
            } else if (n < -LIMIT) {
                n += 2 * LIMIT + 1;
                overflow = true;
            }
            count = n;
        }
        presetPrev = preset;
        dir = enabled ? Long.signum(delta) : 0;
        int s = S_CARD;
        if (enabled) s |= S_ENABLED;
        if (count == cmp) s |= S_EQ;
        if (count >= cmp) s |= S_GE;
        if (dir > 0) s |= S_UP;
        if (dir < 0) s |= S_DOWN;
        if (overflow) s |= S_OVERFLOW;
        return s;
    }

    public static long clamp(long v) { return Math.max(-LIMIT, Math.min(LIMIT, v)); }

    /** Speed in revolutions per minute, averaged over the last {@link #WINDOW} ticks (counts per revolution = ppr). */
    public double rpm(int ppr) {
        long sum = 0;
        for (long d : recent) sum += d;
        return sum * (1200.0 / WINDOW) / Math.max(1, ppr);
    }
}
