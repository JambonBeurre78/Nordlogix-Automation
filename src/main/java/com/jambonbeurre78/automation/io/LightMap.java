package com.jambonbeurre78.automation.io;

/**
 * How the wireless light controller maps its 8 outputs: group g takes the PLC outputs Q(8g)..Q(8g+7), bank b sends them to
 * the light channels 8b+1..8b+8 of Mekanism Diesel Generators (channel 0 there = no channel). Plain Java, unit tested.
 */
public final class LightMap {
    private LightMap() {}

    public static final int OUTPUTS = 8, GROUPS = 4, BANKS = 8;

    /** PLC output bit of the controller's k-th output. */
    public static int output(int group, int k) {
        return group * OUTPUTS + k;
    }

    /** MDG light channel of the controller's k-th output. */
    public static int channel(int bank, int k) {
        return bank * OUTPUTS + k + 1;
    }

    /** "Q8..Q15 > light channels 9..16". */
    public static String[] describe(int group, int bank) {
        return new String[]{"Q" + output(group, 0) + "..Q" + output(group, OUTPUTS - 1), channel(bank, 0) + ".." + channel(bank, OUTPUTS - 1)};
    }
}
