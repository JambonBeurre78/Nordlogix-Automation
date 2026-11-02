package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.demo.CompleteDemo;
import com.jambonbeurre78.automation.demo.Demos;
import com.jambonbeurre78.automation.demo.FactoryDemos;
import com.jambonbeurre78.automation.demo.Lessons;
import com.jambonbeurre78.automation.drive.DriveBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The /mca demo lessons: each one is built in an empty test structure and must work as the tutorial says. */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class DemoTests {
    private DemoTests() {}

    private static BlockPos at(GameTestHelper h, String name) {
        return h.absolutePos(new BlockPos(Lessons.width(name) / 2, 2, 3 + Lessons.depth(name)));
    }

    /** Language of the lesson program in the next build: st, lad (the LAD versions of the robot lessons are tested like the ST ones). */
    private static String view = "st";

    private static List<Component> build(GameTestHelper h, String name) {
        com.jambonbeurre78.automation.demo.LessonView.view = view;
        List<Component> lines;
        boolean wantLad = !view.equals("st");
        view = "st";
        try {
            lines = Demos.build(h.getLevel(), at(h, name), name);
        } finally {
            com.jambonbeurre78.automation.demo.LessonView.view = "st";
        }
        if (wantLad) h.assertTrue(com.jambonbeurre78.automation.demo.LessonView.used, "the lad version of " + name + " was not loaded");
        h.assertTrue(lines != null && lines.size() >= Lessons.steps(name) + 4, "demo said: " + lines);
        h.assertTrue(lines.stream().noneMatch(c -> c.getString().startsWith("Demo ") && c.getString().contains("failed")), "demo failed: " + lines);
        return lines;
    }

    /** Local position in the demo (x east, y up, z south from the cabinet row, as in DemoKit). */
    private static BlockPos p(GameTestHelper h, String name, int x, int y, int z) {
        return Lessons.origin(at(h, name), name).offset(x, y, z);
    }

    /** Leaves the world as it was found: the demo area back to air (other tests share the grid). */
    private static void finish(GameTestHelper h, String name) {
        ServerLevel level = h.getLevel();
        int w = Lessons.width(name);
        for (int x = -3; x <= w + 3; x++)
            for (int z = -3; z <= Lessons.depth(name) + 1; z++)
                for (int y = -1; y <= 7; y++) level.setBlock(p(h, name, x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.succeed();
    }

    private static void press(GameTestHelper h, BlockPos button, boolean on) {
        BlockState s = h.getLevel().getBlockState(button);
        h.assertTrue(s.getBlock() instanceof ButtonBlock, "no button at " + button.toShortString());
        h.getLevel().setBlock(button, s.setValue(ButtonBlock.POWERED, on), Block.UPDATE_ALL);
    }

    private static boolean lit(GameTestHelper h, BlockPos lamp) {
        BlockState s = h.getLevel().getBlockState(lamp);
        return s.getBlock() instanceof RedstoneLampBlock && s.getValue(RedstoneLampBlock.LIT);
    }

    private static SectionBlockEntity head(GameTestHelper h, String name) {
        h.assertTrue(h.getLevel().getBlockEntity(p(h, name, 0, 0, 0)) instanceof SectionBlockEntity, "no cabinet");
        return (SectionBlockEntity) h.getLevel().getBlockEntity(p(h, name, 0, 0, 0));
    }

    private static void running(GameTestHelper h, SectionBlockEntity head) {
        h.assertTrue(head.plc.running && head.fault() == Hardware.Fault.NONE, "cabinet: running " + head.plc.running + " fault " + head.fault() + " energy " + head.energy());
        h.assertTrue(head.plc.stErrors().isEmpty(), "ST errors " + head.plc.stErrors());
    }

    private static float motorSpeed(net.minecraft.world.level.block.entity.BlockEntity be) {
        try {
            return Math.abs(((Number) be.getClass().getMethod("getSpeed").invoke(be)).floatValue());
        } catch (ReflectiveOperationException e) {
            return Float.NaN;
        }
    }

    /** Whether the motor of a drive demo turns (MDG: its speed; Create: the speed setting the drive wrote), or true when there is none. */
    private static boolean motorTurns(GameTestHelper h, float min) {
        BlockPos m = Lessons.lastMotor;
        return switch (Lessons.lastMotorKind) {
            case "mdg" -> {
                var be = h.getLevel().getBlockEntity(m);
                yield be != null && motorSpeed(be) >= min;
            }
            case "create" -> com.jambonbeurre78.automation.compat.CreateSpeed.value(h.getLevel(), m) >= min;
            default -> true;
        };
    }

    // ---- 1. basics
    /** Press start: Q0.0 and the lime lamp stay on and Q0.1 blinks; stop, or the Enable lever off, drops them. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "demo_basics")
    public static void demoBasics(GameTestHelper h) {
        String n = "basics";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        BlockPos start = p(h, n, 3, 0, 3), stop = p(h, n, 5, 0, 3), lever = p(h, n, 7, 0, 3), lamp = p(h, n, 11, 1, 2);
        boolean[] seen = new boolean[2];
        h.runAtTickTime(20, () -> {
            running(h, head);
            h.assertFalse(head.plc.out[0], "Q0.0 on before Start");
            press(h, start, true);
        });
        h.runAtTickTime(24, () -> press(h, start, false));
        h.runAtTickTime(40, () -> {
            h.assertTrue(head.plc.out[0] && lit(h, lamp), "Q0.0 / lamp not latched after Start");
        });
        for (int t = 41; t <= 100; t++) h.runAtTickTime(t, () -> {
            h.assertTrue(head.plc.out[0], "latch dropped");
            seen[head.plc.out[1] ? 1 : 0] = true;
        });
        h.runAtTickTime(101, () -> {
            h.assertTrue(seen[0] && seen[1], "Q0.1 does not blink: off seen " + seen[0] + " on seen " + seen[1]);
            press(h, stop, true);
        });
        h.runAtTickTime(105, () -> press(h, stop, false));
        h.runAtTickTime(115, () -> {
            h.assertFalse(head.plc.out[0] || head.plc.out[1], "Stop did not drop the outputs");
            h.assertFalse(lit(h, lamp), "lamp still lit after Stop");
            press(h, start, true);
        });
        h.runAtTickTime(119, () -> press(h, start, false));
        h.runAtTickTime(130, () -> {
            h.assertTrue(head.plc.out[0], "restart failed");
            var lv = h.getLevel().getBlockState(lever);
            h.getLevel().setBlock(lever, lv.setValue(net.minecraft.world.level.block.LeverBlock.POWERED, false), Block.UPDATE_ALL);
        });
        h.runAtTickTime(145, () -> {
            h.assertFalse(head.plc.out[0], "Enable lever off did not stop the machine");
            var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) h.getLevel().getBlockEntity(p(h, n, 15, 0, 2));
            h.assertTrue(lap != null && lap.project.programTag().equals(head.plc.programTag()), "laptop does not hold the project");
            finish(h, n);
        });
    }

    // ---- 2. counter
    /** Five pulses on the part button: count 5, batch done lamp; remove one: back to filling; reset: 0. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "demo_counter")
    public static void demoCounter(GameTestHelper h) {
        String n = "counter";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        BlockPos part = p(h, n, 3, 0, 3), remove = p(h, n, 5, 0, 3), reset = p(h, n, 7, 0, 3), done = p(h, n, 11, 1, 2), filling = p(h, n, 13, 1, 2);
        int count = Operand.of(Operand.MW, 0);
        h.runAtTickTime(20, () -> running(h, head));
        for (int i = 0; i < 5; i++) {
            h.runAtTickTime(25 + i * 8, () -> press(h, part, true));
            h.runAtTickTime(29 + i * 8, () -> press(h, part, false));
        }
        h.runAtTickTime(25 + 3 * 8 + 6, () -> h.assertTrue(head.plc.value(count) == 4 && !head.plc.out[0], "done too early: " + head.plc.value(count)));
        h.runAtTickTime(80, () -> {
            h.assertTrue(head.plc.value(count) == 5, "count " + head.plc.value(count));
            h.assertTrue(head.plc.out[0] && lit(h, done) && !lit(h, filling), "batch done lamp");
            press(h, remove, true);
        });
        h.runAtTickTime(84, () -> press(h, remove, false));
        h.runAtTickTime(95, () -> {
            h.assertTrue(head.plc.value(count) == 4 && !head.plc.out[0] && head.plc.out[1] && lit(h, filling), "after remove: " + head.plc.value(count));
            press(h, reset, true);
        });
        h.runAtTickTime(99, () -> press(h, reset, false));
        h.runAtTickTime(110, () -> {
            h.assertTrue(head.plc.value(count) == 0, "reset: " + head.plc.value(count));
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) h.getLevel().getBlockEntity(p(h, n, 16, 1, 0));
            h.assertTrue(hmi != null && hmi.layout().cols() == 3 && hmi.layout().rows() == 2 && hmi.master().config().contains("Screens"), "HMI wall");
            finish(h, n);
        });
    }

    // ---- 3. traffic
    /** The cycle runs by itself; a pedestrian request shortens the green and gives the pedestrians a green during the red. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "demo_traffic")
    public static void demoTraffic(GameTestHelper h) {
        String n = "traffic";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        BlockPos ped = p(h, n, 3, 0, 3);
        boolean[] o = head.plc.out;
        h.runAtTickTime(10, () -> {
            running(h, head);
            press(h, ped, true);
        });
        h.runAtTickTime(14, () -> press(h, ped, false));
        h.runAtTickTime(40, () -> h.assertTrue(o[2] && !o[0] && !o[1] && o[3] && !o[4], "green phase: " + java.util.Arrays.toString(java.util.Arrays.copyOf(o, 5))));
        h.runAtTickTime(85, () -> h.assertTrue(o[1] && !o[0] && !o[2], "yellow phase: " + java.util.Arrays.toString(java.util.Arrays.copyOf(o, 5))));
        h.runAtTickTime(150, () -> h.assertTrue(o[0] && !o[1] && !o[2] && o[4] && !o[3], "red phase with pedestrian green: " + java.util.Arrays.toString(java.util.Arrays.copyOf(o, 5))));
        h.runAtTickTime(232, () -> h.assertTrue(o[0] && o[1] && !o[2], "red + yellow: " + java.util.Arrays.toString(java.util.Arrays.copyOf(o, 5))));
        h.runAtTickTime(290, () -> {
            h.assertTrue(o[2] && !o[0] && o[3] && !o[4], "green again: " + java.util.Arrays.toString(java.util.Arrays.copyOf(o, 5)));
            // night lever: flashing yellow only
            BlockPos lever = p(h, n, 5, 0, 3);
            h.getLevel().setBlock(lever, h.getLevel().getBlockState(lever).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        boolean[] flash = new boolean[2];
        for (int t = 310; t <= 350; t++) h.runAtTickTime(t, () -> {
            h.assertTrue(!o[0] && !o[2] && !o[3] && !o[4], "night mode: only yellow may light");
            flash[o[1] ? 1 : 0] = true;
        });
        h.runAtTickTime(351, () -> {
            h.assertTrue(flash[0] && flash[1], "yellow does not flash at night");
            finish(h, n);
        });
    }

    // ---- 4. analog
    /** A redstone strength on the hopper channel is scaled to percent in ST, drives the lamp bar through the AQ-4 and the alarm lamp. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "demo_analog")
    public static void demoAnalog(GameTestHelper h) {
        String n = "analog";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        int level = Operand.of(Operand.MW, 0);
        BlockPos source = p(h, n, 3, 1, 2), alarm = p(h, n, 12, 1, 2);
        h.runAtTickTime(40, () -> {
            running(h, head);
            float raw = head.plc.iw[0], pct = head.plc.value(level);
            h.assertTrue(raw >= 1 && Math.abs(pct - raw * 100f / 15f) < 0.01f, "scaling: raw " + raw + " level " + pct);
            int lamps = 0;
            for (int i = 0; i < 15; i++) if (lit(h, p(h, n, 17 + i, 0, 2))) lamps++;
            h.assertTrue(lamps == Math.round(pct * 15f / 100f), "lamp bar shows " + lamps + " for " + pct + " % (raw " + raw + ", module power "
                    + h.getLevel().getBlockState(p(h, n, 15, 1, 2)).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER)
                    + ", dust " + h.getLevel().getBlockState(p(h, n, 16, 1, 2)).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER) + ")");
            h.getLevel().setBlock(source, Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(head.plc.iw[0] == 15 && head.plc.value(level) == 100, "full signal: raw " + head.plc.iw[0] + " level " + head.plc.value(level));
            h.assertTrue(head.plc.out[0] && lit(h, alarm), "high alarm");
            h.assertTrue(lit(h, p(h, n, 17, 0, 2)) && lit(h, p(h, n, 31, 0, 2)), "lamp bar not full");
            h.getLevel().setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(160, () -> {
            h.assertTrue(head.plc.value(level) < 100 && !head.plc.out[0] && !lit(h, alarm) && !lit(h, p(h, n, 31, 0, 2)), "back to the hopper level: " + head.plc.value(level));
            finish(h, n);
        });
    }

    // ---- 5. keypad drive
    /** No PLC: the keypad run at the preset the demo selected; the motor (when MDG or Create is there) turns. */
    @GameTest(template = "empty", timeoutTicks = 900, batch = "demo_keypad")
    public static void demoDriveKeypad(GameTestHelper h) {
        String n = "drive_keypad";
        build(h, n);
        var drive = (DriveBlockEntity) h.getLevel().getBlockEntity(p(h, n, 8, 0, 2));
        h.assertTrue(drive != null && drive.cfg.name.equals("Keypad drive"), "no drive");
        h.runAtTickTime(5, () -> drive.keyRun = true);
        h.runAtTickTime(100, () -> {
            h.assertTrue(drive.energy() > 0, "the demo power block does not feed the drive");
            h.assertTrue(!drive.networked(), "networked without a PLC");
            h.assertTrue(Math.abs(drive.logic.actual - 128) < 0.5f, "keypad speed " + drive.logic.actual);
            h.assertTrue(!Lessons.lastMotorKind.equals("mdg") || drive.hasMotor(), "the drive does not see the " + Lessons.lastMotorKind + " motor");
            var lap = h.getLevel().getBlockEntity(p(h, n, 12, 0, 2));
            h.assertTrue(lap instanceof com.jambonbeurre78.automation.station.LaptopBlockEntity, "no laptop");
        });
        h.runAtTickTime(600, () -> {
            h.assertTrue(motorTurns(h, 20), "the " + Lessons.lastMotorKind + " motor does not turn");
            drive.keyRun = false;
            finish(h, n);
        });
    }

    // ---- 6. drive on the PLC
    /** HMI bits start the drive over the NET card: preset 3 (96 rpm), then preset 8 (256 rpm); a fast stop is absorbed by the resistor. */
    @GameTest(template = "empty", timeoutTicks = 1000, batch = "demo_drive")
    public static void demoDrive(GameTestHelper h) {
        String n = "drive";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var drive = (DriveBlockEntity) h.getLevel().getBlockEntity(p(h, n, 11, 0, 2));
        h.assertTrue(drive != null && drive.cfg.address == 1, "no drive");
        h.runAtTickTime(20, () -> {
            running(h, head);
            h.assertTrue(drive.networked(), "the NET card does not reach the drive");
            h.assertTrue(drive.hasResistor(), "the drive does not see its braking resistor");
            head.plc.mem[0] = true;   // HMI_Start
        });
        h.runAtTickTime(24, () -> head.plc.mem[0] = false);
        h.runAtTickTime(120, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 96) < 0.5f, "preset 3: " + drive.logic.actual);
            h.assertTrue(head.plc.iw[9] == 96 && head.plc.value(Operand.of(Operand.MW, 1)) == 96, "speed word " + head.plc.iw[9]);
            h.assertTrue(head.plc.mem[8] && head.plc.mem[9] && !head.plc.mem[10], "status bits running / at speed");
            head.plc.mw[0] = 8;   // HMI_Preset
        });
        h.runAtTickTime(220, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 256) < 0.5f, "preset 8: " + drive.logic.actual);
            head.plc.mem[1] = true;   // HMI_Stop
        });
        h.runAtTickTime(224, () -> head.plc.mem[1] = false);
        h.runAtTickTime(320, () -> {
            // without a motor the fast stop is over; a real motor has inertia and may use the resistor up (then it runs down by itself)
            h.assertTrue(drive.logic.fault == com.jambonbeurre78.automation.drive.DriveLogic.FAULT_NONE, "tripped on a fast stop: fault " + drive.logic.fault);
            h.assertTrue(Lessons.lastMotorKind.equals("none") ? drive.logic.actual == 0 : drive.logic.actual < 256, "fast stop: speed " + drive.logic.actual);
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) h.getLevel().getBlockEntity(p(h, n, 5, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 3 && hmi.grid() != null, "HMI wall on the network");
            var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) h.getLevel().getBlockEntity(p(h, n, 2, 0, 2));
            h.assertTrue(lap != null && lap.project.programTag().equals(head.plc.programTag()), "laptop does not hold the project");
        });
        h.runAtTickTime(560, () -> {
            h.assertTrue(drive.logic.actual == 0 && drive.logic.fault == com.jambonbeurre78.automation.drive.DriveLogic.FAULT_NONE, "stopped: speed " + drive.logic.actual + " fault " + drive.logic.fault);
            h.assertTrue(!head.plc.mem[8] && !head.plc.mem[10], "status bits after the stop");
            head.plc.mem[0] = true;
        });
        h.runAtTickTime(564, () -> head.plc.mem[0] = false);
        h.runAtTickTime(900, () -> {
            h.assertTrue(motorTurns(h, 20), "the " + Lessons.lastMotorKind + " motor does not turn");
            h.assertTrue(!Lessons.lastMotorKind.equals("mdg") || drive.hasMotor(), "the drive does not see the motor");
            finish(h, n);
        });
    }

    // ---- 7. robot
    /** HMI Start: the robot loads the furnace from chest 1 with the filter (cobblestone stays), unloads the ingots into chest 2, the PLC counts them. */
    @GameTest(template = "empty", timeoutTicks = 700, batch = "demo_robot")
    public static void demoRobot(GameTestHelper h) {
        String n = "robot";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var robot = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(p(h, n, 10, 0, 3));
        var in = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(Lessons.lastChestIn);
        var furnace = (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) level.getBlockEntity(Lessons.lastFurnace);
        var out = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(Lessons.lastChestOut);
        h.assertTrue(robot != null && robot.cfg.address == 1 && robot.cfg.points[3] != null, "no robot");
        h.runAtTickTime(20, () -> {
            running(h, head);
            h.assertTrue(robot.networked(), "the NET card does not reach the robot");
            h.assertTrue(robot.energy() > 0, "the demo power block does not feed the robot");
            h.assertTrue(head.plc.iw[8] == robot.statusWord() && !robot.isRunning(), "idle status word " + head.plc.iw[8]);
            head.plc.mem[0] = true;   // HMI_Start
        });
        h.runAtTickTime(24, () -> head.plc.mem[0] = false);
        h.runAtTickTime(100, () -> {
            h.assertTrue(robot.isRunning() && head.plc.mem[8], "not running: mem " + head.plc.mem[8]);
            int raw = 0, cobble = 0;
            for (int i = 0; i < in.getContainerSize(); i++) {
                if (in.getItem(i).is(net.minecraft.world.item.Items.RAW_IRON)) raw += in.getItem(i).getCount();
                if (in.getItem(i).is(net.minecraft.world.item.Items.COBBLESTONE)) cobble += in.getItem(i).getCount();
            }
            h.assertTrue(raw == 60 && cobble == 16, "chest 1: " + raw + " raw iron, " + cobble + " cobblestone (the filter takes 4 raw iron only)");
            h.assertTrue(furnace.getItem(0).is(net.minecraft.world.item.Items.RAW_IRON) || furnace.getItem(2).is(net.minecraft.world.item.Items.IRON_INGOT), "furnace not loaded: " + furnace.getItem(0));
        });
        // smelting takes 10 s per ingot: hand the robot ingots instead of waiting
        h.runAtTickTime(130, () -> furnace.setItem(2, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 3)));
        h.runAtTickTime(330, () -> {
            int ingots = 0;
            for (int i = 0; i < out.getContainerSize(); i++) if (out.getItem(i).is(net.minecraft.world.item.Items.IRON_INGOT)) ingots += out.getItem(i).getCount();
            // the 3 handed over, plus the one the furnace smelted by itself since the first load
            h.assertTrue(ingots >= 3 && ingots <= 4, "chest 2 has " + ingots + " ingots");
            h.assertTrue(Math.round(head.plc.mw[1]) >= 3 && Math.round(head.plc.mw[1]) <= ingots, "part counter " + head.plc.mw[1] + " for " + ingots + " ingots");
            h.assertTrue(robot.logic.faultCode() == 0, "fault " + robot.logic.faultCode());
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(p(h, n, 4, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 3 && hmi.grid() != null, "HMI wall on the network");
            var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(p(h, n, 2, 0, 2));
            h.assertTrue(lap != null && lap.project.programTag().equals(head.plc.programTag()), "laptop does not hold the project");
            head.plc.mem[1] = true;   // HMI_Stop
        });
        h.runAtTickTime(334, () -> head.plc.mem[1] = false);
        h.runAtTickTime(420, () -> {
            h.assertTrue(!robot.isRunning() && !head.plc.mem[8], "still running after Stop");
            finish(h, n);
        });
    }

    // ---- 8-11. robot lessons
    private static int held(net.minecraft.world.level.Level level, BlockPos chest, net.minecraft.world.item.Item item) {
        var c = (net.minecraft.world.Container) level.getBlockEntity(chest);
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    private static int items(net.minecraft.world.level.Level level, BlockPos chest) {
        var c = (net.minecraft.world.Container) level.getBlockEntity(chest);
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    private static void pulse(GameTestHelper h, SectionBlockEntity head, int bit, int tick) {
        h.runAtTickTime(tick, () -> head.plc.mem[bit] = true);
        h.runAtTickTime(tick + 4, () -> head.plc.mem[bit] = false);
    }

    /** Lesson 8: ores, food and the rest end in their own bins, and the PLC counts each bin. */
    @GameTest(template = "empty", timeoutTicks = 640, batch = "demo_robot_sort")
    public static void demoRobotSort(GameTestHelper h) {
        view = "st";
        runRobotSort(h);
    }

    /** The same lesson with its program in LAD (/mca demo robot_sort lad): same behaviour, same checks. */
    @GameTest(template = "empty", timeoutTicks = 640, batch = "demo_robot_sort_lad")
    public static void demoRobotSortLad(GameTestHelper h) {
        view = "lad";
        runRobotSort(h);
    }

    private static void runRobotSort(GameTestHelper h) {
        String n = "robot_sort";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var robot = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(Lessons.lastRobot);
        h.runAtTickTime(40, () -> {
            running(h, head);
            h.assertTrue(robot.networked() && robot.energy() > 0, "robot not on the network or not powered: net " + robot.networked() + " e " + robot.energy() + " plc " + head.plc.running + " qw8 " + head.plc.qw[8]);
        });
        pulse(h, head, 0, 44);
        h.runAtTickTime(520, () -> {
            h.assertTrue(items(level, Lessons.lastChestIn) == 0, "the mixed chest still holds " + items(level, Lessons.lastChestIn));
            var ores = Lessons.lastBins[0];
            var food = Lessons.lastBins[1];
            var rest = Lessons.lastBins[2];
            h.assertTrue(held(level, ores, net.minecraft.world.item.Items.IRON_ORE) == 6 && held(level, ores, net.minecraft.world.item.Items.GOLD_ORE) == 4 && items(level, ores) == 10, "bin A (ores) holds " + items(level, ores));
            h.assertTrue(held(level, food, net.minecraft.world.item.Items.BREAD) == 5 && held(level, food, net.minecraft.world.item.Items.APPLE) == 3 && held(level, food, net.minecraft.world.item.Items.COOKED_BEEF) == 2 && items(level, food) == 10, "bin B (food) holds " + items(level, food));
            h.assertTrue(held(level, rest, net.minecraft.world.item.Items.COBBLESTONE) == 7 && held(level, rest, net.minecraft.world.item.Items.STICK) == 4 && held(level, rest, net.minecraft.world.item.Items.FEATHER) == 3 && items(level, rest) == 14, "bin C (rest) holds " + items(level, rest));
            h.assertTrue(Math.round(head.plc.mw[1]) == 10 && Math.round(head.plc.mw[2]) == 10 && Math.round(head.plc.mw[3]) == 14 && Math.round(head.plc.mw[4]) == 34,
                    "counters " + head.plc.mw[1] + " " + head.plc.mw[2] + " " + head.plc.mw[3] + " " + head.plc.mw[4]);
            h.assertTrue(robot.logic.faultCode() == 0, "fault " + robot.logic.faultCode());
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(p(h, n, 4, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 3 && hmi.grid() != null, "HMI wall on the network");
            var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(p(h, n, 2, 0, 2));
            h.assertTrue(lap != null && lap.project.programTag().equals(head.plc.programTag()), "laptop does not hold the project");
            finish(h, n);
        });
    }

    /** Lesson 9: 24 parts go into four chests, 6 each in order; the PLC lights the full lamp and the reset button starts over. */
    @GameTest(template = "empty", timeoutTicks = 1350, batch = "demo_robot_palletize")
    public static void demoRobotPalletize(GameTestHelper h) {
        view = "st";
        runRobotPalletize(h);
    }

    /** The same lesson with its program in LAD (/mca demo robot_palletize lad): same behaviour, same checks. */
    @GameTest(template = "empty", timeoutTicks = 1350, batch = "demo_robot_palletize_lad")
    public static void demoRobotPalletizeLad(GameTestHelper h) {
        view = "lad";
        runRobotPalletize(h);
    }

    private static void runRobotPalletize(GameTestHelper h) {
        String n = "robot_palletize";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var ingot = net.minecraft.world.item.Items.IRON_INGOT;
        var robot = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(Lessons.lastRobot);
        h.runAtTickTime(40, () -> {
            running(h, head);
            h.assertTrue(robot.networked() && robot.energy() > 0, "robot not on the network or not powered: net " + robot.networked() + " e " + robot.energy() + " plc " + head.plc.running + " qw8 " + head.plc.qw[8]);
            h.assertTrue(!lit(h, p(h, n, 16, 1, 2)), "lamp on at the start");
        });
        pulse(h, head, 0, 44);
        h.runAtTickTime(270, () -> {
            // pallets are filled in order: a later chest never holds parts while an earlier one is not full
            for (int i = 1; i < 4; i++)
                h.assertTrue(held(level, Lessons.lastBins[i], ingot) == 0 || held(level, Lessons.lastBins[i - 1], ingot) == 6, "pallet " + (i + 1) + " started before pallet " + i + " was full");
            h.assertTrue(held(level, Lessons.lastBins[0], ingot) > 0, "pallet 1 empty");
        });
        h.runAtTickTime(1020, () -> {
            for (int i = 0; i < 4; i++) h.assertTrue(held(level, Lessons.lastBins[i], ingot) == 6, "pallet " + (i + 1) + " holds " + held(level, Lessons.lastBins[i], ingot));
            h.assertTrue(held(level, Lessons.lastChestIn, ingot) == 4, "source holds " + held(level, Lessons.lastChestIn, ingot));
            h.assertTrue(head.plc.mem[12] && lit(h, p(h, n, 16, 1, 2)), "pallet full lamp: bit " + head.plc.mem[12]);
            h.assertTrue(Math.round(head.plc.mw[5]) == 24 && Math.round(head.plc.mw[1]) == 6 && Math.round(head.plc.mw[4]) == 6, "counters " + head.plc.mw[5]);
            h.assertTrue(!robot.isRunning(), "robot still running");
            press(h, p(h, n, 14, 0, 3), true);   // the red push button: a new pallet
        });
        h.runAtTickTime(1060, () -> {
            h.assertTrue(!head.plc.mem[12] && !lit(h, p(h, n, 16, 1, 2)) && Math.round(head.plc.mw[5]) == 0, "reset: full " + head.plc.mem[12] + " total " + head.plc.mw[5]);
            finish(h, n);
        });
    }

    /** Lesson 10: the robot loads the blast furnace, waits at WAIT_INPUT until the PLC timer says done, and only then unloads. */
    @GameTest(template = "empty", timeoutTicks = 540, batch = "demo_robot_tending")
    public static void demoRobotTending(GameTestHelper h) {
        view = "st";
        runRobotTending(h);
    }

    /** The same lesson with its program in LAD (/mca demo robot_tending lad): same behaviour, same checks. */
    @GameTest(template = "empty", timeoutTicks = 540, batch = "demo_robot_tending_lad")
    public static void demoRobotTendingLad(GameTestHelper h) {
        view = "lad";
        runRobotTending(h);
    }

    private static void runRobotTending(GameTestHelper h) {
        String n = "robot_tending";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var robot = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(Lessons.lastRobot);
        var furnace = (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) level.getBlockEntity(Lessons.lastFurnace);
        h.assertTrue(level.getBlockState(Lessons.lastFurnace).is(Blocks.BLAST_FURNACE), "no blast furnace");
        h.runAtTickTime(40, () -> {
            running(h, head);
            h.assertTrue(robot.networked() && robot.energy() > 0, "robot not on the network or not powered: net " + robot.networked() + " e " + robot.energy() + " plc " + head.plc.running + " qw8 " + head.plc.qw[8]);
        });
        pulse(h, head, 0, 44);
        h.runAtTickTime(170, () -> {
            h.assertTrue(furnace.getItem(0).is(net.minecraft.world.item.Items.RAW_IRON) || furnace.getItem(2).is(net.minecraft.world.item.Items.IRON_INGOT), "furnace not loaded: " + furnace.getItem(0));
            h.assertTrue(head.plc.iw[9] == 3 && head.plc.mem[9], "the robot should wait at step 3: step " + head.plc.iw[9]);
            h.assertTrue(head.plc.mem[13] && !head.plc.mem[12], "busy lamp: busy " + head.plc.mem[13] + " done " + head.plc.mem[12]);
            h.assertTrue(held(level, Lessons.lastChestOut, net.minecraft.world.item.Items.IRON_INGOT) == 0, "unloaded before the end");
        });
        h.runAtTickTime(270, () -> h.assertTrue(held(level, Lessons.lastChestOut, net.minecraft.world.item.Items.IRON_INGOT) == 0 && head.plc.iw[9] == 3, "unloaded early, step " + head.plc.iw[9]));
        h.runAtTickTime(500, () -> {
            h.assertTrue(held(level, Lessons.lastChestOut, net.minecraft.world.item.Items.IRON_INGOT) == 2, "output chest holds " + held(level, Lessons.lastChestOut, net.minecraft.world.item.Items.IRON_INGOT));
            h.assertTrue(Math.round(head.plc.mw[1]) == 2, "part counter " + head.plc.mw[1]);
            h.assertTrue(robot.logic.faultCode() == 0, "fault " + robot.logic.faultCode());
            finish(h, n);
        });
    }

    /** Lesson 11: A feeds the buffer, B empties it; never both at the buffer; the E-stop holds both and Reset lets them finish. */
    @GameTest(template = "empty", timeoutTicks = 900, batch = "demo_robot_cell")
    public static void demoRobotCell(GameTestHelper h) {
        view = "st";
        runRobotCell(h);
    }

    /** The same lesson with its program in LAD (/mca demo robot_cell lad): same behaviour, same checks. */
    @GameTest(template = "empty", timeoutTicks = 900, batch = "demo_robot_cell_lad")
    public static void demoRobotCellLad(GameTestHelper h) {
        view = "lad";
        runRobotCell(h);
    }

    private static void runRobotCell(GameTestHelper h) {
        String n = "robot_cell";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var a = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(Lessons.lastRobot);
        var b = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(Lessons.lastRobotB);
        var copper = net.minecraft.world.item.Items.COPPER_INGOT;
        h.assertTrue(a != null && b != null && a.cfg.address == 1 && b.cfg.address == 2, "two robots expected");
        h.runAtTickTime(40, () -> {
            running(h, head);
            h.assertTrue(a.networked() && b.networked() && a.energy() > 0 && b.energy() > 0, "robots not on the network or not powered");
        });
        pulse(h, head, 0, 44);
        // the interlock: A placing into the buffer (step 3) and B picking from it (step 2) must never overlap
        boolean[] overlap = new boolean[1];
        for (int t = 30; t < 800; t += 2)
            h.runAtTickTime(t, () -> {
                if (a.logic.pc == 2 && b.logic.pc == 1 && (a.logic.moving() || a.logic.waiting) && (b.logic.moving() || b.logic.waiting)) overlap[0] = true;
            });
        int[] moved = new int[1];
        pulse(h, head, 2, 130);   // E-STOP in the middle of the work
        h.runAtTickTime(160, () -> {
            h.assertTrue(!a.isRunning() && !b.isRunning() && head.plc.mem[15], "E-stop: robots running " + a.isRunning() + " " + b.isRunning());
            moved[0] = held(level, Lessons.lastChestOut, copper);
        });
        h.runAtTickTime(220, () -> {
            h.assertTrue(held(level, Lessons.lastChestOut, copper) == moved[0] && !a.logic.moving() && !b.logic.moving(), "something moved during the E-stop");
        });
        pulse(h, head, 3, 230);   // Reset
        pulse(h, head, 0, 240);   // Start
        h.runAtTickTime(780, () -> {
            h.assertTrue(!overlap[0], "both robots were at the buffer together");
            h.assertTrue(held(level, Lessons.lastChestOut, copper) == 20, "output chest holds " + held(level, Lessons.lastChestOut, copper) + " (buffer " + held(level, Lessons.lastBuffer, copper) + ", input " + held(level, Lessons.lastChestIn, copper) + ")");
            h.assertTrue(Math.round(head.plc.mw[1]) == 20 && Math.round(head.plc.mw[0]) == 0, "counters out " + head.plc.mw[1] + " buffer " + head.plc.mw[0]);
            h.assertTrue(a.logic.faultCode() == 0 && b.logic.faultCode() == 0, "faults");
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(p(h, n, 2, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 4 && hmi.grid() != null, "HMI wall on the network");
            finish(h, n);
        });
    }

    // ---- showcases
    private static String diag(net.minecraft.world.level.Level level, com.jambonbeurre78.automation.robot.RobotBlockEntity[] robots) {
        StringBuilder b = new StringBuilder();
        for (var f : FactoryDemos.furnaces)
            if (level.getBlockEntity(f) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity fe) b.append("F[").append(fe.getItem(0)).append(" ").append(fe.getItem(2)).append("] ");
        for (var r : robots) b.append("R pc=").append(r.logic.pc).append(" fault=").append(r.logic.faultCode()).append(" ");
        for (var r : robots) b.append("held=").append(r.heldCount()).append(" ");
        for (int x = 0; x < 8; x++) {
            var pos = FactoryDemos.lineStart.east(x);
            var hc = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, pos, net.minecraft.core.Direction.UP);
            if (hc != null && !(level.getBlockEntity(pos) instanceof net.minecraft.world.Container)) b.append("B").append(x).append("=").append(hc.getStackInSlot(0)).append(" ");
            if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container c) b.append("L").append(x).append("=").append(c.getItem(0)).append(c.getItem(1)).append(" ");
        }
        b.append("raw=").append(items(level, FactoryDemos.rawChest));
        return b.toString();
    }

    /** The robot factory: raw chest to pallets through four robots, one PLC; E-stop in the middle; stack light follows. */
    @GameTest(template = "empty", timeoutTicks = 1500, batch = "demo_robot_factory")
    public static void demoRobotFactory(GameTestHelper h) {
        view = "st";
        runRobotFactory(h);
    }

    /** The same lesson with its program in LAD (/mca demo robot_factory lad): same behaviour, same checks. */
    @GameTest(template = "empty", timeoutTicks = 1500, batch = "demo_robot_factory_lad")
    public static void demoRobotFactoryLad(GameTestHelper h) {
        view = "lad";
        runRobotFactory(h);
    }

    private static void runRobotFactory(GameTestHelper h) {
        String n = "robot_factory";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var iron = net.minecraft.world.item.Items.IRON_INGOT;
        var robots = new com.jambonbeurre78.automation.robot.RobotBlockEntity[4];
        for (int i = 0; i < 4; i++) {
            robots[i] = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(FactoryDemos.robots[i]);
            h.assertTrue(robots[i] != null && robots[i].cfg.address == i + 1, "robot " + (i + 1));
        }
        BlockPos[] pal = FactoryDemos.pallets.clone(), bins = {FactoryDemos.ironBin, FactoryDemos.goldBin};
        BlockPos raw = FactoryDemos.rawChest;
        h.assertTrue(!FactoryDemos.lineKind.equals("none"), "no transport line");
        BlockPos red = p(h, n, 24, 2, 3), amber = p(h, n, 24, 1, 3), green = p(h, n, 24, 0, 3);
        h.runAtTickTime(80, () -> {
            running(h, head);
            for (var r : robots) h.assertTrue(r.networked() && r.energy() > 0, "robot not on the network or not powered: net " + r.networked() + " e " + r.energy() + " plc " + head.plc.running + " qw8 " + head.plc.qw[8]);
            h.assertTrue(!lit(h, green) && lit(h, amber) && !lit(h, red), "stack light before the start: amber only");
        });
        pulse(h, head, 0, 84);
        h.runAtTickTime(170, () -> {
            h.assertTrue(lit(h, green) && !lit(h, amber), "green while running");
            pulse(h, head, 2, 171);   // E-STOP
        });
        h.runAtTickTime(200, () -> {
            for (var r : robots) h.assertTrue(!r.isRunning(), "robot running during the E-stop");
            h.assertTrue(lit(h, red) && !lit(h, green), "red during the E-stop");
        });
        pulse(h, head, 3, 210);   // Reset
        pulse(h, head, 0, 220);   // Start
        h.runAtTickTime(1400, () -> {
            for (int i = 0; i < 4; i++) h.assertTrue(held(level, pal[i], iron) == 2, "pallet " + (i + 1) + " holds " + held(level, pal[i], iron) + " (raw " + items(level, raw) + ", line " + FactoryDemos.lineKind + ", iron bin " + items(level, bins[0]) + ", gold bin " + items(level, bins[1]) + ", mw " + head.plc.mw[0] + " " + head.plc.mw[1] + " " + head.plc.mw[4] + ") " + diag(level, robots));
            h.assertTrue(held(level, bins[1], net.minecraft.world.item.Items.GOLD_INGOT) == 2 && items(level, bins[0]) == 0 && items(level, raw) == 0, "bins: iron " + items(level, bins[0]) + " gold " + items(level, bins[1]) + " | " + diag(level, robots));
            h.assertTrue(Math.round(head.plc.mw[4]) == 8 && Math.round(head.plc.mw[0]) == 10, "counters pallets " + head.plc.mw[4] + " loaded " + head.plc.mw[0]);
            h.assertTrue(head.plc.mem[13], "pallets full bit");
            h.assertTrue(lit(h, amber) && !lit(h, red) && !lit(h, green), "amber when the pallets are full");
            for (var r : robots) h.assertTrue(r.logic.faultCode() == 0, "fault " + r.logic.faultCode());
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(p(h, n, 8, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 4 && hmi.grid() != null, "HMI wall on the network");
            finish(h, n);
        });
    }

    /** The mega factory builds with whatever is loaded, says what it skipped, and its PLC runs without error. */
    @GameTest(template = "empty", timeoutTicks = 1300, batch = "demo_mega_factory")
    public static void demoMegaFactory(GameTestHelper h) {
        String n = "mega_factory";
        var lines = build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        h.assertTrue(!FactoryDemos.built.isEmpty(), "nothing built");
        h.assertTrue(!ModList.get().isLoaded("mekanism") == FactoryDemos.skipped.contains("mekanism"), "skipped list: " + FactoryDemos.skipped);
        for (int i = 0; i < 3; i++) {
            var r = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(FactoryDemos.robots[i]);
            h.assertTrue(r != null && r.cfg.address == i + 1, "robot " + (i + 1));
        }
        h.runAtTickTime(80, () -> {
            running(h, head);
            for (int i = 0; i < 3; i++) h.assertTrue(((com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(FactoryDemos.robots[i])).networked(), "robot not on the network");
        });
        pulse(h, head, 0, 84);
        h.runAtTickTime(1200, () -> {
            running(h, head);
            int pallets = 0;
            for (int i = 0; i < 3; i++) pallets += items(level, FactoryDemos.pallets[i]);
            if (FactoryDemos.built.contains("create:mechanical_press")) {
                var dep = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, p(h, n, 10, 0, 5), net.minecraft.core.Direction.UP);
                org.slf4j.LoggerFactory.getLogger("mcautomation").info("mega_factory press: depot {} press speed {} motor speed {}", dep == null ? "none" : dep.getStackInSlot(0), motorSpeed(level.getBlockEntity(p(h, n, 10, 2, 5))), motorSpeed(level.getBlockEntity(p(h, n, 11, 2, 5))));
            }
            for (int x = 4; x <= 6; x += 2) {
                var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, p(h, n, x, 0, 5), null);
                StringBuilder sb = new StringBuilder();
                if (cap != null) for (int i = 0; i < cap.getSlots(); i++) sb.append(cap.getStackInSlot(i)).append(" ");
                org.slf4j.LoggerFactory.getLogger("mcautomation").info("mega_factory machine x={}: {}", x, sb);
            }
            org.slf4j.LoggerFactory.getLogger("mcautomation").info("mega_factory: built {} skipped {} line {} pallets {} mw {}", FactoryDemos.built, FactoryDemos.skipped, FactoryDemos.lineKind, pallets, head.plc.mw[0]);
            h.assertTrue(pallets > 0, "nothing reached the pallets (line " + FactoryDemos.lineKind + ", built " + FactoryDemos.built + ")");
            for (int i = 0; i < 3; i++) {
                var r = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(FactoryDemos.robots[i]);
                org.slf4j.LoggerFactory.getLogger("mcautomation").info("mega_factory robot {} fault {} step {}", i + 1, r.logic.faultCode(), r.logic.pc);
                h.assertTrue(r.logic.faultCode() == 0, "mega_factory robot " + (i + 1) + " fault " + r.logic.faultCode() + " step " + r.logic.pc);
            }
            finish(h, n);
        });
    }

    /** complete_demo: the plots do not overlap, every demo is built in its plot, and every PLC is in RUN. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "demo_complete")
    public static void demoComplete(GameTestHelper h) {
        BlockPos at = h.absolutePos(new BlockPos(0, 2, 0)).offset(3000, 0, 3000);
        var plots = CompleteDemo.plan(at);
        h.assertTrue(plots.size() >= 12, "plots " + plots.size());
        h.assertTrue(CompleteDemo.noOverlap(plots), "plots overlap");
        var lines = Demos.build(h.getLevel(), at, "complete_demo");
        h.assertTrue(lines.size() == plots.size() + 2, "chat lines " + lines.size());
        h.assertTrue(lines.get(1).getString().contains("basics") && lines.get(plots.size()).getString().contains("robot_factory") || FactoryDemos.megaAvailable(), "chat order");
        h.runAtTickTime(plots.size() + 60, () -> {
            for (var p : plots) {
                var be = h.getLevel().getBlockEntity(Lessons.origin(p.at(), p.name()));
                if (p.name().equals("drive_keypad")) {
                    h.assertTrue(h.getLevel().getBlockState(p.at().offset(0, 1, 0)).is(Blocks.POLISHED_BLACKSTONE_BRICKS), "drive_keypad: no title board");
                    continue;
                }
                h.assertTrue(be instanceof SectionBlockEntity, p.name() + ": no cabinet");
                var head = (SectionBlockEntity) be;
                if (p.name().equals("drive_keypad")) continue;   // no PLC in that lesson
                h.assertTrue(head.plc.running, p.name() + ": PLC not in RUN");
                h.assertTrue(head.plc.stErrors().isEmpty(), p.name() + ": ST errors " + head.plc.stErrors());
                h.assertTrue(h.getLevel().getBlockState(p.at().offset(0, 1, 0)).is(Blocks.POLISHED_BLACKSTONE_BRICKS), p.name() + ": no title board");
            }
            h.succeed();
        });
    }

    /** The listing names every lesson in order and every demo text exists. */
    // ---- lessons 12-14: sensors, encoder, servo
    private static net.minecraft.world.entity.item.ItemEntity drop(ServerLevel level, BlockPos cell, net.minecraft.world.item.ItemStack stack) {
        return SensorTests.drop(level, cell, stack);
    }

    /** The lesson's motor, stood in for by the drive's own speed: the encoder and the Hall sensor read it whatever motor the environment has. */
    private static boolean[] plant(GameTestHelper h, String n, DriveBlockEntity drive, int mx) {
        BlockPos m = p(h, n, mx, 0, 2), m2 = p(h, n, mx + 1, 0, 2);
        boolean[] frozen = new boolean[1];
        com.jambonbeurre78.automation.sensor.ShaftSource.TEST_RPM.add(pos -> pos.equals(m) || pos.equals(m2) ? (frozen[0] ? 0 : drive.logic.actual) : Double.NaN);
        return frozen;
    }

    /** Lesson 12: each sensor lights its bit, its lamp and the HMI; the level is in percent; the beam is counted. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "demo_sensors")
    public static void demoSensors(GameTestHelper h) {
        view = "st";
        runSensors(h);
    }

    @GameTest(template = "empty", timeoutTicks = 300, batch = "demo_sensors_lad")
    public static void demoSensorsLad(GameTestHelper h) {
        view = "lad";
        runSensors(h);
    }

    private static void runSensors(GameTestHelper h) {
        String n = "sensors";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var items = new net.minecraft.world.entity.item.ItemEntity[5];
        h.runAtTickTime(35, () -> {
            running(h, head);
            for (int i = 0; i < 6; i++) h.assertFalse(head.plc.out[i], "Q0." + i + " on before anything is in front of a sensor");
            h.assertTrue(Math.abs(head.plc.mw[0] - 33.3f) < 0.5f, "level of the cauldron " + head.plc.mw[0]);
            items[0] = drop(level, p(h, n, 3, 0, 3), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT));
            level.setBlock(p(h, n, 5, 0, 4), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
            items[2] = drop(level, p(h, n, 7, 0, 4), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
            items[3] = drop(level, p(h, n, 9, 0, 3), new net.minecraft.world.item.ItemStack(Automation.MAGNET.get()));
            items[4] = drop(level, p(h, n, 11, 0, 3), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
            level.setBlock(p(h, n, 13, 0, 3), Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3), Block.UPDATE_ALL);
        });
        h.runAtTickTime(70, () -> {
            for (int i = 0; i < 6; i++) {
                h.assertTrue(head.plc.in[i], "I0." + i + " (sensor " + i + ") not on");
                h.assertTrue(head.plc.out[i], "Q0." + i + " not on");
                h.assertTrue(lit(h, p(h, n, 18 + i, 1, 2)), "lamp " + i + " not lit");
            }
            h.assertTrue(head.plc.mw[0] == 100f && Math.round(head.plc.mw[1]) == 1, "level " + head.plc.mw[0] + " beam count " + head.plc.mw[1]);
            for (var e : items) if (e != null) e.discard();
            level.setBlock(p(h, n, 5, 0, 4), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(p(h, n, 13, 0, 3), Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 1), Block.UPDATE_ALL);
        });
        h.runAtTickTime(100, () -> {
            for (int i = 0; i < 6; i++) {
                h.assertFalse(head.plc.out[i], "Q0." + i + " still on");
                h.assertFalse(lit(h, p(h, n, 18 + i, 1, 2)), "lamp " + i + " still lit");
            }
            h.assertTrue(Math.round(head.plc.mw[1]) == 1, "the count stays: " + head.plc.mw[1]);
            items[1] = drop(level, p(h, n, 7, 0, 3), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
        });
        h.runAtTickTime(125, () -> {
            h.assertTrue(Math.round(head.plc.mw[1]) == 2, "second crossing counted: " + head.plc.mw[1]);
            items[1].discard();
            head.plc.mem[0] = true;   // HMI Reset
        });
        h.runAtTickTime(135, () -> {
            h.assertTrue(Math.round(head.plc.mw[1]) == 0, "reset: " + head.plc.mw[1]);
            head.plc.mem[0] = false;
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(p(h, n, 5, 1, 0));
            h.assertTrue(hmi != null && hmi.master().layout().cols() == 3 && hmi.grid() != null, "HMI on the network");
            var ind = (com.jambonbeurre78.automation.sensor.SensorNode) level.getBlockEntity(Lessons.lastSensors[0]);
            h.assertTrue(ind != null && ind.cfg.range == 2 && ind.cfg.name.equals("Inductive") && ind.grid() != null, "sensors configured and on the network");
            finish(h, n);
        });
    }

    /** Lesson 13: Start turns the shaft; the HSC channel counts, gives rpm and angle; Zero, Load 1000 and the compare bit work; Stop holds the count. */
    @GameTest(template = "empty", timeoutTicks = 560, batch = "demo_encoder")
    public static void demoEncoder(GameTestHelper h) {
        view = "st";
        runEncoder(h);
    }

    @GameTest(template = "empty", timeoutTicks = 560, batch = "demo_encoder_lad")
    public static void demoEncoderLad(GameTestHelper h) {
        view = "lad";
        runEncoder(h);
    }

    private static void runEncoder(GameTestHelper h) {
        String n = "encoder";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        var drive = (DriveBlockEntity) level.getBlockEntity(Lessons.lastDrive);
        var enc = (com.jambonbeurre78.automation.sensor.SensorNode) level.getBlockEntity(Lessons.lastEncoder);
        var ang = (com.jambonbeurre78.automation.sensor.SensorNode) level.getBlockEntity(Lessons.lastAngle);
        plant(h, n, drive, 12);
        h.runAtTickTime(50, () -> {
            running(h, head);
            h.assertTrue(drive.networked() && enc != null && enc.networked(), "drive and encoder served by their cards");
            h.assertTrue(enc.cfg.address == 2 && enc.cfg.ppr == 100 && enc.cfg.cmp == 500 && ang != null, "encoder configured");
            h.assertTrue(Math.round(head.plc.mw[1]) == 0, "no count before Start: " + head.plc.mw[1]);
        });
        pulse(h, head, 0, 54);   // Start
        h.runAtTickTime(240, () -> {
            h.assertTrue(drive.logic.actual > 60, "the drive turns the shaft: " + drive.logic.actual);
            h.assertTrue(head.plc.mw[1] > 300, "count " + head.plc.mw[1]);
            h.assertTrue(Math.abs(head.plc.mw[2] - drive.logic.actual) < 20, "rpm " + head.plc.mw[2] + " against " + drive.logic.actual);
            h.assertTrue(head.plc.mw[3] > 3, "turns " + head.plc.mw[3]);
            h.assertTrue(head.plc.mw[4] >= 0 && head.plc.mw[4] < 360 && Math.abs(ang.analog() - ((ang.shaftCounts() % 360 + 360) % 360)) < 1.1, "angle " + head.plc.mw[4] + " sensor " + ang.analog());
            h.assertTrue(head.plc.mem[9], "compare lamp: count >= 500");
            h.assertTrue(head.plc.mem[10], "counting up");
        });
        pulse(h, head, 2, 250);   // Zero
        h.runAtTickTime(258, () -> h.assertTrue(head.plc.mw[1] < 250 && !head.plc.mem[9], "zeroed: " + head.plc.mw[1]));
        pulse(h, head, 3, 270);   // Load 1000
        h.runAtTickTime(280, () -> h.assertTrue(head.plc.mw[1] >= 1000 && head.plc.mw[1] < 1400, "preset 1000 loaded: " + head.plc.mw[1]));
        pulse(h, head, 1, 290);   // Stop
        h.runAtTickTime(520, () -> {
            h.assertTrue(drive.logic.actual < 1, "the drive stopped: " + drive.logic.actual);
            float c = head.plc.mw[1];
            h.assertTrue(Math.abs(head.plc.mw[2]) < 3 && c > 1000, "rpm back to 0, the count holds: " + head.plc.mw[2] + " / " + c);
            finish(h, n);
        });
    }

    /** Lesson 14: Power, Home on the Hall sensor, then 90 / 180 / 270 / 0 degrees from the HMI with no overshoot beyond the window; a seized shaft is a following error, Reset clears it. */
    @GameTest(template = "empty", timeoutTicks = 1800, batch = "demo_servo")
    public static void demoServo(GameTestHelper h) {
        view = "st";
        runServo(h);
    }

    @GameTest(template = "empty", timeoutTicks = 1800, batch = "demo_servo_lad")
    public static void demoServoLad(GameTestHelper h) {
        view = "lad";
        runServo(h);
    }

    private static void runServo(GameTestHelper h) {
        String n = "servo";
        build(h, n);
        SectionBlockEntity head = head(h, n);
        var level = h.getLevel();
        // with Create the motor and its shafts used to be built over the drive (the demo failed): the drive must still be there
        h.assertTrue(level.getBlockEntity(Lessons.lastDrive) instanceof DriveBlockEntity, "the motor and its shafts must not replace the drive: " + level.getBlockState(Lessons.lastDrive));
        var drive = (DriveBlockEntity) level.getBlockEntity(Lessons.lastDrive);
        boolean[] frozen = plant(h, n, drive, 12);
        double[] over = new double[1];
        int[] goal = {0};
        h.runAtTickTime(50, () -> {
            running(h, head);
            h.assertTrue(drive.servoMode() && drive.networked() && drive.encoder() != null, "servo mode, on the NET card, encoder found");
            h.assertTrue(drive.cfg.homeChannel == 0 && drive.cfg.unitsPerRev == 360, "configured");
            head.plc.mem[0] = true;   // Power
        });
        pulse(h, head, 2, 70);   // Home
        h.runAtTickTime(160, () -> {
            h.assertTrue(drive.servo.homed && head.plc.mem[12], "homed on the Hall sensor: " + drive.servo.homed + " fault " + drive.servo.fault);
            h.assertTrue(head.plc.mem[8], "ready");
            h.assertTrue(Math.abs(head.plc.mw[0]) <= 4, "position after homing " + head.plc.mw[0]);
        });
        int[][] moves = {{5, 90}, {6, 180}, {7, 270}, {4, 0}};
        double[] start = new double[1];
        for (int i = 0; i < moves.length; i++) {
            int bit = moves[i][0], deg = moves[i][1], t0 = 170 + i * 250;
            h.runAtTickTime(t0, () -> {
                goal[0] = deg;
                start[0] = drive.servo.position;
                over[0] = -1000;
            });
            pulse(h, head, bit, t0 + 2);
            for (int t = t0 + 10; t < t0 + 240; t += 2)
                h.runAtTickTime(t, () -> over[0] = Math.max(over[0], (drive.servo.position - goal[0]) * Math.signum(goal[0] - start[0])));
            h.runAtTickTime(t0 + 240, () -> {
                h.assertTrue(head.plc.mem[10], "in position at " + deg + ": position " + drive.servo.position + " fault " + drive.servo.fault + " status " + drive.servo.statusWord());
                h.assertTrue(Math.abs(head.plc.mw[0] - deg) <= 3, "Pos_Deg " + head.plc.mw[0] + " for " + deg);
                h.assertTrue(Math.abs(drive.servo.position - deg) <= 3 && !head.plc.mem[11], "arrived at " + deg + ": " + drive.servo.position);
                h.assertTrue(over[0] <= drive.cfg.window + 1.0, "overshoot " + over[0] + " beyond the window going to " + deg);
            });
        }
        // a seized shaft: following error, then a reset on a healthy shaft
        h.runAtTickTime(1180, () -> frozen[0] = true);
        pulse(h, head, 5, 1185);   // go to 90 with a jammed shaft
        h.runAtTickTime(1250, () -> {
            h.assertTrue(head.plc.mem[11] && Math.round(head.plc.mw[3]) == 1, "following error: fault " + head.plc.mem[11] + " code " + head.plc.mw[3]);
            frozen[0] = false;
        });
        pulse(h, head, 1, 1260);   // Reset
        h.runAtTickTime(1280, () -> h.assertTrue(!head.plc.mem[11] && drive.servo.fault == 0, "fault cleared by Reset"));
        h.runAtTickTime(1310, () -> {
            finish(h, n);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void demoListing(GameTestHelper h) {
        var list = Demos.listing();
        h.assertTrue(list.size() == 1 + Demos.NAMES.size(), "listing " + list.size());
        h.assertTrue(list.get(1).getString().startsWith("1. /mca demo basics") && list.get(6).getString().startsWith("6. /mca demo drive - ") && list.get(7).getString().startsWith("7. /mca demo robot - ") && list.get(11).getString().startsWith("11. /mca demo robot_cell - ") && list.size() == 1 + Demos.NAMES.size(), "order: " + list.get(1).getString());
        h.assertTrue(Demos.build(h.getLevel(), at(h, "basics"), "nope") == null, "unknown demo");
        h.succeed();
    }
}
