package com.jambonbeurre78.automation.net.lan;

import javax.annotation.Nullable;

/** An IPv4 style address of a device of the Nordlogix network (level 1: no mask, no gateway: one flat address space). */
public record Ip4(int v) implements Comparable<Ip4> {
    /** Auto-assigned addresses come from 10.77.0.1 .. 10.77.255.254 (256 x 254 addresses) (the host byte is never 0 or 255). */
    public static final int POOL_BASE = (10 << 24) | (77 << 16);
    public static final int POOL_SIZE = 256 * 254;

    /** "a.b.c.d" (strict: four decimal numbers 0..255, no sign, no blank), or null. Only usable host addresses are accepted. */
    @Nullable
    public static Ip4 parse(@Nullable String s) {
        if (s == null) return null;
        String[] p = s.trim().split("\\.", -1);
        if (p.length != 4) return null;
        int v = 0;
        for (String q : p) {
            if (q.isEmpty() || q.length() > 3) return null;
            for (int i = 0; i < q.length(); i++) if (q.charAt(i) < '0' || q.charAt(i) > '9') return null;
            int n = Integer.parseInt(q);
            if (n > 255) return null;
            v = v << 8 | n;
        }
        Ip4 ip = new Ip4(v);
        return ip.usable() ? ip : null;
    }

    /** A unicast host address: first byte 1..223 (not 127 loopback), last byte 1..254. */
    public boolean usable() {
        int a = v >>> 24, d = v & 255;
        return a >= 1 && a <= 223 && a != 127 && d >= 1 && d <= 254;
    }

    /** The n-th address of the automatic pool (0 based), or null beyond it. */
    @Nullable
    public static Ip4 pool(int n) {
        if (n < 0 || n >= POOL_SIZE) return null;
        return new Ip4(POOL_BASE | (n / 254) << 8 | (n % 254 + 1));
    }

    /** "IP_10_77_0_3": the way a program writes an address in front of a tag (PLC names cannot hold dots). */
    @Nullable
    public static Ip4 parseUnit(String unit) {
        if (unit == null || !unit.toUpperCase(java.util.Locale.ROOT).startsWith("IP_")) return null;
        return parse(unit.substring(3).replace('_', '.'));
    }

    public String unit() {
        return "IP_" + toString().replace('.', '_');
    }

    @Override
    public String toString() {
        return (v >>> 24) + "." + (v >> 16 & 255) + "." + (v >> 8 & 255) + "." + (v & 255);
    }

    @Override
    public int compareTo(Ip4 o) {
        return Integer.compareUnsigned(v, o.v);
    }
}
