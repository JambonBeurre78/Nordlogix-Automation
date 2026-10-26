package com.jambonbeurre78.automation.electrotech.core;

/**
 * Every device that can sit in a wiring cabinet. A device covers w cells (2 px each) of h levels (6 px each) of the
 * mounting plate; its terminals are points (u, v in px from its lower left corner) the wiring tool can click.
 * The sizes and terminal points are mirrored in tools/gen_electrotech.py (components.json); a unit test keeps them in step.
 */
public enum ComponentType {
    TERMINAL("terminal", Kind.TERMINAL, 1, 1, 1, false, t("1", 1, 5, "2", 1, 1)),
    FUSE("fuse", Kind.FUSE, 1, 1, 2, false, t("1", 1, 5, "2", 1, 1)),
    PSU24("psu24", Kind.PSU, 4, 1, 2, false, t("L+", 2, 1, "M", 6, 1)),
    MAINS("mains", Kind.MAINS, 5, 1, 1, false, t("L1", 1.5f, 1, "L2", 4, 1, "L3", 6.5f, 1, "PE", 9, 1)),
    MOTOR("motor", Kind.MOTOR, 5, 1, 1, false, t("U", 1.5f, 1, "V", 4, 1, "W", 6.5f, 1, "PE", 9, 1)),
    MOTOR6("motor6", Kind.MOTOR6, 6, 1, 1, false, t("U1", 2, 1, "V1", 6, 1, "W1", 10, 1, "W2", 2, 5, "U2", 6, 5, "V2", 10, 5)),
    CORES("cores", Kind.CORES, 4, 1, 1, false, t("1", 1, 5, "2", 3, 5, "3", 5, 5, "4", 7, 5, "5", 1, 1, "6", 3, 1, "7", 5, 1, "8", 7, 1)),
    PB_START("pb_start", Kind.PB_NO, 3, 1, 2, true, t("13", 1.5f, 1, "14", 4.5f, 1)),
    PB_STOP("pb_stop", Kind.PB_NC, 3, 1, 2, true, t("11", 1.5f, 1, "12", 4.5f, 1)),
    ESTOP("estop", Kind.ESTOP, 3, 1, 2, true, t("11", 1.5f, 1, "12", 4.5f, 1)),
    SEL2("sel2", Kind.SEL2, 3, 1, 2, true, t("13", 1.5f, 1, "14", 4.5f, 1)),
    SEL3("sel3", Kind.SEL3, 3, 1, 3, true, t("13", 1.5f, 5, "14", 4.5f, 5, "23", 1.5f, 1, "24", 4.5f, 1)),
    KEY("key", Kind.KEY, 3, 1, 2, true, t("13", 1.5f, 1, "14", 4.5f, 1)),
    LAMP_RED("lamp_red", Kind.LAMP, 3, 1, 2, true, t("X1", 1.5f, 1, "X2", 4.5f, 1)),
    LAMP_GREEN("lamp_green", Kind.LAMP, 3, 1, 2, true, t("X1", 1.5f, 1, "X2", 4.5f, 1)),
    LAMP_YELLOW("lamp_yellow", Kind.LAMP, 3, 1, 2, true, t("X1", 1.5f, 1, "X2", 4.5f, 1)),
    LAMP_WHITE("lamp_white", Kind.LAMP, 3, 1, 2, true, t("X1", 1.5f, 1, "X2", 4.5f, 1)),
    LAMP_BLUE("lamp_blue", Kind.LAMP, 3, 1, 2, true, t("X1", 1.5f, 1, "X2", 4.5f, 1)),
    RELAY("relay", Kind.RELAY, 4, 1, 2, false,
            t("A1", 1, 5, "12", 3, 5, "11", 5, 5, "14", 7, 5, "A2", 1, 1, "22", 3, 1, "21", 5, 1, "24", 7, 1)),
    CONTACTOR("contactor", Kind.CONTACTOR, 4, 2, 2, false,
            t("L1", 1, 11, "L2", 4, 11, "L3", 7, 11, "T1", 1, 1, "T2", 4, 1, "T3", 7, 1,
                    "A1", 1, 8, "A2", 1, 4, "13", 4, 8, "14", 4, 4, "21", 7, 8, "22", 7, 4)),
    OVERLOAD("overload", Kind.OVERLOAD, 4, 2, 2, false,
            t("L1", 1, 11, "L2", 4, 11, "L3", 7, 11, "T1", 1, 1, "T2", 4, 1, "T3", 7, 1,
                    "95", 1, 8, "96", 1, 4, "97", 7, 8, "98", 7, 4)),
    MCB("mcb", Kind.MCB, 4, 2, 3, false,
            t("L1", 1, 11, "L2", 4, 11, "L3", 7, 11, "T1", 1, 1, "T2", 4, 1, "T3", 7, 1)),
    TIMER("timer", Kind.TIMER, 4, 1, 2, false, t("A1", 1, 5, "16", 3, 5, "15", 5, 5, "18", 7, 5, "A2", 1, 1)),
    POT("pot", Kind.POT, 3, 1, 1, true, t("+", 1, 1, "W", 3, 1, "-", 5, 1)),
    // the Nordlogix rack modules (their own items), wired by hand inside the cabinet: terminal names are filled in by the card number
    PLC_PSU("plc_psu", Kind.PSU, 4, 1, 2, false, t("L+", 2, 1, "M", 6, 1), "psu"),
    PLC_CPU("plc_cpu", Kind.CPU, 4, 1, 2, false, t("L+", 2, 1, "M", 6, 1), "cpu"),
    PLC_DI8("plc_di8", Kind.DI, 6, 2, 1, false,
            t("1M", 1, 10, "I0", 3.5f, 10, "I1", 6, 10, "I2", 8.5f, 10, "I3", 11, 10, "I4", 1.5f, 2, "I5", 4.5f, 2, "I6", 7.5f, 2, "I7", 10.5f, 2), "di8"),
    PLC_DO8("plc_do8", Kind.DQ, 6, 2, 1, false,
            t("2L+", 1, 10, "2M", 3.5f, 10, "Q0", 6, 10, "Q1", 8.5f, 10, "Q2", 11, 10, "Q3", 1, 2, "Q4", 3.5f, 2, "Q5", 6, 2, "Q6", 8.5f, 2, "Q7", 11, 2), "do8"),
    PLC_AI4("plc_ai4", Kind.AI, 6, 1, 1, false,
            t("0+", 1.5f, 5, "1+", 4.5f, 5, "2+", 7.5f, 5, "3+", 10.5f, 5, "0-", 1.5f, 1, "1-", 4.5f, 1, "2-", 7.5f, 1, "3-", 10.5f, 1), "ai4"),
    PLC_AQ4("plc_aq4", Kind.AQ, 6, 1, 1, false,
            t("0+", 1.5f, 5, "1+", 4.5f, 5, "2+", 7.5f, 5, "3+", 10.5f, 5, "0-", 1.5f, 1, "1-", 4.5f, 1, "2-", 7.5f, 1, "3-", 10.5f, 1), "aq4");

