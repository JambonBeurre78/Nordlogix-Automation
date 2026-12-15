package com.jambonbeurre78.automation.mfg;

import java.util.Locale;

/** The part-making machines. One block entity class serves all of them; they differ by their recipes (type mcautomation:machining), tool and unit. */
public enum MachineKind {
    LATHE("cnc_lathe", "rpm"),
    MILL("cnc_mill", "rpm"),
    LASER("laser_cutter", "W"),
    FDM("fdm_printer", "C");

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
