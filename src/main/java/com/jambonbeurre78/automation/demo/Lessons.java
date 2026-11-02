package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.drive.DriveBlock;
import com.jambonbeurre78.automation.drive.DriveBlockEntity;
import com.jambonbeurre78.automation.drive.DriveConfig;
import com.jambonbeurre78.automation.io.ModuleNode;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.robot.RobotConfig;
import com.jambonbeurre78.automation.robot.RobotProgram;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;

/** The tutorial demos of /mca demo, in teaching order (basics -> servo). Each one is a small working installation. */
public final class Lessons {
    private Lessons() {}

    public static final List<String> NAMES = List.of("basics", "counter", "traffic", "analog", "drive_keypad", "drive", "robot",
            "robot_sort", "robot_palletize", "robot_tending", "robot_cell", "sensors", "encoder", "servo");
    private static final int[] STEPS = {4, 4, 4, 5, 4, 6, 6, 6, 6, 6, 6, 6, 6, 6};

    /** Number of numbered steps (signs and chat lines) of a lesson. */
    public static int steps(String name) { return NAMES.contains(name) ? STEPS[NAMES.indexOf(name)] : 6; }

    /** Width of a lesson's footprint, and where its local origin (the cabinet / drive row, west end) is for a player at at. */
    public static int width(String name) { return NAMES.contains(name) ? WIDTH[NAMES.indexOf(name)] : FactoryDemos.WIDTH; }

    /** The depth of the demo's footprint (z = 0..depth): 5 for the lessons, deeper for the factories. */
    public static int depth(String name) { return NAMES.contains(name) ? 5 : FactoryDemos.DEPTH; }

    private static final int[] WIDTH = {16, 22, 20, 33, 14, 18, 20, 20, 20, 20, 20, 30, 22, 22};

    public static BlockPos origin(BlockPos at, String name) { return at.offset(-width(name) / 2, 0, -depth(name) - 1); }

    /** The position of the drive and the kind of motor of the last drive demo (read by the game tests). */
    public static BlockPos lastDrive, lastMotor;
    public static String lastMotorKind = "none";

    public static List<Component> build(ServerLevel level, BlockPos at, String name) {
        try {
            DemoKit k;
            Component motor = null;
            switch (name) {
                case "basics" -> k = basics(level, at);
                case "counter" -> k = counter(level, at);
                case "traffic" -> k = traffic(level, at);
                case "analog" -> k = analog(level, at);
                case "robot" -> k = robot(level, at);
                case "robot_sort" -> k = robotSort(level, at);
                case "robot_palletize" -> k = robotPalletize(level, at);
                case "robot_tending" -> k = robotTending(level, at);
                case "robot_cell" -> k = robotCell(level, at);
                case "sensors" -> k = sensors(level, at);
                case "encoder" -> {
                    k = encoder(level, at);
                    motor = motorLine();
                }
                case "servo" -> {
                    k = servo(level, at);
                    motor = motorLine();
                }
                case "drive_keypad" -> {
                    k = driveKeypad(level, at);
                    motor = motorLine();
                }
                case "drive" -> {
                    k = drive(level, at);
                    motor = motorLine();
                }
                default -> {
                    return null;
                }
            }
            return tutorial(name, motor);
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("mcautomation").error("demo {} failed", name, e);
            return List.of(Component.literal("Demo " + name + " failed: " + e));
        }
    }

    // ---- chat
    private static List<Component> tutorial(String name, Component motor) {
        int idx = NAMES.indexOf(name);
        String p = "demo.mcautomation." + name + ".";
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("demo.mcautomation.placed").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("demo.mcautomation.lesson", idx + 1, NAMES.size(), Component.translatable(p + "title")).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        out.add(Component.translatable(p + "goal"));
        for (int i = 1; i <= STEPS[idx]; i++) out.add(Component.translatable(p + "step" + i));
        if (motor != null) out.add(motor);
        out.add(Component.translatable(p + "try").withStyle(ChatFormatting.YELLOW));
        if (idx + 1 < NAMES.size()) out.add(Component.translatable("demo.mcautomation.next", command(NAMES.get(idx + 1))));
        else out.add(Component.translatable("demo.mcautomation.next_showcase", command("robot_factory")));
        return out;
    }

