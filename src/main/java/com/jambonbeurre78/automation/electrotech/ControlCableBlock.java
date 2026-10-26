package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The multicore control cable: eight cores run through it, the same ones from end to end. It joins other control cables and the
 * top or bottom (gland plate) of a wiring cabinet; core k of every cabinet on the same cable is one wire (see the cable gland strip).
 */
public class ControlCableBlock extends CableBlock {
    public ControlCableBlock(Properties p) {
        super(p, 3);
    }

    @Override
    protected boolean joins(Level level, BlockPos pos, Direction d) {
        BlockPos np = pos.relative(d);
        if (!level.hasChunkAt(np)) return false;
        BlockState s = level.getBlockState(np);
        if (s.getBlock() instanceof ControlCableBlock) return true;
        Object[] f = CabinetBlockEntity.faceOf(level, np, d.getOpposite());
        return f != null && ((CabinetBlockEntity) f[0]).mode((Face) f[1]) == FaceMode.CONTROL;
    }
}
