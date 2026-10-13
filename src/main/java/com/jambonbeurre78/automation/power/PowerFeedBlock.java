package com.jambonbeurre78.automation.power;

import com.jambonbeurre78.automation.Automation;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import javax.annotation.Nullable;

/** Creative only: endless energy. Gives FE to every neighbour that takes it (cables, motors...) and to cables that pull. */
public class PowerFeedBlock extends BaseEntityBlock {
    public static final int PER_SIDE = 1_000_000;

    public PowerFeedBlock(Properties p) {
        super(p);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(PowerFeedBlock::new);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.POWER_FEED_BE.get()) return null;
        return (l, p, s, be) -> ((Entity) be).serverTick();
    }

    public static class Entity extends BlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(Automation.POWER_FEED_BE.get(), pos, state);
        }

        void serverTick() {
            if (level == null) return;
            for (Direction d : Direction.values()) {
                BlockPos n = worldPosition.relative(d);
                if (!level.hasChunkAt(n)) continue;
                IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, n, d.getOpposite());
                if (e != null && e.canReceive()) e.receiveEnergy(PER_SIDE, false);
            }
        }
    }
}
