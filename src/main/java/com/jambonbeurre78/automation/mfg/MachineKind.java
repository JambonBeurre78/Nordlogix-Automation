package com.jambonbeurre78.automation.mfg;

import java.util.Locale;

/** The part-making machines. One block entity class serves all of them; they differ by their recipes (type mcautomation:machining), tool and unit. */
public enum MachineKind {
    LATHE("cnc_lathe", "rpm"),
    MILL("cnc_mill", "rpm"),
    LASER("laser_cutter", "W"),
    FDM("fdm_printer", "C"),
    SLS("sls_printer", "W"),
    BRAKE("press_brake", "t"),
    WIRE("wire_drawer", "m/min"),
    INJECT("injection_press", "C"),
    PRESS("pcb_press", "C"),
    REFLOW("reflow_oven", "C");

    public final String blockId;
    /** What the process value of the machine means (shown in the GUI and sent to the PLC). */
    public final String unit;

    MachineKind(String blockId, String unit) {
        this.blockId = blockId;
        this.unit = unit;
    }

    /** The id used in recipes ("machine": "lathe"). */
    public String id() { return name().toLowerCase(Locale.ROOT); }

    public static MachineKind byId(String id) {
        for (MachineKind k : values()) if (k.id().equals(id)) return k;
        return null;
    }
}
