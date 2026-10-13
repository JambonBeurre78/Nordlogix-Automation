package com.jambonbeurre78.automation.net.bus;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Wireless modem: plugged on a field cable, it joins the networks of the other modems on the same frequency (0..15)
 * within {@link #RANGE} blocks. Data only (I/O, drives, bus): power does not go through the air. Right click: next
 * frequency (sneak: previous).
 */
public class ModemBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final int RANGE = 128;
    public static final IntegerProperty FREQUENCY = IntegerProperty.create("frequency", 0, 15);
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 10, 13);
    private static final Map<Level, Set<BlockPos>> LOADED = Collections.synchronizedMap(new WeakHashMap<>());

    public ModemBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FREQUENCY, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(ModemBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, FREQUENCY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide) LOADED.computeIfAbsent(level, l -> Collections.synchronizedSet(new HashSet<>())).add(pos.immutable());
        BusNetwork.invalidate(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!newState.is(this)) {
            Set<BlockPos> s = LOADED.get(level);
            if (s != null) s.remove(pos);
        }
        BusNetwork.invalidate(level);
    }

    /** A modem loaded with the chunk (placed before the server started) registers itself on its first use. */
    public static void register(Level level, BlockPos pos) {
        LOADED.computeIfAbsent(level, l -> Collections.synchronizedSet(new HashSet<>())).add(pos.immutable());
    }

    /** The other loaded modems on the same frequency within range. */
    public static List<BlockPos> partners(Level level, BlockPos modem) {
        List<BlockPos> out = new ArrayList<>();
        BlockState s = level.getBlockState(modem);
        if (!(s.getBlock() instanceof ModemBlock)) return out;
        register(level, modem);
        int f = s.getValue(FREQUENCY);
        Set<BlockPos> all = LOADED.get(level);
        if (all == null) return out;
        synchronized (all) {
            for (BlockPos p : all) {
                if (p.equals(modem) || p.distSqr(modem) > RANGE * RANGE || !level.hasChunkAt(p)) continue;
                BlockState o = level.getBlockState(p);
                if (o.getBlock() instanceof ModemBlock && o.getValue(FREQUENCY) == f) out.add(p);
            }
        }
        return out;
    }

    /** The networks of the cables a modem is plugged on. */
    public static List<BusNetwork> networksOf(Level level, BlockPos modem) {
        List<BusNetwork> out = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos q = modem.relative(d);
            if (level.hasChunkAt(q) && level.getBlockState(q).getBlock() instanceof FieldCableBlock) out.add(BusNetwork.of(level, q));
        }
        return out;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int f = Math.floorMod(state.getValue(FREQUENCY) + (player.isShiftKeyDown() ? -1 : 1), 16);
        level.setBlock(pos, state.setValue(FREQUENCY, f), Block.UPDATE_ALL);
        register(level, pos);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.6f);
        player.displayClientMessage(Component.translatable("message.mcautomation.modem", f, partners(level, pos).size()), true);
        return InteractionResult.CONSUME;
    }

    /** Only there to register the modem when its chunk loads. */
    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ModemBlockEntity(pos, state);
    }

    public static class ModemBlockEntity extends net.minecraft.world.level.block.entity.BlockEntity {
        public ModemBlockEntity(BlockPos pos, BlockState state) {
            super(com.jambonbeurre78.automation.Automation.MODEM_BE.get(), pos, state);
        }

        @Override
        public void onLoad() {
            super.onLoad();
            if (level != null && !level.isClientSide) register(level, worldPosition);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }
}
