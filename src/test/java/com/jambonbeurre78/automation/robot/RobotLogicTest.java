package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import com.jambonbeurre78.automation.robot.RobotProgram.Step;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The robot program interpreter: steps, jumps, waits, filters, faults, with a fake world. */
class RobotLogicTest {
    /** A world that logs the transfers and answers as told. */
    static final class FakeEnv implements RobotLogic.Env {
        final List<String> log = new ArrayList<>();
        int energy = 1000, checkResult = 0, moveFe = 10;
        RobotLogic.Result pickResult = RobotLogic.Result.OK, placeResult = RobotLogic.Result.OK;
        boolean held;

        @Override public int check(int point) { return checkResult; }

        @Override
        public boolean takeEnergy() {
            if (energy < moveFe) return false;
            energy -= moveFe;
            return true;
        }

        @Override
        public RobotLogic.Result pick(int point, String filter, int count) {
            log.add("pick P" + point + " [" + filter + "] x" + count + " -> " + pickResult);
            if (pickResult == RobotLogic.Result.OK) held = true;
            return pickResult;
        }

        @Override
        public RobotLogic.Result place(int point) {
            log.add("place P" + point + " -> " + placeResult);
            if (placeResult == RobotLogic.Result.OK) held = false;
            return placeResult;
        }

        @Override public boolean holding() { return held; }
    }

    private static Step[] prog(Step... s) {
        Step[] p = new Step[RobotProgram.STEPS];
        for (int i = 0; i < p.length; i++) p[i] = i < s.length ? s[i] : new Step();
        return p;
    }

    private static Step pick(int pt, String f, int n) { return new Step(Op.PICK, pt, f, n); }

    private static Step place(int pt) { return new Step(Op.PLACE, pt, "", 0); }

    private static void run(RobotLogic l, FakeEnv e, Step[] p, int ticks, boolean run, int inputs) {
        for (int i = 0; i < ticks; i++) l.tick(run, false, false, false, 0, inputs, p, 20, 100, e);
    }

