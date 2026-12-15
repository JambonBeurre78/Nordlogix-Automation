package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;

import javax.annotation.Nullable;

/** A casing or port block of a machining multiblock: it remembers the controller it belongs to. */
public interface MbPart {
    @Nullable
    BlockPos controllerPos();

    void setController(@Nullable BlockPos pos);
}
