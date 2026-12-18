package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** The control cabinet of a machining multiblock: the only block with a GUI. Right click an incomplete machine to see what is missing. */
public class ControllerBlock extends FabBlock {
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    /** Formed with the old solid-box layout (the model shows the old machine cell). */
    public static final BooleanProperty LEGACY = BooleanProperty.create("legacy");
    public final MbLayout layout;

    public ControllerBlock(Properties p, MbLayout layout) {
        super(p, layout.kind);
        this.layout = layout;
        registerDefaultState(defaultBlockState().setValue(FORMED, false).setValue(LEGACY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(FORMED, LEGACY);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!state.getValue(FORMED) && level.getBlockEntity(pos) instanceof FabBlockEntity be) {
            Component err = be.tryForm();
            player.displayClientMessage(err != null ? err : Component.translatable("message.mcautomation.mb.formed"), true);
            return InteractionResult.CONSUME;
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof FabBlockEntity be) be.unform();
        super.onRemove(state, level, pos, newState, moved);
    }
}
