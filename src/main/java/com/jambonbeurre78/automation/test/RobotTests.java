package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.drive.DriveBlockEntity;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.robot.RobotConfig;
import com.jambonbeurre78.automation.robot.RobotLogic;
import com.jambonbeurre78.automation.robot.RobotProgram;
import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import com.jambonbeurre78.automation.robot.RobotProgram.Step;
import com.jambonbeurre78.automation.robot.TeachPendantItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Industrial robot arms: transfers between inventories, furnace tending, PLC control, faults, energy, the NET card shared with drives, the pendant. */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class RobotTests {
    private RobotTests() {}

    private static final int UP = Direction.UP.get3DDataValue(), DOWN = Direction.DOWN.get3DDataValue();

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(5, 2, 2)); }

    private static RobotBlockEntity robot(ServerLevel level, BlockPos p) {
        level.setBlock(p, Automation.ROBOT_ARM.get().defaultBlockState(), Block.UPDATE_ALL);
        return (RobotBlockEntity) level.getBlockEntity(p);
    }

    private static ChestBlockEntity chest(ServerLevel level, BlockPos p) {
        level.setBlock(p, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        return (ChestBlockEntity) level.getBlockEntity(p);
    }

    private static int count(ChestBlockEntity c, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) n += c.getItem(i).getCount();
        return n;
    }

    private static void power(GameTestHelper h, RobotBlockEntity r, int until) {
        for (int t = 1; t < until; t += 40) h.runAtTickTime(t, () -> r.energyIn.receiveEnergy(RobotBlockEntity.CAPACITY, false));
    }

    private static int iw(SectionBlockEntity cab, int i) { return Math.round(cab.plc.iw[i]); }

    private static Step pick(int pt, String f, int n) { return new Step(Op.PICK, pt, f, n); }

    private static Step place(int pt) { return new Step(Op.PLACE, pt, "", 0); }

    private static Step end() { return new Step(Op.END, 0, "", 0); }

    private static void program(RobotConfig c, int prog, Step... steps) {
        for (int i = 0; i < steps.length; i++) c.program.steps[prog][i] = steps[i];
    }

    /** Takes up to a stack with a filter from chest A and puts it in chest B; the rest of chest A is left alone. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void robotPicksAndPlacesTheRightCount(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        a.setItem(1, new ItemStack(Items.IRON_INGOT, 10));
        h.runAtTickTime(1, () -> r.energyIn.receiveEnergy(1000, false));
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 0, pick(1, "minecraft:iron_ingot", 7), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(25, () -> h.assertTrue(count(b, Items.IRON_INGOT) == 0, "placed before the arm arrived"));
        h.runAtTickTime(120, () -> {
            h.assertTrue(count(b, Items.IRON_INGOT) == 7 && count(b, Items.COBBLESTONE) == 0, "chest B: " + count(b, Items.IRON_INGOT) + " iron " + count(b, Items.COBBLESTONE) + " cobble");
            h.assertTrue(count(a, Items.IRON_INGOT) == 3 && count(a, Items.COBBLESTONE) == 64, "chest A kept " + count(a, Items.IRON_INGOT) + " iron");
            h.assertTrue(r.heldCount() == 0 && r.logic.atEnd && r.logic.faultCode() == 0, "state: held " + r.heldCount() + " fault " + r.logic.faultCode());
            h.assertTrue(r.energy() == 1000 - 2 * com.jambonbeurre78.automation.Config.robotFe(), "two moves cost their FE: " + r.energy());
            // the config and the program are kept in the block's NBT
            var back = new RobotConfig();
            back.load(r.saveWithFullMetadata(level.registryAccess()).getCompound("Cfg"));
            h.assertTrue(back.points[1] != null && back.points[1].pos().equals(b.getBlockPos()) && back.program.steps[0][0].filter.equals("minecraft:iron_ingot"), "saved config");
            h.succeed();
        });
    }

    /** A furnace is loaded from the top and emptied from the bottom into a chest, with the default program replaced by a tending cycle. */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void robotTendsAFurnace(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var in = chest(level, o.offset(-2, 0, 2));
        level.setBlock(o.offset(0, 0, 2), Blocks.FURNACE.defaultBlockState(), Block.UPDATE_ALL);
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(o.offset(0, 0, 2));
        furnace.setItem(1, new ItemStack(Items.COAL, 8));
        var out = chest(level, o.offset(2, 0, 2));
        in.setItem(0, new ItemStack(Items.RAW_IRON, 2));
        power(h, r, 700);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(in.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(furnace.getBlockPos(), UP);
            c.points[2] = new RobotConfig.Point(furnace.getBlockPos(), DOWN);
            c.points[3] = new RobotConfig.Point(out.getBlockPos(), UP);
            c.moveTicks = 8;
            program(c, 0, pick(1, "raw_iron", 1), place(2), pick(3, "", 0), place(4), new Step(Op.JUMP, 1, "", 0));
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(60, () -> h.assertTrue(furnace.getItem(0).is(Items.RAW_IRON) || furnace.getItem(2).is(Items.IRON_INGOT) || furnace.getItem(0).isEmpty() && furnace.getItem(2).isEmpty()
                && count(in, Items.RAW_IRON) == 0, "the furnace was not loaded: " + furnace.getItem(0) + " / " + furnace.getItem(2)));
        h.runAtTickTime(600, () -> {
            h.assertTrue(count(out, Items.IRON_INGOT) == 2, "ingots in the output chest: " + count(out, Items.IRON_INGOT) + " (furnace " + furnace.getItem(0) + " / " + furnace.getItem(2) + ", step " + r.logic.stepWord() + ")");
            h.assertTrue(count(in, Items.RAW_IRON) == 0 && r.logic.faultCode() == 0, "input chest " + count(in, Items.RAW_IRON) + " fault " + r.logic.faultCode());
            h.assertTrue(furnace.getItem(1).is(Items.COAL), "coal was taken out of the fuel slot");
            r.keyRun = false;
            h.succeed();
        });
    }

    /** Ground points: pick up a dropped item and drop what the gripper holds on the ground. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void robotUsesGroundPoints(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        BlockPos from = o.offset(-2, 0, 1), to = o.offset(2, 0, 1);
        level.setBlock(from.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(to.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        // the 5-argument constructor gives the entity a random hop (up to 0.1 block/tick sideways): it could land outside its cell
        // before the arm arrives (the old 1-in-3 failure). The item must stay where the point was taught.
        var gold = new ItemEntity(level, from.getX() + 0.5, from.getY() + 0.2, from.getZ() + 0.5, new ItemStack(Items.GOLD_INGOT, 5));
        gold.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(gold);
        power(h, r, 200);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(from, RobotConfig.GROUND);
            c.points[1] = new RobotConfig.Point(to, RobotConfig.GROUND);
            program(c, 0, pick(1, "", 3), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(3, () -> {
            var all = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(o).inflate(10));
            h.assertTrue(!all.isEmpty(), "no item entity at all");
            h.assertTrue(all.get(0).getBoundingBox().intersects(new net.minecraft.world.phys.AABB(from).inflate(0.1)), "entity at " + all.get(0).position() + " cell " + from + " floor " + level.getBlockState(from.below()));
        });
        h.runAtTickTime(120, () -> {
            int atFrom = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(from).inflate(0.5)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            int atTo = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(to).inflate(0.5)).stream().mapToInt(e -> e.getItem().getCount()).sum();
            h.assertTrue(atFrom == 2 && atTo == 3, "ground: " + atFrom + " left, " + atTo + " dropped; fault " + r.logic.faultCode() + " pc " + r.logic.pc + " held " + r.heldCount() + " e " + r.energy() + " run " + r.keyRun);
            h.succeed();
        });
    }

    /** A stop in the middle of a program, then a start: the arm goes through HOME (not READY while it does), the program restarts at step 1, then HOMED and READY. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void robotRestartPassesThroughHome(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        power(h, r, 300);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 0, pick(1, "", 2), place(2), pick(1, "", 2), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(3, () -> h.assertTrue((r.statusWord() & RobotLogic.S_HOMED) != 0 && (r.statusWord() & RobotLogic.S_READY) != 0, "a robot that never moved is at home"));
        h.runAtTickTime(50, () -> {
            h.assertTrue(r.logic.pc >= 2 && r.logic.target != 0, "in the middle of the program: pc " + r.logic.pc);
            r.keyRun = false;   // stop
        });
        h.runAtTickTime(90, () -> {
            h.assertTrue((r.statusWord() & RobotLogic.S_HOMED) == 0, "after a stop the arm is no longer reported at home");
            h.assertTrue(!r.logic.moving() && r.logic.pc >= 2, "stopped where it was: pc " + r.logic.pc);
            r.dropHeld();       // (an item kept through HOME is placed first, see RobotLogicTest: here the gripper is emptied)
            r.keyRun = true;    // restart
        });
        h.runAtTickTime(93, () -> {
            h.assertTrue(r.logic.homing && r.logic.moving() && r.logic.target == 0, "the restart starts a homing move");
            h.assertTrue((r.statusWord() & (RobotLogic.S_READY | RobotLogic.S_HOMED)) == 0, "not ready while homing: " + r.statusWord());
        });
        h.runAtTickTime(120, () -> {
            h.assertTrue(!r.logic.homing && (r.statusWord() & RobotLogic.S_HOMED) != 0 && (r.statusWord() & RobotLogic.S_READY) != 0, "homed and ready: " + r.statusWord());
            h.assertTrue(r.logic.pc == 0 && r.logic.target == 1, "the program restarted at step 1 (pick P1): pc " + r.logic.pc + " target " + r.logic.target);
            h.succeed();
        });
    }

    /** The HOME bit of the control word homes a stopped arm; the held item is kept (default) or dropped at the base (option). */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void robotHomeCommandKeepsOrDropsTheItem(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        a.setItem(0, new ItemStack(Items.GOLD_INGOT, 5));
        power(h, r, 300);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(o.offset(2, 0, 2), UP);
            program(c, 0, pick(1, "", 3), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        // the pick is done at tick 22, the arm then moves to P2 (no inventory there: fault 2 after the move)
        h.runAtTickTime(60, () -> {
            h.assertTrue(r.heldCount() == 3, "holding " + r.heldCount());
            r.keyRun = false;
        });
        h.runAtTickTime(70, r::keyReset);   // the move to P2 ended in fault 2 (no inventory): cleared
        for (int t = 62; t < 140; t++) {
            int tick = t;
            h.runAtTickTime(tick, () -> r.busWrite(tick < 66 ? 0 : RobotLogic.C_HOME, 0));
        }
        h.runAtTickTime(130, () -> {
            h.assertTrue(r.networked() && !r.logic.homing && (r.statusWord() & RobotLogic.S_HOMED) != 0, "homed by the control word bit: " + r.statusWord());
            h.assertTrue(r.logic.target == 0 && r.logic.pc == 0, "at home, program at step 1");
            h.assertTrue(r.heldCount() == 3, "the item is kept by default");
            var c = r.cfg.copy();
            c.homeDrop = true;
            r.setConfig(c.save());
        });
        // a second HOME (rising edge) with the drop option
        for (int t = 140; t < 200; t++) {
            int tick = t;
            h.runAtTickTime(tick, () -> r.busWrite(tick < 145 ? 0 : RobotLogic.C_HOME, 0));
        }
        h.runAtTickTime(230, () -> {
            h.assertTrue(r.heldCount() == 0, "dropped at home with the option: " + r.heldCount());
            h.succeed();
        });
    }

    // ---- the PLC (NET card)
    private static SectionBlockEntity rack(ServerLevel level, BlockPos o) {
        CabinetSectionBlock b = Automation.SECTION.get();
        BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH).setValue(CabinetSectionBlock.LEFT, false).setValue(CabinetSectionBlock.RIGHT, false);
        level.setBlock(o, s, Block.UPDATE_ALL);
        level.setBlock(o.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        var cab = (SectionBlockEntity) level.getBlockEntity(o);
        ModuleKind[] kinds = {ModuleKind.PSU, ModuleKind.CPU, ModuleKind.NET};
        for (int i = 0; i < kinds.length; i++) cab.slots.setStackInSlot(i, new ItemStack(Automation.module(kinds[i])));
        for (int x = 0; x <= 8; x++) AutomationTests.meCable(level, o.offset(x, 0, 1));
        cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
        return cab;
    }

    /** The control word picks program 2; the status, step and held words come back; the default program is not run. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void plcControlWordRunsProgram2(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        var cab = rack(level, o);
        var r = robot(level, o.offset(4, 0, 2));
        var a = chest(level, o.offset(2, 0, 4));
        var b = chest(level, o.offset(6, 0, 4));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 20));
        a.setItem(1, new ItemStack(Items.GOLD_INGOT, 6));
        power(h, r, 260);
        h.runAtTickTime(4, () -> {
            var c = r.cfg.copy();
            c.address = 1;
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 2, pick(1, "minecraft:gold_ingot", 4), place(2), end());
            r.setConfig(c.save());
            cab.plc.start(false);
        });
        h.runAtTickTime(10, () -> {
            h.assertTrue(r.networked(), "the NET card does not reach the robot");
            h.assertTrue(count(b, Items.GOLD_INGOT) == 0, "ran without the run bit");
            cab.plc.qw[8] = RobotLogic.C_RUN | 2 << 4;
            cab.plc.qw[9] = 200;   // speed override 200 %
        });
        h.runAtTickTime(15, () -> {
            h.assertTrue((iw(cab, 8) & RobotLogic.S_RUNNING) != 0 && (iw(cab, 8) & RobotLogic.S_NET) != 0, "status word " + iw(cab, 8));
            h.assertTrue(iw(cab, 9) >= 1 && iw(cab, 9) <= 2, "step word " + iw(cab, 9));
        });
        h.runAtTickTime(150, () -> {
            h.assertTrue(count(b, Items.GOLD_INGOT) == 4 && count(b, Items.IRON_INGOT) == 0, "chest B: " + count(b, Items.GOLD_INGOT) + " gold " + count(b, Items.IRON_INGOT) + " iron");
            h.assertTrue((iw(cab, 8) & RobotLogic.S_DONE) != 0 && iw(cab, 9) == 0, "done: status " + iw(cab, 8) + " step " + iw(cab, 9));
            h.assertTrue(r.heldCount() == 0 && iw(cab, 10) == 0, "held word");
            cab.plc.qw[8] = 0;   // stop: the PLC is in charge, the keypad run is ignored
            r.keyRun = true;
        });
        h.runAtTickTime(220, () -> {
            h.assertTrue(count(b, Items.GOLD_INGOT) == 4, "ran with the run bit off");
            h.succeed();
        });
    }

    /** A point outside the reach faults at once (code 1 in the status word), nothing moves; a reset after the fix runs it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void outOfReachFaults(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        var cab = rack(level, o);
        var r = robot(level, o.offset(4, 0, 2));
        var a = chest(level, o.offset(4, 0, 6));   // 4 blocks away
        var b = chest(level, o.offset(6, 0, 4));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 10));
        power(h, r, 200);
        h.runAtTickTime(4, () -> {
            var c = r.cfg.copy();
            c.address = 1;
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 0, pick(1, "", 0), place(2), end());
            r.setConfig(c.save());
            cab.plc.start(false);
            cab.plc.qw[8] = RobotLogic.C_RUN;
        });
        h.runAtTickTime(40, () -> {
            h.assertTrue(r.logic.faultCode() == RobotLogic.F_REACH, "fault " + r.logic.faultCode());
            int st = iw(cab, 8);
            h.assertTrue((st & RobotLogic.S_FAULT) != 0 && st >> 8 == RobotLogic.F_REACH && (st & RobotLogic.S_RUNNING) == 0, "status word " + st);
            h.assertTrue(count(a, Items.IRON_INGOT) == 10 && !r.logic.moving(), "something moved");
            // taught closer: the fault stays until the reset bit
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(o.offset(2, 0, 4), UP);
            level.setBlock(o.offset(2, 0, 4), Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
            ((ChestBlockEntity) level.getBlockEntity(o.offset(2, 0, 4))).setItem(0, new ItemStack(Items.IRON_INGOT, 3));
            r.setConfig(c.save());
        });
        h.runAtTickTime(60, () -> {
            h.assertTrue(r.logic.faultCode() == RobotLogic.F_REACH, "the fault is latched");
            cab.plc.qw[8] = RobotLogic.C_RUN | RobotLogic.C_RESET;
        });
        h.runAtTickTime(64, () -> cab.plc.qw[8] = RobotLogic.C_RUN);
        h.runAtTickTime(150, () -> {
            h.assertTrue(r.logic.faultCode() == 0 && count(b, Items.IRON_INGOT) == 3, "after the reset: fault " + r.logic.faultCode() + ", " + count(b, Items.IRON_INGOT) + " in B");
            h.succeed();
        });
    }

    /** No FE, no move (fault code 3 shows); the arm runs by itself once the cable brings energy. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void noEnergyNoMove(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, o, null) != null, "no energy capability");
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 0, pick(1, "", 0), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(80, () -> {
            h.assertTrue(r.energy() == 0 && count(a, Items.IRON_INGOT) == 5 && count(b, Items.IRON_INGOT) == 0 && !r.logic.moving(), "it moved without energy");
            h.assertTrue(r.logic.faultCode() == RobotLogic.F_NO_ENERGY, "fault code " + r.logic.faultCode());
            h.assertTrue(r.energyIn.receiveEnergy(RobotBlockEntity.CAPACITY, false) == RobotBlockEntity.CAPACITY, "the buffer does not take FE");
        });
        h.runAtTickTime(160, () -> {
            h.assertTrue(count(b, Items.IRON_INGOT) == 5 && r.logic.faultCode() == 0, "did not resume: " + count(b, Items.IRON_INGOT));
            h.succeed();
        });
    }

    /** Drives and robots share the NET card: device numbers pick the slots, and the words of one never touch the other. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void netCardServesADriveAndARobot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        var cab = rack(level, o);
        BlockPos dp = o.offset(2, 0, 2), rp = o.offset(5, 0, 2);
        level.setBlock(dp, Automation.DRIVE.get().defaultBlockState(), Block.UPDATE_ALL);
        var drive = (DriveBlockEntity) level.getBlockEntity(dp);
        var r = robot(level, rp);
        var a = chest(level, rp.offset(-2, 0, 2));
        var b = chest(level, rp.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        power(h, r, 260);
        for (int t = 1; t < 260; t += 40) h.runAtTickTime(t, () -> drive.energyIn.receiveEnergy(DriveBlockEntity.CAPACITY, false));
        h.runAtTickTime(4, () -> {
            var dc = drive.cfg.copy();
            dc.address = 0;   // auto: the first by position takes slot 1
            dc.presets[8] = 128;
            drive.setConfig(dc.save());
            var c = r.cfg.copy();
            c.address = 0;    // auto: the next free slot
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            program(c, 0, pick(1, "", 0), place(2), end());
            r.setConfig(c.save());
            cab.plc.start(false);
        });
        h.runAtTickTime(10, () -> {
            h.assertTrue(drive.networked() && r.networked(), "both devices must be on the card: drive " + drive.networked() + " robot " + r.networked());
            cab.plc.qw[8] = 1 | 8 << 4;   // slot 1 = the drive (first by position): run at preset 8
            cab.plc.qw[10] = 0;           // slot 2 = the robot: not running
        });
        h.runAtTickTime(80, () -> {
            h.assertTrue(Math.abs(drive.logic.actual - 128) < 0.5f, "drive speed " + drive.logic.actual);
            h.assertTrue(iw(cab, 9) == 128, "drive speed word " + iw(cab, 9));
            h.assertTrue(count(b, Items.IRON_INGOT) == 0 && !r.isRunning(), "the drive's words ran the robot");
            cab.plc.qw[10] = RobotLogic.C_RUN;   // slot 2 words: %QW10 control, %QW11 override
        });
        h.runAtTickTime(180, () -> {
            h.assertTrue(count(b, Items.IRON_INGOT) == 4, "robot did not run from slot 2: " + count(b, Items.IRON_INGOT));
            h.assertTrue(Math.abs(drive.logic.actual - 128) < 0.5f, "the robot's run bit stopped the drive: " + drive.logic.actual);
            h.assertTrue((iw(cab, 11) & RobotLogic.S_DONE) != 0 && iw(cab, 12) == 0 && iw(cab, 13) == 0, "robot words %IW11.. " + iw(cab, 11) + " " + iw(cab, 12) + " " + iw(cab, 13));
            h.assertTrue(iw(cab, 8) == drive.statusWord(), "drive status word moved");
            cab.plc.qw[8] = 0;
            cab.plc.qw[10] = 0;
            h.succeed();
        });
    }

    /** The large RA-12 reaches 6 blocks (2 down to 5 up) where the RA-6 faults, costs 3 times the FE per move and is slower. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void largeRobotReachesSixBlocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        level.setBlock(o, Automation.ROBOT_ARM_LARGE.get().defaultBlockState(), Block.UPDATE_ALL);
        var r = (RobotBlockEntity) level.getBlockEntity(o);
        var a = chest(level, o.offset(-5, 0, 3));   // 5.8 blocks away
        var b = chest(level, o.offset(4, 2, 4));    // 5.7 blocks away, 2 up
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        h.assertTrue(r.model() == com.jambonbeurre78.automation.robot.RobotModel.RA_12, "model");
        h.assertTrue(!RobotConfig.inReach(o, a.getBlockPos()) && !RobotConfig.inReach(o, b.getBlockPos()), "the RA-6 would not reach");
        h.runAtTickTime(1, () -> r.energyIn.receiveEnergy(RobotBlockEntity.CAPACITY, false));
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            c.moveTicks = 20;
            program(c, 0, pick(1, "", 0), place(2), end());
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(30, () -> h.assertTrue(count(b, Items.IRON_INGOT) == 0 && r.logic.faultCode() == 0, "a move of the large robot takes 30 ticks, not 20: fault " + r.logic.faultCode()));
        h.runAtTickTime(250, () -> {
            h.assertTrue(r.logic.faultCode() == 0, "fault " + r.logic.faultCode());
            h.assertTrue(count(b, Items.IRON_INGOT) == 5, "chest B has " + count(b, Items.IRON_INGOT));
            h.assertTrue(r.energy() == RobotBlockEntity.CAPACITY - 2 * 3 * com.jambonbeurre78.automation.Config.robotFe(), "3 times the FE per move: " + r.energy());
            // a point beyond 6 blocks still faults
            var c = r.cfg.copy();
            c.points[2] = new RobotConfig.Point(o.offset(7, 0, 0), UP);
            r.setConfig(c.save());
            h.assertTrue(r.model().inReach(o, o.offset(6, 0, 0)) && !r.model().inReach(o, o.offset(7, 0, 0)) && !r.model().inReach(o, o.offset(0, 6, 0)), "limits");
            h.succeed();
        });
    }

    /** A robot and a drive placed like a player does (the item used on the floor) join the network, show in NX Studio and the drive finds the motor next to it. */
    @GameTest(template = "empty", timeoutTicks = 120)
    public static void handPlacedRobotAndDriveAreSeen(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 1));
        var cab = rack(level, o);
        BlockPos lp = o.offset(8, 0, 2), rp = o.offset(5, 0, 2), dp = o.offset(2, 0, 2), motor = o.offset(2, 0, 3);
        level.setBlock(lp, Automation.LAPTOP.get().defaultBlockState(), Block.UPDATE_ALL);
        var lap = (com.jambonbeurre78.automation.station.LaptopBlockEntity) level.getBlockEntity(lp);
        for (BlockPos f : new BlockPos[]{rp, dp, motor}) level.setBlock(f.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(motor, Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        com.jambonbeurre78.automation.compat.MdgMotors.testMotor = p -> p.equals(motor);
        var set = new java.util.ArrayList<String>();
        com.jambonbeurre78.automation.compat.MdgMotors.testSet = (p, rpm) -> set.add(p.toShortString() + "=" + rpm);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        h.runAtTickTime(2, () -> {
            for (var e : java.util.List.of(new Object[]{Automation.ROBOT_ARM_ITEM.get(), rp}, new Object[]{Automation.DRIVE_ITEM.get(), dp})) {
                var stack = new ItemStack((net.minecraft.world.item.Item) e[0]);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockPos at = ((BlockPos) e[1]).below();
                var r = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false)));
                h.assertTrue(r.consumesAction(), "the item was not placed: " + r);
            }
            h.assertTrue(level.getBlockEntity(rp) instanceof RobotBlockEntity && level.getBlockEntity(dp) instanceof DriveBlockEntity, "blocks not placed");
            cab.plc.start(false);
        });
        h.runAtTickTime(40, () -> {
            var robot = (RobotBlockEntity) level.getBlockEntity(rp);
            var drive = (DriveBlockEntity) level.getBlockEntity(dp);
            var online = lap.getUpdateTag(level.registryAccess()).getCompound("Online");
            h.assertTrue(online.getList("Robots", 10).size() == 1, "the robot is not listed in NX Studio: grid " + (robot.grid() == null ? "none" : String.valueOf(robot.grid().size())) + " online keys " + online.getAllKeys());
            h.assertTrue(online.getList("Drives", 10).size() == 1, "the drive is not listed in NX Studio");
            h.assertTrue(drive.hasMotor(), "the drive does not see the motor next to it");
            h.assertTrue(robot.networked() && drive.networked(), "the NET card does not serve the hand placed devices");
            // breaking the drive does not leave the motor turning at its last speed
            set.clear();
            drive.setConfig(drive.cfg.save());
            level.destroyBlock(dp, false);
            h.assertTrue(set.contains(motor.toShortString() + "=0"), "the motor keeps its speed after the drive is broken: " + set);
        });
        h.runAtTickTime(60, () -> {
            com.jambonbeurre78.automation.compat.MdgMotors.testMotor = null;
            com.jambonbeurre78.automation.compat.MdgMotors.testSet = null;
            h.succeed();
        });
    }

    /** The teach pendant: select a robot, sneak + use on faces stores P1, P2... (inventory face or ground), far blocks are refused. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void pendantTeachesPoints(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var c1 = chest(level, o.offset(-2, 0, 2));
        BlockPos floor = o.offset(2, -1, 1);
        level.setBlock(floor, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos far = o.offset(6, 0, 0);
        level.setBlock(far, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pendant = new ItemStack(Automation.TEACH_PENDANT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, pendant);
        h.runAtTickTime(2, () -> {
            player.setShiftKeyDown(true);
            var item = (TeachPendantItem) pendant.getItem();
            // nothing selected yet: no point is stored
            item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(c1.getBlockPos()), Direction.UP, c1.getBlockPos(), false)));
            h.assertTrue(r.cfg.points[0] == null, "taught without a selection");
            TeachPendantItem.touchRobot(pendant, level, o, player);
            item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(c1.getBlockPos()), Direction.UP, c1.getBlockPos(), false)));
            item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false)));
            item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(far), Direction.UP, far, false)));
            var p1 = r.cfg.points[0];
            h.assertTrue(p1 != null && p1.pos().equals(c1.getBlockPos()) && p1.side() == UP, "P1 " + p1);
            var p2 = r.cfg.points[1];
            h.assertTrue(p2 != null && p2.pos().equals(floor.above()) && p2.side() == RobotConfig.GROUND, "P2 (ground in front of the floor) " + p2);
            h.assertTrue(r.cfg.points[2] == null, "the far chest was stored: " + r.cfg.points[2]);
            // a second right click on the selected robot toggles run / stop (the keypad)
            player.setShiftKeyDown(false);
            TeachPendantItem.touchRobot(pendant, level, o, player);
            h.assertTrue(r.keyRun, "the pendant does not start the selected robot");
            r.keyRun = false;
            h.succeed();
        });
    }

    /** The default program (pick P1, place P2, repeat) runs when no program is written; the sides of a furnace are respected. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void defaultProgramLoops(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.COBBLESTONE, 64));
        a.setItem(1, new ItemStack(Items.COBBLESTONE, 64));
        power(h, r, 200);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.moveTicks = 6;
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP);
            r.setConfig(c.save());
            h.assertTrue(r.cfg.program.isEmpty(0), "a program was set");
            r.keyRun = true;
        });
        h.runAtTickTime(170, () -> {
            h.assertTrue(count(b, Items.COBBLESTONE) == 128 && count(a, Items.COBBLESTONE) == 0, "two stacks moved: " + count(b, Items.COBBLESTONE));
            h.assertTrue(r.logic.waiting && r.logic.faultCode() == 0, "waiting for more items, not faulted");
            h.assertTrue(r.logic.pc == 0, "pc " + r.logic.pc);
            r.keyRun = false;
            h.succeed();
        });
    }

    private static double[] pose(RobotBlockEntity r, int n) {
        double[] out = new double[9];
        com.jambonbeurre78.automation.robot.RobotKinematics.forward(r.joints(n), r.model().scale, out);
        return out;
    }

    /** Pick from the east side of a chest (the tool comes in horizontally) and place on the top of another one (the tool comes from above, rolled by 90). */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void robotPicksFromAChestSideAndPlacesOnTop(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.IRON_INGOT, 12));
        power(h, r, 260);
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            c.points[0] = new RobotConfig.Point(a.getBlockPos(), Direction.EAST.get3DDataValue(), 0);
            c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP, 90);
            program(c, 0, pick(1, "", 5), place(2), end());
            r.setConfig(c.save());
            h.assertTrue(r.cfg.points[1].roll() == 90 && r.cfg.points[0].roll() == 0, "roll kept by the config");
            // the side point arrives horizontally (towards -x, into the east face), the top point from above
            double[] side = pose(r, 1), top = pose(r, 2);
            h.assertTrue(Math.abs(side[4]) < 0.01 && side[3] < -0.99, "side approach: tool " + side[3] + "," + side[4] + "," + side[5]);
            h.assertTrue(top[4] < -0.99, "top approach: tool y " + top[4]);
            h.assertTrue(Math.abs(side[0] - (-1.5)) < 0.02 && Math.abs(side[2] - 2.0) < 0.02, "fingertip on the east face: " + side[0] + "," + side[2]);
            // roll 90 on a top face opens the jaws along the arm instead of across it
            double rl = Math.hypot(top[0], top[2]);
            h.assertTrue(Math.abs(top[6] * top[0] / rl + top[8] * top[2] / rl) > 0.99, "rolled jaws: " + top[6] + "," + top[7] + "," + top[8]);
            r.keyRun = true;
        });
        h.runAtTickTime(200, () -> {
            h.assertTrue(count(b, Items.IRON_INGOT) == 5 && count(a, Items.IRON_INGOT) == 7, "moved: " + count(b, Items.IRON_INGOT) + " / " + count(a, Items.IRON_INGOT));
            h.assertTrue(r.logic.faultCode() == 0 && r.heldCount() == 0, "fault " + r.logic.faultCode());
            // the synced move carries six joints per end
            var tag = r.getUpdateTag(level.registryAccess());
            h.assertTrue(tag.getList("TQ", 5).size() == 6 && tag.getList("FQ", 5).size() == 6, "joint data synced");
            h.succeed();
        });
    }

    /** A robot saved by an older version (points with no roll key, no joint data) loads, keeps its program and still works. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void oldSavedProgramsLoad(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        var r = robot(level, o);
        var a = chest(level, o.offset(-2, 0, 2));
        var b = chest(level, o.offset(2, 0, 2));
        a.setItem(0, new ItemStack(Items.GOLD_INGOT, 9));
        var c = new RobotConfig();
        c.points[0] = new RobotConfig.Point(a.getBlockPos(), UP, 180);
        c.points[1] = new RobotConfig.Point(b.getBlockPos(), UP, 270);
        program(c, 0, pick(1, "minecraft:gold_ingot", 4), place(2), end());
        var cfg = c.save();
        for (var e : cfg.getList("Points", 10)) ((net.minecraft.nbt.CompoundTag) e).remove("R");   // what 0.31 wrote
        var be = new net.minecraft.nbt.CompoundTag();
        be.put("Cfg", cfg);
        be.putInt("Energy", 5000);
        r.loadWithComponents(be, level.registryAccess());
        h.assertTrue(r.cfg.points[0].roll() == 0 && r.cfg.points[1].roll() == 0 && r.cfg.points[0].side() == UP, "old points default to roll 0");
        h.assertTrue(r.cfg.program.steps[0][0].filter.equals("minecraft:gold_ingot") && r.cfg.program.steps[0][1].op == Op.PLACE, "old program kept");
        h.runAtTickTime(2, () -> r.keyRun = true);
        h.runAtTickTime(150, () -> {
            h.assertTrue(count(b, Items.GOLD_INGOT) == 4 && r.logic.faultCode() == 0, "old program ran: " + count(b, Items.GOLD_INGOT));
            h.succeed();
        });
    }
}
