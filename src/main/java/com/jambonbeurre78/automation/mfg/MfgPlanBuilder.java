package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Prints the projection of a machine plan: the missing blocks are placed (taken from the inventory unless creative or config
 * plan.buildsFromInventory is off), block by block (4 cells a tick, sound and sparks) unless plan.buildsBlockByBlock is off, then
 * the controller forms the multiblock. The server decides everything: the anchor and machine come from the stack, never from the client.
 */
@EventBusSubscriber(modid = Automation.MODID)
public final class MfgPlanBuilder {
    private MfgPlanBuilder() {}

    public static final int PER_TICK = 4;

    public enum Step { DONE, PLACED, MISSING, BLOCKED }

    public record Result(int placed, int missing, int blocked, boolean formed) {}

    private static final class Job {
        final Player player;
        final MfgPlan plan;
        final MfgPlanItem.Anchor anchor;
        final InteractionHand hand;
        final ArrayDeque<Integer> todo = new ArrayDeque<>();
        final Map<MfgPlan.Kind, Integer> missing = new EnumMap<>(MfgPlan.Kind.class);
        int placed, blocked;

        Job(Player player, MfgPlan plan, MfgPlanItem.Anchor anchor, InteractionHand hand) {
            this.player = player;
            this.plan = plan;
            this.anchor = anchor;
            this.hand = hand;
            for (int i = 0; i < plan.total(); i++) todo.add(i); // cellIndex grows with z: from the ground up
        }
    }

    private static final Map<UUID, Job> JOBS = new HashMap<>();

    /** Result of the last print of each player (tests, messages). */
    public static final Map<UUID, Result> LAST = new HashMap<>();

    public static boolean busy(Player p) { return JOBS.containsKey(p.getUUID()); }

    /** The block a cell of the plan holds when printed. */
    public static BlockState stateOf(MfgPlan plan, MfgPlan.Kind k, Direction f) {
        BlockState s = MfgPlan.block(plan.layout, k).defaultBlockState();
        return k == MfgPlan.Kind.CONTROLLER ? s.setValue(FabBlock.FACING, f) : s;
    }

    /** Build key / right click on a block: prints the plan held in that hand. All checks are made here, on the server. */
    public static void startBuild(Player player, InteractionHand hand) {
        if (player.level().isClientSide) return;
        ItemStack stack = player.getItemInHand(hand);
        MfgPlanItem.Anchor anchor = stack.getItem() instanceof MfgPlanItem ? MfgPlanItem.anchor(stack) : null;
        if (anchor == null) {
            player.displayClientMessage(Component.translatable("message.mcautomation.plan.none"), true);
            return;
        }
        if (player.distanceToSqr(anchor.ctrl().getCenter()) > MfgPlanItem.REACH * MfgPlanItem.REACH) {
            player.displayClientMessage(Component.translatable("message.mcautomation.plan.far"), true);
            return;
        }
        MfgPlan plan = MfgPlanItem.plan(stack);
        Job job = new Job(player, plan, anchor, hand);
        if (!Config.planBlockByBlock()) {
            while (!job.todo.isEmpty()) step(player.level(), job, false);
            finish(job);
            return;
        }
        JOBS.put(player.getUUID(), job);
        player.displayClientMessage(Component.translatable("message.mcautomation.plan.building",
                Component.translatable("gui.mcautomation.plan.machine." + plan.layout.id)), true);
    }

    private static void step(Level level, Job job, boolean fx) {
        int i = job.todo.poll();
        MbLayout l = job.plan.layout;
        int x = i % l.w, y = i / l.w % l.d, z = i / (l.w * l.d);
        switch (placeCell(level, job.player, job.plan, job.anchor, x, y, z)) {
            case PLACED -> {
                job.placed++;
                if (fx && level instanceof ServerLevel sl) {
                    BlockPos pos = l.pos(job.anchor.ctrl(), job.anchor.facing(), x, y, z);
                    sl.playSound(null, pos, SoundEvents.NETHERITE_BLOCK_PLACE, SoundSource.BLOCKS, 0.5f, 0.9f + sl.random.nextFloat() * 0.2f);
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
                }
            }
            case MISSING -> job.missing.merge(job.plan.kind(x, y, z), 1, Integer::sum);
            case BLOCKED -> job.blocked++;
            default -> { }
        }
    }

    /** True when the cell is paid for with items from the inventory. */
    private static boolean paid(Player p) { return !p.getAbilities().instabuild && Config.planFromInventory(); }

