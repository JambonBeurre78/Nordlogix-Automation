package com.jambonbeurre78.automation.cabinet;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Redwell RX chassis: ONE block with the 8 card slots on its front, a cover that lifts when the rack screen is open. It is a
 * one-block-high section (the cabinet property HALF stays LOWER): chassis side by side join like cabinet sections, each adds 8 slots.
 */
public class RedwellChassisBlock extends CabinetSectionBlock {
    public static final MapCodec<RedwellChassisBlock> CODEC = simpleCodec(RedwellChassisBlock::new);

    public RedwellChassisBlock(Properties p) {
        super(p);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public Family family() {
        return Family.REDWELL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return connect(defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player pl) {
            SectionBlockEntity own = SectionBlockEntity.headOf(level, pos);
            if (own != null) own.claim(pl);
        }
        if (!level.isClientSide && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            SectionBlockEntity head = SectionBlockEntity.headOf(level, pos);
            if (head != null) head.setPlcName(stack.getHoverName().getString());
        }
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        Direction f = s.getValue(FACING);
        if (dir == left(f)) return s.setValue(LEFT, joins(s, other));
        if (dir == right(f)) return s.setValue(RIGHT, joins(s, other));
        return s;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }
}
