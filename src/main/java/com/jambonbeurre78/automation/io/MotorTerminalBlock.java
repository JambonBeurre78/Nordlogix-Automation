package com.jambonbeurre78.automation.io;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.ModList;

import javax.annotation.Nullable;

/**
 * The motor terminal box of a variable speed drive (D0..D7) of the nearest cabinet: it gives the drive's speed to the
 * machine next to it. With Create, it sets the speed of an adjacent Rotation Speed Controller, Creative Motor or any
 * motor with a speed setting; without, it outputs an analog redstone signal (15 = 256 rpm). Right click: next channel.
 */
public class MotorTerminalBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 7);
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public MotorTerminalBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANNEL, 0).setValue(POWER, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(MotorTerminalBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CHANNEL, POWER);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) return;
        if (placer instanceof Player p) p.displayClientMessage(describe(state), true);
    }

    private static Component describe(BlockState state) {
        String ch = "D" + state.getValue(CHANNEL);
        return Component.translatable("message.mcautomation.part.channel", ch);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int ch = Math.floorMod(state.getValue(CHANNEL) + (player.isShiftKeyDown() ? -1 : 1), 8);
        BlockState ns = state.setValue(CHANNEL, ch);
        level.setBlock(pos, ns, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.4f);
        player.displayClientMessage(describe(ns), true);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return state.getValue(POWER);
    }

    /** Whether a Create machine with a speed setting touches the terminal (then it gets no redstone signal: motors treat it as a stop). */
    public static boolean drivesCreate(Level level, BlockPos pos) {
        return ModList.get().isLoaded("create") && com.jambonbeurre78.automation.compat.CreateSpeed.hasTarget(level, pos);
    }

    /** Sets the speed of the Create machines around (speed controllers, motors with a speed setting). */
    public static void driveNeighbours(Level level, BlockPos pos, int rpm) {
        if (ModList.get().isLoaded("create")) com.jambonbeurre78.automation.compat.CreateSpeed.set(level, pos, rpm);
    }

    @Nullable
    @Override
    public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            net.minecraft.world.level.Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return ModuleNode.ticker(level, type);
    }

    @Nullable
    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ModuleNode(pos, state);
    }
}
