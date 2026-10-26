package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import net.minecraft.world.item.Item;

/** A device for a wiring cabinet: right click a free place of the plate (door open) with it. */
public class ComponentItem extends Item {
    public final ComponentType type;

    public ComponentItem(Properties p, ComponentType type) {
        super(p);
        this.type = type;
    }
}
