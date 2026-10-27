package com.jambonbeurre78.automation.demo;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.stream.Stream;

/**
 * /mca demo complete_demo: every lesson, the robot factory (and the mega factory when one of its mods is loaded) side by side, each in
 * its own plot with a title board and a smooth stone walkway. The plots are built one per tick so that no tick takes long.
 */
public final class CompleteDemo {
    private CompleteDemo() {}

    /** A plot: the demo and where its player would stand (`at`), plus the rectangle it clears (x0..x1, z0..z1, absolute). */
    public record Plot(int index, String name, BlockPos at, int x0, int x1, int z0, int z1) {
        boolean overlaps(Plot o) { return x0 <= o.x1 && o.x0 <= x1 && z0 <= o.z1 && o.z0 <= z1; }

        public BlockPos stand() { return at.offset(0, 0, 3); }
    }

    private static final int GAP = 4, ROW_MAX = 130, PITCH = 22, MARGIN = 3;

    public static List<String> names() {
        List<String> n = new ArrayList<>(Lessons.NAMES);
        n.add("robot_factory");
        if (FactoryDemos.megaAvailable()) n.add("mega_factory");
        return n;
    }

    /** The plots for a player standing at `at`: rows going north, plots west to east, wrapping when a row is too long. */
    public static List<Plot> plan(BlockPos at) {
        List<Plot> out = new ArrayList<>();
        int cursor = at.getX() - 12, row = 0, rowStart = cursor;
        for (String name : names()) {
            int w = Lessons.width(name), d = Lessons.depth(name);
            if (cursor + w + 5 + 2 * MARGIN > rowStart + ROW_MAX) {
                row++;
                cursor = rowStart;
            }
            int cx = cursor + MARGIN + 2 + w / 2;
            BlockPos p = new BlockPos(cx, at.getY(), at.getZ() - 4 - row * PITCH);
            out.add(new Plot(out.size() + 1, name, p, cx - w / 2 - 2 - 1, cx - w / 2 + w + 2 + 1, p.getZ() - d - 3 - 1, p.getZ() + 5));
            cursor += w + 5 + 2 * MARGIN;
        }
        return out;
    }

    public static boolean noOverlap(List<Plot> plots) {
        for (int i = 0; i < plots.size(); i++)
            for (int j = i + 1; j < plots.size(); j++) if (plots.get(i).overlaps(plots.get(j))) return false;
        return true;
    }

    // ---- progressive building
    private static final Queue<Runnable> QUEUE = new ArrayDeque<>();
    private static boolean registered;

    private static synchronized void schedule(Runnable r) {
        if (!registered) {
            registered = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, ev -> {
                Runnable next;
                synchronized (CompleteDemo.class) { next = QUEUE.poll(); }
                if (next != null) next.run();
            });
        }
        QUEUE.add(r);
    }

    private record Later(int[] left, Runnable r) {}

    private static final List<Later> LATER = new ArrayList<>();
    private static boolean laterRegistered;

    /** Runs r after `ticks` server ticks (used by the demos for things that need the block entities to have ticked once). */
    public static synchronized void later(int ticks, Runnable r) {
        if (!laterRegistered) {
            laterRegistered = true;
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, ev -> {
                List<Runnable> due = new ArrayList<>();
                synchronized (CompleteDemo.class) {
                    LATER.removeIf(l -> {
                        if (--l.left()[0] > 0) return false;
                        due.add(l.r());
                        return true;
                    });
                }
                due.forEach(Runnable::run);
            });
        }
        LATER.add(new Later(new int[]{ticks}, r));
    }

    public static List<Component> build(ServerLevel level, BlockPos at) {
        List<Plot> plots = plan(at);
        int total = plots.size();
        // the walkways first (cheap), then one demo per tick
        schedule(() -> walkways(level, at, plots));
        for (Plot p : plots) schedule(() -> {
            try {
                Demos.build(level, p.at(), p.name());
                board(level, p, total);
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("mcautomation").error("complete_demo plot {} failed", p.name(), e);
            }
        });
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("demo.mcautomation.complete.placed", total).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (Plot p : plots) {
            String tp = "/tp @s " + p.stand().getX() + " " + p.stand().getY() + " " + p.stand().getZ() + " 180 0";
            out.add(Component.literal(p.index() + ". ").append(Component.literal(p.name()).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" - ")).append(Component.translatable("demo.mcautomation." + p.name() + ".desc"))
                    .append(Component.literal("  "))
                    .append(Component.translatable("demo.mcautomation.complete.tp").withStyle(s -> s.withColor(ChatFormatting.GREEN).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, tp))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(tp))))));
        }
        out.add(Component.translatable("demo.mcautomation.complete.each").withStyle(ChatFormatting.GRAY));
        return out;
    }

    private static void walkways(ServerLevel level, BlockPos at, List<Plot> plots) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (Plot p : plots) {
            minX = Math.min(minX, p.x0());
            maxX = Math.max(maxX, p.x1());
            minZ = Math.min(minZ, p.z0());
            maxZ = Math.max(maxZ, p.at().getZ() + 5);
        }
        int y = at.getY() - 1;
        // an east-west strip in front of every row and a north-south one at the west end
        for (int row = 0; ; row++) {
            int rz = at.getZ() - 4 - row * PITCH;
            if (rz < minZ) break;
            for (int x = minX - 4; x <= maxX; x++)
                for (int z = rz + 1; z <= rz + 5; z++) level.setBlock(new BlockPos(x, y, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        for (int x = minX - 4; x <= minX - 2; x++)
            for (int z = minZ; z <= maxZ; z++) level.setBlock(new BlockPos(x, y, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The title board in front of a plot: a blackstone wall with three signs (plot, name, kind). */
    private static void board(ServerLevel level, Plot p, int total) {
        int y = p.at().getY();
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = 0; dy <= 2; dy++) level.setBlock(new BlockPos(p.at().getX() + dx, y + dy, p.at().getZ()), Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
        boolean lesson = Lessons.NAMES.contains(p.name());
        Component[][] text = {
                {Component.translatable("demo.mcautomation.complete.plot", p.index(), total).withStyle(ChatFormatting.BOLD)},
                {Component.literal("/mca demo"), Component.literal(p.name()).withStyle(ChatFormatting.BOLD)},
                {lesson ? Component.translatable("demo.mcautomation.complete.lesson", Lessons.NAMES.indexOf(p.name()) + 1).withStyle(ChatFormatting.BOLD)
                        : Component.translatable("demo.mcautomation.complete.showcase").withStyle(ChatFormatting.BOLD)}};
        for (int i = 0; i < 3; i++) {
            BlockPos sp = new BlockPos(p.at().getX() - 1 + i, y + 1, p.at().getZ() + 1);
            level.setBlock(sp, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
            if (!(level.getBlockEntity(sp) instanceof SignBlockEntity sign)) continue;
            SignText t = new SignText();
            int row = 1;
            for (Component c : text[i]) t = t.setMessage(row++, c);
            sign.setText(t, true);
            sign.setWaxed(true);
            sign.setChanged();
            level.sendBlockUpdated(sp, level.getBlockState(sp), level.getBlockState(sp), Block.UPDATE_ALL);
        }
    }

    public static Stream<String> allNames() { return names().stream(); }
}
