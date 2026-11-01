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

import javax.annotation.Nullable;

/**
 * A remote analog module, one channel (0..7). Input: the strongest redstone signal around it (0..15, a comparator on a
 * tank or a chest, a redstone line...) is word %IW(channel) of the nearest cabinet. Output: it emits the word
 * %QW(channel) (rounded, 0..15) as a redstone signal. Right click: next channel; sneak: previous channel.
 */
public class AnalogBlock extends HorizontalDirectionalBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 7);
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    public final boolean output;

    public AnalogBlock(Properties p, boolean output) {
        super(p);
        this.output = output;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANNEL, 0).setValue(POWER, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(p -> new AnalogBlock(p, output));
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

    private Component describe(BlockState state) {
        return Component.translatable("message.mcautomation.part.channel", (output ? "%QW" : "%IW") + state.getValue(CHANNEL));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && placer instanceof Player p) p.displayClientMessage(describe(state), true);
    }

    private static Component scaleText(ModuleNode n) {
        return switch (n.mode()) {
            case ModuleNode.PERCENT -> Component.translatable("message.mcautomation.analog.percent");
            case ModuleNode.RANGE -> Component.translatable("message.mcautomation.analog.range", n.lo(), n.hi());
            default -> Component.translatable("message.mcautomation.analog.raw");
        };
    }

    /** Redstone dust: next scale (raw 0-15, percent 0-100, engineering range set with /plc analog range). */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.REDSTONE) && level.getBlockEntity(pos) instanceof ModuleNode n) {
            if (!level.isClientSide) {
                n.setScale((n.mode() + 1) % 3, n.lo(), n.hi());
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4f, 1.0f);
                player.displayClientMessage(scaleText(n), true);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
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
        return output;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction dir) {
        return output ? state.getValue(POWER) : 0;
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
