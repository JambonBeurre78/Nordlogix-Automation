package com.jambonbeurre78.automation.drive;

import net.minecraft.world.level.block.Block;

/** A braking resistor: put it against a drive set to "braking resistor" and short deceleration ramps no longer trip it (the resistor heats up, see the drive's page). */
public class BrakeResistorBlock extends Block {
    public BrakeResistorBlock(Properties p) {
        super(p);
    }
}
