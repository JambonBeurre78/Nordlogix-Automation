package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.demo.Demos;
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
        return h.absolutePos(new BlockPos(Lessons.width(name) / 2, 2, 8));
    }

    private static List<Component> build(GameTestHelper h, String name) {
        List<Component> lines = Demos.build(h.getLevel(), at(h, name), name);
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
            for (int z = -3; z <= 6; z++)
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

    /** The listing names every lesson in order and every demo text exists. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void demoListing(GameTestHelper h) {
        var list = Demos.listing();
        h.assertTrue(list.size() == 1 + Demos.NAMES.size(), "listing " + list.size());
        h.assertTrue(list.get(1).getString().startsWith("1. /mca demo basics") && list.get(6).getString().startsWith("6. /mca demo drive - ") && list.get(7).getString().startsWith("7. /mca demo robot - "), "order: " + list.get(1).getString());
        h.assertTrue(Demos.build(h.getLevel(), at(h, "basics"), "nope") == null, "unknown demo");
        h.succeed();
    }
}
