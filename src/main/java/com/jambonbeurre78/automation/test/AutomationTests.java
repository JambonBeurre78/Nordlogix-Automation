package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetBlock;
import com.jambonbeurre78.automation.cabinet.CabinetBlockEntity;
import com.jambonbeurre78.automation.io.IoBlock;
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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class AutomationTests {
    private AutomationTests() {}

    /** Places a cabinet (front south) with its cell 0 at `origin`, as the item would. */
    private static CabinetBlockEntity cabinet(ServerLevel level, BlockPos origin) {
        CabinetBlock b = Automation.CABINET.get();
        BlockState s = b.defaultBlockState().setValue(CabinetBlock.FACING, Direction.SOUTH);
        for (int c = 0; c < 4; c++) level.setBlock(CabinetBlock.cellPos(origin, Direction.SOUTH, c), s.setValue(CabinetBlock.CELL, c), Block.UPDATE_ALL);
        return (CabinetBlockEntity) level.getBlockEntity(origin);
    }

    private static void module(ServerLevel level, BlockPos p, boolean output, int ch, CabinetBlockEntity cab) {
        IoBlock b = output ? Automation.OUTPUT.get() : Automation.INPUT.get();
        level.setBlock(p, b.defaultBlockState().setValue(IoBlock.CHANNEL, ch), Block.UPDATE_ALL);
        cab.addModule(p);
    }

    /** Start / stop template: a pulse on I0 latches Q0 (the lamp stays lit), a pulse on I1 drops it. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void selfHoldLatches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        CabinetBlockEntity cab = cabinet(level, o);
        BlockPos start = o.offset(4, 0, 0), stop = o.offset(6, 0, 0), lamp = o.offset(8, 0, 0);
        module(level, start, false, 0, cab);
        module(level, stop, false, 1, cab);
        module(level, lamp, true, 0, cab);
        level.setBlock(lamp.above(), Blocks.REDSTONE_LAMP.defaultBlockState(), Block.UPDATE_ALL);
        Templates.load(cab.plc, 0);
        cab.plc.running = true;
        h.runAtTickTime(5, () -> level.setBlock(start.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(10, () -> level.setBlock(start.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
        h.runAtTickTime(20, () -> {
            h.assertTrue(cab.plc.out[0], "Q0 should be latched after the start pulse");
            h.assertTrue(level.getBlockState(lamp).getValue(IoBlock.LIT), "output module not lit");
            h.assertTrue(level.getBlockState(lamp.above()).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT), "lamp not lit");
            level.setBlock(stop.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(30, () -> {
            h.assertFalse(cab.plc.out[0], "Q0 should drop on stop");
            h.succeed();
        });
    }

    /** Traffic light template: green at once, amber after 5 s, red after 7 s. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void trafficLightTimers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        CabinetBlockEntity cab = cabinet(level, o);
        BlockPos sw = o.offset(4, 0, 0);
        module(level, sw, false, 0, cab);
        level.setBlock(sw.above(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        Templates.load(cab.plc, 2);
        cab.plc.running = true;
        h.runAtTickTime(20, () -> h.assertTrue(cab.plc.out[0] && !cab.plc.out[1] && !cab.plc.out[2], "green expected"));
        h.runAtTickTime(110, () -> h.assertTrue(!cab.plc.out[0] && cab.plc.out[1] && !cab.plc.out[2], "amber expected"));
        h.runAtTickTime(160, () -> {
            h.assertTrue(!cab.plc.out[0] && !cab.plc.out[1] && cab.plc.out[2], "red expected");
            h.succeed();
        });
    }

    /** Breaking any cell removes the whole cabinet and drops one item. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void cabinetBreaksWhole(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        cabinet(level, o);
        BlockPos top = CabinetBlock.cellPos(o, Direction.SOUTH, 3);
        level.destroyBlock(top, true);
        h.runAtTickTime(5, () -> {
            for (int c = 0; c < 4; c++)
                h.assertTrue(level.getBlockState(CabinetBlock.cellPos(o, Direction.SOUTH, c)).isAir(), "cell " + c + " left behind");
            int n = 0;
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(4)))
                if (e.getItem().is(Automation.CABINET_ITEM.get())) n += e.getItem().getCount();
            h.assertTrue(n == 1, "dropped " + n + " cabinets");
            h.succeed();
        });
    }
}
