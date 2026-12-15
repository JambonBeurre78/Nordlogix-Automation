package com.jambonbeurre78.automation.mfg;

import net.minecraft.world.item.Item;

/** A wearing tool of a machine (turning insert, end mill, lens, nozzle, die): put in the tool slot, it loses durability per finished part. */
public class MachineToolItem extends Item {
    public MachineToolItem(int durability) {
        super(new Item.Properties().durability(durability));
    }
}
