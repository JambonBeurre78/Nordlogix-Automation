package com.jambonbeurre78.automation.net;

import net.minecraft.world.level.block.entity.BlockEntity;

/** A block entity that has an address on the network: the PLC cabinet (its head section) and the patch cabinet (its lower half). */
public interface NetDevice {
    NetIdentity netIdentity();

    /** "plc" or "patch". */
    String netKind();

    /** The name shown in the network page. */
    String netName();

    /** Whether the other block entity is a part of this same device (the other sections of a cabinet, the other half of a patch cabinet). */
    boolean sameDevice(BlockEntity other);

    /** The identity was changed (new id, address): save it, and copy it to the other parts of the device. */
    void netChanged();

    /** The device state shown in the page: "run", "stop", "fault", "up", "down". */
    String netState();

    /** Where the device is (a cabinet: its head section; a patch cabinet: its lower half). */
    net.minecraft.core.BlockPos netPos();

    /** The BlockEntity itself. */
    default BlockEntity be() { return (BlockEntity) this; }
}
