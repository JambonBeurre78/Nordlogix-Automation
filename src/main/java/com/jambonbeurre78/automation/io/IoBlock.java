package com.jambonbeurre78.automation.io;

import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * A remote digital I/O module, one channel. Input: any redstone signal around it sets its channel (I0..I31) in the
 * nearest cabinet. Output: lit (and a redstone source on every face) while its channel (Q0..Q31) is on. Right click: next
 * channel; sneak + right click: previous channel. It links to the nearest cabinet within 16 blocks.
 */
public class IoBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 31);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public final boolean output;

    public IoBlock(Properties p, boolean output) {
        super(p);
        this.output = output;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANNEL, 0).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new IoBlock(p, output));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CHANNEL, LIT);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) return;
        SectionBlockEntity cab = SectionBlockEntity.nearestHead(level, pos);
        if (cab != null) cab.addModule(pos);
        if (placer instanceof Player p) p.displayClientMessage(describe(state, cab), true);
    }

    private Component describe(BlockState state, @Nullable SectionBlockEntity cab) {
        String ch = (output ? "Q" : "I") + state.getValue(CHANNEL);
        return cab == null ? Component.translatable("message.mcautomation.module.unlinked", ch)
                : Component.translatable("message.mcautomation.module.linked", ch,
                        cab.getBlockPos().getX(), cab.getBlockPos().getY(), cab.getBlockPos().getZ());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int ch = Math.floorMod(state.getValue(CHANNEL) + (player.isShiftKeyDown() ? -1 : 1), 32);
        BlockState ns = state.setValue(CHANNEL, ch).setValue(LIT, false);
        level.setBlock(pos, ns, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.4f);
        SectionBlockEntity cab = SectionBlockEntity.nearestHead(level, pos);
        if (cab != null) cab.addModule(pos);
        player.displayClientMessage(describe(ns, cab), true);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return output;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return output && state.getValue(LIT) ? 15 : 0;
    }
}
