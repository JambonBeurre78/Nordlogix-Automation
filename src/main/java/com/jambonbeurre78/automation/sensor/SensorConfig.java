package com.jambonbeurre78.automation.sensor;

import net.minecraft.nbt.CompoundTag;

/** The parameters of a sensor or encoder (its page in NX Studio). */
public final class SensorConfig {
    public static final int MAX_PPR = 10_000, MAX_CMP = 16_000_000;

    public String name = "";
    /** Device number 1..8 on the cards (encoders, Hall counting); 0 = the next free slot (a Hall sensor then does not count). */
    public int address = 0;
    /** Detection range in blocks. */
    public int range = 1;
    /** Output inverted (normally closed contact, dark-on). */
    public boolean invert;
    /** Level / temperature switch point (% / degrees C), and whether the digital output is a low switch (on at or below the point). */
    public int limit = 80;
    public boolean low;
    /** Counts per revolution (an encoder), magnets per revolution (Hall on a shaft), counts per block (linear encoder). */
    public int ppr = 100;
    /** Compare value of the counter (compare bits and the redstone output of an encoder). */
    public int cmp = 0;
    /** Count the other way. */
    public boolean reverse;
    /** The servo drive (device number) this encoder is for; 0 = the nearest drive in servo mode. */
    public int link = 0;
    /** Angle offset (degrees) of an angle sensor. */
    public int zero = 0;

    public static SensorConfig defaults(SensorKind k) {
        SensorConfig c = new SensorConfig();
        c.range = k == SensorKind.PHOTO ? 4 : k == SensorKind.LIMIT || k.maxRange == 1 ? 1 : 2;
        if (k == SensorKind.LEVEL) c.limit = 90;
        if (k == SensorKind.TEMPERATURE) c.limit = 80;
        if (k == SensorKind.HALL) c.ppr = 1;
        if (k == SensorKind.LINEAR) c.ppr = 16;
        if (k == SensorKind.ANGLE) c.ppr = 360;
        return c;
    }

    public void clamp(SensorKind k) {
        if (name == null) name = "";
        name = name.length() > 24 ? name.substring(0, 24) : name;
        address = Math.max(0, Math.min(8, address));
        range = Math.max(1, Math.min(k.maxRange, range));
        limit = Math.max(-1000, Math.min(100_000, limit));
        ppr = Math.max(1, Math.min(MAX_PPR, ppr));
        cmp = Math.max(-MAX_CMP, Math.min(MAX_CMP, cmp));
        link = Math.max(0, Math.min(8, link));
        zero = Math.floorMod(zero, 360);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Name", name);
        t.putInt("Addr", address);
        t.putInt("Range", range);
        t.putBoolean("Inv", invert);
        t.putInt("Limit", limit);
        t.putBoolean("Low", low);
        t.putInt("Ppr", ppr);
        t.putInt("Cmp", cmp);
        t.putBoolean("Rev", reverse);
        t.putInt("Link", link);
        t.putInt("Zero", zero);
        return t;
    }

    public void load(SensorKind k, CompoundTag t) {
        SensorConfig d = defaults(k);
        name = t.contains("Name") ? t.getString("Name") : d.name;
        address = t.contains("Addr") ? t.getInt("Addr") : d.address;
        range = t.contains("Range") ? t.getInt("Range") : d.range;
        invert = t.contains("Inv") ? t.getBoolean("Inv") : d.invert;
        limit = t.contains("Limit") ? t.getInt("Limit") : d.limit;
        low = t.contains("Low") ? t.getBoolean("Low") : d.low;
        ppr = t.contains("Ppr") ? t.getInt("Ppr") : d.ppr;
        cmp = t.contains("Cmp") ? t.getInt("Cmp") : d.cmp;
        reverse = t.contains("Rev") ? t.getBoolean("Rev") : d.reverse;
        link = t.contains("Link") ? t.getInt("Link") : d.link;
        zero = t.contains("Zero") ? t.getInt("Zero") : d.zero;
        clamp(k);
    }
}
