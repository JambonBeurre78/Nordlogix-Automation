package com.jambonbeurre78.automation.electrotech;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * A wiring cabinet block. Big cabinets are several blocks (door-like): every block carries its place (dx to the right, dy up,
 * seen from the front) and only the lower left one, the origin, has the block entity; the others hand every click to it.
 */
public class CabinetBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final IntegerProperty DX = IntegerProperty.create("dx", 0, 1), DY = IntegerProperty.create("dy", 0, 1);
    public final CabinetKind kind;

    public CabinetBlock(Properties p, CabinetKind kind) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(DX, 0).setValue(DY, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new CabinetBlock(p, kind));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, OPEN, DX, DY);
    }

    // ---- the parts of a cabinet
    public static BlockPos originOf(BlockPos pos, BlockState s) {
        return pos.relative(Geometry.right(s.getValue(FACING)).getOpposite(), s.getValue(DX)).below(s.getValue(DY));
    }

    @Nullable
    public static CabinetBlockEntity originEntity(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState s) {
        BlockPos o = originOf(pos, s);
        return level.getBlockEntity(o) instanceof CabinetBlockEntity be ? be : null;
    }

    /** The position of the part (dx, dy) of the cabinet whose origin is `origin`. */
    public static BlockPos partPos(BlockPos origin, Direction facing, int dx, int dy) {
        return origin.relative(Geometry.right(facing), dx).above(dy);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction f = ctx.getHorizontalDirection().getOpposite();
        BlockPos o = ctx.getClickedPos();
        Level level = ctx.getLevel();
        for (int x = 0; x < kind.bw; x++)
            for (int y = 0; y < kind.bh; y++) {
                BlockPos p = partPos(o, f, x, y);
                if (p.getY() >= level.getMaxBuildHeight() || !level.getBlockState(p).canBeReplaced(ctx)) return null;
            }
        return defaultBlockState().setValue(FACING, f);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        Direction f = state.getValue(FACING);
        for (int x = 0; x < kind.bw; x++)
            for (int y = 0; y < kind.bh; y++)
                if (x != 0 || y != 0) level.setBlock(partPos(pos, f, x, y), state.setValue(DX, x).setValue(DY, y), Block.UPDATE_ALL);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            BlockPos o = originOf(pos, state);
            Direction f = state.getValue(FACING);
            if (pos.equals(o) && level.getBlockEntity(pos) instanceof CabinetBlockEntity be && !level.isClientSide) be.dropAll(level, pos);
            for (int x = 0; x < kind.bw; x++)
                for (int y = 0; y < kind.bh; y++) {
                    BlockPos p = partPos(o, f, x, y);
                    if (p.equals(pos)) continue;
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() == this && s.getValue(DX) == x && s.getValue(DY) == y && s.getValue(FACING) == f) {
                        // the origin carries the loot; a broken part takes the origin with it, drops included
                        if (p.equals(o) && !level.isClientSide) level.destroyBlock(p, true);
                        else level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                    }
                }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- shape: the cabinet sits against the back of its blocks
    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int d = kind.depth;
        return switch (s.getValue(FACING)) {
            case NORTH -> Shapes.box(0, 0, (16 - d) / 16.0, 1, 1, 1);
            case SOUTH -> Shapes.box(0, 0, 0, 1, 1, d / 16.0);
            case EAST -> Shapes.box(0, 0, 0, d / 16.0, 1, 1);
            default -> Shapes.box((16 - d) / 16.0, 0, 0, 1, 1, 1);
        };
    }

    // ---- redstone: a face set to redstone out gives power 15
    @Override
    protected boolean isSignalSource(BlockState s) {
        return true;
    }

    @Override
    protected int getSignal(BlockState s, BlockGetter level, BlockPos pos, Direction dir) {
        Face f = Face.of(s.getValue(FACING), dir.getOpposite());
        if (!f.outer(kind, s.getValue(DX), s.getValue(DY))) return 0;
        CabinetBlockEntity be = originEntity(level, pos, s);
        return be != null && be.rsOut(f) ? 15 : 0;
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level.isClientSide) return;
        CabinetBlockEntity be = originEntity(level, pos, s);
        if (be != null) be.markDirty();
        CabinetBlockEntity.bump();
    }

    // ---- clicks
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof ConfiguratorItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!Interact.handles(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        CabinetBlockEntity be = originEntity(level, pos, state);
        if (be != null) Interact.useItem(be, player, hand, stack);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        CabinetBlockEntity be = originEntity(level, pos, state);
        if (be != null) Interact.useEmpty(be, player);
        return InteractionResult.CONSUME;
    }

    // ---- block entity
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(DX) == 0 && state.getValue(DY) == 0 ? new CabinetBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Electrotech.CABINET_BE.get()) return null;
        return (lv, p, st, be) -> CabinetBlockEntity.serverTick(lv, p, st, (CabinetBlockEntity) be);
    }
}
