package com.jambonbeurre78.automation.net.bus;

import net.minecraft.util.StringRepresentable;

/** What the middle of a cable block looks like: a straight run (no hub, like AE2) or a junction hub. */
public enum CableShape implements StringRepresentable {
    JUNCTION, X, Y, Z;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
