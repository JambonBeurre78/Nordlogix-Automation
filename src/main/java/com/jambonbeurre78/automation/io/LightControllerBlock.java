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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * Wireless light controller: a field module with 8 outputs sent by radio to the light channels of Mekanism Diesel
 * Generators (its industrial lights). GROUP picks the PLC outputs (Q0..Q7, Q8..Q15...), BANK the light channels (1..8,
 * 9..16...), see {@link LightMap}. Right click: next output group; sneak + right click: next light bank. Lit while one of
 * its outputs is on. Like the other modules it reaches a cabinet through the ME cables; without MDG it does nothing.
 */
public class LightControllerBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final IntegerProperty GROUP = IntegerProperty.create("group", 0, LightMap.GROUPS - 1);
    public static final IntegerProperty BANK = IntegerProperty.create("bank", 0, LightMap.BANKS - 1);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public LightControllerBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(GROUP, 0).setValue(BANK, 0).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(LightControllerBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, GROUP, BANK, LIT);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player p) p.displayClientMessage(describe(state), true);
    }

    public static Component describe(BlockState state) {
        String[] d = LightMap.describe(state.getValue(GROUP), state.getValue(BANK));
        return Component.translatable("message.mcautomation.light_controller", d[0], d[1]);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockState ns = player.isShiftKeyDown()
                ? state.setValue(BANK, (state.getValue(BANK) + 1) % LightMap.BANKS)
                : state.setValue(GROUP, (state.getValue(GROUP) + 1) % LightMap.GROUPS);
        level.setBlock(pos, ns, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.4f);
        player.displayClientMessage(describe(ns), true);
        return InteractionResult.CONSUME;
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
