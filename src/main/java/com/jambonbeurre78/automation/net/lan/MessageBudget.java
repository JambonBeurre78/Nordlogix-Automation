package com.jambonbeurre78.automation.net.lan;

/** At most `limit` network messages per game tick (anti-lag): the ones that do not fit wait for the next tick. */
public final class MessageBudget {
    private int limit;
    private long tick = Long.MIN_VALUE;
    private int used, refused;
    private long total;

    public MessageBudget(int limit) {
        this.limit = Math.max(1, limit);
    }

    public void setLimit(int limit) {
        this.limit = Math.max(1, limit);
    }

    public int limit() { return limit; }

    /** Takes one message for this tick; false when the tick is full. */
    public boolean take(long now) {
        if (now != tick) {
            tick = now;
            used = 0;
        }
        if (used >= limit) {
            refused++;
            return false;
        }
        used++;
        total++;
        return true;
    }

    public int usedThisTick(long now) { return now == tick ? used : 0; }

    /** Messages that had to wait since the start (for diagnostics and tests). */
    public int refused() { return refused; }

    public long total() { return total; }
}
