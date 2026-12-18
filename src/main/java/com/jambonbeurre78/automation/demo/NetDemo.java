package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.FabInv;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.jambonbeurre78.automation.net.NetService;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlock;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.robot.RobotConfig;
import com.jambonbeurre78.automation.robot.RobotProgram;
import com.jambonbeurre78.automation.sensor.SensorBlock;
import com.jambonbeurre78.automation.sensor.SensorKind;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/**
 * /mca demo net_demo: a small plant that shows network level 1. Four automation sub-networks (A, B, C, D), each behind its own patch
 * cabinet, hang off two ME networks: ME-1 (controller, drive, interface, energy source) joins A, B and C; ME-2 joins C and D, so C is a
 * "switch" between the two and A reaches D in two hops. Everything is pre-wired and powered; the machine on C and the robot cell on D
 * start from levers on A. Local coordinates: x east, y up, z south; the cabinet row is z = 4, the player stands at z = 15.
 * <pre>
 *   y=3  ME-1 ======================= ME-2 ============      (cables, controller, drive, interface, energy cells)
 *   y=0  [A: CMD] [B: TANK] [C: MACH + turning centre] [D: CELL + sensor + robot]
 * </pre>
 */
public final class NetDemo {
    private NetDemo() {}

    public static final int WIDTH = 30, DEPTH = 14;
    public static final String IP_CMD = "10.10.1.10", IP_MACH = "10.30.1.10", IP_CELL = "10.40.1.10";

    /** What the last build made (read by the game tests); absolute positions. */
    public static BlockPos cmd, tank, mach, cell, machine, leverMachine, leverCell, robot, chestIn, chestOut, patchA, patchB, patchC1, patchC2, patchD,
            lampMachine, lampTank, controller;

    public static BlockPos origin(BlockPos at) { return at.offset(-WIDTH / 2, 0, -DEPTH - 1); }

