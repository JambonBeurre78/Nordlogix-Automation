package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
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

    private static final appeng.api.parts.IPartItem<?> CABLE = (appeng.api.parts.IPartItem<?>) net.minecraft.core.registries.BuiltInRegistries.ITEM
            .get(net.minecraft.resources.ResourceLocation.parse("ae2:fluix_glass_cable"));

    /** An ME cable block at p (idempotent). */
    static void meCable(ServerLevel level, BlockPos p) {
        if (appeng.api.parts.PartHelper.getPartHost(level, p) == null) appeng.api.parts.PartHelper.setPart(level, p, null, null, CABLE);
    }

    /** A part clipped on the ME cable at the block north of p, facing p (the old module position): its target is p. */
    static <P extends com.jambonbeurre78.automation.part.AutoPart> P clip(ServerLevel level, BlockPos p,
            appeng.api.parts.IPartItem<P> item) {
        meCable(level, p.north());
        return appeng.api.parts.PartHelper.setPart(level, p.north(), Direction.SOUTH, null, item);
    }

    private static void module(ServerLevel level, BlockPos p, boolean output, int ch, SectionBlockEntity cab) {
        var b = output ? Automation.OUTPUT.get() : Automation.INPUT.get();
        level.setBlock(p, b.defaultBlockState().setValue(com.jambonbeurre78.automation.io.IoBlock.CHANNEL, ch), Block.UPDATE_ALL);
    }

    /** An ME cable along x in front of the cabinet (z + 1), from x0 to x1; powered = the cabinet buffer is filled (external current). */
    private static void cable(ServerLevel level, BlockPos o, int x0, int x1, boolean power) {
        for (int x = x0; x <= x1; x++) meCable(level, o.offset(x, 0, 1));
        if (power && level.getBlockEntity(o) instanceof SectionBlockEntity head) head.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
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

    /**
     * The wireless light controller sends Q0 to light channel 1 of Mekanism Diesel Generators: the self-holding start pulse
     * lights it (and an MDG light on channel 1 when MDG is there), the stop pulse puts it out.
     */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void lightControllerSwitchesChannel(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 2);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o.east(), ModuleKind.DI8, ModuleKind.DO8);
        BlockPos start = o.offset(4, 0, 2), stop = o.offset(6, 0, 2), ctrl = o.offset(8, 0, 2), light = o.offset(10, 0, 6);
        cable(level, o, 0, 8, true);
        module(level, start, false, 0, cab);
        module(level, stop, false, 1, cab);
        level.setBlock(ctrl, Automation.LIGHT_CONTROLLER.get().defaultBlockState(), Block.UPDATE_ALL);
        boolean mdg = com.jambonbeurre78.automation.compat.MdgLights.available();
        if (mdg) {
            com.jambonbeurre78.automation.compat.MdgLights.set(level, 1, false);
            level.setBlock(light, net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                    net.minecraft.resources.ResourceLocation.parse("mekanismdieselgenerators:cage_lamp")).defaultBlockState(), Block.UPDATE_ALL);
            h.assertTrue(com.jambonbeurre78.automation.compat.MdgMachines.write(level, light, "CHANNEL", 1), "MDG light: no CHANNEL command");
        }
        h.runAtTickTime(2, () -> {
            Templates.load(cab.plc, 0);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(5, () -> level.setBlock(start.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(10, () -> level.setBlock(start.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(20, () -> {
            h.assertTrue(cab.plc.out[0], "Q0 should be latched after the start pulse");
            h.assertTrue(level.getBlockState(ctrl).getValue(com.jambonbeurre78.automation.io.LightControllerBlock.LIT), "controller not lit");
            if (mdg) {
                h.assertTrue(com.jambonbeurre78.automation.compat.MdgLights.isOn(level, 1), "MDG channel 1 not on");
                h.assertTrue(com.jambonbeurre78.automation.compat.MdgMachines.read(level, light).getOrDefault("ON", 0.0) == 1, "MDG light not lit");
                h.assertFalse(com.jambonbeurre78.automation.compat.MdgLights.isOn(level, 2), "MDG channel 2 switched by Q0");
            }
            level.setBlock(stop.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(30, () -> {
            h.assertFalse(cab.plc.out[0], "Q0 should drop on stop");
            h.assertFalse(level.getBlockState(ctrl).getValue(com.jambonbeurre78.automation.io.LightControllerBlock.LIT), "controller still lit");
            if (mdg) h.assertTrue(com.jambonbeurre78.automation.compat.MdgMachines.read(level, light).getOrDefault("ON", 1.0) == 0, "MDG light still lit");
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
            h.assertTrue(cab.plc.in[3], "I3 not read: fault " + cab.fault() + " grid " + (cab.grid() == null ? "none" : cab.grid().size() + " parts " + cab.grid().getMachines(com.jambonbeurre78.automation.part.AutoPart.class).size()));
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
            int pw = level.getBlockState(motor).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER);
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
    /** Fail-safe of the network coupler: a PLC that stops, a cable that is cut or a coupler that is broken takes the commands back to 0 (a motor on SPEED stops). */
    @GameTest(template = "empty", timeoutTicks = 90)
    public static void couplerFailSafe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        BlockPos target = o.offset(2, 0, 2);
        level.setBlock(target, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var adapter = clip(level, target, com.jambonbeurre78.automation.compat.ae2.Ae2Compat.ADAPTER.get());
        var log = new java.util.ArrayList<String>();
        var old = com.jambonbeurre78.automation.part.NetworkAdapterPart.sink;
        com.jambonbeurre78.automation.part.NetworkAdapterPart.sink = (lv, pos, key, v) -> log.add(key + "=" + (int) v);
        // 1. the PLC stops
        h.runAtTickTime(3, () -> cab.plc.start(false));
        h.runAtTickTime(5, () -> adapter.command("SPEED", 120));
        h.runAtTickTime(10, () -> {
            h.assertTrue(log.contains("SPEED=120"), "command not sent: " + log);
            cab.plc.stop();
        });
        h.runAtTickTime(16, () -> {
            h.assertTrue(log.get(log.size() - 1).equals("SPEED=0"), "the motor keeps its speed after the PLC stopped: " + log);
            log.clear();
            cab.plc.start(false);
        });
        // 2. a cable is cut between the cabinet and the coupler
        h.runAtTickTime(18, () -> adapter.command("SPEED", 90));
        h.runAtTickTime(24, () -> {
            h.assertTrue(log.contains("SPEED=90"), "command 2 not sent: " + log);
            level.removeBlock(o.offset(1, 0, 1), false);
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(log.get(log.size() - 1).equals("SPEED=0"), "the motor keeps its speed after the cable was cut: " + log);
            log.clear();
            meCableAgain(level, o.offset(1, 0, 1));
        });
        // 3. the coupler is broken
        h.runAtTickTime(48, () -> adapter.command("SPEED", 60));
        h.runAtTickTime(56, () -> {
            h.assertTrue(log.contains("SPEED=60"), "command 3 not sent: " + log);
            appeng.api.parts.PartHelper.getPartHost(level, target.north()).removePartFromSide(Direction.SOUTH);
        });
        h.runAtTickTime(62, () -> {
            com.jambonbeurre78.automation.part.NetworkAdapterPart.sink = old;
            h.assertTrue(log.get(log.size() - 1).equals("SPEED=0"), "the motor keeps its speed after the coupler was broken: " + log);
            h.succeed();
        });
    }

    /** An output module nobody drives any more (cabinet broken, cable cut) switches off by itself; one that is driven every tick stays on. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void outputModuleFailSafe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(1, 2, 1)), b = h.absolutePos(new BlockPos(3, 2, 1));
        module(level, a, true, 0, null);
        module(level, b, true, 1, null);
        var na = (com.jambonbeurre78.automation.io.ModuleNode) level.getBlockEntity(a);
        var nb = (com.jambonbeurre78.automation.io.ModuleNode) level.getBlockEntity(b);
        for (int t = 1; t <= 40; t++) h.runAtTickTime(t, () -> nb.setLit(true));
        h.runAtTickTime(1, () -> na.setLit(true));
        h.runAtTickTime(8, () -> h.assertTrue(level.getBlockState(a).getValue(com.jambonbeurre78.automation.io.IoBlock.LIT), "lit while driven"));
        h.runAtTickTime(45, () -> {
            h.assertTrue(!level.getBlockState(a).getValue(com.jambonbeurre78.automation.io.IoBlock.LIT), "an output nobody drives stays on");
            h.assertTrue(level.getBlockState(b).getValue(com.jambonbeurre78.automation.io.IoBlock.LIT), "a driven output went off");
            h.succeed();
        });
    }

    private static void meCableAgain(ServerLevel level, BlockPos p) { meCable(level, p); }

    /** The tag table of the laptop (0.31): data types, addresses checked against the type, overlap, retain, analog tags by hand, download. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void laptopTagTypes(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity head = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        BlockPos lp = o.offset(4, 0, 2);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(3, () -> {
            var p = lap.project;
            // analog tags created by hand: an Int on the analog inputs, a Real on the outputs, a DInt in memory
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.IW, com.jambonbeurre78.automation.plc.TagType.INT.ordinal(), 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.QW, com.jambonbeurre78.automation.plc.TagType.REAL.ordinal(), 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.M, com.jambonbeurre78.automation.plc.TagType.DINT.ordinal(), 0, "");
            int iw0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.IW, 0);
            int qw0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.QW, 0);
            int mw0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0);
            h.assertTrue(p.tags.containsKey(iw0) && p.tags.containsKey(qw0) && p.tags.containsKey(mw0), "analog tags by hand " + p.tags.keySet());
            h.assertTrue(p.tagAddress(iw0).equals("%IW0") && p.tagAddress(qw0).equals("%QD0") && p.tagAddress(mw0).equals("%MD0"), p.tagAddress(iw0) + p.tagAddress(qw0) + p.tagAddress(mw0));
            // a bit tag turned into a byte (%M0.0 is %MB0); a typed address is checked
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.M, 0, 0, "");
            int m00 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 0);
            h.assertTrue(p.tags.containsKey(m00) && p.tagType(m00) == com.jambonbeurre78.automation.plc.TagType.BOOL, "bit tag");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_TYPE, m00, com.jambonbeurre78.automation.plc.TagType.BYTE.ordinal(), 0, "");
            int mb1 = m00;
            h.assertTrue(p.tagType(mb1) == com.jambonbeurre78.automation.plc.TagType.BYTE && p.tagAddress(mb1).equals("%MB0"), "bit tag at a byte boundary becomes the byte " + p.tags.keySet());
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADDR, mb1, -1, 0, "%MW3");
            h.assertTrue(lap.messageIsError() && p.tags.containsKey(mb1), "a word address is refused for a byte");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADDR, mb1, -1, 0, "%MB3");
            h.assertTrue(p.tags.containsKey(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 24)) && !p.tags.containsKey(mb1), "byte re-addressed");
            // a bit tag that is not on a byte boundary becomes a word tag: it moves to the next free word cell
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.M, 0, 0, "");
            int bit = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 0);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_TYPE, bit, com.jambonbeurre78.automation.plc.TagType.WORD.ordinal(), 0, "");
            h.assertTrue(!p.tags.containsKey(bit) && p.tagType(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 1)) == com.jambonbeurre78.automation.plc.TagType.WORD, "bit became a word " + p.tags.keySet());
            // a bit tag inside that byte: overlap warning, still created
            int mb3 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 24);
            h.assertTrue(!p.tagOverlaps(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 26), com.jambonbeurre78.automation.plc.TagType.BOOL).isEmpty(), "overlap");
            // retain
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_RETAIN, mw0, 1, 0, "");
            h.assertTrue(p.isRetain(mw0), "retain");
            // download: the types travel to the CPU and back (the unused default names Tag_n are dropped on a download: name them)
            for (int key : new java.util.ArrayList<>(p.tags.keySet()))
                lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_NAME, key, 0, 0, "Var_" + key);
            int q0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 0);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CONTACT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.I, 0)), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.OUTPUT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(1, q0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TARGET, 0, 0, 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            var back = new com.jambonbeurre78.automation.plc.Plc();
            Hardware.readProgram(head.slots.getStackInSlot(1), back);
            h.assertTrue(back.tagType(mw0) == com.jambonbeurre78.automation.plc.TagType.DINT && back.isRetain(mw0) && back.tagType(mb3) == com.jambonbeurre78.automation.plc.TagType.BYTE
                    && back.tagType(qw0) == com.jambonbeurre78.automation.plc.TagType.REAL, "types not stored on the CPU: " + back.tags.keySet() + " " + back.tagTypes + " retain " + back.tagRetain);
            h.succeed();
        });
    }

    /** A download keeps the tags added by hand in the tag table (unused, default name), in STOP and in RUN, and after a reload from the CPU. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void laptopDownloadKeepsHandTags(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity head = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        BlockPos lp = o.offset(4, 0, 2);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(3, () -> {
            for (int i = 0; i < 3; i++) lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.M, 0, 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.IW, com.jambonbeurre78.automation.plc.TagType.INT.ordinal(), 0, "");
            h.assertTrue(lap.project.tags.size() == 4, "4 tags added by hand " + lap.project.tags.keySet());
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TARGET, 0, 0, 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(lap.project.tags.size() == 4, "the download kept the project table " + lap.project.tags.keySet());
            h.assertTrue(head.plc.tags.size() == 4, "STOP: tags reached the PLC " + head.plc.tags.keySet());
            // RUN: a fifth tag, downloaded while the PLC runs
            head.plc.running = true;
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TAG_ADD, com.jambonbeurre78.automation.plc.Operand.M, 0, 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(head.plc.tags.size() == 5 && head.plc.running, "RUN: tags " + head.plc.tags.keySet() + " running " + head.plc.running);
            var back = new com.jambonbeurre78.automation.plc.Plc();
            Hardware.readProgram(head.slots.getStackInSlot(1), back);
            h.assertTrue(back.tags.size() == 5, "the CPU module holds the 5 tags " + back.tags.keySet());
            // a reload from the CPU (chunk reload) then a download of the same project changes nothing
            head.plc.loadProgram(head.plc.programTag());
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(head.plc.tags.size() == 5, "after a reload " + head.plc.tags.keySet());
            // a default tag nobody uses and nobody asked for (auto-created) is still tidied away
            lap.project.autoTag(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 100));
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(head.plc.tags.size() == 5, "stale auto tag dropped " + head.plc.tags.keySet());
            // a Redwell RX-1 CPU holds 64 tags: 65 are refused with a reason, nothing is downloaded
            head.slots.setStackInSlot(1, rxCpu());
            for (int i = 0; i < 70; i++) lap.project.tags.put(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 10 + i), new String[]{"W" + i, ""});
            int before = head.plc.tags.size();
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            h.assertTrue(lap.messageIsError() && lap.messageText().getString().contains("64") && head.plc.tags.size() == before,
                    "over the tag memory: refused with a reason: " + lap.messageText().getString() + " / " + head.plc.tags.size());
            h.succeed();
        });
    }

    private static ItemStack rxCpu() {
        return new ItemStack(Automation.RX_CARDS.get("rx_cpu_1").get());
    }

    /**
     * Changing the T of a timer from NX Studio (0.33.1): PT typed on a running TON reaches the controller without a download, a PT bound
     * to a Time tag follows the tag written online, and the project keeps it.
     */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void laptopTimerPresetOnline(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity head = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        BlockPos lp = o.offset(4, 0, 2);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(3, () -> {
            int i0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.I, 0);
            int t0 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.T, 0);
            int md = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 10);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.CONTACT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(1, i0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.OUTPUT, 0, 0, com.jambonbeurre78.automation.plc.Plc.cell(com.jambonbeurre78.automation.plc.Plc.TON, t0), "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.PRESET, 0, 0, 40, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.TARGET, 0, 0, 0, "");
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.DOWNLOAD, 0, 0, 0, "");
            var live = head.plc;
            h.assertTrue(live.preset[0] == 40 && live.outType[0] == com.jambonbeurre78.automation.plc.Plc.TON, "downloaded: PT " + live.preset[0]);
            live.running = true;
            boolean[] in = new boolean[32];
            in[0] = true;
            for (int k = 0; k < 10; k++) live.scan(in);
            h.assertTrue(!live.bit(t0) && live.timerEt[0] == 10, "T#2s not reached yet");
            // PT typed in NX Studio (T#0.25s): the running controller takes it at once, no download
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.PRESET, 0, 0, com.jambonbeurre78.automation.iec.IecTime.parse("T#250ms"), "");
            h.assertTrue(live.preset[0] == 5 && lap.project.preset[0] == 5, "online PT " + live.preset[0] + " project " + lap.project.preset[0]);
            live.scan(in);
            h.assertTrue(live.bit(t0), "the timer uses the new PT");
            // PT bound to a Time tag: a tag of the project (typed Time), written online
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.PRESET, 0, 0, com.jambonbeurre78.automation.plc.Plc.presetBind(md), "");
            var p = lap.project;
            h.assertTrue(p.tags.containsKey(md) && p.tagType(md) == com.jambonbeurre78.automation.plc.TagType.TIME, "the bound tag is a Time tag " + p.tags.keySet());
            h.assertTrue(com.jambonbeurre78.automation.plc.Plc.presetOp(live.preset[0]) == md, "bound online");
            in[0] = false;
            live.scan(in);
            lap.apply(null, com.jambonbeurre78.automation.station.LaptopBlockEntity.VALUE_WRITE, md, 0, 0, "1000");
            h.assertTrue(live.mw[10] == 1000f, "Time tag written online");
            in[0] = true;
            int done = -1;
            for (int k = 1; k <= 40 && done < 0; k++) {
                live.scan(in);
                if (live.bit(t0)) done = k;
            }
            h.assertTrue(done == 20, "T#1s from the tag: done after " + done + " scans");
            // the project file keeps it through a save and reload
            try {
                var back = com.jambonbeurre78.automation.station.ProjectFile.read(com.jambonbeurre78.automation.station.ProjectFile.write(p));
                h.assertTrue(back.preset[0] == p.preset[0], "saved preset " + back.preset[0]);
            } catch (com.jambonbeurre78.automation.station.ProjectFile.Problems e) {
                h.fail("project file: " + e.getMessage());
            }
            h.succeed();
        });
    }

    /** A robot or a sensor joins the ME network whichever comes first, the block or the cable next to it (AE2 asks the capability when a cable is placed later). */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void gridBlocksConnectInAnyOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        SectionBlockEntity head = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        cable(level, o, 0, 6, true);
        var kind = com.jambonbeurre78.automation.sensor.SensorKind.values()[0];
        // block first, cable afterwards: x 7 (robot) and 8 (sensor); cable first, block afterwards: x 9 (robot) and 10 (sensor)
        h.runAtTickTime(2, () -> {
            level.setBlock(o.offset(7, 0, 2), Automation.ROBOT_ARM.get().defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(o.offset(8, 0, 2), Automation.SENSORS.get(kind).get().defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(12, () -> {
            for (int x = 7; x <= 10; x++) meCable(level, o.offset(x, 0, 1));
        });
        h.runAtTickTime(20, () -> {
            level.setBlock(o.offset(9, 0, 2), Automation.ROBOT_ARM.get().defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(o.offset(10, 0, 2), Automation.SENSORS.get(kind).get().defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(50, () -> {
            h.assertTrue(head.grid() != null, "the cabinet is on a grid");
            String[] names = {"robot placed first", "sensor placed first", "robot placed after the cable", "sensor placed after the cable"};
            for (int i = 0; i < 4; i++) {
                var be = (com.jambonbeurre78.automation.grid.GridBlockEntity) level.getBlockEntity(o.offset(7 + i, 0, 2));
                h.assertTrue(be != null && be.grid() != null && be.grid() == head.grid(), names[i] + ": not on the cabinet's ME network");
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void fbdGatesScan(GameTestHelper h) {
        var p = new com.jambonbeurre78.automation.plc.Plc();
        int I = com.jambonbeurre78.automation.plc.Operand.I;
        p.contacts[0][0] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 0));
        p.contacts[0][1] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 1));
        p.contacts[0][p.cols] = com.jambonbeurre78.automation.plc.Plc.cell(1, com.jambonbeurre78.automation.plc.Operand.of(I, 2));
        p.contacts[0][p.cols + 1] = com.jambonbeurre78.automation.plc.Plc.cell(2, com.jambonbeurre78.automation.plc.Operand.of(I, 3));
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
            int ap = level.getBlockState(out).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER);
            h.assertTrue(ap == 15, "analog output power " + ap);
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

    /** Two PLC cabinets on one ME sub-network see each other as peripherals (plc_0): read a tag of the other, write a tag in it. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void plcsAreEachOthersPeripherals(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(2, 2, 2)), b = a.east(6);
        SectionBlockEntity ca = cabinet(level, a, 1), cb = cabinet(level, b, 1);
        mount(level, a, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, b, ModuleKind.PSU, ModuleKind.CPU);
        for (int x = 0; x <= 6; x++) meCable(level, a.east(x).south());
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

    /** A new program has OB1 calling PROGRAM then OUTPUT; at most 10 function blocks of 30 networks; blocks survive the project file. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void functionBlocks(GameTestHelper h) throws Exception {
        var p = new com.jambonbeurre78.automation.plc.Plc();
        h.assertTrue(new com.jambonbeurre78.automation.plc.Plc().rungs == com.jambonbeurre78.automation.plc.Plc.RUNGS, "networks follow the config");
        h.assertTrue(p.blocks.size() == 3 && p.blockName(1).equals("PROGRAM") && p.blockName(2).equals("OUTPUT"), "default blocks " + p.blocks.size());
        h.assertTrue(p.blocks.get(0).outType[p.rungs - 2] == com.jambonbeurre78.automation.plc.Plc.CALL && p.blocks.get(0).outOp[p.rungs - 1] == 2, "OB1 does not call them");
        // PROGRAM latches %M0, OUTPUT copies it to %Q0: the scan runs both through OB1 without any contact on the call networks
        p.select(1);
        p.contacts[0][0] = com.jambonbeurre78.automation.plc.Plc.cell(com.jambonbeurre78.automation.plc.Plc.NO, com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.I, 0));
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.COIL;
        p.outOp[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 0);
        p.select(2);
        p.contacts[0][0] = com.jambonbeurre78.automation.plc.Plc.cell(com.jambonbeurre78.automation.plc.Plc.NO, com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 0));
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.COIL;
        p.outOp[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.Q, 0);
        p.select(0);
        p.running = true;
        boolean[] in = new boolean[32];
        in[0] = true;
        h.assertTrue(p.scan(in)[0], "Q0 not set through PROGRAM and OUTPUT");
        p.autoTagAll();
        var back = com.jambonbeurre78.automation.station.ProjectFile.read(com.jambonbeurre78.automation.station.ProjectFile.write(p));
        h.assertTrue(back.blocks.size() == 3 && back.blockName(2).equals("OUTPUT") && back.blocks.get(0).outOp[back.rungs - 1] == 2, "blocks lost in the file");
        h.assertTrue(back.codeTag().equals(p.codeTag()), "program changed through the file");
        while (p.addBlock() >= 0) { }
        h.assertTrue(p.blocks.size() == p.maxBlocks, "OB1 + the others up to the configured maximum, got " + p.blocks.size());
        h.succeed();
    }

    /** On a grid with an ME controller the cabinet must sit behind a patch cabinet (uplink on its back, sub-network on its front). */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void controllerNeedsPatchCabinet(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 2));
        level.setBlock(o.above(), net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("ae2:controller")).defaultBlockState(), Block.UPDATE_ALL);
        meCable(level, o.above().east());
        meCable(level, o.above().east(2));
        var pc = Automation.PATCH_CABINET.get();
        // facing east: the front (sub-network) is towards the cabinet, the back (uplink) towards the controller
        level.setBlock(o.east(3), pc.defaultBlockState().setValue(com.jambonbeurre78.automation.net.bus.PatchCabinetBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        level.setBlock(o.east(3).above(), pc.defaultBlockState().setValue(com.jambonbeurre78.automation.net.bus.PatchCabinetBlock.FACING, Direction.EAST)
                .setValue(com.jambonbeurre78.automation.net.bus.PatchCabinetBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity cab = cabinet(level, o.east(4), 1);
        mount(level, o.east(4), ModuleKind.PSU, ModuleKind.CPU);
        // a second cabinet wired to the controller grid directly
        SectionBlockEntity bad = cabinet(level, o.offset(0, 0, 6), 1);
        mount(level, o.offset(0, 0, 6), ModuleKind.PSU, ModuleKind.CPU);
        for (int z = 1; z <= 5; z++) meCable(level, o.above().south(z));
        meCable(level, o.south(5));
        h.runAtTickTime(3, () -> {
            cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            bad.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            cab.programChanged();
            bad.programChanged();
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(cab.fault() == Hardware.Fault.NONE, "behind the patch cabinet the cabinet must be fine: " + cab.fault()
                    + " grid " + (cab.grid() == null ? "none" : cab.grid().size()));
            h.assertTrue(bad.fault() == Hardware.Fault.ON_CONTROLLER, "a cabinet straight on the controller grid: " + bad.fault() + " grid " + (bad.grid() == null ? "none" : bad.grid().size()));
            h.succeed();
        });
    }

    /** /mca demo refinery_plant (MDG + Create + Mekanism): the control room runs on the V16 grid, the drives start the W22
     *  motors, couplers watch the tanks, the HMI panel and the SCADA see the PLC and the machines. */
    /**
     * Four HMI panels on a wall make one 2 x 2 screen whose master is the top-left one seen from the front; its screen reads PLC
     * tags by name and a touch on a button writes the PLC (also through a point of the world on the face).
     */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void hmiWallReadsAndWrites(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, a, 1);
        mount(level, a, ModuleKind.PSU, ModuleKind.CPU);
        for (int z = 1; z <= 3; z++) meCable(level, a.south(z));
        for (int x = 0; x <= 1; x++)
            for (int y = 1; y <= 2; y++)
                level.setBlock(a.offset(x, y, 3), Automation.HMI_PANEL.get().defaultBlockState()
                        .setValue(com.jambonbeurre78.automation.hmi.HmiPanelBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        var lay = com.jambonbeurre78.automation.hmi.HmiLayout.of(level, a.offset(0, 1, 3));
        h.assertTrue(lay.cols() == 2 && lay.rows() == 2 && lay.master().equals(a.offset(1, 2, 3)), "layout " + lay);
        int cmd = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.M, 0);
        int lvl = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0);
        var panel = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(a.offset(0, 1, 3));
        var master = panel.master();
        h.assertTrue(master.getBlockPos().equals(lay.master()), "master " + master.getBlockPos());
        net.minecraft.nbt.CompoundTag cfg = com.jambonbeurre78.automation.hmi.HmiConfig.empty();
        var es = com.jambonbeurre78.automation.hmi.HmiConfig.elements(cfg, 0);
        var v = com.jambonbeurre78.automation.hmi.HmiConfig.element(com.jambonbeurre78.automation.hmi.HmiConfig.VALUE, 10, 50);
        v.putString("G", "PLC_1.Level");
        es.add(v);
        var b = com.jambonbeurre78.automation.hmi.HmiConfig.element(com.jambonbeurre78.automation.hmi.HmiConfig.BUTTON, 10, 20);
        b.putString("G", "Pump_Cmd");
        b.putInt("M", com.jambonbeurre78.automation.hmi.HmiConfig.TOGGLE);
        es.add(b);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        h.runAtTickTime(3, () -> {
            cab.plc.tags.put(cmd, new String[]{"Pump_Cmd", ""});
            cab.plc.tags.put(lvl, new String[]{"Level", ""});
            cab.plc.mw[0] = 37;
            cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            master.setConfig(cfg);
        });
        h.runAtTickTime(40, () -> {
            int[] vals = master.getUpdateTag(level.registryAccess()).getIntArray("Vals");
            h.assertTrue(vals.length == 2 && Float.intBitsToFloat(vals[0]) == 37, "value shown " + (vals.length > 0 ? Float.intBitsToFloat(vals[0]) : -1));
            h.assertTrue(master.touch(player, 20, 25) && cab.plc.mem[0], "touch did not switch Pump_Cmd on");
            // the same button through a point of the world on the face: pixel (20, 25) back from the world
            var l = master.layout();
            var c = net.minecraft.world.phys.Vec3.atCenterOf(l.master());
            var r = net.minecraft.world.phys.Vec3.atLowerCornerOf(com.jambonbeurre78.automation.hmi.HmiLayout.right(l.facing()).getNormal());
            var hit = c.add(r.scale(20 * l.kx() - 0.5 + com.jambonbeurre78.automation.hmi.HmiLayout.BEZEL))
                    .add(0, 0.5 - com.jambonbeurre78.automation.hmi.HmiLayout.BEZEL - 25 * l.ky(), 0);
            float[] px = l.pixel(hit);
            h.assertTrue(px != null && Math.abs(px[0] - 20) < 0.01 && Math.abs(px[1] - 25) < 0.01, "pixel " + java.util.Arrays.toString(px));
            h.assertTrue(master.touch(player, hit) && !cab.plc.mem[0], "touch through the world did not switch Pump_Cmd off");
            // a machine signal or an input is read only: the touch is refused
            b.putString("G", "%I0.0");
            master.setConfig(cfg);
            master.touch(player, 20, 25);
            h.assertFalse(cab.plc.in[0], "an input was written");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 3400)
    public static void demoRefineryPlant(GameTestHelper h) {
        var ml = net.neoforged.fml.ModList.get();
        if (!ml.isLoaded("mekanismdieselgenerators") || !ml.isLoaded("create") || !ml.isLoaded("mekanism")) { h.succeed(); return; }
        ServerLevel level = h.getLevel();
        BlockPos player = h.absolutePos(new BlockPos(2, 2, 12));
        for (int cx = (player.getX() - 8) >> 4; cx <= (player.getX() + 112) >> 4; cx++)
            for (int cz = (player.getZ() - 96) >> 4; cz <= (player.getZ() + 16) >> 4; cz++) level.setChunkForced(cx, cz, true);
        var lines = com.jambonbeurre78.automation.demo.Demos.build(level, player, "refinery_plant");
        h.assertTrue(lines != null && lines.size() >= 3, "demo said: " + lines);
        BlockPos o = com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastHead;
        var head = (SectionBlockEntity) level.getBlockEntity(o);
        h.runAtTickTime(1700, () -> {
            h.assertTrue(head.plc.running && head.fault() == Hardware.Fault.NONE, "plant cabinet: " + head.fault() + " energy " + head.energy() + " | " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastInfo);
            level.setBlock(o.offset(3, 0, 3), Blocks.LEVER.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)
                    .setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true), Block.UPDATE_ALL);
        });
        h.runAtTickTime(3000, () -> {
            h.assertTrue(com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastProbes >= 1, "couplers: " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastProbes);
            h.assertTrue(head.plc.driveRun[0] && head.plc.driveSpeed[0] > 0, "crude pump drive: run " + head.plc.driveRun[0] + " speed " + head.plc.driveSpeed[0]);
            var hmi = (com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity) level.getBlockEntity(o.offset(21, 1, 2));
            h.assertTrue(hmi != null && hmi.grid() != null, "no HMI on the network");
            var d = com.jambonbeurre78.automation.scada.PlantData.build(hmi.grid(), level, new com.jambonbeurre78.automation.scada.PlantData.History());
            var head2 = (SectionBlockEntity) level.getBlockEntity(o.offset(11, 0, 0));
            h.assertTrue(head2 != null && head2.plc.running && head2.fault() == Hardware.Fault.NONE, "PLC_2: " + (head2 == null ? "none" : head2.fault()));
            h.assertTrue(head.plc.stErrors().isEmpty() && head2.plc.stErrors().isEmpty(), "ST errors " + head.plc.stErrors() + head2.plc.stErrors());
            var units = com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastUnits;
            h.assertTrue(units.size() >= 18 && units.contains("SEP") && units.contains("COLUMN") && units.contains("T_DIESEL") && units.contains("GEN"), "units " + units);
            h.assertTrue(head.units().contains("SEP"), "PLC_1 does not see SEP: " + head.units());
            float step = head.plc.value(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0));
            h.assertTrue(step >= 10, "crude unit sequence did not start: step " + step);
            var sep = com.jambonbeurre78.automation.compat.MdgMachines.read(level, com.jambonbeurre78.automation.demo.RefineryPlantDemo.unitPos(level, "SEP"));
            h.assertTrue(sep.getOrDefault("REMOTE", 0.0) == 1, "SEP not supervised: " + sep);
            var wall = level.getBlockEntity(com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastHmi);
            h.assertTrue(wall instanceof com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity w && w.layout().cols() == 4 && w.layout().rows() == 3
                    && com.jambonbeurre78.automation.hmi.HmiConfig.screens(w.config()).size() == 3 && w.grid() != null, "control room HMI wall");
            h.assertTrue(!com.jambonbeurre78.automation.demo.RefineryPlantDemo.localHmi.equals(BlockPos.ZERO), "no local HMI by the desalter");
            h.assertTrue(d.getList("Plcs", 10).size() == 2 && d.getList("Units", 10).size() >= 18, "HMI sees " + d.getList("Plcs", 10).size() + " PLC, " + d.getList("Units", 10).size() + " machines; grid " + hmi.grid().size() + " adapters " + hmi.grid().getMachines(com.jambonbeurre78.automation.part.NetworkAdapterPart.class).size() + " cables " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastCables + " info " + com.jambonbeurre78.automation.demo.RefineryPlantDemo.lastInfo);
            h.succeed();
        });
    }

    // ---- lot 1: analog scaling, protection, caches, lean updates

    private static final net.minecraft.world.level.block.state.properties.IntegerProperty POWER = net.minecraft.world.level.block.state.properties.BlockStateProperties.POWER;

    /** Analog input: a source at 7 reads 7 raw, 46.7 percent and 140 in the range 100..200 (a chest and a comparator make the 7). */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void analogScaleIn(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 2);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o.east(), ModuleKind.AI4);
        cable(level, o, 0, 8, true);
        BlockPos in = o.offset(4, 0, 2);
        level.setBlock(in, Automation.ANALOG_IN.get().defaultBlockState(), Block.UPDATE_ALL);
        // a source at 7: an analog output module of an unused channel (no card behind it keeps it as placed)
        BlockPos src = in.above();
        level.setBlock(src, Automation.ANALOG_OUT.get().defaultBlockState().setValue(com.jambonbeurre78.automation.io.AnalogBlock.CHANNEL, 6)
                .setValue(POWER, 7), Block.UPDATE_ALL);
        // and a vanilla one: a chest 13/27 full read by a comparator that touches the module
        BlockPos cmp = in.west(), chest = in.west(2);
        level.setBlock(chest.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(cmp.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        var inv = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(chest);
        for (int i = 0; i < 13; i++) inv.setItem(i, new ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
        level.setBlock(cmp, Blocks.COMPARATOR.defaultBlockState().setValue(net.minecraft.world.level.block.ComparatorBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        var node = (com.jambonbeurre78.automation.io.ModuleNode) level.getBlockEntity(in);
        h.runAtTickTime(25, () -> {
            h.assertTrue(node.strength() == 7, "strength " + node.strength());
            h.assertTrue(cab.plc.iw[0] == 7f, "raw IW0 = " + cab.plc.iw[0] + " fault " + cab.fault());
            node.setScale(com.jambonbeurre78.automation.io.ModuleNode.PERCENT, 0, 100);
        });
        h.runAtTickTime(35, () -> {
            h.assertTrue(Math.abs(cab.plc.iw[0] - 700f / 15f) < 0.01f, "percent IW0 = " + cab.plc.iw[0]);
            node.setScale(com.jambonbeurre78.automation.io.ModuleNode.RANGE, 100, 200);
        });
        h.runAtTickTime(45, () -> {
            h.assertTrue(Math.abs(cab.plc.iw[0] - (100f + 7f * 100f / 15f)) < 0.01f, "range IW0 = " + cab.plc.iw[0]);
            // the saved module keeps its scale
            var tag = node.saveWithoutMetadata(level.registryAccess());
            h.assertTrue(tag.getInt("Mode") == com.jambonbeurre78.automation.io.ModuleNode.RANGE && tag.getFloat("Hi") == 200f, "scale not saved");
            // vanilla source: remove the analog one, the comparator (chest at 7) still gives 7
            level.setBlock(src, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            node.setScale(com.jambonbeurre78.automation.io.ModuleNode.RAW, 0, 100);
        });
        h.runAtTickTime(70, () -> {
            h.assertTrue(node.strength() == 7, "chest comparator strength " + node.strength());
            h.assertTrue(cab.plc.iw[0] == 7f, "IW0 from the comparator = " + cab.plc.iw[0]);
            h.succeed();
        });
    }

    /** Analog output: QW0 = 12 gives a redstone signal 12 (a comparator beside it reads 12); percent 50 gives 8; out of range is clamped. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void analogScaleOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 2);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        mount(level, o.east(), ModuleKind.AQ4);
        cable(level, o, 0, 8, true);
        BlockPos out = o.offset(4, 0, 2), cmp = out.east();
        level.removeBlockEntity(out); // a stale entity from a neighbouring test would otherwise survive the setBlock
        level.setBlock(out, Automation.ANALOG_OUT.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(cmp.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(cmp, Blocks.COMPARATOR.defaultBlockState().setValue(net.minecraft.world.level.block.ComparatorBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
        var node = (com.jambonbeurre78.automation.io.ModuleNode) level.getBlockEntity(out);
        h.runAtTickTime(2, () -> {
            cab.plc.calcOp[0] = com.jambonbeurre78.automation.plc.Plc.MOVE;
            cab.plc.calcDst[0] = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.QW, 0);
            cab.plc.calcAVal[0] = 12f;
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(20, () -> {
            h.assertTrue(level.getBlockState(out).getValue(POWER) == 12, "power " + level.getBlockState(out).getValue(POWER) + " fault " + cab.fault());
            var cb = level.getBlockEntity(cmp);
            h.assertTrue(cb instanceof net.minecraft.world.level.block.entity.ComparatorBlockEntity c && c.getOutputSignal() == 12,
                    "comparator " + (cb instanceof net.minecraft.world.level.block.entity.ComparatorBlockEntity c2 ? c2.getOutputSignal() : -1));
            node.setScale(com.jambonbeurre78.automation.io.ModuleNode.PERCENT, 0, 100);
            cab.plc.calcAVal[0] = 50f;
        });
        h.runAtTickTime(30, () -> {
            h.assertTrue(level.getBlockState(out).getValue(POWER) == 8, "50 percent gave " + level.getBlockState(out).getValue(POWER));
            cab.plc.calcAVal[0] = 400f;
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(level.getBlockState(out).getValue(POWER) == 15, "clamped value gave " + level.getBlockState(out).getValue(POWER));
            h.succeed();
        });
    }

    private static net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet(SectionBlockEntity be) {
        return (net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket) be.getUpdatePacket();
    }

    private static int mockPlayers;

    /**
     * A server player that is not in the level (bare connection): GameTestHelper.makeMockServerPlayerInLevel() would add it
     * to the level, where other mods (Create, Copycats+, MDG...) send it payloads its bare test connection refuses, which
     * crashes the tick loop as soon as one of them is on the classpath.
     */
    public static net.minecraft.server.level.ServerPlayer player(GameTestHelper h) {
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(("mock" + mockPlayers).getBytes()), "mock-" + mockPlayers++);
        var p = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(), profile, net.minecraft.server.level.ClientInformation.createDefault());
        p.setPos(h.absoluteVec(new net.minecraft.world.phys.Vec3(1, 2, 1)));
        var conn = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(conn);
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(), conn, p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
        return p;
    }

    /** The first player to place a cabinet owns the PLC; locked, only the owner (or an operator) commands it, others still look. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void lockedPlcObeysItsOwner(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        var owner = player(h);
        var other = player(h);
        BlockPos lp = o.offset(0, 0, 1);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        h.runAtTickTime(5, () -> {
            h.assertTrue(cab.ownerId() == null, "owner before placement");
            cab.claim(owner);
            h.assertTrue(owner.getUUID().equals(cab.ownerId()), "owner not set");
            cab.claim(other);
            h.assertTrue(owner.getUUID().equals(cab.ownerId()), "the owner changed");
            h.assertTrue(com.jambonbeurre78.automation.security.PlcAccess.mayControl(cab, other), "an unlocked PLC is open to all");
            cab.setLocked(true);
            h.assertFalse(com.jambonbeurre78.automation.security.PlcAccess.mayControl(cab, other), "locked PLC open to another player");
            h.assertTrue(com.jambonbeurre78.automation.security.PlcAccess.mayControl(cab, owner), "owner shut out");
            lap.refreshStations();
            // the other player cannot run it from the laptop, the owner can
            lap.apply(other, com.jambonbeurre78.automation.station.LaptopBlockEntity.RUN, 0, 0, 1, "");
            h.assertFalse(cab.plc.running, "another player started a locked PLC");
            lap.apply(owner, com.jambonbeurre78.automation.station.LaptopBlockEntity.RUN, 0, 0, 1, "");
            h.assertTrue(cab.plc.running, "the owner could not start it: " + lap.messageText().getString() + " fault " + cab.fault());
            lap.apply(other, com.jambonbeurre78.automation.station.LaptopBlockEntity.RUN, 0, 0, 0, "");
            h.assertTrue(cab.plc.running, "another player stopped a locked PLC");
            cab.setLocked(false);
            lap.apply(other, com.jambonbeurre78.automation.station.LaptopBlockEntity.RUN, 0, 0, 0, "");
            h.assertFalse(cab.plc.running, "unlocked PLC cannot be stopped");
            // owner and lock survive a save
            var tag = cab.saveWithoutMetadata(level.registryAccess());
            h.assertTrue(tag.hasUUID("Owner") && tag.getString("OwnerName").equals(owner.getGameProfile().getName()), "owner not saved");
            h.succeed();
        });
    }

    /** The rate limit lets `limit` calls through per window, per player and key. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void rateLimit(GameTestHelper h) {
        var p = player(h);
        com.jambonbeurre78.automation.security.PlcAccess.reset();
        h.assertTrue(com.jambonbeurre78.automation.security.PlcAccess.rate(p, "k", 2, 100), "1st");
        h.assertTrue(com.jambonbeurre78.automation.security.PlcAccess.rate(p, "k", 2, 100), "2nd");
        h.assertFalse(com.jambonbeurre78.automation.security.PlcAccess.rate(p, "k", 2, 100), "3rd must be refused");
        h.assertTrue(com.jambonbeurre78.automation.security.PlcAccess.rate(p, "other", 2, 100), "another key has its own window");
        h.assertTrue(com.jambonbeurre78.automation.Config.maxPlc() == com.jambonbeurre78.automation.Config.DEF_MAX_PLC || com.jambonbeurre78.automation.Config.SPEC.isLoaded(), "default max PLCs");
        h.succeed();
    }

    /** The cached hardware / network membership follow the rack and the cables: a card or a module added later is seen. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void cachesFollowChanges(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        cable(level, o, 0, 8, true);
        BlockPos in = o.offset(4, 0, 2);
        level.setBlock(in.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(10, () -> {
            h.assertFalse(cab.plc.in[0], "I0 read without a DI card");
            // a module joins the network after the cabinet cached it, a card is put in later still
            module(level, in, false, 0, cab);
        });
        h.runAtTickTime(20, () -> {
            h.assertFalse(cab.plc.in[0], "I0 read without a DI card (module added)");
            cab.slots.setStackInSlot(2, new ItemStack(Automation.module(ModuleKind.DI8)));
        });
        h.runAtTickTime(30, () -> {
            h.assertTrue(cab.plc.in[0], "I0 not read after the DI card was inserted: fault " + cab.fault());
            // the card goes again: the input is dropped
            cab.slots.setStackInSlot(2, ItemStack.EMPTY);
            level.destroyBlock(in, false);
        });
        h.runAtTickTime(45, () -> {
            h.assertFalse(cab.plc.in[0], "I0 still read after the card and the module are gone");
            h.succeed();
        });
    }

    /** Updates to the clients carry the I/O state; the program and the rack slots go only after they changed (and with the chunk). */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void leanUpdates(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU);
        Templates.load(cab.plc, 0);
        h.runAtTickTime(5, () -> {
            var reg = level.registryAccess();
            cab.getUpdatePacket();   // the first update carries everything and clears the marks
            var p2 = packet(cab);
            h.assertTrue(p2 != null && p2.getTag() != null && p2.getTag().contains("State"), "no state in a lean update");
            h.assertFalse(p2.getTag().contains("Program"), "program resent in a lean update");
            h.assertFalse(p2.getTag().contains("Slots"), "rack slots resent in a lean update");
            cab.programChanged();
            var p3 = packet(cab);
            h.assertTrue(p3.getTag().contains("Program") && !p3.getTag().contains("Slots"), "program not sent after a change");
            cab.slots.setStackInSlot(5, new ItemStack(Automation.module(ModuleKind.DI8)));
            var p4 = packet(cab);
            h.assertTrue(p4.getTag().contains("Slots"), "slots not sent after a change");
            var full = cab.getUpdateTag(reg);
            h.assertTrue(full.contains("Program") && full.contains("Slots") && full.contains("State"), "chunk update incomplete");
            try {
                cab.openProgram(player(h));   // the menu packet of a mock player is refused; the program mark is set before
            } catch (RuntimeException ignored) { }
            h.assertTrue(packet(cab).getTag().contains("Program"), "program not sent when a screen opens");
            h.succeed();
        });
    }

    /** Every item of the mod has its tooltip lines in en_us and fr_fr; every ST error key is translated. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void tooltipsAndMessagesTranslated(GameTestHelper h) {
        for (String lang : new String[]{"en_us", "fr_fr"}) {
            com.google.gson.JsonObject j;
            try (var in = AutomationTests.class.getResourceAsStream("/assets/mcautomation/lang/" + lang + ".json")) {
                j = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (java.io.IOException | RuntimeException e) {
                h.fail(lang + ": " + e);
                return;
            }
            for (var id : net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet()) {
                if (!id.getNamespace().equals(Automation.MODID)) continue;
                String path = id.getPath();
                if (path.startsWith("module_")) {
                    h.assertTrue(j.has("tip.mcautomation." + path + ".channels") && j.has("item.mcautomation." + path + ".desc"), lang + ": module tooltip " + path);
                } else if (path.startsWith("rx_")) {
                    h.assertTrue(j.has("item.mcautomation." + path + ".desc"), lang + ": Redwell card tooltip " + path);
                } else {
                    for (String part : new String[]{"what", "power", "channels"})
                        h.assertTrue(j.has("tip.mcautomation." + path + "." + part), lang + ": tooltip " + path + "." + part);
                }
            }
            for (String key : com.jambonbeurre78.automation.iec.StMsgs.EN.keySet())
                h.assertTrue(j.has("st.mcautomation." + key), lang + ": ST message " + key);
        }
        h.succeed();
    }

    /** OB1 calls a Structured Text block (block 1) holding the source. */
    private static void stProgram(com.jambonbeurre78.automation.plc.Plc p, String source) {
        p.select(0);
        int idx = p.addBlock();
        p.blocks.get(idx).st = source;
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.CALL;
        p.outOp[0] = idx;
    }

    private static long stVar(SectionBlockEntity cab, String name) { return cab.plc.blocks.get(1).compiled.getLong(name); }

    /**
     * Structured Text with RETAIN: the cabinet is saved and loaded like a world reload (nothing restarts, every variable goes on),
     * then STOP / RUN is a warm restart (RETAIN kept, the others start again) and RUN cold resets everything.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void stRetainAcrossWorldReloadAndRestarts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        long[] mark = new long[4];
        SectionBlockEntity[] now = {cab};
        h.runAtTickTime(3, () -> {
            var p = cab.plc;
            stProgram(p, "VAR RETAIN kept : DINT; END_VAR VAR plain : DINT; msg : STRING; END_VAR kept := kept + 1; plain := plain + 1; msg := 'on'; %Q0.0 := TRUE;");
            h.assertTrue(p.stErrors().isEmpty(), "ST errors: " + p.stErrors());
            cab.programChanged();
            p.running = true;
        });
        h.runAtTickTime(30, () -> {
            mark[0] = stVar(cab, "kept");
            mark[1] = stVar(cab, "plain");
            h.assertTrue(mark[0] > 5 && mark[0] == mark[1], "counted " + mark[0] + " / " + mark[1]);
            // the world is saved, the chunk unloads, the world is loaded again
            net.minecraft.nbt.CompoundTag tag = cab.saveWithFullMetadata(level.registryAccess());
            level.removeBlock(o, false);
            level.removeBlock(o.above(), false);
            SectionBlockEntity fresh = cabinet(level, o, 1);
            fresh.loadWithComponents(tag, level.registryAccess());
            now[0] = fresh;
        });
        h.runAtTickTime(60, () -> {
            SectionBlockEntity c = now[0];
            h.assertTrue(c != cab && c.plc.running, "the controller runs again after the reload");
            long kept = stVar(c, "kept"), plain = stVar(c, "plain");
            h.assertTrue(kept > mark[0] + 10 && plain > mark[1] + 10, "a reload is no restart: " + kept + " / " + plain + " after " + mark[0]
                    + " fault " + c.fault() + " energy " + c.energy() + " scans " + c.plc.scans);
            h.assertTrue(c.plc.blocks.get(1).compiled.getString("msg").equals("on"), "string kept");
            mark[2] = kept;
            // STOP then RUN: a warm restart
            c.plc.stop();
            c.plc.start(false);
        });
        h.runAtTickTime(75, () -> {
            SectionBlockEntity c = now[0];
            long kept = stVar(c, "kept"), plain = stVar(c, "plain");
            h.assertTrue(kept > mark[2] && kept < mark[2] + 30, "RETAIN goes on after a warm restart: " + kept + " after " + mark[2]);
            h.assertTrue(plain < 30 && plain < kept - mark[2] + 2, "the others start again: " + plain);
            c.plc.stop();
            c.plc.start(true);
        });
        h.runAtTickTime(90, () -> {
            SectionBlockEntity c = now[0];
            h.assertTrue(stVar(c, "kept") < 30, "a cold restart resets RETAIN too: " + stVar(c, "kept"));
            h.succeed();
        });
    }

    /** A runtime fault of Structured Text (array index out of range) puts the CPU to STOP with the fault saved; RUN clears it. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void stFaultStopsTheCpu(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 1));
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 4, true);
        h.runAtTickTime(3, () -> {
            var p = cab.plc;
            stProgram(p, "VAR a : ARRAY[1..3] OF INT; i : INT; END_VAR i := i + 1; a[i] := i; %Q0.0 := TRUE;");
            cab.programChanged();
            p.running = true;
        });
        h.runAtTickTime(20, () -> {
            var p = cab.plc;
            h.assertTrue(!p.running, "the CPU stopped on the fault");
            h.assertTrue("FC1".equals(p.faultBlock), "fault block " + p.faultBlock);
            var f = p.blocks.get(1).compiled.fault();
            h.assertTrue(f != null && f.key.equals("index_range") && f.line == 1, "fault " + f);
            var tag = new net.minecraft.nbt.CompoundTag();
            p.saveState(tag);
            h.assertTrue(tag.getString("FaultBlock").equals("FC1") && tag.toString().contains("index_range"), "fault not saved: " + tag);
            h.assertTrue(!p.out[0], "outputs are off in STOP");
            p.start(false);
        });
        h.runAtTickTime(22, () -> h.assertTrue(cab.plc.running && cab.plc.blocks.get(1).compiled.fault() == null, "the restart cleared the fault"));
        h.runAtTickTime(32, () -> {
            h.assertTrue(!cab.plc.running && cab.plc.blocks.get(1).compiled.fault() != null, "and the same fault stops it again on the 4th scan");
            h.succeed();
        });
    }

    // ---- standalone drives on the network card

    private static final int CTRL_RUN = com.jambonbeurre78.automation.drive.DriveLogic.C_RUN;

    /** A cabinet with a NET network card and a drive on its ME cable (slot 1), powered; the PLC runs without a program so the tests write %QW8 / %QW9. */
    private static com.jambonbeurre78.automation.drive.DriveBlockEntity driveRig(GameTestHelper h, BlockPos o, SectionBlockEntity[] cabOut,
            java.util.function.Consumer<com.jambonbeurre78.automation.drive.DriveConfig> setup) {
        ServerLevel level = h.getLevel();
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET);
        cable(level, o, 0, 2, true);
        BlockPos dp = o.offset(3, 0, 1);
        level.setBlock(dp, Automation.DRIVE.get().defaultBlockState(), Block.UPDATE_ALL);
        var drive = (com.jambonbeurre78.automation.drive.DriveBlockEntity) level.getBlockEntity(dp);
        cabOut[0] = cab;
        for (int t = 1; t < 1000; t += 40) h.runAtTickTime(t, () -> drive.energyIn.receiveEnergy(com.jambonbeurre78.automation.drive.DriveBlockEntity.CAPACITY, false));
        h.runAtTickTime(4, () -> {
            var c = drive.cfg.copy();
            c.address = 1;
            setup.accept(c);
            drive.setConfig(c.save());
            cab.plc.start(false);
        });
        return drive;
    }

    /** The MDG small motor (2 blocks, energy inlet south of it) when MDG and Create are in the game, else null. */
    @javax.annotation.Nullable
    private static net.minecraft.world.level.block.entity.BlockEntity smallMotor(GameTestHelper h, BlockPos pos) {
        var ml = net.neoforged.fml.ModList.get();
        if (!ml.isLoaded("mekanismdieselgenerators") || !ml.isLoaded("create")) return null;
        ServerLevel level = h.getLevel();
        Block block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("mekanismdieselgenerators:small_motor_2"));
        BlockState st = block.defaultBlockState();
        var facing = block.getStateDefinition().getProperty("facing");
        if (facing instanceof net.minecraft.world.level.block.state.properties.DirectionProperty dp) st = st.setValue(dp, Direction.NORTH);
        level.setBlock(pos, st, Block.UPDATE_ALL);
        block.setPlacedBy(level, pos, st, null, ItemStack.EMPTY);
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, pos.south(), Direction.SOUTH);
        if (cap == null) return null;
        for (int t = 5; t < 1000; t += 5) h.runAtTickTime(t, () -> cap.receiveEnergy(1_000_000, false));
        return level.getBlockEntity(pos);
    }

    private static float motorSpeed(net.minecraft.world.level.block.entity.BlockEntity be) {
        try {
            return ((Number) be.getClass().getMethod("getSpeed").invoke(be)).floatValue();
        } catch (ReflectiveOperationException e) {
            return Float.NaN;
        }
    }

    /**
     * The drive on slot 1 of the network card: the PLC writes control word %QW8 (run + preset 5 in bits 4..7), the drive follows its
     * preset 5 (120 rpm), reports it in the status word / speed word %IW8 / %IW9 and, with MDG and Create, the small motor next to it turns.
     */
    @GameTest(template = "empty", timeoutTicks = 1000)
    public static void driveOnNetworkCardRunsPreset5(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity[] cab = new SectionBlockEntity[1];
        var drive = driveRig(h, o, cab, c -> {
            c.presets[5] = 120;
            c.accelTicks = 40;
        });
        var motor = smallMotor(h, o.offset(4, 0, 1));
        h.runAtTickTime(6, () -> {
            cab[0].plc.qw[8] = CTRL_RUN | 5 << 4;
            cab[0].plc.qw[9] = 0;
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(cab[0].fault() == Hardware.Fault.NONE, "cabinet " + cab[0].fault());
            h.assertTrue(drive.networked(), "the network card does not reach the drive");
            h.assertTrue(Math.abs(drive.logic.actual - 120) < 0.5f, "drive speed " + drive.logic.actual);
            int status = (int) cab[0].plc.iw[8];
            h.assertTrue((status & 7) == 7, "status word " + status + " (ready, running, at speed)");
            h.assertTrue(cab[0].plc.iw[9] == 120, "speed word " + cab[0].plc.iw[9]);
            h.assertTrue(cab[0].plc.iw[10] > 0, "current word " + cab[0].plc.iw[10]);
            h.assertTrue(com.jambonbeurre78.automation.plc.Operand.valid(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.IW, 10)), "IW10 invalid");
            if (motor == null) h.succeed();
            else h.assertTrue(drive.hasMotor(), "the drive does not see the small motor");
        });
        if (motor != null) h.runAtTickTime(900, () -> {
            float v = Math.abs(motorSpeed(motor));   // the sign is the turning direction of the motor, not of the setpoint
            h.assertTrue(Math.abs(v - 120) <= 3, "small motor speed " + v + " (expected about 120)");
            h.succeed();
        });
    }

    /** The speed setting (rpm) held by the MDG motor at pos (its value box), -1 when it cannot be read. */
    private static int motorSetting(ServerLevel level, BlockPos pos) {
        try {
            var end = (BlockPos) Class.forName("com.jambonbeurre78.mdg.api.MotorSpeed").getMethod("driveEnd", net.minecraft.world.level.Level.class, BlockPos.class).invoke(null, level, pos);
            if (end == null) return -1;
            var be = level.getBlockEntity(end);
            return ((Number) be.getClass().getMethod("speedSettingValue").invoke(be)).intValue();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    /**
     * Community report (Nordlogix + MDG): a motor commanded through the network coupler must stop when the link goes away. With the
     * real MDG motor: PLC stopped, cable cut, coupler removed, the whole cable block broken, cabinet broken, and a reload where the
     * 0 never reached the motor (the coupler restores its live commands from the save and takes them back unless a PLC sends them).
     * Skipped without MDG + Create.
     */
    @GameTest(template = "empty", timeoutTicks = 1300, batch = "mdglink")   // own batch: couplerFailSafe swaps the global command sink
    public static void mdgMotorStopsWhenLinkIsLost(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        BlockPos mp = o.offset(5, 0, 5);
        var motor = smallMotor(h, mp);
        if (motor == null) { h.succeed(); return; }
        SectionBlockEntity cab = cabinet(level, o, 1);
        mount(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.DO8);
        cable(level, o, 0, 6, true);
        for (int z = 2; z <= 4; z++) meCable(level, o.offset(5, 0, z));   // down to the coupler on the motor's north side
        var adapter = clip(level, mp, com.jambonbeurre78.automation.compat.ae2.Ae2Compat.ADAPTER.get());
        BlockPos host = mp.north();
        int[] t = {2};
        // 1. the PLC runs and commands 120 rpm: the motor's setting follows, then the PLC stops
        h.runAtTickTime(t[0], () -> cab.plc.start(false));
        h.runAtTickTime(t[0] += 3, () -> adapter.command("SPEED", 120));
        h.runAtTickTime(t[0] += 10, () -> {
            h.assertTrue(motorSetting(level, mp) == 120, "the PLC command did not reach the MDG motor: " + motorSetting(level, mp));
            cab.plc.stop();
        });
        h.runAtTickTime(t[0] += 8, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "PLC stopped, motor setting " + motorSetting(level, mp));
            cab.plc.start(false);
            adapter.command("SPEED", 90);
        });
        // 2. a cable is cut between the cabinet and the coupler
        h.runAtTickTime(t[0] += 10, () -> {
            h.assertTrue(motorSetting(level, mp) == 90, "command 2 not applied: " + motorSetting(level, mp));
            level.removeBlock(o.offset(5, 0, 3), false);
        });
        h.runAtTickTime(t[0] += 30, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "cable cut, motor setting " + motorSetting(level, mp));
            meCable(level, o.offset(5, 0, 3));
            adapter.command("SPEED", 60);
        });
        // 3. the coupler part is removed
        h.runAtTickTime(t[0] += 15, () -> {
            h.assertTrue(motorSetting(level, mp) == 60, "command 3 not applied: " + motorSetting(level, mp));
            appeng.api.parts.PartHelper.getPartHost(level, host).removePartFromSide(Direction.SOUTH);
        });
        h.runAtTickTime(t[0] += 5, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "coupler removed, motor setting " + motorSetting(level, mp));
        });
        // 4. the whole cable block holding the coupler is broken (as a player does)
        h.runAtTickTime(t[0] += 2, () -> {
            var a2 = clip(level, mp, com.jambonbeurre78.automation.compat.ae2.Ae2Compat.ADAPTER.get());
            a2.command("SPEED", 70);
        });
        h.runAtTickTime(t[0] += 15, () -> {
            h.assertTrue(motorSetting(level, mp) == 70, "command 4 not applied: " + motorSetting(level, mp));
            level.destroyBlock(host, false);
        });
        h.runAtTickTime(t[0] += 5, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "cable block broken, motor setting " + motorSetting(level, mp));
        });
        // 4b. a reload where the 0 never reached the motor (crash, kill): the coupler comes back from its save with the live command
        // it held and no PLC sends it again, so it takes it back to 0 after the grace time
        var saved = new Object[2];
        h.runAtTickTime(t[0] += 2, () -> {
            var a2 = clip(level, mp, com.jambonbeurre78.automation.compat.ae2.Ae2Compat.ADAPTER.get());
            a2.command("SPEED", 55);
        });
        h.runAtTickTime(t[0] += 15, () -> {
            h.assertTrue(motorSetting(level, mp) == 55, "command 4b not applied: " + motorSetting(level, mp));
            saved[0] = level.getBlockState(host);
            saved[1] = level.getBlockEntity(host).saveWithFullMetadata(level.registryAccess());
            var old = com.jambonbeurre78.automation.part.NetworkAdapterPart.sink;
            com.jambonbeurre78.automation.part.NetworkAdapterPart.sink = (lv, pos, key, v) -> true;   // the 0 is lost
            level.removeBlock(host, false);
            com.jambonbeurre78.automation.part.NetworkAdapterPart.sink = old;
            h.assertTrue(motorSetting(level, mp) == 55, "the lost 0 reached the motor: " + motorSetting(level, mp));
        });
        h.runAtTickTime(t[0] += 3, () -> {
            level.setBlock(host, (BlockState) saved[0], Block.UPDATE_ALL);
            level.getBlockEntity(host).loadWithComponents((net.minecraft.nbt.CompoundTag) saved[1], level.registryAccess());
        });
        h.runAtTickTime(t[0] += 40, () -> h.assertTrue(motorSetting(level, mp) == 55, "restored coupler dropped the speed before the grace time: " + motorSetting(level, mp)));
        h.runAtTickTime(t[0] += 130, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "reload: the motor keeps its old setting " + motorSetting(level, mp));
            level.removeBlock(host, false);
        });
        // 5. the cabinet is broken
        h.runAtTickTime(t[0] += 2, () -> {
            meCable(level, host);
            var a3 = appeng.api.parts.PartHelper.setPart(level, host, Direction.SOUTH, null, com.jambonbeurre78.automation.compat.ae2.Ae2Compat.ADAPTER.get());
            a3.command("SPEED", 80);
        });
        h.runAtTickTime(t[0] += 15, () -> {
            h.assertTrue(motorSetting(level, mp) == 80, "command 5 not applied: " + motorSetting(level, mp));
            level.destroyBlock(o, false);
        });
        h.runAtTickTime(t[0] += 40, () -> {
            h.assertTrue(motorSetting(level, mp) == 0, "cabinet broken, motor setting " + motorSetting(level, mp));
            h.succeed();
        });
    }

    /**
     * Community report #3 ("trouble with the VFDs and the MDG beta"): one drive on an MDG small motor through the scenarios of a plant:
     * 120 rpm, a setpoint that changes every tick, 1 and 255 rpm, reversal, a supply that goes weak and comes back, and a second
     * drive (keypad) on the same motor. Observations go to the log (NXOBS); the asserts check the drive ends each phase where it was told.
     */
    @GameTest(template = "empty", timeoutTicks = 3300, batch = "mdglink")
    public static void mdgDriveScenarios(GameTestHelper h) throws Exception {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity[] cab = new SectionBlockEntity[1];
        var drive = driveRig(h, o, cab, c -> {
            c.source = com.jambonbeurre78.automation.drive.DriveConfig.SRC_ANALOG;
            c.accelTicks = 40;
            c.decelTicks = 40;
            c.minRpm = -256;
            c.maxRpm = 256;
        });
        BlockPos mp = o.offset(4, 0, 1);
        var motor = smallMotor(h, mp);
        if (motor == null) { h.succeed(); return; }
        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, mp.south(), Direction.SOUTH);
        for (int t = 1000; t < 3300; t += 5) h.runAtTickTime(t, () -> cap.receiveEnergy(1_000_000, false));
        for (int t = 1000; t < 3300; t += 40) h.runAtTickTime(t, () -> drive.energyIn.receiveEnergy(com.jambonbeurre78.automation.drive.DriveBlockEntity.CAPACITY, false));
        var energy = com.jambonbeurre78.automation.drive.DriveBlockEntity.class.getDeclaredField("energy");
        energy.setAccessible(true);
        float[] mm = {1e9f, -1e9f};
        java.util.function.BiConsumer<String, Integer> obs = (name, sp) -> {
            float v = motorSpeed(motor);
            System.out.println("NXOBS " + name + " sp=" + sp + " motor=" + v + " drive=" + drive.logic.actual + " setting=" + motorSetting(level, mp)
                    + " fault=" + drive.logic.fault + " min=" + mm[0] + " max=" + mm[1]);
        };
        // phase 1: 120 rpm, settle
        h.runAtTickTime(6, () -> { cab[0].plc.qw[8] = CTRL_RUN; cab[0].plc.qw[9] = 120; });
        h.runAtTickTime(500, () -> {
            obs.accept("steady120", 120);
            h.assertTrue(Math.abs(Math.abs(motorSpeed(motor)) - 120) <= 4, "120 rpm: motor " + motorSpeed(motor));
        });
        // phase 2: the PLC program rewrites the setpoint every tick (square wave 60 / 180)
        h.runAtTickTime(501, () -> {
            mm[0] = 1e9f;
            mm[1] = -1e9f;
            // without a brake a tick-by-tick setpoint trips the drive (overvoltage, see NXOBS of the first run); with the regenerative option it rides through
            var c = drive.cfg.copy();
            c.brake = com.jambonbeurre78.automation.drive.DriveConfig.BRAKE_REGEN;
            drive.setConfig(c.save());
        });
        for (int t = 502; t < 800; t++) {
            int tt = t;
            h.runAtTickTime(t, () -> {
                cab[0].plc.qw[9] = (tt & 1) == 0 ? 60 : 180;
                float v = Math.abs(motorSpeed(motor));
                mm[0] = Math.min(mm[0], v);
                mm[1] = Math.max(mm[1], v);
            });
        }
        h.runAtTickTime(800, () -> {
            obs.accept("squarewave", 0);
            h.assertTrue(mm[0] >= 40 && mm[1] <= 200, "square wave: motor between " + mm[0] + " and " + mm[1]);
            cab[0].plc.qw[9] = 1;
        });
        // phase 3: 1 rpm, then 255
        h.runAtTickTime(1000, () -> { obs.accept("low1", 1); cab[0].plc.qw[9] = 255; });
        h.runAtTickTime(1400, () -> {
            obs.accept("high255", 255);
            h.assertTrue(Math.abs(Math.abs(motorSpeed(motor)) - 255) <= 6, "255 rpm: motor " + motorSpeed(motor));
            cab[0].plc.qw[9] = -120;
        });
        // phase 4: reversal
        h.runAtTickTime(1900, () -> {
            obs.accept("reverse-120", -120);
            h.assertTrue(Math.abs(Math.abs(motorSpeed(motor)) - 120) <= 4, "reversed: motor " + motorSpeed(motor));
            cab[0].plc.qw[9] = 120;
        });
        // phase 5: the drive's supply fails for a while, then is back: it must come back to 120 on its own
        h.runAtTickTime(2200, () -> {
            try { energy.setInt(drive, 0); } catch (IllegalAccessException e) { throw new RuntimeException(e); }
        });
        h.runAtTickTime(2230, () -> obs.accept("weak-supply", 120));
        h.runAtTickTime(2231, () -> drive.energyIn.receiveEnergy(0, false));
        // (the feeding loop above refills it every 40 ticks)
        h.runAtTickTime(2800, () -> {
            obs.accept("after-supply", 120);
            h.assertTrue(Math.abs(Math.abs(motorSpeed(motor)) - 120) <= 5, "after the supply came back: motor " + motorSpeed(motor) + " fault " + drive.logic.fault);
        });
        // phase 6: a second drive (keypad, 60 rpm) on the same motor
        h.runAtTickTime(2801, () -> {
            BlockPos dp2 = mp.east();
            level.setBlock(dp2, Automation.DRIVE.get().defaultBlockState(), Block.UPDATE_ALL);
            var d2 = (com.jambonbeurre78.automation.drive.DriveBlockEntity) level.getBlockEntity(dp2);
            d2.keyRun = true;
            d2.keyRpm(60);
            var c = d2.cfg.copy();
            c.source = com.jambonbeurre78.automation.drive.DriveConfig.SRC_ANALOG;
            d2.setConfig(c.save());
            for (int t = 0; t < 400; t += 20) h.runAtTickTime(2801 + t, () -> d2.energyIn.receiveEnergy(com.jambonbeurre78.automation.drive.DriveBlockEntity.CAPACITY, false));
        });
        h.runAtTickTime(3250, () -> {
            obs.accept("two-drives", 120);
            h.succeed();
        });
    }

    /** Analog word setpoint (rpm, negative = reverse) and the scaled 0..15 word between min and max. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void driveAnalogAndScaledSetpoint(GameTestHelper h) {
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity[] cab = new SectionBlockEntity[1];
        var drive = driveRig(h, o, cab, c -> {
            c.source = com.jambonbeurre78.automation.drive.DriveConfig.SRC_ANALOG;
            c.accelTicks = 20;
            c.minRpm = -200;
            c.maxRpm = 200;
        });
        h.runAtTickTime(6, () -> {
            cab[0].plc.qw[8] = CTRL_RUN;
            cab[0].plc.qw[9] = -90;
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(Math.abs(drive.logic.actual + 90) < 0.5f, "analog -90: " + drive.logic.actual);
            h.assertTrue(cab[0].plc.iw[9] == -90, "speed word " + cab[0].plc.iw[9]);
            h.assertTrue(((int) cab[0].plc.iw[8] & com.jambonbeurre78.automation.drive.DriveLogic.S_REVERSE) != 0, "reverse bit");
            var c = drive.cfg.copy();
            c.source = com.jambonbeurre78.automation.drive.DriveConfig.SRC_SCALED;
            c.minRpm = 40;
            c.maxRpm = 160;
            drive.setConfig(c.save());
            cab[0].plc.qw[9] = 15;
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 160) < 0.5f, "scaled 15: " + drive.logic.actual);
            h.succeed();
        });
    }

    /** A decel ramp far shorter than the motor run-down trips the drive (overvoltage fault word) when it has no brake; a reset acknowledges it. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void driveShortDecelWithoutResistorTrips(GameTestHelper h) {
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity[] cab = new SectionBlockEntity[1];
        var drive = driveRig(h, o, cab, c -> {
            c.accelTicks = 20;
            c.decelTicks = 20;
            c.presets[8] = 256;
        });
        h.runAtTickTime(6, () -> cab[0].plc.qw[8] = CTRL_RUN | 8 << 4);
        h.runAtTickTime(80, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 256) < 0.5f, "not at full speed: " + drive.logic.actual);
            cab[0].plc.qw[8] = 8 << 4;   // stop
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(drive.logic.fault == com.jambonbeurre78.automation.drive.DriveLogic.FAULT_OVERVOLTAGE, "no trip, speed " + drive.logic.actual);
            int status = (int) cab[0].plc.iw[8];
            h.assertTrue((status & com.jambonbeurre78.automation.drive.DriveLogic.S_FAULT) != 0 && (status >> 8 & 0xFF) == 1, "status word " + status);
        });
        h.runAtTickTime(450, () -> {
            h.assertTrue(drive.logic.actual == 0, "did not coast to a stop: " + drive.logic.actual);
            cab[0].plc.qw[8] = com.jambonbeurre78.automation.drive.DriveLogic.C_RESET;
        });
        h.runAtTickTime(470, () -> {
            h.assertTrue(drive.logic.fault == com.jambonbeurre78.automation.drive.DriveLogic.FAULT_NONE, "fault not reset");
            h.succeed();
        });
    }

    /** The same short ramp with a braking resistor against the drive: no trip, the resistor heats up. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void driveShortDecelWithResistorDoesNotTrip(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity[] cab = new SectionBlockEntity[1];
        var drive = driveRig(h, o, cab, c -> {
            c.accelTicks = 20;
            c.decelTicks = 20;
            c.presets[8] = 256;
            c.brake = com.jambonbeurre78.automation.drive.DriveConfig.BRAKE_RESISTOR;
        });
        level.setBlock(o.offset(3, 1, 1), Automation.BRAKE_RESISTOR.get().defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(6, () -> cab[0].plc.qw[8] = CTRL_RUN | 8 << 4);
        h.runAtTickTime(80, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 256) < 0.5f, "not at full speed: " + drive.logic.actual);
            h.assertTrue(drive.hasResistor(), "the drive does not see its resistor");
            cab[0].plc.qw[8] = 8 << 4;
        });
        h.runAtTickTime(120, () -> {
            h.assertTrue(drive.logic.fault == com.jambonbeurre78.automation.drive.DriveLogic.FAULT_NONE, "tripped with a resistor");
            h.assertTrue(drive.logic.actual == 0, "did not stop with the short ramp: " + drive.logic.actual);
            h.assertTrue(drive.logic.heat > 5, "the resistor stayed cold: " + drive.logic.heat);
            h.succeed();
        });
    }

    /** Standalone (no PLC on the bus): the keypad runs the drive at a preset; the drive keeps the name and parameters in its NBT. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void driveKeypadStandalone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos dp = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(dp, Automation.DRIVE.get().defaultBlockState(), Block.UPDATE_ALL);
        var drive = (com.jambonbeurre78.automation.drive.DriveBlockEntity) level.getBlockEntity(dp);
        for (int t = 1; t < 200; t += 40) h.runAtTickTime(t, () -> drive.energyIn.receiveEnergy(5000, false));
        h.runAtTickTime(2, () -> {
            var c = drive.cfg.copy();
            c.name = "Pump 1";
            c.presets[3] = 60;
            c.accelTicks = 10;
            drive.setConfig(c.save());
            drive.keyPreset(3);
            drive.keyRun = true;
        });
        h.runAtTickTime(60, () -> {
            h.assertTrue(!drive.networked(), "networked without a card");
            h.assertTrue(Math.abs(drive.logic.actual - 60) < 0.5f, "keypad speed " + drive.logic.actual);
            var tag = drive.saveWithFullMetadata(level.registryAccess());
            var back = new com.jambonbeurre78.automation.drive.DriveConfig();
            back.load(tag.getCompound("Cfg"));
            h.assertTrue(back.name.equals("Pump 1") && back.presets[3] == 60, "saved config " + back.name);
            h.succeed();
        });
    }
}
