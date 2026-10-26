package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

import javax.annotation.Nullable;

/** The thin power cable: carries FE from a motor output (or any energy source) to a motor box, a motor or another cable. */
public class PowerCableBlock extends CableBlock implements EntityBlock {
    public PowerCableBlock(Properties p) {
        super(p, 4);
    }

    @Override
    protected boolean joins(Level level, BlockPos pos, Direction d) {
        BlockPos np = pos.relative(d);
        if (!level.hasChunkAt(np)) return false;
        if (level.getBlockState(np).getBlock() instanceof PowerCableBlock) return true;
        if (level.getBlockState(np).getBlock() instanceof CabinetBlock) {
            Object[] f = CabinetBlockEntity.faceOf(level, np, d.getOpposite());
            return f != null && (((CabinetBlockEntity) f[0]).mode((Face) f[1]) == FaceMode.FE_IN || ((CabinetBlockEntity) f[0]).mode((Face) f[1]) == FaceMode.FE_OUT);
        }
        return level.getCapability(Capabilities.EnergyStorage.BLOCK, np, d.getOpposite()) != null;
    }

    @Override
    protected void changed(Level level) {
        // FE only: no cabinet network changes
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PowerCableBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Electrotech.POWER_CABLE_BE.get()) return null;
        return (lv, p, st, be) -> ((PowerCableBlockEntity) be).tick();
    }
}
