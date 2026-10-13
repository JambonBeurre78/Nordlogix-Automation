package com.jambonbeurre78.automation.compat;

import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Create only (loaded when Create is present): writes a speed into the speed setting of the blocks around. */
public final class CreateSpeed {
    private CreateSpeed() {}

    public static void set(Level level, BlockPos pos, int rpm) {
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (!level.hasChunkAt(n)) continue;
            ScrollValueBehaviour v = BlockEntityBehaviour.get(level, n, ScrollValueBehaviour.TYPE);
            if (v != null && v.getValue() != rpm) v.setValue(rpm);
        }
    }
}
