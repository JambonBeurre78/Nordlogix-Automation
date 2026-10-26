package com.jambonbeurre78.automation.electrotech;

import net.minecraft.world.item.Item;

/** A length of wire (one wire of the wiring tool), in the colours of real panels: blue control, red and black power, green-yellow earth. */
public class WireItem extends Item {
    public final int color;

    public WireItem(Properties p, int color) {
        super(p);
        this.color = color;
    }
}