    /** What a device does; the solver switches on it. */
    public enum Kind { TERMINAL, FUSE, PSU, MAINS, MOTOR, MOTOR6, CORES, PB_NO, PB_NC, ESTOP, SEL2, SEL3, KEY, LAMP, RELAY, CONTACTOR, OVERLOAD, MCB, TIMER, POT,
        CPU, DI, DQ, AI, AQ }

    /** A terminal point. */
    public record Term(String name, float u, float v) {}

    public final String id;
    public final Kind kind;
    public final int w, h, states;
    /** Mounted on the front panel (door): an operator you can press with the door closed. */
    public final boolean panel;
    public final Term[] terms;
    /** The id of the Nordlogix rack module this is (its item), or null for the devices of this module. */
    public final String rack;

    ComponentType(String id, Kind kind, int w, int h, int states, boolean panel, Term[] terms) {
        this(id, kind, w, h, states, panel, terms, null);
    }

    ComponentType(String id, Kind kind, int w, int h, int states, boolean panel, Term[] terms, String rack) {
        this.id = id;
        this.kind = kind;
        this.w = w;
        this.h = h;
        this.states = states;
        this.panel = panel;
        this.terms = terms;
        this.rack = rack;
    }

    private static Term[] t(Object... a) {
        Term[] out = new Term[a.length / 3];
        for (int i = 0; i < out.length; i++)
            out[i] = new Term((String) a[3 * i], ((Number) a[3 * i + 1]).floatValue(), ((Number) a[3 * i + 2]).floatValue());
        return out;
    }

    public boolean isRack() { return rack != null; }

    /** The index of the terminal called name, or -1. */
    public int index(String name) {
        for (int i = 0; i < terms.length; i++) if (terms[i].name.equals(name)) return i;
        return -1;
    }

    public static ComponentType byId(String id) {
        for (ComponentType t : values()) if (t.id.equals(id)) return t;
        return null;
    }

    /** Whether the device draws a coil / lamp between two terminals (the solver tells when it is energised). */
    public boolean hasCoil() {
        return kind == Kind.RELAY || kind == Kind.CONTACTOR || kind == Kind.TIMER || kind == Kind.LAMP;
    }
}