    public static List<Component> build(ServerLevel level, BlockPos at) {
        try {
            new Builder(level, at).run();
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("mcautomation").error("demo net_demo failed", e);
            return List.of(Component.literal("Demo net_demo failed: " + e));
        }
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("demo.mcautomation.placed").withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable("demo.mcautomation.net_demo.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (int i = 1; i <= 6; i++) out.add(Component.translatable("demo.mcautomation.net_demo.step" + i));
        out.add(Component.translatable("demo.mcautomation.net_demo.try").withStyle(ChatFormatting.YELLOW));
        return out;
    }

    private static final class Builder {
        final ServerLevel level;
        final BlockPos o;

        Builder(ServerLevel level, BlockPos at) {
            this.level = level;
            this.o = origin(at);
            // the footprint: air above, smooth stone below (the same clearing as the lessons)
            for (int x = -2; x <= WIDTH + 2; x++)
                for (int z = -2; z <= DEPTH; z++) {
                    for (int y = 0; y <= 6; y++) level.setBlock(at(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(at(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
        }

        BlockPos at(int x, int y, int z) { return o.offset(x, y, z); }

        void put(int x, int y, int z, BlockState s) { level.setBlock(at(x, y, z), s, Block.UPDATE_ALL); }

        void put(int x, int y, int z, Block b) { put(x, y, z, b.defaultBlockState()); }

        void cable(int x, int y, int z) { RefineryPlantDemo.meCable(level, at(x, y, z)); }

        void power(int x, int y, int z) { put(x, y, z, Automation.DEMO_POWER.get()); }

        void ae2(int x, int y, int z, String id) {
            put(x, y, z, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState());
        }

        // ------------------------------------------------------------ pieces
        /** A PLC cabinet facing south at (x, 0, 4) with these cards and this program (ST), named and with a fixed address (or automatic). */
        SectionBlockEntity plc(int x, String name, String ip, String program, ModuleKind... cards) {
            BlockState st = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                    .setValue(CabinetSectionBlock.LEFT, false).setValue(CabinetSectionBlock.RIGHT, false);
            put(x, 0, 4, st);
            put(x, 1, 4, st.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER));
            var head = (SectionBlockEntity) level.getBlockEntity(at(x, 0, 4));
            for (int i = 0; i < cards.length; i++) head.slots.setStackInSlot(i, new ItemStack(Automation.module(cards[i])));
            head.setPlcName(name);
            head.plc.select(0);
            int idx = head.plc.addBlock();
            head.plc.blocks.get(idx).st = program;
            head.plc.outType[0] = com.jambonbeurre78.automation.plc.Plc.CALL;
            head.plc.outOp[0] = idx;
            return head;
        }

        void share(SectionBlockEntity head, int area, int n, String name, String mode) {
            head.plc.tags.put(Operand.of(area, n), new String[]{name, mode});
        }

        void finish(SectionBlockEntity head, String ip) {
            head.programChanged();
            head.plc.running = true;
            head.plc.start(false);
            head.sync();
            if (ip != null) {
                head.ensureNet();
                NetService.setFixed(head, Ip4.parse(ip));
            }
        }

        /** A patch cabinet at (x, 0, 4); `front` is the side of the sub-network (towards the PLC cabinet), the ME riser goes up on top. */
        BlockPos patch(int x, Direction front, String ip) {
            var pc = Automation.PATCH_CABINET.get();
            put(x, 0, 4, pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front));
            put(x, 1, 4, pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front).setValue(PatchCabinetBlock.HALF, DoubleBlockHalf.UPPER));
            if (ip != null && level.getBlockEntity(at(x, 0, 4)) instanceof PatchCabinetBlockEntity pe) {
                NetService.setFixed(pe, Ip4.parse(ip));
            }
            cable(x, 2, 4);
            cable(x, 3, 4);
            return at(x, 0, 4);
        }

        void backbone(int x0, int x1) {
            for (int x = x0; x <= x1; x++) cable(x, 3, 4);
        }

        void input(int x, int channel, boolean lever) {
            put(x, 0, 6, Automation.INPUT.get().defaultBlockState().setValue(IoBlock.CHANNEL, channel).setValue(IoBlock.FACING, Direction.SOUTH));
            put(x, -1, 7, lever ? Blocks.YELLOW_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE);
            put(x, 0, 7, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.SOUTH)
                    .setValue(LeverBlock.POWERED, false));
        }

        BlockPos output(int x, int channel, Block cap) {
            put(x, 0, 6, Automation.OUTPUT.get().defaultBlockState().setValue(IoBlock.CHANNEL, channel).setValue(IoBlock.FACING, Direction.SOUTH));
            put(x, 1, 6, Blocks.REDSTONE_LAMP);
            put(x, 2, 6, cap);
            return at(x, 1, 6);
        }

        void sign(int n, int x, int z) {
            BlockPos p = at(x, 0, z);
            level.setBlock(p, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0), Block.UPDATE_ALL);
            if (!(level.getBlockEntity(p) instanceof SignBlockEntity sign)) return;
            SignText t = new SignText();
            for (int i = 0; i < 4; i++) {
                Component line = Component.translatable("demo.mcautomation.net_demo.s" + n + ".l" + i);
                t = t.setMessage(i, i == 0 ? line.copy().withStyle(ChatFormatting.BOLD) : line);
            }
            sign.setText(t, true);
            sign.setWaxed(true);
            sign.setChanged();
            level.sendBlockUpdated(p, level.getBlockState(p), level.getBlockState(p), Block.UPDATE_ALL);
        }

        // ------------------------------------------------------------ the plant
        void run() throws Exception {
            // ---- ME-1: backbone at y = 3 from the riser of A to the riser of C1, controller, drive, interface, energy source on the north side
            backbone(4, 18);
            ae2(6, 3, 3, "ae2:creative_energy_cell");
            ae2(10, 3, 3, "ae2:controller");
            ae2(12, 3, 3, "ae2:drive");
            ae2(14, 3, 3, "ae2:interface");
            controller = at(10, 3, 3);
            // ---- ME-2: no controller, an energy source and an interface; joins C2 and D
            backbone(20, 25);
            ae2(22, 3, 3, "ae2:creative_energy_cell");
            ae2(24, 3, 3, "ae2:interface");

            // ---- sub-network A: PLC CMD (levers in, lamps out) and the engineering laptop
            for (int x = 2; x <= 7; x++) cable(x, 0, 5);
            power(2, 0, 4);
            var a = plc(3, "CMD", IP_CMD,
                    """
                    (* NET DEMO - PLC CMD, sub-network A (10.10.1.x).
                       Lever 1 switches the turning centre on sub-network C: written by ADDRESS (IP_10_30_1_10.Enable).
                       Lever 2 starts the robot cell on sub-network D, two tunnels away: written by NAME (CELL.Go).
                       The lamps show what comes back: the machine is running, and the quality (_Q) of the two links. *)
                    IP_10_30_1_10.Enable := %I0.0;
                    CELL.Go := %I0.1;
                    %Q0.0 := IP_10_30_1_10.Running;
                    %Q0.1 := IP_10_30_1_10.Running_Q;
                    %Q0.2 := CELL.Go_Q;
                    """, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
            cmd = a.getBlockPos();
            finish(a, IP_CMD);
            patchA = patch(4, Direction.WEST, "10.10.1.1");
            input(2, 0, true);
            input(3, 1, true);
            leverMachine = at(2, 0, 7);
            leverCell = at(3, 0, 7);
            output(5, 0, Blocks.LIME_CONCRETE);
            output(6, 1, Blocks.ORANGE_CONCRETE);
            output(7, 2, Blocks.ORANGE_CONCRETE);
            lampMachine = at(5, 1, 6);
            put(1, 0, 6, Automation.LAPTOP.get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.SOUTH));
            cable(1, 0, 5);

            // ---- sub-network B: PLC TANK (automatic address), reads the machine by name
            for (int x = 10; x <= 14; x++) cable(x, 0, 5);
            power(14, 0, 4);
            var b = plc(13, "TANK", null,
                    """
                    (* NET DEMO - PLC TANK, sub-network B (10.20.1.x, address left automatic: see the Network page).
                       It only reads: the lamps copy the state of the machine on sub-network C, found by its NAME. *)
                    %Q0.0 := MACH.Running;
                    %Q0.1 := MACH.Running_Q;
                    """, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DO8);
            tank = b.getBlockPos();
            finish(b, null);
            patchB = patch(12, Direction.EAST, "10.20.1.1");
            output(10, 0, Blocks.LIME_CONCRETE);
            output(11, 1, Blocks.ORANGE_CONCRETE);
            lampTank = at(10, 1, 6);

            // ---- sub-network C: PLC MACH between two patch cabinets (C1 up to ME-1, C2 up to ME-2), and the turning centre
            cable(20, 0, 5);
            cable(21, 0, 5);
            power(19, 0, 5);
            var c = plc(19, "MACH", IP_MACH,
                    """
                    (* NET DEMO - PLC MACH, sub-network C (10.30.1.x). It runs the turning centre through the NET card:
                       device 1 = %QW8 control (bit 0 = enable), %IW8 status (bit 1 = running), %IW10 progress in percent.
                       Enable is exported read / write: another PLC switches the machine by writing it. *)
                    %QW8 := 0;
                    IF "Enable" THEN
                      %QW8 := 1;
                    END_IF
                    %QW9 := 100;
                    "Running" := (%IW8 AND 2) <> 0;
                    "Progress" := %IW10;
                    """, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
            mach = c.getBlockPos();
            share(c, Operand.M, 0, "Enable", "#shared:rw");
            share(c, Operand.M, 1, "Running", "#shared");
            share(c, Operand.MW, 0, "Progress", "#shared");
            finish(c, IP_MACH);
            patchC1 = patch(18, Direction.EAST, "10.30.1.1");
            patchC2 = patch(20, Direction.WEST, "10.30.1.2");
            machine();

            // ---- sub-network D: PLC CELL, a sensor, a robot between two chests
            for (int x = 24; x <= 28; x++) cable(x, 0, 5);
            power(27, 0, 4);
            var d = plc(26, "CELL", IP_CELL,
                    """
                    (* NET DEMO - PLC CELL, sub-network D (10.40.1.x). The robot (NET device 1) moves items from chest P1 to chest P2 while
                       Go is set (written from the PLC CMD, two tunnels away) and the sensor sees the pallet (chest P1) in place. *)
                    VAR
                      rob : ROBOT_CTRL;
                    END_VAR
                    rob(RUN := "Go" AND %I0.0, RESET := FALSE, PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);
                    %QW8 := rob.CTRL;
                    %QW9 := 100;
                    """, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.NET);
            cell = d.getBlockPos();
            share(d, Operand.M, 0, "Go", "#shared:rw");
            finish(d, IP_CELL);
            patchD = patch(25, Direction.EAST, "10.40.1.1");
            cell();

            decor();
        }

        /** The turning centre: formed, its network port tied to the sub-network of C by a cable, its FE port fed by a demo source. */
        void machine() {
            MbLayout l = MbLayout.BY_ID.get("turning");
            BlockPos ctrl = at(18, 1, 10); // the controller stands one block above the bottom row of the machine
            Direction f = Direction.SOUTH;
            for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
                if (x == l.cx && y == l.cy && z == l.cz) continue;
                level.setBlock(l.pos(ctrl, f, x, y, z), l.defaultBlock(x, y, z).defaultBlockState(), Block.UPDATE_ALL);
            }
            level.setBlock(ctrl, Mfg.CONTROLLERS.get("turning").get().defaultBlockState().setValue(FabBlock.FACING, f), Block.UPDATE_ALL);
            var be = (FabBlockEntity) level.getBlockEntity(ctrl);
            machine = ctrl;
            BlockPos net = null, fe = null;
            for (var p : l.ports) {
                if (p.type().equals("net")) net = l.pos(ctrl, f, p.x(), p.y(), p.z());
                if (p.type().equals("fe")) fe = l.pos(ctrl, f, p.x(), p.y(), p.z());
            }
            // the cable from the sub-network (row z = 5) down to the cell north of the network port
            BlockPos n = net.east();
            for (int z = 6; z <= n.getZ() - o.getZ(); z++) cable(net.getX() - o.getX(), 0, z);
            cable(net.getX() - o.getX(), n.getY() - o.getY(), n.getZ() - o.getZ());
            level.setBlock(fe.below(), Automation.DEMO_POWER.get().defaultBlockState(), Block.UPDATE_ALL);
            be.inv.setStackInSlot(FabInv.KEY, new ItemStack(BuiltInRegistries.ITEM.get(Automation.id("key_lathe_shaft"))));
            be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(BuiltInRegistries.ITEM.get(Automation.id("turning_insert"))));
            be.inv.setStackInSlot(FabInv.IN_A, new ItemStack(Items.IRON_INGOT, 64));
            be.tryForm();
        }

        /** The robot cell: a capacitive sensor watching the pickup chest, the robot, two chests. */
        void cell() {
            cable(24, 0, 6);
            put(24, 0, 7, Automation.SENSORS.get(SensorKind.CAPACITIVE).get().defaultBlockState().setValue(SensorBlock.FACING, Direction.SOUTH));
            put(24, -1, 8, Blocks.ORANGE_CONCRETE);
            put(24, 0, 8, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
            put(28, -1, 8, Blocks.LIME_CONCRETE);
            put(28, 0, 8, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH));
            chestIn = at(24, 0, 8);
            chestOut = at(28, 0, 8);
            if (level.getBlockEntity(chestIn) instanceof ChestBlockEntity c) {
                c.setItem(0, new ItemStack(Items.IRON_INGOT, 32));
                c.setItem(1, new ItemStack(Items.GOLD_INGOT, 32));
            }
            cable(26, 0, 5);
            put(26, 0, 6, Automation.ROBOT_ARM.get());
            power(27, 0, 6);
            robot = at(26, 0, 6);
            var r = (RobotBlockEntity) level.getBlockEntity(robot);
            var cfg = r.cfg.copy();
            cfg.name = "Cell robot";
            cfg.address = 1;
            cfg.points[0] = new RobotConfig.Point(chestIn, Direction.UP.get3DDataValue());
            cfg.points[1] = new RobotConfig.Point(chestOut, Direction.UP.get3DDataValue());
            cfg.program.steps[0][0] = new RobotProgram.Step(RobotProgram.Op.PICK, 1, "", 4);
            cfg.program.steps[0][1] = new RobotProgram.Step(RobotProgram.Op.PLACE, 2, "", 0);
            cfg.program.steps[0][2] = new RobotProgram.Step(RobotProgram.Op.JUMP, 1, "", 0);
            r.setConfig(cfg.save());
        }

        void decor() {
            for (int x = 0; x <= WIDTH; x++) {
                Block stripe = (x / 2) % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE;
                put(x, -1, DEPTH - 1, stripe);
            }
            sign(1, 8, 12);
            sign(2, 9, 2);
            sign(3, 4, 9);
            sign(4, 12, 9);
            sign(5, 17, 9);
            sign(6, 21, 2);
            sign(7, 26, 10);
            sign(8, 15, 12);
            sign(9, 22, 12);
        }
    }
}
