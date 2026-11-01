package com.jambonbeurre78.automation.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;

/**
 * The teach pendant. Right click a robot: select it (right click it again: run / stop). Sneak + right click a block face: teach
 * the next point (P1..P8, then round again) at that face's inventory, or at the ground of the cell in front of a face without
 * one. Right click in the air or on another block: one program step; sneak + right click in the air: next program. Sneak + scroll wheel: the tool roll (0, 90, 180, 270) of the points taught next.
 */
public class TeachPendantItem extends Item {
    public TeachPendantItem(Properties p) {
        super(p);
    }

    private static CompoundTag data(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d == null ? new CompoundTag() : d.copyTag();
    }

    /** The tool roll (degrees, 0/90/180/270 by the scroll wheel) the next taught points get. */
    public static int roll(ItemStack s) { return Math.floorMod(data(s).getInt("Roll"), 360); }

    /** Sneak + scroll with the pendant in hand: turns the tool roll of the next points by 90 degrees (any value set in NX Studio stays free). */
    public static int turnRoll(ItemStack s, int dir) {
        CompoundTag t = data(s);
        int r = Math.floorMod(Math.floorDiv(Math.floorMod(t.getInt("Roll"), 360) + 45, 90) * 90 + 90 * Integer.signum(dir), 360);
        t.putInt("Roll", r);
        CustomData.set(DataComponents.CUSTOM_DATA, s, t);
        return r;
    }

    /** The selected robot, if it is in this level and loaded. */
    static RobotBlockEntity selected(ItemStack s, Level level) {
        CompoundTag t = data(s);
        if (!t.contains("Robot") || !t.getString("Dim").equals(level.dimension().location().toString())) return null;
        BlockPos p = BlockPos.of(t.getLong("Robot"));
        return level.hasChunkAt(p) && level.getBlockEntity(p) instanceof RobotBlockEntity r ? r : null;
    }

    public static void touchRobot(ItemStack s, Level level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof RobotBlockEntity r)) return;
        CompoundTag t = data(s);
        if (t.contains("Robot") && t.getLong("Robot") == pos.asLong() && t.getString("Dim").equals(level.dimension().location().toString())) {
            player.displayClientMessage(RobotBlock.toggle(r, false), true);
            return;
        }
        t.putLong("Robot", pos.asLong());
        t.putString("Dim", level.dimension().location().toString());
        t.putInt("Next", 1);
        CustomData.set(DataComponents.CUSTOM_DATA, s, t);
        player.sendSystemMessage(Component.translatable("message.mcautomation.pendant.selected", r.displayName()));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        if (player == null || !player.isShiftKeyDown()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        ItemStack stack = ctx.getItemInHand();
        RobotBlockEntity r = selected(stack, level);
        if (r == null) {
            player.sendSystemMessage(Component.translatable("message.mcautomation.pendant.none"));
            return InteractionResult.CONSUME;
        }
        BlockPos pos = ctx.getClickedPos();
        Direction face = ctx.getClickedFace();
        if (level.getBlockEntity(pos) instanceof RobotBlockEntity) {
            // sneak + right click on the selected robot: the next taught position is HOME (again: back to P1...)
            CompoundTag t = data(stack);
            boolean home = t.getInt("Next") != 0;
            t.putInt("Next", home ? 0 : 1);
            CustomData.set(DataComponents.CUSTOM_DATA, stack, t);
            player.displayClientMessage(Component.translatable(home ? "message.mcautomation.pendant.home_next" : "message.mcautomation.pendant.points_next", r.displayName()), true);
            return InteractionResult.CONSUME;
        }
        boolean inv = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face) != null;
        RobotConfig.Point p = inv ? new RobotConfig.Point(pos, face.get3DDataValue(), roll(stack)) : new RobotConfig.Point(pos.relative(face), RobotConfig.GROUND, roll(stack));
        if (!r.model().inReach(r.getBlockPos(), p.pos())) {
            player.sendSystemMessage(Component.translatable("message.mcautomation.pendant.reach", r.displayName(), r.model().reach, r.model().below, r.model().above));
            return InteractionResult.CONSUME;
        }
        CompoundTag t = data(stack);
        if (t.contains("Next") && t.getInt("Next") == 0) {
            r.teachHome(p);
            t.putInt("Next", 1);
            CustomData.set(DataComponents.CUSTOM_DATA, stack, t);
            player.sendSystemMessage(Component.translatable("message.mcautomation.pendant.home_taught", r.displayName(), p.pos().getX(), p.pos().getY(), p.pos().getZ()));
            return InteractionResult.CONSUME;
        }
        int n = Math.max(1, Math.min(RobotConfig.POINTS, t.getInt("Next")));
        r.teach(n, p);
        t.putInt("Next", n % RobotConfig.POINTS + 1);
        CustomData.set(DataComponents.CUSTOM_DATA, stack, t);
        player.sendSystemMessage(Component.translatable(inv ? "message.mcautomation.pendant.taught" : "message.mcautomation.pendant.taught_ground",
                n, r.displayName(), p.pos().getX(), p.pos().getY(), p.pos().getZ(), Component.translatable("message.mcautomation.side." + face.getName())));
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(stack);
        RobotBlockEntity r = selected(stack, level);
        if (r == null) {
            player.displayClientMessage(Component.translatable("message.mcautomation.pendant.none"), true);
            return InteractionResultHolder.consume(stack);
        }
        if (r.networked()) {
            player.displayClientMessage(Component.translatable("message.mcautomation.robot.networked", r.displayName()), true);
        } else if (player.isShiftKeyDown()) {
            r.keyProgram(r.keyProgram + 1);
            player.displayClientMessage(Component.translatable("message.mcautomation.robot.program", r.displayName(), r.keyProgram + 1), true);
        } else {
            r.keyStep();
            player.displayClientMessage(Component.translatable("message.mcautomation.robot.step", r.displayName()), true);
        }
        r.setChanged();
        return InteractionResultHolder.consume(stack);
    }
}
