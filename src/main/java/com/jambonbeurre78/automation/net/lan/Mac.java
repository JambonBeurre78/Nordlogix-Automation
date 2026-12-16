package com.jambonbeurre78.automation.net.lan;

import java.util.UUID;

/** The hardware address of a device: 48 bits derived from its persistent id, so it never changes (locally administered unicast, like a virtual NIC). */
public final class Mac {
    private Mac() {}

    public static long of(UUID id) {
        long x = id.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ id.getLeastSignificantBits();
        x ^= x >>> 29;
        x &= 0xFFFFFFFFFFFFL;
        // first byte: bit 1 set (locally administered), bit 0 clear (unicast)
        return x & ~(0x01L << 40) | (0x02L << 40);
    }

    public static String format(long mac) {
        StringBuilder b = new StringBuilder(17);
        for (int i = 5; i >= 0; i--) {
            if (i < 5) b.append(':');
            b.append(String.format("%02X", mac >> (8 * i) & 255));
        }
        return b.toString();
    }

    public static String format(UUID id) {
        return format(of(id));
    }
}
