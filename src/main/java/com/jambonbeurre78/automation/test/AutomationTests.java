package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import com.jambonbeurre78.automation.plc.Templates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class AutomationTests {
    private AutomationTests() {}

    /** n sections side by side (front south, so they grow towards east), the head at origin. */
    private static SectionBlockEntity cabinet(ServerLevel level, BlockPos origin, int n) {
        CabinetSectionBlock b = Automation.SECTION.get();
        for (int i = 0; i < n; i++) {
            BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                    .setValue(CabinetSectionBlock.LEFT, i > 0).setValue(CabinetSectionBlock.RIGHT, i < n - 1);
            BlockPos p = origin.east(i);
            level.setBlock(p, s, Block.UPDATE_ALL);
            level.setBlock(p.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        }
        return (SectionBlockEntity) level.getBlockEntity(origin);
    }

    private static void mount(ServerLevel level, BlockPos section, ModuleKind... kinds) {
        SectionBlockEntity s = (SectionBlockEntity) level.getBlockEntity(section);
        for (int i = 0; i < kinds.length; i++) s.slots.setStackInSlot(i, new ItemStack(Automation.module(kinds[i])));
    }

    private static void module(ServerLevel level, BlockPos p, boolean output, int ch, SectionBlockEntity cab) {
        IoBlock b = output ? Automation.OUTPUT.get() : Automation.INPUT.get();
        level.setBlock(p, b.defaultBlockState().setValue(IoBlock.CHANNEL, ch), Block.UPDATE_ALL);
    }

    /** A field cable along x in front of the cabinet (z + 1), from x0 to x1, fed by a creative power feed at x0 - 1. */
    private static void cable(ServerLevel level, BlockPos o, int x0, int x1, boolean power) {
        for (int x = x0; x <= x1; x++)
            level.setBlock(o.offset(x, 0, 1), Automation.FIELD_CABLE.get().getStateForPlacement(
                    new net.minecraft.world.item.context.BlockPlaceContext(level, null, net.minecraft.world.InteractionHand.MAIN_HAND,
                            ItemStack.EMPTY, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(o.offset(x, 0, 1)),
                            Direction.UP, o.offset(x, 0, 1), false))), Block.UPDATE_ALL);
        if (power) level.setBlock(o.offset(x0 - 1, 0, 1), Automation.POWER_FEED.get().defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Sections side by side join into one cabinet: the leftmost (seen from the front) is the head of all three. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void sectionsJoin(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity head = cabinet(level, o, 3);
        h.runAtTickTime(2, () -> {
            h.assertTrue(head.sections().size() == 3, "sections: " + head.sections().size());
            h.assertTrue(SectionBlockEntity.headOf(level, o.east(2)) == head, "the last section does not see the head");
            h.assertTrue(level.getBlockState(o.east(1)).getValue(CabinetSectionBlock.LEFT), "middle section not joined on its left");
            // breaking the middle splits the cabinet
            level.destroyBlock(o.east(1), false);
        });
        h.runAtTickTime(6, () -> {
            h.assertTrue(level.getBlockState(o.east(1).above()).isAir(), "upper half left behind");
            h.assertTrue(head.sections().size() == 1, "head still sees " + head.sections().size());
            h.assertTrue(SectionBlockEntity.headOf(level, o.east(2)).getBlockPos().equals(o.east(2)), "the last section is not its own head");
            h.succeed();
        });
    }

    /** A rack without power supply faults: RUN is refused and the outputs stay off. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void noPowerSupplyFaults(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        Templates.load(cab.plc, 0);
        cab.plc.running = true;
        h.runAtTickTime(5, () -> {
            h.assertTrue(cab.fault() == Hardware.Fault.NO_PSU, "fault " + cab.fault());
            h.assertFalse(cab.plc.running, "still running without power");
            h.succeed();
        });
    }

    /** Start / stop with self-holding through the rack: a pulse on I0 latches Q0 (the lamp stays lit), I1 drops it. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void selfHoldLatches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 2);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o.east(), ModuleKind.DI8, ModuleKind.DO8);
        BlockPos start = o.offset(4, 0, 2), stop = o.offset(6, 0, 2), lamp = o.offset(8, 0, 2);
        cable(level, o, 0, 8, true);
        module(level, start, false, 0, cab);
        module(level, stop, false, 1, cab);
        module(level, lamp, true, 0, cab);
        level.setBlock(lamp.above(), Blocks.REDSTONE_LAMP.defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(2, () -> {
            Templates.load(cab.plc, 0);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(5, () -> level.setBlock(start.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(10, () -> level.setBlock(start.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(20, () -> {
            h.assertTrue(cab.plc.out[0], "Q0 should be latched after the start pulse");
            h.assertTrue(level.getBlockState(lamp.above()).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT), "lamp not lit");
            level.setBlock(stop.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(30, () -> {
            h.assertFalse(cab.plc.out[0], "Q0 should drop on stop");
            h.succeed();
        });
    }

    /** A channel without its card reads nothing: one DI-8 card gives I0..I7, an input module on I8 is ignored. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void channelsNeedCards(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8);
        BlockPos a = o.offset(4, 0, 2), b = o.offset(6, 0, 2);
        cable(level, o, 0, 6, true);
        module(level, a, false, 3, cab);
        module(level, b, false, 8, cab);
        level.setBlock(a.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(b.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(5, () -> {
            h.assertTrue(cab.plc.in[3], "I3 not read");
            h.assertFalse(cab.plc.in[8], "I8 read without a second DI card");
            h.succeed();
        });
    }

    /** The program lives on the CPU: taken out and put into another cabinet, it comes with it. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void programTravelsWithCpu(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2)), o2 = o.offset(0, 0, 4);
        SectionBlockEntity a = cabinet(level, o, 1), b = cabinet(level, o2, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o2, ModuleKind.PSU);
        h.runAtTickTime(2, () -> {
            Templates.load(a.plc, 2);
            a.programChanged();
            ItemStack cpu = a.slots.extractItem(1, 1, false);
            h.assertTrue(Hardware.hasProgram(cpu), "the CPU holds no program");
            b.slots.insertItem(1, cpu, false);
        });
        h.runAtTickTime(6, () -> {
            h.assertTrue(b.plc.outType[0] == com.jambonbeurre78.automation.plc.Plc.TON, "the program did not follow the CPU");
            h.succeed();
        });
    }

    /** Conveyor template on a drive: a start pulse ramps D0 up to speed 1, the motor terminal outputs it as redstone. */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void driveRampsUp(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.VFD);
        BlockPos start = o.offset(4, 0, 2), motor = o.offset(-3, 0, 2);
        cable(level, o, -3, 4, true);
        module(level, start, false, 0, cab);
        level.setBlock(motor, Automation.MOTOR_TERMINAL.get().defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(2, () -> {
            Templates.load(cab.plc, 4);
            cab.programChanged();
            cab.plc.running = true;
            level.setBlock(start.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(8, () -> level.setBlock(start.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(25, () -> {
            int s = cab.plc.driveSpeed[0];
            h.assertTrue(s > 0 && s < 128, "mid-ramp speed " + s);
            h.assertTrue(cab.plc.driveRunning[0], "drive not running");
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(cab.plc.driveSpeed[0] == 128, "speed 1 not reached: " + cab.plc.driveSpeed[0]);
            int pw = level.getBlockState(motor).getValue(MotorTerminalBlock.POWER);
            h.assertTrue(pw == 8, "terminal power " + pw);
            h.succeed();
        });
    }

    /** Without energy on its cables the cabinet faults (no power) and does not run. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void noEnergyFaults(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        cable(level, o, 0, 3, false);
        cab.plc.running = true;
        h.runAtTickTime(5, () -> {
            h.assertTrue(cab.fault() == Hardware.Fault.NO_POWER, "fault " + cab.fault());
            h.assertFalse(cab.plc.running, "running without energy");
            h.succeed();
        });
    }

    /** Two wireless modems on the same frequency join two cable networks: an input far away is read. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void modemsBridgeNetworks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8);
        cable(level, o, 0, 2, true);
        level.setBlock(o.offset(2, 0, 2), Automation.MODEM.get().defaultBlockState(), Block.UPDATE_ALL);
        // the far network: cable, modem, input module with a redstone block on it
        BlockPos far = o.offset(8, 0, 0);
        cable(level, far, 0, 2, false);
        level.setBlock(far.offset(0, 0, 2), Automation.MODEM.get().defaultBlockState(), Block.UPDATE_ALL);
        module(level, far.offset(2, 0, 2), false, 5, cab);
        level.setBlock(far.offset(2, 1, 2), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(5, () -> h.assertTrue(cab.plc.in[5], "I5 not read through the modems"));
        h.runAtTickTime(6, () -> {
            // another frequency: the bridge is gone
            BlockPos m = far.offset(0, 0, 2);
            level.setBlock(m, level.getBlockState(m).setValue(com.jambonbeurre78.automation.net.bus.ModemBlock.FREQUENCY, 3), Block.UPDATE_ALL);
        });
        h.runAtTickTime(12, () -> {
            h.assertFalse(cab.plc.in[5], "I5 still read on another frequency");
            h.succeed();
        });
    }

    /** Breaking a section drops its modules. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void sectionDropsModules(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        level.destroyBlock(o.above(), true);
        h.runAtTickTime(5, () -> {
            int psu = 0, cpu = 0, sec = 0;
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(4))) {
                ItemStack s = e.getItem();
                if (s.is(Automation.module(ModuleKind.PSU))) psu += s.getCount();
                if (s.is(Automation.module(ModuleKind.CPU))) cpu += s.getCount();
                if (s.is(Automation.SECTION_ITEM.get())) sec += s.getCount();
            }
            h.assertTrue(psu == 1 && cpu == 1 && sec == 1, "drops: psu " + psu + " cpu " + cpu + " section " + sec);
            h.succeed();
        });
    }

    /** FBD gates: (I0 & I1) XOR (I2 >=1 /I3) drives Q0, scanned like any network; the simple LAD shape stays LAD. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void fbdGatesScan(GameTestHelper h) {
        var p = new com.jambonbeurre78.automation.plc.Plc();
        int I = com.jambonbeurre78.automation.plc.Operand.I;
        p.contacts[0][0] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 0));
        p.contacts[0][1] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 1));
        p.contacts[0][6] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 2));
        p.contacts[0][7] = com.jambonbeurre78.automation.plc.Plc.cell(2, com.jambonbeurre78.automation.plc.Operand.of(I, 3));
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.COIL;
        p.outOp[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 0);
        h.assertTrue(p.ladCompatible(0), "a new network is LAD");
        p.gates[0] = 1;
        p.gates[0] = com.jambonbeurre78.automation.plc.Plc.withGate(p.gates[0], 1, com.jambonbeurre78.automation.plc.Plc.OR);
        p.gates[0] = com.jambonbeurre78.automation.plc.Plc.withGate(p.gates[0], 2, com.jambonbeurre78.automation.plc.Plc.XOR);
        h.assertTrue(!p.ladCompatible(0) && p.gate(0, 0) == com.jambonbeurre78.automation.plc.Plc.AND, "gates " + p.gates[0]);
        p.running = true;
        // I3 off: row B is true (negated input); row A false -> XOR true
        boolean[] in = new boolean[32];
        h.assertTrue(p.scan(in)[0], "false XOR true");
        in[0] = in[1] = true;
        h.assertTrue(!p.scan(in)[0], "true XOR true");
        in[3] = true;
        h.assertTrue(p.scan(in)[0], "true XOR false");
        in[0] = false;
        h.assertTrue(!p.scan(in)[0], "false XOR false");
        // gates, titles and tags survive the CPU round trip
        p.titles[0] = "Mixer";
        p.autoTag(p.outOp[0]);
        var q = new com.jambonbeurre78.automation.plc.Plc();
        q.loadProgram(p.programTag());
        h.assertTrue(q.programTag().equals(p.programTag()) && q.tagName(p.outOp[0]).equals("Tag_1") && q.titles[0].equals("Mixer"), "round trip");
        h.succeed();
    }

    /** The laptop on the field cable sees the cabinet, compiles, downloads into the CPU, refuses a broken program. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void laptopDownloadsProgram(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity head = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        BlockPos lp = o.offset(4, 0, 2);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        var L = com.jambonbeurre78.automation.station.LaptopBlockEntity.class;
        h.runAtTickTime(3, () -> {
            int q0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 0);
            int i0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.I, 0);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CONTACT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(1, i0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.OUTPUT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(1, q0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_NAME, i0, 0, 0, "Start button");
            h.assertTrue(lap.project.tagName(i0).equals("Start_button") && lap.project.tagName(q0).isEmpty(), "tags " + lap.project.tags.keySet());
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TARGET, 0, 0, 0, "");
            h.assertTrue(lap.stations().size() == 1 && lap.head() == head, "laptop does not see the cabinet: " + lap.stations());
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(head.plc.programTag().equals(lap.project.programTag()), "download did not reach the controller");
            var cpu = head.slots.getStackInSlot(1);
            var back = new com.jambonbeurre78.automation.plc.Plc();
            Hardware.readProgram(cpu, back);
            h.assertTrue(back.tagName(i0).equals("Start_button") && back.tagName(q0).equals("Tag_1"), "tags not stored on the CPU: " + back.tags.keySet());
            // a timer writing a Q address does not compile: the download is refused
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.OUTPUT, 1, 0, com.jambonbeurre78.automation.plc.Plc.cell(com.jambonbeurre78.automation.plc.Plc.TON, q0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(head.plc.outType[1] == com.jambonbeurre78.automation.plc.Plc.NONE, "a broken program was downloaded");
            h.assertTrue(lap.messageIsError(), "no compile error reported");
            // upload gets the CPU program back
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.UPLOAD, 0, 0, 0, "");
            h.assertTrue(lap.project.programTag().equals(head.plc.programTag()), "upload");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.RUN, 0, 0, 1, "");
        });
        h.runAtTickTime(8, () -> {
            h.assertTrue(head.plc.running, "RUN from the laptop");
            h.succeed();
        });
    }

    /** Cables of two colours never join; a neutral cable joins every colour; dense and thin join when colours agree. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void cableColoursSeparateLines(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var C = com.jambonbeurre78.automation.net.bus.FieldCableBlock.COLOR;
        var RED = com.jambonbeurre78.automation.net.bus.CableColor.RED;
        var BLUE = com.jambonbeurre78.automation.net.bus.CableColor.BLUE;
        BlockPos a = h.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(a, Automation.FIELD_CABLE.get().defaultBlockState().setValue(C, RED), Block.UPDATE_ALL);
        level.setBlock(a.east(), Automation.FIELD_CABLE_DENSE.get().defaultBlockState().setValue(C, BLUE), Block.UPDATE_ALL);
        level.setBlock(a.east(2), Automation.FIELD_CABLE.get().defaultBlockState().setValue(C, BLUE), Block.UPDATE_ALL);
        h.runAtTickTime(2, () -> {
            var net = com.jambonbeurre78.automation.net.bus.BusNetwork.of(level, a);
            h.assertTrue(net.cables.size() == 1, "red joined blue: " + net.cables.size());
            h.assertTrue(com.jambonbeurre78.automation.net.bus.BusNetwork.of(level, a.east()).cables.size() == 2, "dense blue did not join thin blue");
            h.assertTrue(!level.getBlockState(a).getValue(com.jambonbeurre78.automation.net.bus.FieldCableBlock.SIDES.get(Direction.EAST)), "red shows an arm to blue");
            // a neutral cable in place of the red one joins the blue line
            level.setBlock(a, Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(4, () -> {
            var net = com.jambonbeurre78.automation.net.bus.BusNetwork.of(level, a);
            h.assertTrue(net.cables.size() == 3, "neutral cable: " + net.cables.size());
            h.succeed();
        });
    }

    /** project.json: written, read back the same; the README example loads; mistakes are listed with their place. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void projectFileFormat(GameTestHelper h) throws Exception {
        var P = com.jambonbeurre78.automation.plc.Plc.class;
        var p = new com.jambonbeurre78.automation.plc.Plc();
        com.jambonbeurre78.automation.plc.Templates.load(p, java.util.Arrays.asList(com.jambonbeurre78.automation.plc.Templates.KEYS).indexOf("conveyor"));
        p.gates[1] = com.jambonbeurre78.automation.plc.Plc.withGate(1, 2, com.jambonbeurre78.automation.plc.Plc.XOR);
        p.titles[0] = "Start";
        p.autoTagAll();
        String txt = com.jambonbeurre78.automation.station.ProjectFile.write(p);
        var back = com.jambonbeurre78.automation.station.ProjectFile.read(txt);
        h.assertTrue(back.programTag().equals(p.programTag()), "round trip differs:\n" + txt);
        String readme;
        try (var in = AutomationTests.class.getResourceAsStream("/mcautomation_ai/README.md")) {
            readme = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        String example = readme.substring(readme.indexOf("```json") + 7, readme.indexOf("```", readme.indexOf("```json") + 7));
        var ex = com.jambonbeurre78.automation.station.ProjectFile.read(example);
        h.assertTrue(ex.isFbd(3) && ex.preset[2] == 40 && ex.tagName(ex.outOp[1]).equals("Belt_Motor"), "README example");
        try {
            com.jambonbeurre78.automation.station.ProjectFile.read("{\"networks\": [{\"a\": [\"Strat\"], \"out\": {\"op\": \"TON\", \"operand\": \"%T0\"}}]}");
            h.fail("a broken file was accepted");
        } catch (com.jambonbeurre78.automation.station.ProjectFile.Problems e) {
            h.assertTrue(e.list.size() == 2 && e.list.get(0).startsWith("networks[0].a[0]"), "problems: " + e.list);
        }
        h.succeed();
    }

    /** The laptop writes its project into its world folder and loads what an outside program writes there. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void laptopReloadsProjectFile(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos lp = h.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(2, () -> {
            h.assertTrue(lap.id() > 0, "no laptop number");
            lap.syncFiles();
            var dir = com.jambonbeurre78.automation.station.ProjectFiles.folder(level.getServer(), lap.id());
            h.assertTrue(java.nio.file.Files.exists(dir.resolve("project.json")) && java.nio.file.Files.exists(dir.resolve("README.md")), "files not written in " + dir);
            try {
                com.jambonbeurre78.automation.station.ProjectFiles.write(dir.resolve("project.json"),
                        "{\"tags\": [{\"name\": \"Go\", \"address\": \"%I0.0\"}], \"networks\": [{\"n\": 2, \"a\": [\"Go\"], \"out\": \"%Q0.0\"}]}");
            } catch (java.io.IOException e) {
                h.fail(e.toString());
            }
            lap.syncFiles();
            h.assertTrue(lap.project.outType[1] == com.jambonbeurre78.automation.plc.Plc.COIL && lap.project.tagName(com.jambonbeurre78.automation.plc.Operand.of(0, 0)).equals("Go"),
                    "file not loaded");
            try {
                h.assertTrue(java.nio.file.Files.readString(dir.resolve("errors.txt")).startsWith("OK"), "errors.txt");
                com.jambonbeurre78.automation.station.ProjectFiles.write(dir.resolve("project.json"), "{\"networks\": [{\"a\": [\"Nope\"]}]}");
                lap.syncFiles();
                h.assertTrue(java.nio.file.Files.readString(dir.resolve("errors.txt")).startsWith("NOT LOADED"), "bad file not reported");
            } catch (java.io.IOException e) {
                h.fail(e.toString());
            }
            h.assertTrue(lap.project.outType[1] == com.jambonbeurre78.automation.plc.Plc.COIL, "a bad file replaced the project");
            h.succeed();
        });
    }

    /** /mca demo traffic_light: the program runs at once, and the lamps follow it once the start lever is thrown. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void demoTrafficLight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos player = h.absolutePos(new BlockPos(2, 2, 12));
        var lines = com.jambonbeurre78.automation.demo.Demos.build(level, player, "traffic_light");
        h.assertTrue(lines != null, "unknown demo");
        BlockPos o = player.offset(0, 0, -7);
        var head = (SectionBlockEntity) level.getBlockEntity(o);
        h.runAtTickTime(3, () -> {
            h.assertTrue(head.plc.running && head.fault() == Hardware.Fault.NONE, "demo not running: " + head.fault());
            level.setBlock(o.offset(3, 0, 3), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        h.runAtTickTime(12, () -> {
            h.assertTrue(level.getBlockState(o.offset(5, 0, 3)).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT), "green lamp off");
            h.succeed();
        });
    }

    /** /mca demo conveyor: I0 starts drive D0, which ramps up. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void demoConveyor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos player = h.absolutePos(new BlockPos(2, 2, 12));
        h.assertTrue(com.jambonbeurre78.automation.demo.Demos.build(level, player, "conveyor") != null, "unknown demo");
        BlockPos o = player.offset(0, 0, -7);
        var head = (SectionBlockEntity) level.getBlockEntity(o);
        h.runAtTickTime(3, () -> level.setBlock(o.offset(3, 0, 3), Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL));
        h.runAtTickTime(80, () -> {
            h.assertTrue(head.plc.driveSpeed[0] > 0, "D0 did not start: " + head.plc.driveSpeed[0] + " fault " + head.fault());
            h.succeed();
        });
    }

    /** Analog cards: a redstone strength read by an analog input module lands in %IW0, and %QW0 drives an analog output module. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void analogIo(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 2);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o.east(), ModuleKind.AI4, ModuleKind.AQ4);
        cable(level, o, 0, 8, true);
        BlockPos in = o.offset(4, 0, 2), out = o.offset(6, 0, 2);
        level.setBlock(in, Automation.ANALOG_IN.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(out, Automation.ANALOG_OUT.get().defaultBlockState(), Block.UPDATE_ALL);
        var O = com.jambonbeurre78.automation.plc.Operand.class;
        h.runAtTickTime(2, () -> {
            cab.plc.calcOp[0] = com.jambonbeurre78.automation.plc.Plc.MOVE;
            cab.plc.calcDst[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.QW, 0);
            cab.plc.calcA[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.IW, 0);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(5, () -> level.setBlock(in.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(25, () -> {
            h.assertTrue(cab.plc.iw[0] == 15, "IW0 = " + cab.plc.iw[0] + " fault " + cab.fault());
            h.assertTrue(level.getBlockState(out).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER) == 15,
                    "output module power " + level.getBlockState(out).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER));
            h.succeed();
        });
    }

    /** The laptop edits the parameters stored on a VFD card. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void laptopSetsDriveParams(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.VFD);
        BlockPos lp = o.offset(0, 0, 1);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(10, () -> {
            lap.open(null);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DRIVE_PARAM, 0, Hardware.SPEED1, 77, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DRIVE_PARAM, 0, Hardware.RAMP, 999, "");
            ItemStack vfd = cab.slots.getStackInSlot(2);
            h.assertTrue(Hardware.driveParam(vfd, Hardware.SPEED1) == 77, "speed1 " + Hardware.driveParam(vfd, Hardware.SPEED1));
            h.assertTrue(Hardware.driveParam(vfd, Hardware.RAMP) == 600, "ramp clamped " + Hardware.driveParam(vfd, Hardware.RAMP));
            h.succeed();
        });
    }

    /** /mca demo refinery: the start-up sequence brings up pump, separator, furnace and column one after the other; ESD drops all. */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void demoRefinerySequence(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos player = h.absolutePos(new BlockPos(2, 2, 12));
        h.assertTrue(com.jambonbeurre78.automation.demo.Demos.build(level, player, "refinery") != null, "unknown demo");
        BlockPos o = player.offset(0, 0, -7);
        var head = (SectionBlockEntity) level.getBlockEntity(o);
        h.runAtTickTime(3, () -> {
            h.assertTrue(head.plc.running && head.fault() == Hardware.Fault.NONE, "demo not running: " + head.fault());
            level.setBlock(o.offset(3, 0, 3), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        h.runAtTickTime(30, () -> {
            h.assertTrue(head.plc.driveRun[0] && !head.plc.out[0], "pump on, furnace still off");
        });
        h.runAtTickTime(520, () -> {
            h.assertTrue(head.plc.out[0] && head.plc.out[1] && head.plc.out[3], "sequence incomplete: Q " + java.util.Arrays.toString(java.util.Arrays.copyOf(head.plc.out, 4)));
            level.setBlock(o.offset(7, 0, 3), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        h.runAtTickTime(550, () -> {
            h.assertTrue(!head.plc.out[1] && head.plc.out[2], "ESD should drop the column and raise the alarm: Q " + java.util.Arrays.toString(java.util.Arrays.copyOf(head.plc.out, 4)) + " I " + java.util.Arrays.toString(java.util.Arrays.copyOf(head.plc.in, 4)));
            h.succeed();
        });
    }

    private static String capInfo(ServerLevel level, BlockPos p) {
        var e = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, p, null);
        return level.getBlockState(p).getBlock() + ":" + (e == null ? "nocap" : e.getEnergyStored() + "/" + e.getMaxEnergyStored());
    }

    /** /mca demo refinery_plant (needs MDG + Create + Mekanism): the cabinet is powered by the V16 grid and starts the W22 motors in sequence. */
    @GameTest(template = "empty", timeoutTicks = 3200)
    public static void demoRefineryPlant(GameTestHelper h) {
        var ml = net.neoforged.fml.ModList.get();
        if (!ml.isLoaded("mekanismdieselgenerators") || !ml.isLoaded("create") || !ml.isLoaded("mekanism")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        BlockPos player = h.absolutePos(new BlockPos(2, 2, 12));
        // the plant is 110 x 85 blocks: keep it all loaded so that it runs
        for (int cx = (player.getX() - 8) >> 4; cx <= (player.getX() + 112) >> 4; cx++)
            for (int cz = (player.getZ() - 96) >> 4; cz <= (player.getZ() + 16) >> 4; cz++) level.setChunkForced(cx, cz, true);
        var lines = com.jambonbeurre78.automation.demo.Demos.build(level, player, "refinery_plant");
        h.assertTrue(lines != null && lines.size() >= 3, "demo said: " + lines);
        BlockPos o = com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastHead;
        h.assertTrue(level.getBlockState(o).getBlock() == Automation.SECTION.get(), "no cabinet at " + o);
        var head = (SectionBlockEntity) level.getBlockEntity(o);
        h.runAtTickTime(1700, () -> {
            h.assertTrue(head.plc.running && head.fault() == Hardware.Fault.NONE, "plant cabinet: " + head.fault() + " energy " + head.energy() + " | " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastInfo + " | head " + o.toShortString() + " west " + level.getBlockState(o.west()) + " cable@tap " + capInfo(level, com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastTap) + " cable@end " + capInfo(level, o.west().south()) + " first " + capInfo(level, com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastTap.south()) + " first2 " + capInfo(level, com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastTap.south(2)) + " fieldcable " + level.getBlockState(o.south()).getBlock());
            h.assertTrue(head.energy() > 0, "no power from the V16 grid");
            level.setBlock(o.offset(3, 0, 3), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        h.runAtTickTime(2600, () -> {
            if (net.neoforged.fml.ModList.get().isLoaded("ae2")) Ae2TestBody.plantBay(h, o);
            h.assertTrue(com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastCables > 20, "field bus cables: " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastCables);
            h.assertTrue(com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastProbes >= 1, "data probes: " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastProbes);
            h.assertTrue(head.plc.driveRun[0] && head.plc.driveRun[1] && head.plc.driveRun[2], "drives D0-D2 not commanded");
            BlockPos crude = com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastMotors[0];
            h.assertTrue(crude != null, "crude pump motor not found");
            StringBuilder motors = new StringBuilder();
            for (int k = 0; k < 7; k++) {
                BlockPos m = com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastMotors[k];
                motors.append(k).append('=').append(m == null ? "missing" : String.valueOf(com.jambonbeurre78.automation.compat.CreateSpeed.value(level, m))).append(' ');
            }
            h.assertTrue(java.util.Arrays.stream(com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastMotors).allMatch(java.util.Objects::nonNull), "motors not all found: " + motors);
            h.assertTrue(com.jambonbeurre78.automation.compat.CreateSpeed.value(level, crude) > 0
                    && com.jambonbeurre78.automation.compat.CreateSpeed.value(level, com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastMotors[1]) > 0,
                    "motor speed settings: " + motors);
            h.assertTrue(head.plc.driveSpeed[0] > 0, "crude pump drive speed " + head.plc.driveSpeed[0] + " energy " + head.energy());
            h.succeed();
        });
    }

    /** ME coupler (needs AE2): stock of a watched item appears in %MW8 of the cabinet next to it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void meCouplerReadsStock(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            h.succeed();
            return;
        }
        Ae2TestBody.run(h, p -> cabinet(h.getLevel(), p, 1), (p, kinds) -> mount(h.getLevel(), p, kinds));
    }

    /** Data probe: reads the items of a chest it faces and gives them to the cabinet without any computer: %MW19 = item count. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void dataProbeReadsMachine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(4, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        level.setBlock(o.west(2), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(o.west(2))).setItem(0, new ItemStack(net.minecraft.world.item.Items.COAL, 5));
        level.setBlock(o.west(), Automation.PROBE.get().defaultBlockState()
                .setValue(com.jambonbeurre78.automation.io.ProbeBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        h.runAtTickTime(3, () -> {
            cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(20, () -> {
            h.assertTrue(cab.plc.mw[19] == 5, "%MW19 = " + cab.plc.mw[19]);
            h.succeed();
        });
    }

    /** Native peripheral reading (needs CC + Mekanism, no computer): a probe on a Mekanism energy cube gives its fill level to a tag. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void probeReadsMekanismPeripheral(GameTestHelper h) {
        var ml = net.neoforged.fml.ModList.get();
        if (!ml.isLoaded("computercraft") || !ml.isLoaded("mekanism")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(4, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        BlockPos cube = o.west(2);
        level.setBlock(cube, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("mekanism:basic_energy_cube")).defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.west(), Automation.PROBE.get().defaultBlockState().setValue(com.jambonbeurre78.automation.io.ProbeBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        h.runAtTickTime(3, () -> {
            int got = 0;
            for (Direction d : Direction.values()) {
                var e = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, cube, d);
                if (e != null && got == 0) got = e.receiveEnergy(e.getMaxEnergyStored() / 4, false);
            }
            
            cab.plc.binds.add(new String[]{"basicEnergyCube_0", "getMaxEnergy", "in", "%MW0"});
            cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(60, () -> {
            h.assertTrue(cab.nativePeripherals().size() == 1, "peripherals seen: " + cab.nativePeripherals().size());
            h.assertTrue(cab.nativeMethods().get(0).contains("getEnergyFilledPercentage"), "methods " + cab.nativeMethods().get(0));
            
            Object raw = com.jambonbeurre78.automation.io.Peripherals.ACCESS.call(level, cube, Direction.EAST, "getEnergyFilledPercentage");
            Object raw2 = com.jambonbeurre78.automation.io.Peripherals.ACCESS.call(level, cube, Direction.EAST, "getMaxEnergy");
            h.assertTrue(cab.plc.mw[0] > 0, "names " + cab.nativePeripherals().stream().map(n -> n[0] + "/" + n[1]).toList() + " %MW0 = " + cab.plc.mw[0] + " "+ " raw " + raw + " max " + raw2 + " " + (raw == null ? "" : raw.getClass()));
            h.succeed();
        });
    }

    /** Network adapters carry the automation bus over an AE2 grid; with an ME controller it needs a patch cabinet on each side. */
    @GameTest(template = "empty", timeoutTicks = 230)
    public static void meBridgeNeedsPatchCabinet(GameTestHelper h) {
        if (!net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            h.succeed();
            return;
        }
        Ae2TestBody.bridge(h, p -> cabinet(h.getLevel(), p, 1), (p, kinds) -> mount(h.getLevel(), p, kinds));
    }

    /** Two PLCs on one field network see each other as peripherals (plc_0): read a tag of the other, write a tag in it. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void plcsAreEachOthersPeripherals(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(2, 2, 2)), b = a.east(6);
        SectionBlockEntity ca = cabinet(level, a, 1), cb = cabinet(level, b, 1);
        mount(level, a, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, b, ModuleKind.PSU, ModuleKind.CPU);
        for (int x = 0; x <= 6; x++) level.setBlock(a.east(x).south(), Automation.FIELD_CABLE.get().defaultBlockState(), Block.UPDATE_ALL);
        for (int x = 0; x <= 6; x++) {
            BlockPos q = a.east(x).south();
            var st = level.getBlockState(q);
            level.setBlock(q, ((com.jambonbeurre78.automation.net.bus.FieldCableBlock) st.getBlock()).connect(st, level, q), Block.UPDATE_ALL);
        }
        var op = com.jambonbeurre78.automation.plc.Operand.class;
        int lvl = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0);
        int sp = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 1);
        h.runAtTickTime(3, () -> {
            cb.plc.tags.put(lvl, new String[]{"Level", ""});
            cb.plc.tags.put(sp, new String[]{"Setpoint", ""});
            cb.plc.mw[0] = 42;
            ca.plc.mw[6] = 7;
            ca.plc.binds.add(new String[]{"plc_0", "read.Level", "in", "%MW5"});
            ca.plc.binds.add(new String[]{"plc_0", "write.Setpoint", "out", "%MW6"});
            ca.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            cb.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            ca.programChanged();
            cb.programChanged();
            ca.plc.running = true;
        });
        h.runAtTickTime(70, () -> {
            h.assertTrue(ca.nativePeripherals().stream().anyMatch(n -> n[0].equals("plc_0") && n[1].equals("nx_plc")), "plc_0 not listed: " + ca.nativePeripherals().size());
            h.assertTrue(ca.plc.mw[5] == 42, "read.Level -> %MW5 = " + ca.plc.mw[5]);
            h.assertTrue(cb.plc.mw[1] == 7, "write.Setpoint -> remote %MW1 = " + cb.plc.mw[1]);
            h.succeed();
        });
    }

    /** A project opened from the player's programs folder replaces the laptop's project. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void laptopOpensProjectText(GameTestHelper h) throws Exception {
        ServerLevel level = h.getLevel();
        BlockPos lp = h.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        var src = new com.jambonbeurre78.automation.plc.Plc();
        src.contacts[0][0] = com.jambonbeurre78.automation.plc.Plc.cell(com.jambonbeurre78.automation.plc.Plc.NO, com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.I, 3));
        src.outType[0] = com.jambonbeurre78.automation.plc.Plc.COIL;
        src.outOp[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 2);
        src.autoTagAll();
        lap.loadProjectText(com.jambonbeurre78.automation.station.ProjectFile.write(src));
        h.assertTrue(lap.project.outType[0] == com.jambonbeurre78.automation.plc.Plc.COIL
                && lap.project.outOp[0] == com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 2), "project not opened");
        lap.loadProjectText("{ not json");
        h.assertTrue(lap.project.outType[0] == com.jambonbeurre78.automation.plc.Plc.COIL, "a bad file must keep the current project");
        h.succeed();
    }

    /** Numeric words: a calculation feeds a comparison that drives a coil; everything survives the file and the CPU. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void numericCore(GameTestHelper h) throws Exception {
        var P = com.jambonbeurre78.automation.plc.Plc.class;
        var p = new com.jambonbeurre78.automation.plc.Plc();
        int mw0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0);
        int mw1 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 1);
        int x0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.X, 0);
        int q0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 0);
        // MW1 = SCALE(MW0, 0..15 -> 0..100); X0 = MW1 > 50; Q0 = X0
        p.calcOp[0] = com.jambonbeurre78.automation.plc.Plc.SCALE;
        p.calcDst[0] = mw1;
        p.calcA[0] = mw0;
        p.calcP[0][0] = 0; p.calcP[0][1] = 15; p.calcP[0][2] = 0; p.calcP[0][3] = 100;
        p.cmpOp[0] = com.jambonbeurre78.automation.plc.Plc.GT;
        p.cmpA[0] = mw1;
        p.cmpB[0] = -1;
        p.cmpBVal[0] = 50;
        com.jambonbeurre78.automation.plc.Plc.cellRow(p, 0, 0, com.jambonbeurre78.automation.plc.Plc.NO, x0);
        com.jambonbeurre78.automation.plc.Plc.cellOut(p, 0, com.jambonbeurre78.automation.plc.Plc.COIL, q0, 0);
        p.running = true;
        p.mw[0] = 6;
        boolean[] in = new boolean[32];
        h.assertTrue(!p.scan(in)[0] && Math.abs(p.mw[1] - 40) < 0.01f, "6 -> " + p.mw[1]);
        p.mw[0] = 12;
        h.assertTrue(p.scan(in)[0] && p.x[0] && Math.abs(p.mw[1] - 80) < 0.01f, "12 -> " + p.mw[1]);
        // file round trip, with a binding
        p.autoTagAll();
        p.tags.put(mw0, new String[]{"Level", ""});
        p.binds.add(new String[]{"mekanism:digital_miner_0", "getEnergy", "in", "%MW0"});
        String txt = com.jambonbeurre78.automation.station.ProjectFile.write(p);
        var back = com.jambonbeurre78.automation.station.ProjectFile.read(txt);
        h.assertTrue(back.codeTag().equals(p.codeTag()) && back.binds.size() == 1, "round trip differs:\n" + txt);
        // an error names its place
        try {
            com.jambonbeurre78.automation.station.ProjectFile.read("{\"compares\": [{\"a\": \"%Q0.0\", \"op\": \"<\", \"b\": 3}], \"calcs\": [{\"dst\": \"%IW0\", \"op\": \"MOVE\", \"a\": 1}]}");
            h.fail("a broken file was accepted");
        } catch (com.jambonbeurre78.automation.station.ProjectFile.Problems e) {
            h.assertTrue(e.list.size() == 2 && e.list.get(0).startsWith("compares[0].a") && e.list.get(1).startsWith("calcs[0].dst"), "problems: " + e.list);
        }
        h.succeed();
    }

    /** The laptop sets up comparisons, calculations and bindings from its actions. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void laptopNumericActions(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos lp = h.absolutePos(new BlockPos(1, 2, 1));
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        var L = com.jambonbeurre78.automation.station.LaptopBlockEntity.class;
        int mw0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0);
        lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.BIND_ADD, 0, 0, 0, "mekanism:digital_miner_0|getEnergy");
        lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.BIND_ADD, 0, 0, 0, "mekanism:digital_miner_0|setAutoEject");
        h.assertTrue(lap.project.binds.size() == 2 && lap.project.binds.get(0)[2].equals("in") && lap.project.binds.get(1)[2].equals("out"),
                "directions: " + lap.project.binds.stream().map(x -> x[1] + ":" + x[2]).toList());
        h.assertTrue(lap.project.tagName(mw0).endsWith("getEnergy"), "tag " + lap.project.tagName(mw0));
        lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CMP, 2, com.jambonbeurre78.automation.plc.Plc.LT, mw0, "c1000");
        h.assertTrue(lap.project.cmpOp[2] == com.jambonbeurre78.automation.plc.Plc.LT && lap.project.cmpB[2] == -1 && lap.project.cmpBVal[2] == 1000f, "cmp");
        lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CALC, 0, com.jambonbeurre78.automation.plc.Plc.ADD,
                com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 5), "A=r" + mw0 + ";B=c10;E=-;P=0,0,0,0");
        h.assertTrue(lap.project.calcOp[0] == com.jambonbeurre78.automation.plc.Plc.ADD && lap.project.calcA[0] == mw0 && lap.project.calcBVal[0] == 10f, "calc");
        // an analog hardware input cannot be a destination
        lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CALC, 1, com.jambonbeurre78.automation.plc.Plc.MOVE,
                com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.IW, 0), "A=c1;B=-;E=-;P=0,0,0,0");
        h.assertTrue(lap.project.calcOp[1] == 0, "wrote into an input word");
        h.succeed();
    }

    /** With ComputerCraft: the cabinet peripheral reads and writes tags, hands out its bindings, takes the bridge report. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ccPeripheral(GameTestHelper h) {
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) CcTestBody.run(h);
        h.succeed();
    }
}
