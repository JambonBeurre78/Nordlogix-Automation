package com.jambonbeurre78.automation.cabinet;

import com.jambonbeurre78.automation.Automation;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * One section of a control cabinet: 1 block wide, 2 high, placed like a door. Sections side by side with the same facing
 * are bayed into one cabinet (up to {@link #MAX_SECTIONS}): LEFT / RIGHT (seen from the front) say a section has a
 * neighbour there, which hides the wall between them. Each section carries 8 rack slots; the leftmost section is the
 * head that runs the controller. Right click opens every door of the cabinet and its rack screen.
 */
public class CabinetSectionBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final int MAX_SECTIONS = 8;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final MapCodec<CabinetSectionBlock> CODEC = simpleCodec(CabinetSectionBlock::new);

    public CabinetSectionBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER)
                .setValue(OPEN, false).setValue(LEFT, false).setValue(RIGHT, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, HALF, OPEN, LEFT, RIGHT);
    }

    /** The viewer's left, seen from the front of a cabinet facing `facing`. */
    public static Direction left(Direction facing) { return facing.getClockWise(); }

    public static Direction right(Direction facing) { return facing.getCounterClockWise(); }

    public static BlockPos lower(BlockPos pos, BlockState s) {
        return s.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    protected boolean joins(BlockState self, BlockState other) {
        return other.is(this) && other.getValue(FACING) == self.getValue(FACING) && other.getValue(HALF) == self.getValue(HALF);
    }

    /** The family of the PLCs this block builds: cards of another family are refused by its racks. */
    public Family family() { return Family.NORDLOGIX; }

    protected BlockState connect(BlockState s, LevelReader level, BlockPos pos) {
        Direction f = s.getValue(FACING);
        return s.setValue(LEFT, joins(s, level.getBlockState(pos.relative(left(f)))))
                .setValue(RIGHT, joins(s, level.getBlockState(pos.relative(right(f)))));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(ctx)) return null;
        BlockState s = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        return connect(s, level, pos);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        BlockState up = state.setValue(HALF, DoubleBlockHalf.UPPER);
        level.setBlock(pos.above(), connect(up, level, pos.above()), Block.UPDATE_ALL);
        if (!level.isClientSide && placer instanceof Player pl) {
            SectionBlockEntity own = SectionBlockEntity.headOf(level, pos);
            if (own != null) own.claim(pl);
        }
        // a cabinet renamed in an anvil names its PLC
        if (!level.isClientSide && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            SectionBlockEntity head = SectionBlockEntity.headOf(level, pos);
            if (head != null) head.setPlcName(stack.getHoverName().getString());
        }
    }

    /** A renamed name tag names the PLC (the tag is kept). */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide) {
                SectionBlockEntity head = SectionBlockEntity.headOf(level, lower(pos, state));
                if (head != null) {
                    head.setPlcName(stack.getHoverName().getString());
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mcautomation.plc_named", head.customName()), true);
                }
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        DoubleBlockHalf half = s.getValue(HALF);
        // the two halves stand and fall together, like a door
        if (dir.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (dir == Direction.UP)) {
            if (!other.is(this) || other.getValue(HALF) == half) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            return s.setValue(OPEN, other.getValue(OPEN));
        }
        Direction f = s.getValue(FACING);
        if (dir == left(f)) return s.setValue(LEFT, joins(s, other));
        if (dir == right(f)) return s.setValue(RIGHT, joins(s, other));
        return s;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // creative: no drop from the lower half when the upper one is broken
        if (!level.isClientSide && player.isCreative() && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = pos.below();
            BlockState bs = level.getBlockState(below);
            if (bs.is(this) && bs.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.setBlock(below, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, below, Block.getId(bs));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SectionBlockEntity be) {
            for (int i = 0; i < be.slots.getSlots(); i++) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), be.slots.getStackInSlot(i));
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        SectionBlockEntity head = SectionBlockEntity.headOf(level, lower(pos, state));
        if (head != null) head.openRack(player);
        return InteractionResult.CONSUME;
    }

    /** Opens or closes every door of the cabinet whose sections are given. */
    public static void setOpen(Level level, java.util.List<BlockPos> sections, boolean open) {
        boolean changed = false;
        for (BlockPos p : sections) {
            Block own = level.getBlockState(p).getBlock();
            for (BlockPos q : new BlockPos[]{p, p.above()}) {
                BlockState s = level.getBlockState(q);
                if (s.getBlock() == own && own instanceof CabinetSectionBlock && s.getValue(OPEN) != open) {
                    level.setBlock(q, s.setValue(OPEN, open), Block.UPDATE_CLIENTS);
                    changed = true;
                }
            }
        }
        if (changed && !sections.isEmpty())
            level.playSound(null, sections.get(0).above(), open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.8f, 1.05f);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER || level.getBlockState(pos.below()).is(this);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new SectionBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.SECTION_BE.get()) return null;
        return (l, p, s, be) -> ((SectionBlockEntity) be).serverTick();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return false;
    }
}
