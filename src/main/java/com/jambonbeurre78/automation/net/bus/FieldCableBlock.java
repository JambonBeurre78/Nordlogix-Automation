package com.jambonbeurre78.automation.net.bus;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.EnumMap;
import java.util.Map;

/**
 * The field cable: power, I/O signals and the device bus in one jacket, without any channel limit. Thin or dense (same
 * job, bigger cable), neutral or in one of the 16 dye colours: two different colours never join, a neutral cable joins
 * them all (like AE2), so parallel lines can run side by side. Right click with a dye: paint, with a water bucket: wash.
 */
public class FieldCableBlock extends Block {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    public static final EnumProperty<CableColor> COLOR = EnumProperty.create("color", CableColor.class);
    public static final EnumProperty<CableShape> SHAPE = EnumProperty.create("shape", CableShape.class);
    public final boolean dense;
    private final VoxelShape[] shapes = new VoxelShape[64];

    public FieldCableBlock(Properties p, boolean dense) {
        super(p);
        this.dense = dense;
        BlockState s = stateDefinition.any().setValue(COLOR, CableColor.NONE).setValue(SHAPE, CableShape.JUNCTION);
        for (BooleanProperty b : SIDES.values()) s = s.setValue(b, false);
        registerDefaultState(s);
        int a = dense ? 3 : 4, z = 16 - a, arm = dense ? 4 : 5, armz = 16 - arm;
        VoxelShape core = Block.box(a, a, a, z, z, z);
        Map<Direction, VoxelShape> arms = new EnumMap<>(Direction.class);
        arms.put(Direction.NORTH, Block.box(arm, arm, 0, armz, armz, a));
        arms.put(Direction.SOUTH, Block.box(arm, arm, z, armz, armz, 16));
        arms.put(Direction.WEST, Block.box(0, arm, arm, a, armz, armz));
        arms.put(Direction.EAST, Block.box(z, arm, arm, 16, armz, armz));
        arms.put(Direction.DOWN, Block.box(arm, 0, arm, armz, a, armz));
        arms.put(Direction.UP, Block.box(arm, z, arm, armz, 16, armz));
        for (int m = 0; m < 64; m++) {
            VoxelShape v = core;
            for (Direction d : Direction.values()) if ((m >> d.ordinal() & 1) != 0) v = Shapes.or(v, arms.get(d));
            shapes[m] = v;
        }
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new FieldCableBlock(p, dense));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        SIDES.values().forEach(b::add);
        b.add(COLOR, SHAPE);
    }

    /** Whether a cable of that colour joins the block on that side. */
    public static boolean joins(LevelAccessor level, BlockPos pos, Direction d, CableColor color) {
        BlockPos q = pos.relative(d);
        BlockState o = level.getBlockState(q);
        Block b = o.getBlock();
        if (b instanceof FieldCableBlock) return color.joins(o.getValue(COLOR));
        if (b instanceof CabinetSectionBlock || BusNetwork.isDevice(b)) return true;
        return level instanceof Level l && l.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite()) != null;
    }

    /** Whether two neighbouring cable states are on the same line. */
    public static boolean linked(BlockState a, BlockState b) {
        return a.getBlock() instanceof FieldCableBlock && b.getBlock() instanceof FieldCableBlock && a.getValue(COLOR).joins(b.getValue(COLOR));
    }

    /** The state with the arms the surroundings call for. */
    public BlockState connect(BlockState s, LevelAccessor level, BlockPos pos) {
        for (Direction d : Direction.values()) s = s.setValue(SIDES.get(d), joins(level, pos, d, s.getValue(COLOR)));
        return shaped(s);
    }

    /** A straight run (exactly two opposite arms) is drawn as a plain tube; anything else gets the junction hub. */
    private static BlockState shaped(BlockState s) {
        int n = 0;
        for (Direction d : Direction.values()) if (s.getValue(SIDES.get(d))) n++;
        CableShape shape = CableShape.JUNCTION;
        if (n == 2)
            for (Direction.Axis a : Direction.Axis.values())
                if (s.getValue(SIDES.get(Direction.fromAxisAndDirection(a, Direction.AxisDirection.POSITIVE)))
                        && s.getValue(SIDES.get(Direction.fromAxisAndDirection(a, Direction.AxisDirection.NEGATIVE))))
                    shape = a == Direction.Axis.X ? CableShape.X : a == Direction.Axis.Y ? CableShape.Y : CableShape.Z;
        return s.setValue(SHAPE, shape);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = defaultBlockState();
        // the colour comes with the item (block_state component), read it first so the arms are right at once
        BlockItemStateProperties props = ctx.getItemInHand().get(DataComponents.BLOCK_STATE);
        if (props != null) s = props.apply(s);
        return connect(s, ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (level instanceof Level l) BusNetwork.invalidate(l);
        return shaped(s.setValue(SIDES.get(dir), joins(level, pos, dir, s.getValue(COLOR))));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        CableColor c;
        if (stack.getItem() instanceof DyeItem dye) c = CableColor.of(dye.getDyeColor());
        else if (stack.is(Items.WATER_BUCKET)) c = CableColor.NONE;
        else return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (state.getValue(COLOR) == c) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            level.setBlock(pos, connect(state.setValue(COLOR, c), level, pos), Block.UPDATE_ALL);
            if (c != CableColor.NONE && !player.getAbilities().instabuild) stack.shrink(1);
            level.playSound(null, pos, c == CableColor.NONE ? SoundEvents.BUCKET_EMPTY : SoundEvents.DYE_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
            BusNetwork.invalidate(level);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        BusNetwork.invalidate(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        BusNetwork.invalidate(level);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int m = 0;
        for (Direction d : Direction.values()) if (s.getValue(SIDES.get(d))) m |= 1 << d.ordinal();
        return shapes[m];
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}
