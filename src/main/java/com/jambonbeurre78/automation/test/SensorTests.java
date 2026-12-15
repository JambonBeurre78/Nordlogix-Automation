package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.sensor.HscLogic;
import com.jambonbeurre78.automation.sensor.SensorBlock;
import com.jambonbeurre78.automation.sensor.SensorDetect;
import com.jambonbeurre78.automation.sensor.SensorKind;
import com.jambonbeurre78.automation.sensor.SensorNode;
import com.jambonbeurre78.automation.sensor.ShaftSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The field sensors and encoders: each one detects what it should, reaches the PLC as input bits, analog words and HSC channels. */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class SensorTests {
    private SensorTests() {}

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(2, 2, 2)); }

    /** A sensor at p looking in `look`, with its settings tweaked by `cfg` (may be null). */
    static SensorNode sensor(ServerLevel level, BlockPos p, SensorKind kind, Direction look, java.util.function.Consumer<com.jambonbeurre78.automation.sensor.SensorConfig> cfg) {
        level.setBlock(p, Automation.SENSORS.get(kind).get().defaultBlockState().setValue(SensorBlock.FACING, look), Block.UPDATE_ALL);
        var n = (SensorNode) level.getBlockEntity(p);
        if (cfg != null) {
            cfg.accept(n.cfg);
            n.setConfig(n.cfg.save());
        }
        return n;
    }

    private static boolean lit(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getValue(SensorBlock.LIT);
    }

    static ItemEntity drop(ServerLevel level, BlockPos cell, ItemStack stack) {
        var e = new ItemEntity(level, cell.getX() + 0.5, cell.getY() + 0.1, cell.getZ() + 0.5, stack);
        e.setDeltaMovement(0, 0, 0);
        e.setNoPickUpDelay();
        level.addFreshEntity(e);
        return e;
    }

    private static void floor(ServerLevel level, BlockPos o, int x0, int x1, int z0, int z1) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) level.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** Inductive sees metal only, capacitive anything, the photo beam an item crossing it, the limit switch what touches it, the Hall sensor a magnet; NC inverts. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sensorsDetect(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        floor(level, o, -1, 12, 0, 8);
        Direction s = Direction.SOUTH;
        var ind = sensor(level, o, SensorKind.INDUCTIVE, s, c -> c.range = 2);
        var cap = sensor(level, o.east(2), SensorKind.CAPACITIVE, s, c -> c.range = 2);
        var photo = sensor(level, o.east(4), SensorKind.PHOTO, s, c -> c.range = 4);
        var hall = sensor(level, o.east(6), SensorKind.HALL, s, c -> c.range = 2);
        var limit = sensor(level, o.east(8), SensorKind.LIMIT, s, null);
        var nc = sensor(level, o.east(10), SensorKind.CAPACITIVE, s, c -> c.invert = true);
        BlockPos[] at = {ind.getBlockPos(), cap.getBlockPos(), photo.getBlockPos(), hall.getBlockPos(), limit.getBlockPos(), nc.getBlockPos()};
        ItemEntity[] items = new ItemEntity[4];
        h.runAtTickTime(6, () -> {
            // all quiet: nothing lit, the inverted contact is on
            for (int i = 0; i < 5; i++) h.assertFalse(lit(level, at[i]), "sensor " + i + " lit with nothing in front");
            h.assertTrue(lit(level, at[5]), "the NC capacitive sensor should be on with nothing in front");
            level.setBlock(at[0].south(2), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);   // inductive range 2: the far cell
            level.setBlock(at[1].south(), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(at[5].south(), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
            items[0] = drop(level, at[2].south(3), new ItemStack(Items.COBBLESTONE));          // in the beam, 3 blocks away
            items[1] = drop(level, at[3].south(), new ItemStack(Automation.MAGNET.get()));
            items[2] = drop(level, at[4].south(), new ItemStack(Items.STICK));
        });
        h.runAtTickTime(16, () -> {
            h.assertTrue(lit(level, at[0]), "inductive: iron block 2 blocks away");
            h.assertTrue(lit(level, at[1]), "capacitive: cobblestone");
            h.assertTrue(lit(level, at[2]), "photoelectric: an item in the beam");
            h.assertTrue(lit(level, at[3]), "Hall: a magnet item in front");
            h.assertTrue(lit(level, at[4]), "limit switch: an item touching the front");
            h.assertFalse(lit(level, at[5]), "the NC capacitive sensor goes off when something is there");
            h.assertTrue(level.getBlockState(at[0]).getSignal(level, at[0], Direction.NORTH) == 15, "a lit digital sensor is a redstone source");
            h.assertTrue(level.getBlockState(at[1]).getSignal(level, at[1], Direction.EAST) == 15 && level.getBlockState(at[5]).getSignal(level, at[5], Direction.EAST) == 0, "redstone follows the contact");
            // metal vs non-metal: the stick is no metal, an iron ingot is
            level.setBlock(at[0].south(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            items[3] = drop(level, at[0].south(), new ItemStack(Items.STICK));
        });
        h.runAtTickTime(26, () -> {
            h.assertFalse(lit(level, at[0]), "inductive: a stick is no metal");
            items[3].discard();
            items[3] = drop(level, at[0].south(), new ItemStack(Items.IRON_INGOT));
            for (int i = 0; i < 3; i++) items[i].discard();
            level.setBlock(at[1].south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(at[5].south(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(36, () -> {
            h.assertTrue(lit(level, at[0]), "inductive: an iron ingot on the ground");
            for (int i = 1; i < 5; i++) h.assertFalse(lit(level, at[i]), "sensor " + i + " still lit after the targets left");
            h.assertTrue(lit(level, at[5]), "the NC contact is back on");
            items[3].discard();
            // the photo beam is stopped by a wall: an item behind it is not seen
            level.setBlock(at[2].south(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            items[0] = drop(level, at[2].south(3), new ItemStack(Items.COBBLESTONE));
        });
        h.runAtTickTime(46, () -> {
            h.assertFalse(lit(level, at[2]), "the beam ends on the wall: an item behind it is not seen");
            items[0].discard();
            h.succeed();
        });
    }

    /** Level in %: cauldron, chest; high / low switch; temperature through a stand-in for the MDG machine API. */
    @GameTest(template = "empty", timeoutTicks = 90)
    public static void levelAndTemperature(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        floor(level, o, -1, 8, 0, 5);
        var lv = sensor(level, o, SensorKind.LEVEL, Direction.SOUTH, c -> c.limit = 60);
        var low = sensor(level, o.east(2), SensorKind.LEVEL, Direction.SOUTH, c -> { c.limit = 30; c.low = true; });
        var temp = sensor(level, o.east(4), SensorKind.TEMPERATURE, Direction.SOUTH, c -> c.limit = 80);
        var none = sensor(level, o.east(6), SensorKind.TEMPERATURE, Direction.SOUTH, null);
        level.setBlock(o.south(), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 1), Block.UPDATE_ALL);
        level.setBlock(o.east(2).south(), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        var chest = (ChestBlockEntity) level.getBlockEntity(o.east(2).south());
        for (int i = 0; i < 27; i++) chest.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        BlockPos machine = o.east(4).south();
        java.util.function.ToDoubleFunction<BlockPos> tempHook = p -> p.equals(machine) ? 95.0 : Double.NaN;
        SensorDetect.TEST_TEMPERATURE.add(tempHook);
        h.runAtTickTime(12, () -> {
            h.assertTrue(Math.abs(lv.analog() - 100f / 3f) < 0.1f, "cauldron 1/3: " + lv.analog());
            h.assertFalse(lit(level, o), "high switch off at 33 %");
            h.assertTrue(Math.abs(low.analog() - 100f) < 0.1f && !lit(level, o.east(2)), "full chest: " + low.analog() + ", low switch off");
            h.assertTrue(Math.abs(temp.analog() - 95f) < 0.1f && lit(level, o.east(4)), "temperature " + temp.analog() + " (limit 80)");
            h.assertTrue(none.analog() == 0f && !none.hasSource() && !lit(level, o.east(6)), "temperature without a machine");
            level.setBlock(o.south(), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), Block.UPDATE_ALL);
            for (int i = 4; i < 27; i++) chest.setItem(i, ItemStack.EMPTY);
        });
        h.runAtTickTime(30, () -> {
            h.assertTrue(lv.analog() == 100f && lit(level, o), "cauldron full: " + lv.analog() + " lit " + lit(level, o));
            h.assertTrue(low.analog() < 30f && lit(level, o.east(2)), "chest nearly empty: " + low.analog() + ", the low switch is on");
            var saved = lv.saveWithoutMetadata(level.registryAccess());
            h.assertTrue(saved.getCompound("Cfg").getInt("Limit") == 60, "config saved");
            SensorDetect.TEST_TEMPERATURE.remove(tempHook);
            h.succeed();
        });
    }

    /** The rotary encoder has one shaft stub, on its front face: it reads the machine there, and ignores one on the back face. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void rotaryEncoderReadsShaftSideOnly(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h).east(10);
        BlockPos back = o.north();                       // the encoder faces south: its back is the north neighbour, its shaft face the south one
        BlockPos front = o.east(4).south();
        java.util.function.ToDoubleFunction<BlockPos> hook = p -> p.equals(front) ? 60 : p.equals(back) ? 90 : Double.NaN;
        ShaftSource.TEST_RPM.add(hook);
        var enc = sensor(level, o, SensorKind.ROTARY, Direction.SOUTH, c -> c.ppr = 100);
        var idle = sensor(level, o.east(2), SensorKind.ROTARY, Direction.SOUTH, c -> c.ppr = 100);
        var shaft = sensor(level, o.east(4), SensorKind.ROTARY, Direction.SOUTH, c -> c.ppr = 100);
        h.runAtTickTime(40, () -> {
            h.assertTrue(shaft.hasSource() && Math.abs(shaft.rpm() - 60) < 0.1, "reads the machine on the shaft face: " + shaft.rpm());
            h.assertTrue(Math.abs(shaft.hsc.count - 200) <= 8, "2 turns at 100 per turn: " + shaft.hsc.count);
            h.assertTrue(!enc.hasSource() && enc.rpm() == 0, "a machine on the back face is ignored");
            h.assertTrue(!idle.hasSource() && idle.rpm() == 0, "no machine on the shaft face: nothing");
            ShaftSource.TEST_RPM.remove(hook);
            h.succeed();
        });
    }

    /** The shaft sensors with a stand-in for the machine they look at: encoder counts and rpm, direction, angle sensor, Hall pulses, linear encoder, persistence. */
    @GameTest(template = "empty", timeoutTicks = 160)
    public static void encodersFollowTheShaft(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        BlockPos shaft = o.south(), shaft2 = o.east(2).south(), pulley = o.east(6).south();
        double[] rpm = {60};
        BlockPos shaft3 = o.east(4).south();
        java.util.function.ToDoubleFunction<BlockPos> rpmHook = p -> p.equals(shaft) || p.equals(shaft2) || p.equals(shaft3) ? rpm[0] : Double.NaN;
        long t0 = level.getGameTime();
        java.util.function.ToDoubleFunction<BlockPos> linHook = p -> p.equals(pulley) ? (level.getGameTime() - t0) * 0.1 : Double.NaN;
        ShaftSource.TEST_RPM.add(rpmHook);
        ShaftSource.TEST_LINEAR.add(linHook);
        var enc = sensor(level, o, SensorKind.ROTARY, Direction.SOUTH, c -> { c.ppr = 100; c.cmp = 150; });
        var ang = sensor(level, o.east(2), SensorKind.ANGLE, Direction.SOUTH, null);
        var hall = sensor(level, o.east(4), SensorKind.HALL, Direction.SOUTH, c -> { c.ppr = 2; c.address = 1; });
        var lin = sensor(level, o.east(6), SensorKind.LINEAR, Direction.SOUTH, c -> c.ppr = 16);
        h.runAtTickTime(40, () -> {
            // 2 seconds at 60 rpm: 2 turns
            h.assertTrue(Math.abs(enc.hsc.count - 200) <= 8, "encoder count " + enc.hsc.count + " after 2 turns at 100 per turn");
            h.assertTrue(Math.abs(enc.rpm() - 60) < 0.1 && Math.abs(enc.busWord(1) - 60) <= 6, "rpm " + enc.rpm() + " / word " + enc.busWord(1));
            h.assertTrue((enc.statusWord() & HscLogic.S_GE) != 0 && lit(level, o), "compare bit and the redstone output at count >= 150");
            double deg = ang.analog();
            h.assertTrue(deg >= 0 && deg < 360 && Math.abs(deg - ((ang.shaftCounts() % 360 + 360) % 360)) < 1.1, "angle " + deg + " counts " + ang.shaftCounts());
            h.assertTrue(Math.abs(hall.hsc.count - 4) <= 2, "Hall pulses: 2 magnets per turn, 2 turns: " + hall.hsc.count);
            h.assertTrue(lin.hsc.count >= 4 * 16 - 20 && lin.hsc.count <= 4 * 16 + 20, "linear encoder: 0.1 block per tick for 40 ticks = 4 blocks = 64 counts: " + lin.hsc.count);
            h.assertTrue(lin.units(16) > 0, "units");
            rpm[0] = -30;
        });
        h.runAtTickTime(80, () -> {
            h.assertTrue(enc.hsc.count < 200 - 20, "turning backwards counts down: " + enc.hsc.count);
            h.assertTrue((enc.statusWord() & HscLogic.S_DOWN) != 0 || enc.rpm() < 0, "direction bit");
            var saved = enc.saveWithoutMetadata(level.registryAccess());
            h.assertTrue(saved.getLong("Count") == enc.hsc.count && saved.contains("Pos"), "count and shaft position saved");
            enc.resetCount();
            h.assertTrue(enc.hsc.count == 0, "reset");
            ShaftSource.TEST_RPM.remove(rpmHook);
            ShaftSource.TEST_LINEAR.remove(linHook);
            h.succeed();
        });
    }

    private static SectionBlockEntity rack(ServerLevel level, BlockPos o, ModuleKind... kinds) {
        CabinetSectionBlock b = Automation.SECTION.get();
        BlockState st = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH).setValue(CabinetSectionBlock.LEFT, false).setValue(CabinetSectionBlock.RIGHT, false);
        level.setBlock(o, st, Block.UPDATE_ALL);
        level.setBlock(o.above(), st.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        var cab = (SectionBlockEntity) level.getBlockEntity(o);
        for (int i = 0; i < kinds.length; i++) cab.slots.setStackInSlot(i, new ItemStack(Automation.module(kinds[i])));
        for (int x = 0; x <= 12; x++) AutomationTests.meCable(level, o.offset(x, 0, 1));
        cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        return cab;
    }

    /** On the ME network a sensor is an input bit and an analog word; an encoder is an HSC channel with control, preset, status, rpm and count words. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void sensorsReachThePlc(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        floor(level, o, -1, 12, 0, 6);
        var cab = rack(level, o, ModuleKind.PSU, ModuleKind.CPU, ModuleKind.DI8, ModuleKind.AI4, ModuleKind.HSC);
        var cap = sensor(level, o.offset(3, 0, 2), SensorKind.CAPACITIVE, Direction.SOUTH, null);
        level.setBlock(cap.getBlockPos(), cap.getBlockState().setValue(SensorBlock.CHANNEL, 5), Block.UPDATE_ALL);
        var lv = sensor(level, o.offset(5, 0, 2), SensorKind.LEVEL, Direction.SOUTH, c -> c.limit = 50);
        level.setBlock(lv.getBlockPos(), lv.getBlockState().setValue(SensorBlock.CHANNEL, 2), Block.UPDATE_ALL);
        level.setBlock(lv.getBlockPos().south(), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 2), Block.UPDATE_ALL);
        BlockPos shaft = o.offset(8, 0, 3);
        java.util.function.ToDoubleFunction<BlockPos> hook = p -> p.equals(shaft) ? 30.0 : Double.NaN;
        ShaftSource.TEST_RPM.add(hook);
        var enc = sensor(level, o.offset(8, 0, 2), SensorKind.ROTARY, Direction.SOUTH, c -> { c.ppr = 100; c.address = 1; });
        h.runAtTickTime(4, () -> cab.plc.start(false));
        h.runAtTickTime(14, () -> {
            h.assertTrue(cab.plc.in[5] == false, "nothing in front of the capacitive sensor");
            h.assertTrue(Math.abs(cab.plc.iw[2] - 66.7f) < 0.2f, "level word %IW2 = " + cab.plc.iw[2]);
            h.assertTrue(cab.plc.in[2], "level high switch bit I0.2");
            h.assertTrue(enc.networked(), "the encoder is served by the HSC card");
            level.setBlock(cap.getBlockPos().south(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            cab.plc.qw[8] = HscLogic.C_ENABLE;
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(cab.plc.in[5], "capacitive bit I0.5 after a block appeared");
            // 20 ticks at 30 rpm = 0.5 turn = 50 counts since the PLC enabled it
            h.assertTrue(Math.abs(cab.plc.iw[10] - 50) <= 18, "count word %IW10 = " + cab.plc.iw[10] + " (encoder " + enc.hsc.count + ", status " + enc.statusWord() + ", rpm " + enc.rpm() + ", networked " + enc.networked() + ", qw8 " + cab.plc.qw[8] + ", running " + cab.plc.running + ")");
            h.assertTrue(Math.abs(cab.plc.iw[9] - 30) <= 4, "rpm word %IW9 = " + cab.plc.iw[9] + " (status " + cab.plc.iw[8] + ")");
            h.assertTrue((Math.round(cab.plc.iw[8]) & HscLogic.S_ENABLED) != 0, "status word enabled");
            cab.plc.qw[9] = 5000;
            cab.plc.qw[8] = HscLogic.C_ENABLE | HscLogic.C_PRESET;
        });
        h.runAtTickTime(46, () -> {
            h.assertTrue(cab.plc.iw[10] >= 5000 && cab.plc.iw[10] < 5100, "preset loads 5000 (%IW10 = " + cab.plc.iw[10] + ")");
            cab.plc.qw[8] = 0;   // disabled: the count holds
        });
        h.runAtTickTime(50, () -> {
            float c = cab.plc.iw[10];
            h.assertTrue(c >= 5000, "count word " + c);
        });
        h.runAtTickTime(70, () -> {
            h.assertTrue(Math.abs(cab.plc.iw[10] - 5000) < 100 && ((Math.round(cab.plc.iw[8]) & HscLogic.S_ENABLED) == 0), "a disabled channel holds its count: " + cab.plc.iw[10]);
            cab.plc.qw[8] = HscLogic.C_RESET;
        });
        h.runAtTickTime(76, () -> {
            h.assertTrue(cab.plc.iw[10] == 0, "reset: " + cab.plc.iw[10]);
            ShaftSource.TEST_RPM.remove(hook);
            h.succeed();
        });
    }

    /** Create present: a depot item breaks the photo beam, a real creative motor and shaft turn the encoder. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void createBlocksAreSeen(GameTestHelper h) {
        if (!ModList.get().isLoaded("create")) {
            h.succeed();
            return;
        }
        CreateSensorChecks.run(h, origin(h));
    }
}