    @Test
    void pickSkipSkipsThePlaceWhenNothingMatches() {
        Step[] p = prog(new Step(Op.PICK_SKIP, 1, "ore", 4), place(2), new Step(Op.JUMP, 1, "", 0), pick(1, "", 0), place(3), new Step(Op.END, 0, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        e.pickResult = RobotLogic.Result.WAIT;
        run(l, e, p, 80, true, 0);
        assertEquals("pick P1 [ore] x4 -> WAIT", e.log.get(0));
        assertTrue(e.log.get(1).startsWith("pick P1 [] x0"), e.log.toString());   // the place and the jump were skipped
        assertFalse(e.log.stream().anyMatch(x -> x.startsWith("place P2")), e.log.toString());
        // with a match it behaves as a pick
        l = new RobotLogic();
        e = new FakeEnv();
        run(l, e, p, 80, true, 0);
        assertTrue(e.log.get(1).startsWith("place P2"), e.log.toString());
    }

    @Test
    void defaultProgramPicksP1PlacesP2AndRepeats() {
        Step[] d = new RobotProgram().effective(0);
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        run(l, e, d, 200, true, 0);
        assertTrue(e.log.size() >= 4, e.log.toString());
        assertEquals("pick P1 [] x0 -> OK", e.log.get(0));
        assertEquals("place P2 -> OK", e.log.get(1));
        assertEquals("pick P1 [] x0 -> OK", e.log.get(2));
    }

    @Test
    void aProgramWithStepsIsNotTheDefaultOne() {
        RobotProgram rp = new RobotProgram();
        rp.steps[1][0] = place(5);
        assertEquals(Op.PLACE, rp.effective(1)[0].op);
        assertEquals(Op.PICK, rp.effective(0)[0].op);
        assertEquals(null, rp.effective(4));
    }

    @Test
    void aMoveTakesTheConfiguredTimeScaledByTheOverride() {
        assertEquals(20, RobotLogic.moveDuration(20, 100));
        assertEquals(10, RobotLogic.moveDuration(20, 200));
        assertEquals(40, RobotLogic.moveDuration(20, 50));
        assertEquals(2, RobotLogic.moveDuration(4, 300));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] p = prog(pick(1, "", 0), new Step(Op.END, 0, "", 0));
        // tick 1 starts the move, the transfer happens when the 20 ticks are over
        run(l, e, p, 20, true, 0);
        assertTrue(e.log.isEmpty(), "too early: " + e.log);
        assertTrue(l.moving());
        run(l, e, p, 1, true, 0);
        assertEquals(1, e.log.size());
        assertEquals(10, 1000 - e.energy, "one move costs its FE");
    }

    @Test
    void jumpsWaitsAndEnd() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] p = prog(new Step(Op.WAIT_TICKS, 5, "", 0), pick(2, "", 1), new Step(Op.JUMP, 1, "", 0));
        run(l, e, p, 4, true, 0);
        assertTrue(l.waiting && l.pc == 0, "waiting 5 ticks");
        run(l, e, p, 2, true, 0);
        assertEquals(1, l.pc, "wait over");
        run(l, e, p, 22, true, 0);
        assertEquals(1, e.log.size());
        run(l, e, p, 1, true, 0);          // jump
        assertEquals(0, l.pc);
        // END stops, the run bit restarts it
        RobotLogic l2 = new RobotLogic();
        Step[] q = prog(pick(1, "", 0), new Step(Op.END, 0, "", 0));
        run(l2, e, q, 60, true, 0);
        assertTrue(l2.atEnd && l2.stepWord() == 0);
        int n = e.log.size();
        run(l2, e, q, 60, true, 0);
        assertEquals(n, e.log.size(), "ended: nothing more");
        run(l2, e, q, 1, false, 0);
        e.held = false;                    // (an item still held would be placed first: see itemKeptThroughHome...)
        run(l2, e, q, 60, true, 0);
        assertEquals(n + 1, e.log.size(), "run edge restarts the program");
    }

    @Test
    void waitInputHoldsUntilTheBitIsOn() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] p = prog(new Step(Op.WAIT_INPUT, 2, "", 0), pick(1, "", 0), new Step(Op.END, 0, "", 0));
        run(l, e, p, 30, true, 0b0001);
        assertTrue(l.waiting && l.pc == 0 && e.log.isEmpty(), "input 1 is not input 2");
        run(l, e, p, 30, true, 0b0010);
        assertEquals(1, e.log.size());
        assertEquals(0b0010, RobotLogic.inputs(0b0010 << RobotLogic.INPUT_SHIFT));
    }

    @Test
    void anEmptySourceWaitsAndRetriesWithoutAFault() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        e.pickResult = RobotLogic.Result.WAIT;
        Step[] p = prog(pick(1, "minecraft:coal", 3), place(2), new Step(Op.END, 0, "", 0));
        run(l, e, p, 20 + 1 + 3 * RobotLogic.RETRY_TICKS, true, 0);
        assertTrue(e.log.size() >= 3, e.log.toString());
        assertEquals(RobotLogic.F_NONE, l.faultCode());
        assertTrue(l.waiting);
        assertEquals(0, l.pc);
        e.pickResult = RobotLogic.Result.OK;
        run(l, e, p, RobotLogic.RETRY_TICKS + 1, true, 0);
        assertEquals(1, l.pc, "the pick worked once ingots were there");
        assertFalse(l.waiting);
    }

    @Test
    void faults() {
        // a point that was never taught
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        e.checkResult = RobotLogic.F_NOT_TAUGHT;
        Step[] p = new RobotProgram().effective(0);
        run(l, e, p, 5, true, 0);
        assertEquals(RobotLogic.F_NOT_TAUGHT, l.faultCode());
        assertTrue((l.status(false, false, true) & RobotLogic.S_FAULT) != 0);
        assertEquals(RobotLogic.F_NOT_TAUGHT, l.status(false, false, true) >> 8);
        // out of reach: latched until reset, then the step is tried again
        e.checkResult = RobotLogic.F_REACH;
        l.tick(false, true, false, false, 0, 0, p, 20, 100, e);
        assertEquals(RobotLogic.F_NONE, l.faultCode());
        run(l, e, p, 3, true, 0);
        assertEquals(RobotLogic.F_REACH, l.faultCode());
        e.checkResult = 0;
        run(l, e, p, 30, true, 0);
        assertEquals(RobotLogic.F_REACH, l.faultCode(), "latched");
        l.tick(true, true, false, false, 0, 0, p, 20, 100, e);
        run(l, e, p, 45, true, 0);
        assertEquals(RobotLogic.F_NONE, l.faultCode());
        assertFalse(e.log.isEmpty());
        // inventory missing, gripper empty, gripper full
        for (var c : new Object[][]{{RobotLogic.Result.NO_INVENTORY, RobotLogic.F_NO_INVENTORY}, {RobotLogic.Result.HOLDING, RobotLogic.F_HOLDING}}) {
            RobotLogic l2 = new RobotLogic();
            FakeEnv e2 = new FakeEnv();
            e2.pickResult = (RobotLogic.Result) c[0];
            run(l2, e2, p, 30, true, 0);
            assertEquals(c[1], l2.faultCode());
        }
        RobotLogic l3 = new RobotLogic();
        FakeEnv e3 = new FakeEnv();
        e3.placeResult = RobotLogic.Result.NOT_HOLDING;
        run(l3, e3, p, 60, true, 0);
        assertEquals(RobotLogic.F_NOT_HOLDING, l3.faultCode());
        // a jump out of the program
        RobotLogic l4 = new RobotLogic();
        Step[] bad = prog(new Step(Op.JUMP, 1, "", 0));
        bad[0].arg = 99;
        run(l4, new FakeEnv(), bad, 3, true, 0);
        assertEquals(RobotLogic.F_BAD_PROGRAM, l4.faultCode());
        // no such program number
        RobotLogic l5 = new RobotLogic();
        run(l5, new FakeEnv(), null, 3, true, 0);
        assertEquals(RobotLogic.F_BAD_PROGRAM, l5.faultCode());
    }

    @Test
    void noEnergyMeansNoMoveAndItResumesByItself() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        e.energy = 5;
        Step[] p = new RobotProgram().effective(0);
        run(l, e, p, 100, true, 0);
        assertTrue(e.log.isEmpty() && !l.moving(), "no move without energy");
        assertEquals(RobotLogic.F_NO_ENERGY, l.faultCode());
        assertEquals(RobotLogic.F_NO_ENERGY, l.status(false, false, true) >> 8);
        e.energy = 100;
        run(l, e, p, 25, true, 0);
        assertEquals(RobotLogic.F_NONE, l.faultCode());
        assertFalse(e.log.isEmpty());
    }

    @Test
    void stopLetsTheMoveFinishThenHolds() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] p = new RobotProgram().effective(0);
        run(l, e, p, 5, true, 0);
        assertTrue(l.moving());
        run(l, e, p, 100, false, 0);
        assertEquals(1, e.log.size(), "the move in progress finished");
        run(l, e, p, 100, false, 0);
        assertEquals(1, e.log.size(), "then nothing");
    }

    @Test
    void singleStepRunsOneMove() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] p = new RobotProgram().effective(0);
        l.tick(false, false, true, false, 0, 0, p, 20, 100, e);
        for (int i = 0; i < 60; i++) l.tick(false, false, false, false, 0, 0, p, 20, 100, e);
        assertEquals(1, e.log.size());
        assertEquals(1, l.pc);
        l.tick(false, false, true, false, 0, 0, p, 20, 100, e);
        for (int i = 0; i < 60; i++) l.tick(false, false, false, false, 0, 0, p, 20, 100, e);
        assertEquals(2, e.log.size());
    }

    @Test
    void changingTheProgramRestartsIt() {
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        Step[] a = prog(pick(1, "", 0), pick(1, "x", 0), new Step(Op.END, 0, "", 0));
        Step[] b = prog(pick(3, "", 0), new Step(Op.END, 0, "", 0));
        run(l, e, a, 25, true, 0);
        assertEquals(1, l.pc);
        e.pickResult = RobotLogic.Result.OK;
        for (int i = 0; i < 50; i++) l.tick(true, false, false, false, 1, 0, b, 20, 100, e);
        assertEquals("pick P3 [] x0 -> OK", e.log.get(e.log.size() - 1));
    }

    @Test
    void statusAndControlWords() {
        RobotLogic l = new RobotLogic();
        assertEquals(RobotLogic.S_READY, l.status(false, false, false));
        assertEquals(RobotLogic.S_READY | RobotLogic.S_HOLDING | RobotLogic.S_NET, l.status(true, true, false));
        assertEquals(RobotLogic.S_READY | RobotLogic.S_RUNNING, l.status(false, false, true));
        assertEquals(1 | 2 << 4, RobotLogic.C_RUN | 2 << 4);
        assertEquals(2, RobotLogic.program(1 | 2 << 4));
        assertEquals(0, RobotLogic.program(0x100 | 0xF000));
        assertEquals(0xF, RobotLogic.inputs(0xF000));
        assertEquals(1, l.stepWord());
    }

    @Test
    void itemFilters() {
        java.util.function.Predicate<String> tags = t -> t.equals("c:ores");
        assertTrue(ItemFilter.matches("", "minecraft:stone", tags));
        assertTrue(ItemFilter.matches("minecraft:iron_ore", "minecraft:iron_ore", tags));
        assertTrue(ItemFilter.matches("iron_ore", "minecraft:iron_ore", tags));
        assertTrue(ItemFilter.matches(" Minecraft:Iron_Ore ", "minecraft:iron_ore", tags));
        assertFalse(ItemFilter.matches("minecraft:iron_ore", "minecraft:gold_ore", tags));
        assertFalse(ItemFilter.matches("iron_ore", "create:iron_ore", tags));
        assertTrue(ItemFilter.matches("#c:ores", "anything:x", tags));
        assertFalse(ItemFilter.matches("#c:gems", "anything:x", tags));
        assertTrue(ItemFilter.matches("create:*", "create:andesite_alloy", tags));
        assertFalse(ItemFilter.matches("create:*", "createx:y", tags));
    }

    @Test
    void reachIsThreeBlocksAroundAndOneDownThreeUp() {
        BlockPos b = new BlockPos(10, 64, 10);
        assertTrue(RobotConfig.inReach(b, b.offset(3, 0, 0)));
        assertTrue(RobotConfig.inReach(b, b.offset(2, 3, 2)));
        assertTrue(RobotConfig.inReach(b, b.offset(-2, -1, 2)));
        assertFalse(RobotConfig.inReach(b, b.offset(3, 0, 1)), "sqrt(10) > 3");
        assertFalse(RobotConfig.inReach(b, b.offset(4, 0, 0)));
        assertFalse(RobotConfig.inReach(b, b.offset(1, 4, 0)));
        assertFalse(RobotConfig.inReach(b, b.offset(1, -2, 0)));
        assertFalse(RobotConfig.inReach(b, b), "the base itself");
        assertTrue(RobotConfig.inReach(b, b.above()), "the cell above the base");
    }

    @Test
    void configAndProgramsSurviveNbt() {
        RobotConfig c = new RobotConfig();
        c.name = "Robot A";
        c.address = 3;
        c.moveTicks = 12;
        c.overridePct = 150;
        c.control = RobotConfig.CTRL_KEYPAD;
        c.points[0] = new RobotConfig.Point(new BlockPos(1, 2, 3), 1);
        c.points[4] = new RobotConfig.Point(new BlockPos(-5, 70, 9), RobotConfig.GROUND);
        c.program.steps[2][0] = pick(1, "#c:ores", 5);
        c.program.steps[2][1] = new Step(Op.WAIT_TICKS, 40, "", 0);
        c.program.steps[2][15] = new Step(Op.JUMP, 1, "", 0);
        RobotConfig d = new RobotConfig();
        d.load(c.save());
        assertEquals("Robot A", d.name);
        assertEquals(3, d.address);
        assertEquals(12, d.moveTicks);
        assertEquals(150, d.overridePct);
        assertEquals(RobotConfig.CTRL_KEYPAD, d.control);
        assertEquals(new BlockPos(1, 2, 3), d.points[0].pos());
        assertEquals(1, d.points[0].side());
        assertEquals(null, d.points[1]);
        assertEquals(RobotConfig.GROUND, d.points[4].side());
        assertEquals(Op.PICK, d.program.steps[2][0].op);
        assertEquals("#c:ores", d.program.steps[2][0].filter);
        assertEquals(5, d.program.steps[2][0].count);
        assertEquals(40, d.program.steps[2][1].arg);
        assertEquals(Op.JUMP, d.program.steps[2][15].op);
        assertTrue(d.program.isEmpty(0) && !d.program.isEmpty(2));
    }

    @Test
    void invalidValuesAreClamped() {
        RobotConfig c = new RobotConfig();
        c.moveTicks = 9999;
        c.overridePct = 0;
        c.address = 77;
        c.program.steps[0][0] = new Step(Op.PICK, 99, "x".repeat(200), 500);
        c.program.steps[0][1] = new Step(Op.PLACE, -3, "junk", 4);
        c.points[2] = new RobotConfig.Point(BlockPos.ZERO, 42);
        c.clamp();
        assertEquals(200, c.moveTicks);
        assertEquals(10, c.overridePct);
        assertEquals(RobotConfig.MAX_ADDRESS, c.address);
        assertEquals(8, c.program.steps[0][0].arg);
        assertEquals(RobotProgram.MAX_FILTER, c.program.steps[0][0].filter.length());
        assertEquals(64, c.program.steps[0][0].count);
        assertEquals(1, c.program.steps[0][1].arg);
        assertEquals("", c.program.steps[0][1].filter);
        assertEquals(RobotConfig.GROUND, c.points[2].side());
    }

    private static void tick(RobotLogic l, FakeEnv e, Step[] p, int ticks, boolean run, boolean home) {
        for (int i = 0; i < ticks; i++) l.tick(run, false, false, home, 0, 0, p, 20, 100, e);
    }

    /** A stop in the middle of a program, then a restart: the arm goes through HOME (a move), the program starts at step 1, READY comes back after. */
    @Test
    void restartAfterAStopGoesThroughHome() {
        Step[] p = prog(pick(1, "", 0), place(2), pick(1, "", 0), place(2), new Step(Op.END, 0, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        tick(l, e, p, 1, true, false);
        assertTrue(l.homed, "never moved: already at home");
        assertEquals(1, l.stepWord() - 0);
        tick(l, e, p, 50, true, false);   // pick, place done, now on step 3
        assertTrue(l.pc >= 2, "pc " + l.pc);
        tick(l, e, p, 1, false, false);   // stop
        tick(l, e, p, 30, false, false);  // the move in progress ends
        assertFalse(l.homed);
        assertEquals(0, l.status(false, false, false) & RobotLogic.S_HOMED);
        int moves = e.log.size();
        e.held = false;
        tick(l, e, p, 1, true, false);    // restart: a homing move starts
        assertTrue(l.homing && l.moving());
        assertEquals(0, l.target);
        assertEquals(0, l.status(false, false, true) & RobotLogic.S_READY, "not ready while homing");
        tick(l, e, p, 25, true, false);
        assertFalse(l.homing);
        assertTrue(l.homed);
        assertEquals(RobotLogic.S_HOMED, l.status(false, false, true) & RobotLogic.S_HOMED);
        assertEquals(RobotLogic.S_READY, l.status(false, false, true) & RobotLogic.S_READY);
        assertEquals(moves, e.log.size(), "homing makes no transfer");
        tick(l, e, p, 1, true, false);
        assertEquals(1, l.target, "the program restarts at step 1: pick P1");
        assertEquals(0, l.pc);
    }

    /** The HOME command homes an arm that is not running and resets its program. */
    @Test
    void homeCommandWhileStopped() {
        Step[] p = prog(pick(1, "", 0), place(2), new Step(Op.END, 0, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        tick(l, e, p, 30, true, false);
        tick(l, e, p, 1, false, false);
        assertFalse(l.homed);
        tick(l, e, p, 30, false, false);
        tick(l, e, p, 1, false, true);
        assertTrue(l.homing);
        tick(l, e, p, 25, false, true);
        assertTrue(l.homed);
        assertEquals(0, l.pc);
        assertEquals(0, l.target);
        assertFalse(l.atEnd);
    }

    /** The HOME step is a plain move home, the program goes on after it. */
    @Test
    void homeStep() {
        Step[] p = prog(pick(1, "", 0), new Step(Op.HOME, 0, "", 0), place(2), new Step(Op.END, 0, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        int seenHome = 0;
        for (int i = 0; i < 100; i++) {
            l.tick(true, false, false, false, 0, 0, p, 20, 100, e);
            if (l.target == 0 && l.moving() && l.pc == 1) seenHome++;
        }
        assertTrue(seenHome > 0, "moved home");
        assertEquals(List.of("pick P1 [] x0 -> OK", "place P2 -> OK"), e.log);
        assertTrue(l.atEnd);
    }

    /** A fault reset also leads to a homing on the next start. */
    @Test
    void faultResetThenStartHomes() {
        Step[] p = prog(pick(1, "", 0), place(2), new Step(Op.END, 0, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        tick(l, e, p, 21, true, false);
        e.pickResult = RobotLogic.Result.NO_INVENTORY;
        e.checkResult = 0;
        tick(l, e, p, 10, true, false);
        l.tick(true, true, false, false, 0, 0, p, 20, 100, e);
        assertFalse(l.homed);
        e.pickResult = RobotLogic.Result.OK;
        tick(l, e, p, 1, true, false);
        assertTrue(l.homing || l.homed);
    }

    /** An item kept through HOME is placed first: the PICK steps are skipped until the next PLACE has put it down. */
    @Test
    void itemKeptThroughHomeIsPlacedBeforeThePickRepeats() {
        Step[] p = prog(pick(1, "", 0), place(2), new Step(Op.JUMP, 1, "", 0));
        RobotLogic l = new RobotLogic();
        FakeEnv e = new FakeEnv();
        tick(l, e, p, 30, true, false);       // picked, on the way to P2
        tick(l, e, p, 1, false, false);
        tick(l, e, p, 30, false, false);      // stopped; the place has been done or is waiting
        e.held = true;                        // as if the gripper still held something
        tick(l, e, p, 1, true, false);
        tick(l, e, p, 60, true, false);
        assertTrue(e.log.stream().anyMatch(x -> x.startsWith("place P2")), e.log.toString());
        assertFalse(l.faultCode() != 0, "no 'gripper full' fault: " + l.faultCode());
    }
}