    /** Brings one cell to what the plan wants: places the block taken from the inventory (free in creative), clears replaceable blocks. */
    public static Step placeCell(Level level, Player player, MfgPlan plan, MfgPlanItem.Anchor a, int x, int y, int z) {
        MbLayout l = plan.layout;
        BlockPos pos = l.pos(a.ctrl(), a.facing(), x, y, z);
        if (!level.isLoaded(pos)) return Step.BLOCKED;
        MfgPlan.Kind k = plan.kind(x, y, z);
        Block want = MfgPlan.block(l, k);
        BlockState now = level.getBlockState(pos);
        if (k == MfgPlan.Kind.AIR) { // hollow cell: only replaceable plants and the like are cleared, anything else is in the way
            if (now.isAir()) return Step.DONE;
            if (!now.canBeReplaced()) return Step.BLOCKED;
            return mayEdit(level, player, pos, want.defaultBlockState()) ? Step.DONE : Step.BLOCKED;
        }
        if (now.getBlock() == want) return Step.DONE;
        if (!now.isAir() && !now.canBeReplaced()) return Step.BLOCKED;
        boolean pay = paid(player);
        if (pay && !take(player, want)) return Step.MISSING;
        if (mayEdit(level, player, pos, stateOf(plan, k, a.facing()))) return Step.PLACED;
        if (pay) player.getInventory().add(new ItemStack(want));
        return Step.BLOCKED;
    }

    /** Places everything at once (tests; the item prints block by block), then forms. */
    public static Result build(Level level, Player player, MfgPlan plan, MfgPlanItem.Anchor anchor, @Nullable ItemStack stack) {
        Job job = new Job(player, plan, anchor, InteractionHand.MAIN_HAND);
        while (!job.todo.isEmpty()) step(level, job, false);
        return finish(job, stack);
    }

    private static Result finish(Job job) {
        ItemStack held = job.player.getItemInHand(job.hand);
        return finish(job, held.getItem() instanceof MfgPlanItem ? held : null);
    }

    private static Result finish(Job job, @Nullable ItemStack stack) {
        Level level = job.player.level();
        boolean formed = false;
        if (job.missing.isEmpty() && job.blocked == 0) {
            if (level.getBlockEntity(job.anchor.ctrl()) instanceof FabBlockEntity be) {
                Component err = be.tryForm();
                formed = err == null && be.isFormed();
                if (err != null) job.player.displayClientMessage(err, false);
            }
        }
        if (formed && stack != null) MfgPlanItem.setAnchor(stack, null);
        if (formed) {
            job.player.displayClientMessage(Component.translatable("message.mcautomation.plan.formed", job.placed), true);
        } else if (!job.missing.isEmpty() || job.blocked > 0) {
            MutableComponent msg = Component.translatable("message.mcautomation.plan.built", job.placed);
            boolean first = true;
            if (!job.missing.isEmpty()) msg.append(" ").append(Component.translatable("message.mcautomation.plan.missing").withStyle(ChatFormatting.RED));
            for (var e : job.missing.entrySet()) {
                msg.append(first ? " " : ", ").append(e.getValue() + " x ").append(MfgPlan.block(job.plan.layout, e.getKey()).getName());
                first = false;
            }
            if (job.blocked > 0) msg.append(" ").append(Component.translatable("message.mcautomation.plan.blocked", job.blocked).withStyle(ChatFormatting.GOLD));
            job.player.displayClientMessage(msg, false);
        }
        int missing = job.missing.values().stream().mapToInt(Integer::intValue).sum();
        Result res = new Result(job.placed, missing, job.blocked, formed);
        LAST.put(job.player.getUUID(), res);
        return res;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        if (JOBS.isEmpty()) return;
        Iterator<Job> it = JOBS.values().iterator();
        while (it.hasNext()) {
            Job job = it.next();
            Player p = job.player;
            if (p.isRemoved() || !p.isAlive() || !(p.level() instanceof ServerLevel level)
                    || p.distanceToSqr(job.anchor.ctrl().getCenter()) > MfgPlanItem.REACH * MfgPlanItem.REACH * 4) {
                it.remove();
                continue;
            }
            for (int n = 0; n < PER_TICK && !job.todo.isEmpty(); n++) {
                int before = job.placed;
                step(level, job, true);
                if (job.placed == before) n--; // only placed blocks count against the per tick budget
            }
            if (job.todo.isEmpty()) {
                it.remove();
                finish(job);
            }
        }
    }

    private static boolean take(Player player, Block block) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.is(block.asItem())) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** Number of items of a block in the inventory. */
    public static int count(Player player, Block block) {
        int n = 0;
        for (ItemStack s : player.getInventory().items) if (s.is(block.asItem())) n += s.getCount();
        for (ItemStack s : player.getInventory().offhand) if (s.is(block.asItem())) n += s.getCount();
        return n;
    }

    /** Sets the block unless a protection (claims, spawn protection, a block-place handler) refuses it. */
    private static boolean mayEdit(Level level, Player player, BlockPos pos, BlockState state) {
        if (!level.mayInteract(player, pos)) return false;
        if (player instanceof ServerPlayer sp && sp.blockActionRestricted(level, pos, sp.gameMode.getGameModeForPlayer())) return false;
        BlockSnapshot snap = BlockSnapshot.create(level.dimension(), level, pos);
        level.setBlock(pos, state, Block.UPDATE_ALL);
        if (EventHooks.onBlockPlace(player, snap, Direction.UP)) {
            snap.restore(Block.UPDATE_ALL);
            return false;
        }
        return true;
    }
}
