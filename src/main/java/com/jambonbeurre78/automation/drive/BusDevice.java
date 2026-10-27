package com.jambonbeurre78.automation.drive;

import net.minecraft.core.BlockPos;

/**
 * A device the network card serves cyclically: a drive or a robot. It takes the slot of its device number (shared numbering, so
 * both kinds coexist on one card): two words out of the PLC (%QW) and three words back (%IW).
 */
public interface BusDevice {
    BlockPos getBlockPos();

    boolean isRemoved();

    /** The configured device number 1..8, 0 = the next free slot. */
    int busAddress();

    /** The two %QW words of the slot, written by the card each PLC scan (zeros while the PLC is stopped or faulted). */
    void busWrite(int word0, int word1);

    /** The %IW words of the slot (i = 0..2). */
    int busWord(int i);
}
