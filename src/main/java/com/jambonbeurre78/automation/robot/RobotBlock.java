package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.Automation;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The base block of an industrial robot arm (the arm itself is drawn by the block entity renderer). Right click: run / stop (or
 * reset a fault); sneak + right click: next program. The teach pendant selects it and teaches its points.
 */
public class RobotBlock extends BaseEntityBlock {
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 16, 15);

    public final RobotModel model;

    public RobotBlock(Properties p) {
        this(p, RobotModel.RA_6);
    }

    public RobotBlock(Properties p, RobotModel model) {
        super(p);
        this.model = model;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new RobotBlock(p, model));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof RobotBlockEntity be)) return InteractionResult.CONSUME;
        player.displayClientMessage(toggle(be, player.isShiftKeyDown()), true);
        level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.5f, 1.2f);
        return InteractionResult.CONSUME;
    }

    /** The keypad action of a right click on the robot (or on it with the selected pendant): returns the message. */
    static Component toggle(RobotBlockEntity be, boolean sneak) {
        Component msg;
        if (be.networked()) msg = Component.translatable("message.mcautomation.robot.networked", be.displayName());
        else if (be.logic.faultCode() != RobotLogic.F_NONE && be.logic.fault != RobotLogic.F_NONE) {
            be.keyReset();
            msg = Component.translatable("message.mcautomation.robot.reset", be.displayName());
        } else if (sneak) {
            be.keyProgram(be.keyProgram + 1);
            msg = Component.translatable("message.mcautomation.robot.program", be.displayName(), be.keyProgram + 1);
        } else {
            be.keyRun = !be.keyRun;
            msg = Component.translatable(be.keyRun ? "message.mcautomation.robot.run" : "message.mcautomation.robot.stop", be.displayName(), be.keyProgram + 1);
        }
        be.setChanged();
        return msg;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof RobotBlockEntity be) {
                var c = be.cfg.save();
                c.putString("Name", stack.getHoverName().getString());
                be.setConfig(c);
                player.displayClientMessage(Component.translatable("message.mcautomation.robot.named", be.displayName()), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.getItem() instanceof TeachPendantItem) {
            if (!level.isClientSide) TeachPendantItem.touchRobot(stack, level, pos, player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof RobotBlockEntity be) be.dropHeld();
        super.onRemove(state, level, pos, newState, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RobotBlockEntity(pos, state);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.ROBOT_BE.get()) return null;
        return (l, p, s, be) -> ((RobotBlockEntity) be).serverTick();
    }
}
