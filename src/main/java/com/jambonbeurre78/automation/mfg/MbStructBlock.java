package com.jambonbeurre78.automation.mfg;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A structure block of the new machine layouts (casings, frame column, pipes, coils, glass, ...): it only needs to know whether it is part of a formed
 * machine, so it has the machine property alone (a handful of block states instead of thousands).
 */
public class MbStructBlock extends MbPartBlock {
    public MbStructBlock(Properties p, String type) {
        super(p, type);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(MACHINE);
    }

    @Override
    protected BlockState initialState() {
        return stateDefinition.any().setValue(MACHINE, 0);
    }
}
