package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.Templates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Redwell RX: cabinet and chassis, family separation of the cards, CPU tiers, tags shared with Nordlogix PLCs. */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class RedwellTests {
    private RedwellTests() {}

    private static ItemStack rx(String id) {
        return new ItemStack(Automation.RX_CARDS.get(id).get());
    }

    /** n Redwell cabinet sections side by side (front south, growing east), the head at origin. */
    private static SectionBlockEntity cabinet(ServerLevel level, BlockPos origin, int n) {
        var b = Automation.RX_CABINET.get();
        for (int i = 0; i < n; i++) {
            BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                    .setValue(CabinetSectionBlock.LEFT, i > 0).setValue(CabinetSectionBlock.RIGHT, i < n - 1);
            level.setBlock(origin.east(i), s, Block.UPDATE_ALL);
            level.setBlock(origin.east(i).above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        }
        return (SectionBlockEntity) level.getBlockEntity(origin);
    }

    private static SectionBlockEntity chassis(ServerLevel level, BlockPos origin, int n) {
        var b = Automation.RX_CHASSIS.get();
        for (int i = 0; i < n; i++)
            level.setBlock(origin.east(i), b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH)
                    .setValue(CabinetSectionBlock.LEFT, i > 0).setValue(CabinetSectionBlock.RIGHT, i < n - 1), Block.UPDATE_ALL);
        return (SectionBlockEntity) level.getBlockEntity(origin);
    }

    private static void fill(SectionBlockEntity s, String... ids) {
        for (int i = 0; i < ids.length; i++) s.slots.setStackInSlot(i, rx(ids[i]));
    }

    /** A Redwell cabinet with PSU, CPU, DI and DO runs the program like a Nordlogix one. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void redwellCabinetRuns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet(level, o, 1);
        fill(cab, "rx_psu", "rx_cpu_2", "rx_di8", "rx_do8");
        Templates.load(cab.plc, 0);
        cab.plc.running = true;
        cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        h.runAtTickTime(10, () -> {
            h.assertTrue(cab.fault() == Hardware.Fault.NONE, "fault " + cab.fault());
            h.assertTrue(cab.plc.running, "not running");
            h.assertTrue(cab.hardware().cpuTier == 2 && cab.hardware().inputs == 8 && cab.hardware().outputs == 8, "hardware");
            h.succeed();
        });
    }

    /** Cards of the two families do not mix: a rack refuses the other family, and a chassis does not join a Nordlogix cabinet. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void familiesDoNotMix(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity rw = cabinet(level, o, 1);
        h.assertTrue(!rw.slots.isItemValid(0, new ItemStack(Automation.module(ModuleKind.PSU))), "a Nordlogix PSU fits a Redwell rack");
        h.assertTrue(rw.slots.isItemValid(0, rx("rx_psu")), "an RX PSU is refused by a Redwell rack");
        // a Nordlogix cabinet next to a Redwell one: two heads, no shared racks
        var b = Automation.SECTION.get();
        BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH).setValue(CabinetSectionBlock.LEFT, true);
        level.setBlock(o.east(), s, Block.UPDATE_ALL);
        level.setBlock(o.east().above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity nl = (SectionBlockEntity) level.getBlockEntity(o.east());
        h.assertTrue(!nl.slots.isItemValid(0, rx("rx_psu")), "an RX card fits a Nordlogix rack");
        h.assertTrue(rw.sections().size() == 1 && nl.sections().size() == 1, "sections " + rw.sections().size() + " / " + nl.sections().size());
        h.assertTrue(SectionBlockEntity.headOf(level, o.east()) == nl, "the Nordlogix section does not head itself");
        h.succeed();
    }

    /** The CPU tier is a tag memory: RX 1 holds 64 tags, RX 3 holds 256. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void cpuTierLimitsTags(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity small = cabinet(level, o, 1), big = cabinet(level, o.east(4), 1);
        fill(small, "rx_psu", "rx_cpu_1");
        fill(big, "rx_psu", "rx_cpu_3");
        for (SectionBlockEntity c : new SectionBlockEntity[]{small, big}) c.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        h.assertTrue(Hardware.tagCap(1) == 64 && Hardware.tagCap(2) == 128 && Hardware.tagCap(3) == 256 && Hardware.tagCap(0) == Plc.MAX_TAGS, "tag caps");
        // the program is read from the CPU on the first tick (it clears the tags), so the tags are added after it
        h.runAtTickTime(4, () -> {
            for (SectionBlockEntity c : new SectionBlockEntity[]{small, big})
                for (int i = 0; i < 70; i++) c.plc.tags.put(Operand.of(Operand.MW, i), new String[]{"T" + i, ""});
        });
        h.runAtTickTime(12, () -> {
            h.assertTrue(small.fault() == Hardware.Fault.OVERSIZE, "RX 1 with 70 tags: " + small.fault());
            h.assertTrue(big.fault() == Hardware.Fault.NONE, "RX 3 with 70 tags: " + big.fault());
            h.succeed();
        });
    }

    /** One-block chassis: runs alone, side by side they join (8 slots each), the cover opens with the rack. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void chassisBlock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity ch = chassis(level, o, 2);
        fill(ch, "rx_psu", "rx_cpu_1", "rx_di8", "rx_do8");
        ((SectionBlockEntity) level.getBlockEntity(o.east())).slots.setStackInSlot(0, rx("rx_ai4"));
        Templates.load(ch.plc, 0);
        ch.plc.running = true;
        ch.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        h.assertTrue(level.getBlockState(o.above()).isAir(), "the chassis is one block high");
        h.runAtTickTime(10, () -> {
            h.assertTrue(ch.sections().size() == 2 && ch.rack().size() == 16, "sections " + ch.sections().size());
            h.assertTrue(ch.fault() == Hardware.Fault.NONE && ch.plc.running, "fault " + ch.fault());
            h.assertTrue(ch.hardware().analogIn == 4, "the card of the second chassis is not seen");
            CabinetSectionBlock.setOpen(level, ch.sections(), true);
            h.assertTrue(level.getBlockState(o).getValue(CabinetSectionBlock.OPEN) && level.getBlockState(o.above()).isAir(), "open state");
            h.succeed();
        });
    }

    /** A Redwell PLC and a Nordlogix PLC on one ME network read each other's #shared tags, nothing else. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void tagsSharedWithNordlogix(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        var b = Automation.SECTION.get();
        BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH);
        level.setBlock(o, s, Block.UPDATE_ALL);
        level.setBlock(o.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity nlx = (SectionBlockEntity) level.getBlockEntity(o);
        BlockPos rp = o.east(4);
        SectionBlockEntity rw = cabinet(level, rp, 1);
        for (int x = 0; x <= 4; x++) AutomationTests.meCable(level, o.offset(x, 0, 1));
        fill(rw, "rx_psu", "rx_cpu_3");
        int open = Operand.of(Operand.MW, 0), hidden = Operand.of(Operand.MW, 1);
        // the first tick reads the program from the CPU (and clears the tags): the tags are written after it
        h.runAtTickTime(5, () -> {
            rw.plc.tags.put(open, new String[]{"Level", "#shared"});
            rw.plc.tags.put(hidden, new String[]{"Secret", ""});
            rw.plc.mw[0] = 37;
            rw.plc.mw[1] = 5;
            nlx.plc.tags.put(open, new String[]{"Setpoint", "#shared"});
            nlx.plc.mw[0] = 12;
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(nlx.plc.external != null && rw.plc.external != null, "network not formed");
            // heads sort by position: the Nordlogix cabinet is PLC_1, the Redwell one PLC_2
            h.assertTrue(nlx.plc.external.get("PLC_2", "Level") == 37, "Nordlogix reads Level: " + nlx.plc.external.get("PLC_2", "Level"));
            h.assertTrue(nlx.plc.external.get("PLC_2", "Secret") == 0, "an unshared tag was readable");
            h.assertTrue(rw.plc.external.get("PLC_1", "Setpoint") == 12, "Redwell reads Setpoint: " + rw.plc.external.get("PLC_1", "Setpoint"));
            h.succeed();
        });
    }
}
