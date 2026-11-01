package com.jambonbeurre78.automation.drive;

import com.jambonbeurre78.automation.Automation;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Variable speed drive in its own small wall enclosure (keypad and display on the front). Right click: run / stop (or reset a
 * fault); sneak + right click: next preset. Everything else is on its config page in NX Studio.
 */
public class DriveBlock extends HorizontalDirectionalBlock implements EntityBlock {
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.NORTH, Block.box(1, 1, 10, 15, 15, 16), Direction.SOUTH, Block.box(1, 1, 0, 15, 15, 6),
            Direction.WEST, Block.box(10, 1, 1, 16, 15, 15), Direction.EAST, Block.box(0, 1, 1, 6, 15, 15));

    public DriveBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(DriveBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    protected void onRemove(BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof DriveBlockEntity d) d.releaseMotor();
        super.onRemove(state, level, pos, newState, moved);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction d = ctx.getClickedFace().getAxis().isHorizontal() ? ctx.getClickedFace() : ctx.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, d);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof DriveBlockEntity be)) return InteractionResult.CONSUME;
        Component msg;
        if (be.networked() && be.cfg.source != DriveConfig.SRC_KEYPAD) msg = Component.translatable("message.mcautomation.drive.networked", be.displayName());
        else if (be.logic.fault != DriveLogic.FAULT_NONE) {
            be.keyReset();
            msg = Component.translatable("message.mcautomation.drive.reset", be.displayName());
        } else if (player.isShiftKeyDown()) {
            be.keyPreset(be.keyPreset + 1);
            msg = Component.translatable("message.mcautomation.drive.preset", be.displayName(), be.keyPreset, be.cfg.presets[be.keyPreset]);
        } else {
            be.keyRun = !be.keyRun;
            if (!be.keyRun) msg = Component.translatable("message.mcautomation.drive.stop", be.displayName());
            else if (!be.hasMotor()) msg = Component.translatable("message.mcautomation.drive.run_no_motor", be.displayName());
            else if (be.energy <= 0) msg = Component.translatable("message.mcautomation.drive.run_no_power", be.displayName());
            else msg = Component.translatable("message.mcautomation.drive.run_at", be.displayName(),
                    be.cfg.source == DriveConfig.SRC_ANALOG ? be.keyRpm : be.cfg.presets[be.keyPreset]);
        }
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5f, 1.2f);
        player.displayClientMessage(msg, true);
        be.setChanged();
        return InteractionResult.CONSUME;
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        // a renamed name tag names the drive (shown in NX Studio's device tree)
        if (stack.is(net.minecraft.world.item.Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof DriveBlockEntity be) {
                var c = be.cfg.save();
                c.putString("Name", stack.getHoverName().getString());
                be.setConfig(c);
                player.displayClientMessage(Component.translatable("message.mcautomation.drive.named", be.displayName()), true);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DriveBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.DRIVE_BE.get()) return null;
        return (l, p, s, be) -> ((DriveBlockEntity) be).serverTick();
    }
}