    /** A clickable "/mca demo <name>". */
    public static Component command(String name) {
        String cmd = "/mca demo " + name;
        return Component.literal(cmd).withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("demo.mcautomation.click"))));
    }

    private static Component motorLine() {
        return Component.translatable("demo.mcautomation.motor." + lastMotorKind);
    }

    // ---- 1. basics
    private static DemoKit basics(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "basics", width("basics"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, 15);
        k.input(3, 0);
        k.button(3, Blocks.GREEN_CONCRETE);
        k.input(5, 1);
        k.button(5, Blocks.RED_CONCRETE);
        k.input(7, 2);
        k.lever(7, Blocks.GRAY_CONCRETE, true);
        k.output(11, 0);
        k.lamp(11, Blocks.LIME_CONCRETE);
        k.output(13, 1);
        k.lamp(13, Blocks.YELLOW_CONCRETE);
        k.program("basics", null);
        k.laptop(15, 2);
        k.sign(1, 0, 4);
        k.sign(2, 5, 4);
        k.sign(3, 12, 4);
        k.sign(4, 15, 4);
        return k;
    }

    // ---- 2. counter
    private static DemoKit counter(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "counter", width("counter"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, 20);
        k.input(3, 0);
        k.button(3, Blocks.GREEN_CONCRETE);
        k.input(5, 1);
        k.button(5, Blocks.YELLOW_CONCRETE);
        k.input(7, 2);
        k.button(7, Blocks.RED_CONCRETE);
        k.output(11, 0);
        k.lamp(11, Blocks.LIME_CONCRETE);
        k.output(13, 1);
        k.lamp(13, Blocks.RED_CONCRETE);
        k.program("counter", null);
        k.hmi(16, 3, 2, DemoHmi.counter(), "BATCH");
        k.laptop(20, 2);
        k.sign(1, 0, 4);
        k.sign(2, 5, 4);
        k.sign(3, 12, 4);
        k.sign(4, 17, 4);
        return k;
    }

    // ---- 3. traffic
    private static DemoKit traffic(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "traffic", width("traffic"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, 18);
        k.input(3, 0);
        k.button(3, Blocks.LIGHT_BLUE_CONCRETE);
        k.input(5, 1);
        k.lever(5, Blocks.BLACK_CONCRETE, false);
        Block[] caps = {Blocks.RED_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.LIME_CONCRETE};
        for (int i = 0; i < 3; i++) {
            k.output(9 + i, i);
            k.lamp(9 + i, caps[i]);
        }
        k.output(15, 3);
        k.lamp(15, Blocks.RED_CONCRETE);
        k.output(16, 4);
        k.lamp(16, Blocks.LIME_CONCRETE);
        k.program("traffic", null);
        k.laptop(18, 2);
        k.sign(1, 0, 4);
        k.sign(2, 4, 4);
        k.sign(3, 12, 4);
        k.sign(4, 18, 4);
        return k;
    }

    // ---- 4. analog
    private static DemoKit analog(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "analog", width("analog"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8, ModuleKind.AI4, ModuleKind.AQ4);
        k.cables(0, 22);
        // %IW0: a hopper read by a comparator (more items, stronger signal); two stacks to start with
        k.analog(3, 0, 0, false);
        k.put(3, 0, 3, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.SOUTH));
        k.put(3, 0, 4, Blocks.HOPPER);
        if (level.getBlockEntity(k.at(3, 0, 4)) instanceof HopperBlockEntity hopper) {
            hopper.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
            hopper.setItem(1, new ItemStack(Items.COBBLESTONE, 64));
        }
        // %IW1: the daylight sensor
        k.analog(6, 0, 1, false);
        k.put(6, 0, 3, Blocks.DAYLIGHT_DETECTOR);
        // I0.0: which one is used
        k.input(9, 0);
        k.lever(9, Blocks.ORANGE_CONCRETE, false);
        // Q0.0: high alarm lamp
        k.output(12, 0);
        k.lamp(12, Blocks.RED_CONCRETE);
        // %QW0: a lamp bar. The module (percent mode) sits on a pedestal, a redstone dust line runs over 15 lamps: the signal
        // fades by one per dust, so the number of lit lamps is the redstone strength
        k.put(15, 0, 2, Blocks.SMOOTH_STONE);
        k.analog(15, 1, 0, true);
        k.cable(15, 0, 1);
        k.cable(15, 1, 1);
        if (level.getBlockEntity(k.at(15, 1, 2)) instanceof ModuleNode n) n.setScale(ModuleNode.PERCENT, 0, 100);
        // (a powered dust also powers the block under it, and that block lights the lamps beside it: the first block is plain stone,
        // so exactly strength-many lamps are lit)
        k.put(16, 0, 2, Blocks.SMOOTH_STONE);
        k.put(16, 1, 2, Blocks.REDSTONE_WIRE);
        for (int i = 0; i < 15; i++) {
            k.put(17 + i, 0, 2, Blocks.REDSTONE_LAMP);
            if (i < 14) k.put(17 + i, 1, 2, Blocks.REDSTONE_WIRE);
        }
        k.program("analog", null);
        k.hmi(18, 3, 2, DemoHmi.analog(), "LEVEL");
        k.laptop(22, 0);
        k.sign(1, 0, 4);
        k.sign(2, 5, 4);
        k.sign(3, 11, 4);
        k.sign(4, 15, 4);
        k.sign(5, 19, 4);
        return k;
    }

    // ---- 5. keypad drive
    private static DemoKit driveKeypad(ServerLevel level, BlockPos at) {
        DemoKit k = new DemoKit(level, at, "drive_keypad", width("drive_keypad"));
        k.cables(8, 12);
        k.put(8, 0, 2, Automation.DRIVE.get().defaultBlockState().setValue(DriveBlock.FACING, Direction.SOUTH));
        k.power(8, 1, 2);
        lastDrive = k.at(8, 0, 2);
        placeMotor(k, 7, 2, true);
        var drive = (DriveBlockEntity) level.getBlockEntity(lastDrive);
        var c = drive.cfg.copy();
        c.name = "Keypad drive";
        for (int i = 0; i <= 8; i++) c.presets[i] = 32 * i;
        c.accelTicks = 40;
        drive.setConfig(c.save());
        drive.keyPreset(4);
        k.laptop(12, 2);
        k.sign(1, 7, 5);
        k.sign(2, 8, 5);
        k.sign(3, 9, 5);
        k.sign(4, 12, 5);
        return k;
    }

    // ---- 6. PLC drive
    private static DemoKit drive(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "drive", width("drive"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        k.cables(0, 11);
        k.put(11, 0, 2, Automation.DRIVE.get().defaultBlockState().setValue(DriveBlock.FACING, Direction.SOUTH));
        k.put(10, 0, 2, Automation.BRAKE_RESISTOR.get());
        k.power(11, 1, 2);
        lastDrive = k.at(11, 0, 2);
        placeMotor(k, 12, 2, false);
        var drive = (DriveBlockEntity) level.getBlockEntity(lastDrive);
        var c = drive.cfg.copy();
        c.name = "Drive 1";
        c.address = 1;
        for (int i = 0; i <= 8; i++) c.presets[i] = 32 * i;
        c.accelTicks = 40;
        c.decelTicks = 60;
        c.brake = DriveConfig.BRAKE_RESISTOR;
        drive.setConfig(c.save());
        k.program("drive", "DRIVE1");
        k.hmi(5, 3, 2, DemoHmi.drive(), "DRIVE_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 6, 4);
        k.sign(4, 11, 4);
        k.sign(5, 13, 4);
        k.sign(6, 8, 4);
        return k;
    }

    // ---- 7. robot
    /** The robot of the last robot demo and its cell (read by the game tests). */
    public static BlockPos lastRobot, lastChestIn, lastFurnace, lastChestOut;

    private static DemoKit robot(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot", width("robot"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        k.cables(0, 11);
        k.cable(10, 0, 2);
        k.put(10, 0, 3, Automation.ROBOT_ARM.get());
        k.power(9, 0, 3);
        // the cell, 2 blocks in front of the robot: raw iron chest, furnace (fuel loaded), ingot chest
        k.put(8, 0, 5, Blocks.CHEST);
        k.put(10, 0, 5, Blocks.FURNACE);
        k.put(12, 0, 5, Blocks.CHEST);
        lastRobot = k.at(10, 0, 3);
        lastChestIn = k.at(8, 0, 5);
        lastFurnace = k.at(10, 0, 5);
        lastChestOut = k.at(12, 0, 5);
        if (level.getBlockEntity(lastChestIn) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.RAW_IRON, 32));
            chest.setItem(1, new ItemStack(Items.COBBLESTONE, 16));   // junk: the filter leaves it alone
            chest.setItem(2, new ItemStack(Items.RAW_IRON, 32));
        }
        if (level.getBlockEntity(lastFurnace) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace)
            furnace.setItem(1, new ItemStack(Items.COAL, 32));
        var robot = (RobotBlockEntity) level.getBlockEntity(lastRobot);
        var c = robot.cfg.copy();
        c.name = "Robot 1";
        c.address = 1;
        c.points[0] = new RobotConfig.Point(lastChestIn, Direction.UP.get3DDataValue());
        c.points[1] = new RobotConfig.Point(lastFurnace, Direction.UP.get3DDataValue());
        c.points[2] = new RobotConfig.Point(lastFurnace, Direction.DOWN.get3DDataValue());
        c.points[3] = new RobotConfig.Point(lastChestOut, Direction.UP.get3DDataValue());
        var steps = c.program.steps[0];
        steps[0] = new RobotProgram.Step(RobotProgram.Op.PICK, 1, "minecraft:raw_iron", 4);
        steps[1] = new RobotProgram.Step(RobotProgram.Op.PLACE, 2, "", 0);
        steps[2] = new RobotProgram.Step(RobotProgram.Op.PICK, 3, "", 0);
        steps[3] = new RobotProgram.Step(RobotProgram.Op.PLACE, 4, "", 0);
        steps[4] = new RobotProgram.Step(RobotProgram.Op.JUMP, 1, "", 0);
        robot.setConfig(c.save());
        k.program("robot", "ROBOT1");
        k.hmi(4, 3, 2, DemoHmi.robot(), "ROBOT_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 5, 4);
        k.sign(4, 7, 4);
        k.sign(5, 13, 4);
        k.sign(6, 15, 4);
        return k;
    }

    // ---- robot lessons 8-11
    /** Robots and containers of the last robot lesson built (read by the game tests). */
    public static BlockPos lastRobotB, lastBuffer, lastChestIn2;
    public static BlockPos[] lastBins = new BlockPos[4];

    static final int UP = Direction.UP.get3DDataValue(), DOWN = Direction.DOWN.get3DDataValue();

    static RobotProgram.Step st(RobotProgram.Op op, int arg, String filter, int count) { return new RobotProgram.Step(op, arg, filter, count); }

    /** Places a robot arm (cable behind it, a demo power block beside it), names it, numbers it and loads its points and program 1. */
    static RobotBlockEntity placeRobot(DemoKit k, int x, int powerX, String name, int address, RobotConfig.Point[] points, RobotProgram.Step... steps) {
        k.cable(x, 0, 2);
        k.put(x, 0, 3, Automation.ROBOT_ARM.get());
        k.power(powerX, 0, 3);
        var robot = (RobotBlockEntity) k.level.getBlockEntity(k.at(x, 0, 3));
        var c = robot.cfg.copy();
        c.name = name;
        c.address = address;
        for (int i = 0; i < points.length; i++) c.points[i] = points[i];
        for (int i = 0; i < steps.length; i++) c.program.steps[0][i] = steps[i];
        robot.setConfig(c.save());
        return robot;
    }

    static RobotConfig.Point pt(BlockPos p, int face) { return new RobotConfig.Point(p, face); }

    static net.minecraft.world.level.block.entity.ChestBlockEntity chestAt(DemoKit k, int x, int z, Block tile) {
        k.put(x, -1, z, tile);
        k.put(x, 0, z, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
        return (net.minecraft.world.level.block.entity.ChestBlockEntity) k.level.getBlockEntity(k.at(x, 0, z));
    }

    static void fill(net.minecraft.world.level.block.entity.ChestBlockEntity c, ItemStack... stacks) {
        for (int i = 0; i < stacks.length; i++) c.setItem(i, stacks[i]);
    }

    static ItemStack of(net.minecraft.world.item.Item item, int n) { return new ItemStack(item, n); }

    // ---- 8. sorting
    private static DemoKit robotSort(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot_sort", width("robot_sort"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        k.cables(0, 11);
        // the mixed chest (P1) in front of the robot, bin A ores, bin B food, bin C the rest
        var in = chestAt(k, 10, 5, Blocks.SMOOTH_STONE);
        fill(in, of(Items.COBBLESTONE, 7), of(Items.IRON_ORE, 6), of(Items.BREAD, 5), of(Items.STICK, 4), of(Items.GOLD_ORE, 4),
                of(Items.APPLE, 3), of(Items.FEATHER, 3), of(Items.COOKED_BEEF, 2));
        chestAt(k, 8, 5, Blocks.ORANGE_CONCRETE);
        chestAt(k, 12, 5, Blocks.LIME_CONCRETE);
        chestAt(k, 13, 3, Blocks.LIGHT_GRAY_CONCRETE);
        lastRobot = k.at(10, 0, 3);
        lastChestIn = k.at(10, 0, 5);
        lastBins = new BlockPos[]{k.at(8, 0, 5), k.at(12, 0, 5), k.at(13, 0, 3), null};
        int t = UP;
        placeRobot(k, 10, 9, "Sorter", 1, new RobotConfig.Point[]{pt(lastChestIn, t), pt(lastBins[0], t), pt(lastBins[1], t), pt(lastBins[2], t)},
                st(RobotProgram.Op.PICK_SKIP, 1, "#c:ores", 8), st(RobotProgram.Op.PLACE, 2, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0),
                st(RobotProgram.Op.PICK_SKIP, 1, "#c:foods", 8), st(RobotProgram.Op.PLACE, 3, "", 0), st(RobotProgram.Op.JUMP, 4, "", 0),
                st(RobotProgram.Op.PICK_SKIP, 1, "", 8), st(RobotProgram.Op.PLACE, 4, "", 0), st(RobotProgram.Op.JUMP, 7, "", 0),
                st(RobotProgram.Op.WAIT_TICKS, 40, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0));
        k.program("robot_sort", "SORT1");
        k.hmi(4, 3, 2, DemoHmi.sort(), "SORT_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 5, 4);
        k.sign(4, 7, 4);
        k.sign(5, 10, 4);
        k.sign(6, 14, 4);
        return k;
    }

    // ---- 9. palletizing
    private static DemoKit robotPalletize(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot_palletize", width("robot_palletize"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET, ModuleKind.DI8, ModuleKind.DO8);
        k.cables(0, 17);
        var src = chestAt(k, 10, 5, Blocks.SMOOTH_STONE);
        fill(src, of(Items.IRON_INGOT, 14), of(Items.IRON_INGOT, 14));
        int[] xs = {8, 9, 11, 12};
        Block[] tiles = {Blocks.BLUE_CONCRETE, Blocks.ORANGE_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.ORANGE_CONCRETE};
        for (int i = 0; i < 4; i++) {
            chestAt(k, xs[i], 5, tiles[i]);
            lastBins[i] = k.at(xs[i], 0, 5);
        }
        lastRobot = k.at(10, 0, 3);
        lastChestIn = k.at(10, 0, 5);
        // four programs, one per pallet position: pick one part from the source, place it in pallet n, wait a moment, repeat
        var robot = placeRobot(k, 10, 9, "Palletizer", 1, new RobotConfig.Point[]{pt(lastChestIn, UP), pt(lastBins[0], UP), pt(lastBins[1], UP), pt(lastBins[2], UP), pt(lastBins[3], UP)},
                st(RobotProgram.Op.PICK, 1, "", 1), st(RobotProgram.Op.PLACE, 2, "", 0), st(RobotProgram.Op.WAIT_TICKS, 5, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0));
        var c = robot.cfg.copy();
        for (int p = 1; p < 4; p++) {
            c.program.steps[p][0] = st(RobotProgram.Op.PICK, 1, "", 1);
            c.program.steps[p][1] = st(RobotProgram.Op.PLACE, p + 2, "", 0);
            c.program.steps[p][2] = st(RobotProgram.Op.WAIT_TICKS, 5, "", 0);
            c.program.steps[p][3] = st(RobotProgram.Op.JUMP, 1, "", 0);
        }
        robot.setConfig(c.save());
        // I0.0 red push button (new pallet), Q0.0 lamp "pallet full"
        k.input(14, 0);
        k.button(14, Blocks.RED_CONCRETE);
        k.output(16, 0);
        k.lamp(16, Blocks.LIME_CONCRETE);
        k.program("robot_palletize", "PALLET1");
        k.hmi(4, 3, 2, DemoHmi.palletize(), "PALLET_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 5, 4);
        k.sign(4, 7, 4);
        k.sign(5, 10, 4);
        k.sign(6, 15, 4);
        return k;
    }

    // ---- 10. machine tending
    private static DemoKit robotTending(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot_tending", width("robot_tending"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        k.cables(0, 11);
        var in = chestAt(k, 8, 5, Blocks.SMOOTH_STONE);
        fill(in, of(Items.RAW_IRON, 24), of(Items.COBBLESTONE, 16), of(Items.RAW_IRON, 24));
        chestAt(k, 12, 5, Blocks.SMOOTH_STONE);
        k.put(10, 0, 5, Blocks.BLAST_FURNACE);
        lastRobot = k.at(10, 0, 3);
        lastChestIn = k.at(8, 0, 5);
        lastFurnace = k.at(10, 0, 5);
        lastChestOut = k.at(12, 0, 5);
        if (level.getBlockEntity(lastFurnace) instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace)
            furnace.setItem(1, of(Items.COAL, 32));
        placeRobot(k, 10, 9, "Tender", 1, new RobotConfig.Point[]{pt(lastChestIn, UP), pt(lastFurnace, UP), pt(lastFurnace, DOWN), pt(lastChestOut, UP)},
                st(RobotProgram.Op.PICK, 1, "minecraft:raw_iron", 2), st(RobotProgram.Op.PLACE, 2, "", 0), st(RobotProgram.Op.WAIT_INPUT, 1, "", 0),
                st(RobotProgram.Op.PICK, 3, "", 0), st(RobotProgram.Op.PLACE, 4, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0));
        k.program("robot_tending", "TEND1");
        k.hmi(4, 3, 2, DemoHmi.tending(), "TEND_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 5, 4);
        k.sign(4, 7, 4);
        k.sign(5, 10, 4);
        k.sign(6, 15, 4);
        return k;
    }

    // ---- 11. a cell with two robots
    private static DemoKit robotCell(ServerLevel level, BlockPos at) throws Exception {
        DemoKit k = new DemoKit(level, at, "robot_cell", width("robot_cell"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        k.cables(0, 13);
        var in = chestAt(k, 5, 3, Blocks.BLUE_CONCRETE);
        fill(in, of(Items.COPPER_INGOT, 10), of(Items.COPPER_INGOT, 10));
        k.put(10, -1, 5, Blocks.YELLOW_CONCRETE);
        k.put(10, 0, 5, Blocks.BARREL);
        chestAt(k, 15, 3, Blocks.LIME_CONCRETE);
        lastRobot = k.at(8, 0, 3);
        lastRobotB = k.at(12, 0, 3);
        lastChestIn = k.at(5, 0, 3);
        lastBuffer = k.at(10, 0, 5);
        lastChestOut = k.at(15, 0, 3);
        placeRobot(k, 8, 9, "Robot A", 1, new RobotConfig.Point[]{pt(lastChestIn, UP), pt(lastBuffer, UP)},
                st(RobotProgram.Op.PICK, 1, "", 4), st(RobotProgram.Op.WAIT_INPUT, 1, "", 0), st(RobotProgram.Op.PLACE, 2, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0));
        placeRobot(k, 12, 11, "Robot B", 2, new RobotConfig.Point[]{null, pt(lastBuffer, UP), pt(lastChestOut, UP)},
                st(RobotProgram.Op.WAIT_INPUT, 1, "", 0), st(RobotProgram.Op.PICK, 2, "", 4), st(RobotProgram.Op.PLACE, 3, "", 0), st(RobotProgram.Op.JUMP, 1, "", 0));
        k.program("robot_cell", "CELL1");
        k.hmi(2, 4, 2, DemoHmi.cell(), "CELL_HMI");
        k.laptop(0, 3);
        k.sign(1, 0, 4);
        k.sign(2, 3, 4);
        k.sign(3, 6, 4);
        k.sign(4, 10, 4);
        k.sign(5, 13, 4);
        k.sign(6, 17, 4);
        return k;
    }

    // ---- lessons 12-14: sensors, encoder, servo (ideas by Ratrix1234)
    /** The sensors, the motor cell, the drive and the encoder of the last sensor lessons built (read by the game tests). */
    public static BlockPos[] lastSensors = new BlockPos[8];
    public static BlockPos lastEncoder, lastAngle, lastHall, lastCauldron, lastChestSensors;

    /** A sensor block at (x, y, z) of the demo, looking in `look`, on channel ch, with its configuration tweaked by `cfg` (may be null). */
    static com.jambonbeurre78.automation.sensor.SensorNode sensor(DemoKit k, com.jambonbeurre78.automation.sensor.SensorKind kind, int x, int y, int z, Direction look,
                                                                  int ch, java.util.function.Consumer<com.jambonbeurre78.automation.sensor.SensorConfig> cfg) {
        k.put(x, y, z, Automation.SENSORS.get(kind).get().defaultBlockState().setValue(com.jambonbeurre78.automation.sensor.SensorBlock.FACING, look)
                .setValue(com.jambonbeurre78.automation.sensor.SensorBlock.CHANNEL, ch));
        var n = (com.jambonbeurre78.automation.sensor.SensorNode) k.level.getBlockEntity(k.at(x, y, z));
        var c = n.cfg;
        if (cfg != null) {
            cfg.accept(c);
            n.setConfig(c.save());
        }
        return n;
    }

    private static DemoKit sensors(ServerLevel level, BlockPos at) throws Exception {
        var kinds = com.jambonbeurre78.automation.sensor.SensorKind.values();
        DemoKit k = new DemoKit(level, at, "sensors", width("sensors"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8, ModuleKind.AI4, ModuleKind.AI4);
        k.cables(0, 26);
        Direction s = Direction.SOUTH;
        Block[] tiles = {Blocks.ORANGE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.RED_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.GRAY_CONCRETE, Blocks.CYAN_CONCRETE};
        lastSensors[0] = k.at(3, 0, 2);
        sensor(k, kinds[0], 3, 0, 2, s, 0, c -> { c.name = "Inductive"; c.range = 2; });
        sensor(k, kinds[1], 5, 0, 2, s, 1, c -> { c.name = "Capacitive"; c.range = 2; });
        sensor(k, kinds[2], 7, 0, 2, s, 2, c -> { c.name = "Photo beam"; c.range = 3; });
        lastHall = k.at(9, 0, 2);
        sensor(k, kinds[3], 9, 0, 2, s, 3, c -> { c.name = "Hall"; c.range = 2; });
        sensor(k, kinds[4], 11, 0, 2, s, 4, c -> c.name = "Limit switch");
        lastCauldron = k.at(13, 0, 3);
        sensor(k, kinds[5], 13, 0, 2, s, 5, c -> { c.name = "Level"; c.limit = 60; });
        for (int i = 0; i < 6; i++) {
            lastSensors[i] = k.at(3 + 2 * i, 0, 2);
            k.put(3 + 2 * i, -1, 3, tiles[i]);
        }
        // the cauldron the level sensor looks at: a third full (33 %), a bucket of water makes it 100 %
        k.put(13, 0, 3, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 1));
        // a chest of things to test with
        var chest = chestAt(k, 16, 3, Blocks.SMOOTH_STONE);
        lastChestSensors = k.at(16, 0, 3);
        fill(chest, of(Items.IRON_INGOT, 8), of(Items.GOLD_INGOT, 4), of(Items.COBBLESTONE, 8), of(Automation.MAGNET.get(), 1), of(Items.WATER_BUCKET, 1));
        // six lamps repeat the six bits
        Block[] caps = {Blocks.ORANGE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.RED_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.GRAY_CONCRETE, Blocks.CYAN_CONCRETE};
        for (int i = 0; i < 6; i++) {
            k.output(18 + i, i);
            k.lamp(18 + i, caps[i]);
        }
        k.program("sensors", "SENSORS1");
        k.hmi(5, 3, 2, DemoHmi.sensors(), "SENSOR_HMI");
        k.laptop(26, 2);
        k.sign(1, 1, 4);
        k.sign(2, 4, 4);
        k.sign(3, 8, 4);
        k.sign(4, 12, 4);
        k.sign(5, 17, 4);
        k.sign(6, 24, 4);
        return k;
    }

    /** Places the motor of a shaft lesson at (mx, 0, 2) with the drive west of it and returns the drive; the sensors look at the motor. */
    private static DriveBlockEntity shaftRig(DemoKit k, int mx, String name, int address, java.util.function.Consumer<DriveConfig> cfg) {
        k.put(mx - 1, 0, 2, Automation.DRIVE.get().defaultBlockState().setValue(DriveBlock.FACING, Direction.SOUTH));
        k.put(mx - 2, 0, 2, Automation.BRAKE_RESISTOR.get());
        k.power(mx - 1, 1, 2);
        lastDrive = k.at(mx - 1, 0, 2);
        placeMotor(k, mx, 2, false);   // the drive is west of the motor: the motor and its shafts go east (not over the drive)
        var drive = (DriveBlockEntity) k.level.getBlockEntity(lastDrive);
        var c = drive.cfg.copy();
        c.name = name;
        c.address = address;
        c.accelTicks = 40;
        c.decelTicks = 100;
        c.maxRpm = 128;
        c.brake = DriveConfig.BRAKE_RESISTOR;
        for (int i = 0; i <= 8; i++) c.presets[i] = 32 * i;
        cfg.accept(c);
        drive.setConfig(c.save());
        return drive;
    }

    private static DemoKit encoder(ServerLevel level, BlockPos at) throws Exception {
        var kinds = com.jambonbeurre78.automation.sensor.SensorKind.values();
        DemoKit k = new DemoKit(level, at, "encoder", width("encoder"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET, ModuleKind.HSC, ModuleKind.AI4);
        k.cables(0, 17);
        int mx = 12;
        shaftRig(k, mx, "Drive 1", 1, c -> { });
        // the encoder sits on the motor from above (device 2 on the HSC card, 100 counts per turn, compare at 500); the angle sensor beside it
        k.cable(mx, 1, 1);
        lastEncoder = k.at(mx, 1, 2);
        sensor(k, kinds[8], mx, 1, 2, Direction.DOWN, 0, c -> { c.name = "Encoder"; c.address = 2; c.ppr = 100; c.cmp = 500; });
        boolean create = lastMotorKind.equals("create");
        int ay = create ? 1 : 0;   // on a Create shaft it looks down onto it, next to an MDG motor it looks west at it
        k.cable(mx + 1, ay, 1);
        lastAngle = k.at(mx + 1, ay, 2);
        sensor(k, kinds[7], mx + 1, ay, 2, create ? Direction.DOWN : Direction.WEST, 0, c -> c.name = "Angle");
        k.program("encoder", "ENCODER1");
        k.hmi(5, 3, 2, DemoHmi.encoder(), "ENCODER_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 6, 4);
        k.sign(4, 11, 4);
        k.sign(5, 14, 4);
        k.sign(6, 8, 4);
        return k;
    }

    private static DemoKit servo(ServerLevel level, BlockPos at) throws Exception {
        var kinds = com.jambonbeurre78.automation.sensor.SensorKind.values();
        DemoKit k = new DemoKit(level, at, "servo", width("servo"));
        k.cabinet(ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET, ModuleKind.DI8);
        k.cables(0, 17);
        int mx = 12;
        shaftRig(k, mx, "Servo 1", 1, c -> {
            c.mode = DriveConfig.MODE_POSITION;
            c.unitsPerRev = 360;
            c.window = 2;
            c.followError = 360;
            c.homeChannel = 0;
            c.homeDir = -1;
            c.homeRpm = 30;
        });
        k.cable(mx, 1, 1);
        lastEncoder = k.at(mx, 1, 2);
        sensor(k, kinds[8], mx, 1, 2, Direction.DOWN, 31, c -> { c.name = "Encoder"; c.ppr = 360; });
        // the Hall sensor on the shaft is the home switch: one pulse per turn (input I0.0)
        boolean create = lastMotorKind.equals("create");
        int hx = mx + 1;
        k.cable(hx, create ? 1 : 0, 1);
        lastHall = k.at(hx, create ? 1 : 0, 2);
        sensor(k, kinds[3], hx, create ? 1 : 0, 2, create ? Direction.DOWN : Direction.WEST, 0, c -> { c.name = "Home"; c.ppr = 1; });
        k.program("servo", "SERVO1");
        k.hmi(5, 3, 2, DemoHmi.servo(), "SERVO_HMI");
        k.laptop(2, 2);
        k.sign(1, 0, 4);
        k.sign(2, 2, 4);
        k.sign(3, 6, 4);
        k.sign(4, 10, 4);
        k.sign(5, 14, 4);
        k.sign(6, 8, 4);
        return k;
    }


    // ---- motors
    /**
     * A motor against the drive: an MDG small motor (2 blocks, energy inlet south) when MDG is loaded, else a Create creative
     * motor with its speed setting (the drive writes it) and a few shafts, else nothing. westOfDrive: the motor is west of the drive
     * (keypad demo), else east.
     */
    private static void placeMotor(DemoKit k, int x, int z, boolean westOfDrive) {
        ServerLevel level = k.level;
        lastMotor = k.at(x, 0, z);
        lastMotorKind = "none";
        ResourceLocation mdg = ResourceLocation.parse("mekanismdieselgenerators:small_motor_2");
        if (ModList.get().isLoaded("mekanismdieselgenerators") && BuiltInRegistries.BLOCK.containsKey(mdg)) {
            Block block = BuiltInRegistries.BLOCK.get(mdg);
            BlockState st = block.defaultBlockState();
            if (block.getStateDefinition().getProperty("facing") instanceof DirectionProperty dp) st = st.setValue(dp, Direction.NORTH);
            BlockPos pos = k.at(x, 0, z);
            level.setBlock(pos, st, Block.UPDATE_ALL);
            block.setPlacedBy(level, pos, st, null, ItemStack.EMPTY);
            k.power(x, 0, z + 2);
            lastMotorKind = "mdg";
            return;
        }
        ResourceLocation cm = ResourceLocation.parse("create:creative_motor"), shaft = ResourceLocation.parse("create:shaft");
        if (ModList.get().isLoaded("create") && BuiltInRegistries.BLOCK.containsKey(cm) && BuiltInRegistries.BLOCK.containsKey(shaft)) {
            Direction out = westOfDrive ? Direction.WEST : Direction.EAST;
            Block motor = BuiltInRegistries.BLOCK.get(cm), sh = BuiltInRegistries.BLOCK.get(shaft);
            BlockState st = motor.defaultBlockState();
            if (motor.getStateDefinition().getProperty("facing") instanceof DirectionProperty dp) st = st.setValue(dp, out);
            level.setBlock(k.at(x, 0, z), st, Block.UPDATE_ALL);
            BlockState ss = sh.defaultBlockState();
            if (sh.getStateDefinition().getProperty("axis") instanceof EnumProperty<?> ap)
                ss = withAxis(ss, ap, Direction.Axis.X);
            for (int i = 1; i <= 3; i++) level.setBlock(k.at(x + out.getStepX() * i, 0, z), ss, Block.UPDATE_ALL);
            lastMotorKind = "create";
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState withAxis(BlockState s, EnumProperty p, Direction.Axis a) {
        return s.setValue(p, a);
    }
}
