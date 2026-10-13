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
        cab.addModule(p);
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
        BlockPos start = o.offset(4, 0, 3), stop = o.offset(6, 0, 3), lamp = o.offset(8, 0, 3);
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
        BlockPos a = o.offset(4, 0, 3), b = o.offset(6, 0, 3);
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
        BlockPos start = o.offset(4, 0, 3), motor = o.offset(-3, 0, 3);
        module(level, start, false, 0, cab);
        level.setBlock(motor, Automation.MOTOR_TERMINAL.get().defaultBlockState(), Block.UPDATE_ALL);
        cab.addModule(motor);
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
}
