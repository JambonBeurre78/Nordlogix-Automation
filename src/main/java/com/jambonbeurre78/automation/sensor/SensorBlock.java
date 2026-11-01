package com.jambonbeurre78.automation.sensor;

import com.jambonbeurre78.automation.Automation;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * A field sensor or encoder: a small body that looks the way you look when you place it. Digital ones give input bit I(channel) of the
 * nearest cabinet and a redstone signal (lit = on), analog ones the word %IW(channel); encoders are high speed counters on the cards.
 * Right click: next channel (sneak: previous); redstone dust: next range; a renamed name tag names it. The rest is in NX Studio.
 */
public class SensorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 31);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public final SensorKind kind;

    public SensorBlock(Properties p, SensorKind kind) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANNEL, 0).setValue(LIT, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new SensorBlock(p, kind));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CHANNEL, LIT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getNearestLookingDirection());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player p) p.displayClientMessage(describe(state), true);
    }

    private Component describe(BlockState state) {
        int ch = state.getValue(CHANNEL);
        String where = kind.digital ? "%I" + (ch / 8) + "." + (ch % 8) : "";
        if (kind.analog && ch < 8) where += (where.isEmpty() ? "" : "  ") + "%IW" + ch;
        if (kind.counter) where += (where.isEmpty() ? "" : "  ") + Component.translatable("message.mcautomation.sensor.counter").getString();
        return Component.translatable("message.mcautomation.sensor.channel", where);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int ch = Math.floorMod(state.getValue(CHANNEL) + (player.isShiftKeyDown() ? -1 : 1), 32);
        BlockState ns = state.setValue(CHANNEL, ch);
        level.setBlock(pos, ns, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.4f);
        player.displayClientMessage(describe(ns), true);
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Items.NAME_TAG) && stack.has(DataComponents.CUSTOM_NAME)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof SensorNode n) {
                var c = n.cfg.save();
                c.putString("Name", stack.getHoverName().getString());
                n.setConfig(c);
                player.displayClientMessage(Component.translatable("message.mcautomation.sensor.named", n.displayName()), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(Items.REDSTONE) && kind.maxRange > 1) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof SensorNode n) {
                var c = n.cfg.save();
                c.putInt("Range", n.cfg.range % kind.maxRange + 1);
                n.setConfig(c);
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.0f);
                player.displayClientMessage(Component.translatable("message.mcautomation.sensor.range", n.cfg.range), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return kind.digital;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return kind.digital && state.getValue(LIT) ? 15 : 0;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SensorNode(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.SENSOR_BE.get()) return null;
        return (l, p, st, be) -> ((SensorNode) be).serverTick();
    }
}
