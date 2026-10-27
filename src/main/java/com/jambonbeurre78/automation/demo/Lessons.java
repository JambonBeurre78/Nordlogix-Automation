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

/** The seven tutorial demos of /mca demo, in teaching order (basics -> robot). Each one is a small working installation. */
public final class Lessons {
    private Lessons() {}

    public static final List<String> NAMES = List.of("basics", "counter", "traffic", "analog", "drive_keypad", "drive", "robot");
    private static final int[] STEPS = {4, 4, 4, 5, 4, 6, 6};

    /** Number of numbered steps (signs and chat lines) of a lesson. */
    public static int steps(String name) { return STEPS[NAMES.indexOf(name)]; }

    /** Width of a lesson's footprint, and where its local origin (the cabinet / drive row, west end) is for a player at at. */
    public static int width(String name) { return WIDTH[NAMES.indexOf(name)]; }

    private static final int[] WIDTH = {16, 22, 20, 33, 14, 18, 20};

    public static BlockPos origin(BlockPos at, String name) { return at.offset(-width(name) / 2, 0, -6); }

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
        else out.add(Component.translatable("demo.mcautomation.last"));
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
