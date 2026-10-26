package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;

/** Demo-only infinite FE source: it fills every energy buffer it touches (cabinet, drive, motor inlet) every other tick. */
public class DemoPowerBlock extends Block implements EntityBlock {
    public DemoPowerBlock(Properties p) {
        super(p);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.DEMO_POWER_BE.get()) return null;
        return (lv, pos, st, be) -> {
            if (lv.getGameTime() % 2 != 0) return;
            for (Direction d : Direction.values()) {
                BlockPos n = pos.relative(d);
                if (!lv.hasChunkAt(n)) continue;
                var cap = lv.getCapability(Capabilities.EnergyStorage.BLOCK, n, d.getOpposite());
                if (cap != null && cap.canReceive()) cap.receiveEnergy(1_000_000, false);
            }
        };
    }

    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(Automation.DEMO_POWER_BE.get(), pos, state);
        }
    }
}
