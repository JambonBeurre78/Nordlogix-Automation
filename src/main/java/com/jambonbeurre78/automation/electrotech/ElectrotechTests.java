package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.Solver;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.commands.arguments.EntityAnchorArgument;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.jambonbeurre78.automation.electrotech.core.ComponentType.*;

/** Game tests of the hand-wired electrotechnics module. */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class ElectrotechTests {
    private ElectrotechTests() {}

    /** Steps well away from the game clock: the tests drive the solver tick by tick, the ticker of the block entity must not collide. */
    private static long clock = 1L << 40;

    /** A cabinet under test, with short ways to fit and wire it. */
    private static final class Panel {
        final CabinetBlockEntity be;

        Panel(ServerLevel level, BlockPos o, CabinetKind kind, Direction facing) {
            CabinetBlock b = Electrotech.CABINETS.get(kind).get();
            BlockState s = b.defaultBlockState().setValue(CabinetBlock.FACING, facing);
            level.setBlock(o, s, Block.UPDATE_ALL);
            b.setPlacedBy(level, o, s, null, ItemStack.EMPTY);
            be = (CabinetBlockEntity) level.getBlockEntity(o);
            be.energyIn.receiveEnergy(CabinetBlockEntity.CAPACITY, false);
        }

        Comp add(ComponentType t, int cx, int level) {
            Comp c = be.place(t, cx, level, ItemStack.EMPTY);
            if (c == null) throw new IllegalStateException("no room for " + t + " at " + cx + "," + level);
            return c;
        }

        void wire(Comp a, String ta, Comp b, String tb) {
            wire(be, a, ta, be, b, tb);
        }

        void wire(CabinetBlockEntity ha, Comp a, String ta, CabinetBlockEntity hb, Comp b, String tb) {
            int x = a.type.index(ta), y = b.type.index(tb);
            if (x < 0 || y < 0) throw new IllegalArgumentException(ta + " / " + tb);
            if (!ha.addWire(Wire.of(ha.id(), a.id, x, hb.id(), b.id, y, Wire.BLUE))) throw new IllegalStateException("wire refused " + ta + " " + tb);
        }

        /** Maps a face to FE out (the motor outputs push through it). */
        void out(Face f) {
            be.setFace(f, FaceMode.FE_OUT, 0, 0);
        }

        void run(int ticks) {
            // the cabinet is fed all the time (a motor takes 6000 FE/t, more than its buffer holds)
            for (int i = 0; i < ticks; i++) {
                be.energyIn.receiveEnergy(CabinetBlockEntity.CAPACITY, false);
                be.tickNetwork(++clock);
            }
        }

        void press(Comp c) {
            c.pressed = Solver.PRESS_TICKS;
            be.markDirty();
        }
    }

    /** The classic start / stop circuit: 24 V -> stop (NC) -> start (NO, with K1's auxiliary contact in parallel) -> coil of K1 -> 0 V. */
    private static Comp[] sealIn(Panel p, boolean estop) {
        Comp psu = p.add(PSU24, 0, 3), start = p.add(PB_START, 4, 3), stop = p.add(PB_STOP, 0, 2), k1 = p.add(CONTACTOR, 0, 0);
        Comp es = estop ? p.add(ESTOP, 3, 2) : null;
        if (estop) {
            p.wire(psu, "L+", es, "11");
            p.wire(es, "12", stop, "11");
        } else p.wire(psu, "L+", stop, "11");
        p.wire(stop, "12", start, "13");
        p.wire(start, "14", k1, "A1");
        p.wire(k1, "13", stop, "12");
        p.wire(k1, "14", k1, "A1");
        p.wire(k1, "A2", psu, "M");
        return new Comp[]{psu, start, stop, k1, es};
    }

    /** With real server ticks: start pushbutton -> K1 coil, K1's auxiliary contact seals it in, the stop button (NC) breaks the seal. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void sealInStartStop(GameTestHelper h) {
        Panel p = new Panel(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        Comp[] c = sealIn(p, false);
        Comp start = c[1], stop = c[2], k1 = c[3];
        h.runAtTickTime(5, () -> {
            h.assertFalse(k1.coil, "K1 pulled in without a start");
            p.press(start);
        });
        h.runAtTickTime(14, () -> h.assertTrue(k1.coil, "K1 did not pull in"));
        h.runAtTickTime(30, () -> {
            h.assertTrue(start.pressed == 0, "start button still pressed");
            h.assertTrue(k1.coil, "K1 did not seal in after the start button was released");
            p.press(stop);
        });
        h.runAtTickTime(44, () -> h.assertFalse(k1.coil, "the stop button (NC) did not drop K1"));
        h.runAtTickTime(60, () -> {
            h.assertFalse(k1.coil, "K1 came back without a start");
            h.succeed();
        });
    }

    /** The emergency stop cuts everything, even a sealed-in circuit, and releasing it does not restart it. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void estopCutsEverything(GameTestHelper h) {
        Panel p = new Panel(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        Comp[] c = sealIn(p, true);
        Comp psu = c[0], start = c[1], k1 = c[3], es = c[4];
        h.runAtTickTime(2, () -> {
            p.run(2);
            p.press(start);
            p.run(20);
            h.assertTrue(k1.coil, "K1 not running");
            es.latched = true;
            p.be.markDirty();
            p.run(5);
            h.assertFalse(k1.coil, "the E-stop did not drop K1");
            h.assertTrue(psu.powered, "the supply itself must stay on");
            es.latched = false;
            p.be.markDirty();
            p.run(10);
            h.assertFalse(k1.coil, "K1 restarted by itself when the E-stop was released");
            p.press(start);
            p.run(10);
            h.assertTrue(k1.coil, "no restart with the start button");
            h.succeed();
        });
    }

    /** An on-delay timer relay closes after its dial and drops at once; an off-delay one closes at once and holds for the dial. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void timerRelayDelays(GameTestHelper h) {
        Panel p = new Panel(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        Comp psu = p.add(PSU24, 0, 3), key = p.add(KEY, 4, 3), timer = p.add(TIMER, 0, 2), lamp = p.add(LAMP_GREEN, 4, 2);
        p.wire(psu, "L+", key, "13");
        p.wire(key, "14", timer, "A1");
        p.wire(timer, "A2", psu, "M");
        p.wire(psu, "L+", timer, "15");
        p.wire(timer, "18", lamp, "X1");
        p.wire(lamp, "X2", psu, "M");
        timer.setting = 1;      // one second = 20 ticks
        h.runAtTickTime(2, () -> {
            p.run(3);
            key.pos = 1;
            p.be.markDirty();
            p.run(10);
            h.assertTrue(timer.coil && !timer.out && !lamp.coil, "on-delay: closed too early");
            p.run(15);
            h.assertTrue(timer.out && lamp.coil, "on-delay: not closed after the dial");
            key.pos = 0;
            p.be.markDirty();
            p.run(3);
            h.assertTrue(!timer.out && !lamp.coil, "on-delay: did not drop at once");
            timer.mode = 1;
            key.pos = 1;
            p.be.markDirty();
            p.run(3);
            h.assertTrue(lamp.coil, "off-delay: not closed at once");
            key.pos = 0;
            p.be.markDirty();
            p.run(10);
            h.assertTrue(lamp.coil, "off-delay: dropped before the dial");
            p.run(20);
            h.assertFalse(lamp.coil, "off-delay: still closed after the dial");
            h.succeed();
        });
    }

    /** A supply wired onto itself trips (short circuit) and comes back by hand. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void shortCircuitTripsTheSupply(GameTestHelper h) {
        Panel p = new Panel(h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), CabinetKind.WALL_CABINET, Direction.SOUTH);
        Comp psu = p.add(PSU24, 0, 1), t = p.add(TERMINAL, 5, 1);
        h.runAtTickTime(2, () -> {
            p.run(2);
            h.assertTrue(psu.powered, "supply not on");
            p.wire(psu, "L+", t, "1");
            p.wire(t, "2", psu, "M");
            p.run(4);
            h.assertTrue(psu.tripped && !psu.powered, "no trip on a short circuit");
            var snap = p.be.network().snapshot;
            h.assertTrue(snap != null, "no snapshot");
            h.succeed();
        });
    }

    /** A direct-on-line starter: FE reaches the load only while K1 is closed; the overload relay trips on too much current and resets by hand. */
    private static Comp[] dol(Panel p) {
        Comp psu = p.add(PSU24, 0, 3), start = p.add(PB_START, 4, 3), stop = p.add(PB_STOP, 7, 3);
        Comp mains = p.add(MAINS, 0, 2), motor = p.add(MOTOR, 5, 2), k1 = p.add(CONTACTOR, 0, 0), ol = p.add(OVERLOAD, 4, 0);
        p.wire(psu, "L+", stop, "11");
        p.wire(stop, "12", start, "13");
        p.wire(start, "14", k1, "A1");
        p.wire(k1, "13", stop, "12");
        p.wire(k1, "14", k1, "A1");
        p.wire(k1, "A2", ol, "95");
        p.wire(ol, "96", psu, "M");
        for (String ph : new String[]{"L1", "L2", "L3"}) {
            p.wire(mains, ph, k1, ph);
            p.wire(k1, "T" + ph.charAt(1), ol, ph);
        }
        p.wire(ol, "T1", motor, "U");
        p.wire(ol, "T2", motor, "V");
        p.wire(ol, "T3", motor, "W");
        return new Comp[]{start, stop, k1, ol};
    }

    /** A cabinet section next to the cabinet takes the FE of the motor outputs (it stands for the motor). */
    private static SectionBlockEntity load(ServerLevel level, BlockPos at) {
        CabinetSectionBlock b = Automation.SECTION.get();
        BlockState s = b.defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH);
        level.setBlock(at, s, Block.UPDATE_ALL);
        level.setBlock(at.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        return (SectionBlockEntity) level.getBlockEntity(at);
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void dolStarterFeedsTheLoadOnlyWhenK1IsClosed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(3, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        // seen from the front (south) the cabinet grows to the east: the load goes on its west side
        SectionBlockEntity motor = load(level, o.west());
        p.out(Face.LEFT);
        Comp[] c = dol(p);
        Comp start = c[0], stop = c[1], k1 = c[2], ol = c[3];
        ol.setting = 4000;
        h.runAtTickTime(2, () -> {
            p.run(10);
            h.assertTrue(motor.energy() == 0, "FE flows with K1 open: " + motor.energy());
            p.press(start);
            p.run(5);
            h.assertTrue(k1.coil, "K1 not closed");
            p.run(5);
            int e = motor.energy();
            h.assertTrue(e > 0, "no FE to the load with K1 closed");
            p.run(30);
            h.assertTrue(motor.energy() > e + 10000, "FE does not keep flowing: " + motor.energy());
            h.assertFalse(ol.tripped, "overload tripped at a normal load");
            p.press(stop);
            p.run(5);
            h.assertFalse(k1.coil, "K1 still closed after the stop");
            int after = motor.energy();
            p.run(10);
            h.assertTrue(motor.energy() == after, "FE still flows with K1 open");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void overloadRelayTripsAndResetsByHand(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(3, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        SectionBlockEntity motor = load(level, o.west());
        p.out(Face.LEFT);
        Comp[] c = dol(p);
        Comp start = c[0], k1 = c[2], ol = c[3];
        ol.setting = 250;       // the load takes 2000 FE per phase: eight times the setting
        var player = com.jambonbeurre78.automation.test.AutomationTests.player(h);
        h.runAtTickTime(2, () -> {
            p.run(2);
            p.press(start);
            for (int i = 0; i < 300 && !ol.tripped; i++) p.run(1);
            h.assertTrue(ol.tripped, "the overload relay did not trip");
            p.run(2);
            h.assertFalse(k1.coil, "the tripped overload (NC 95-96) did not drop K1");
            int e = motor.energy();
            p.run(5);
            h.assertTrue(motor.energy() == e, "FE flows through a tripped overload");
            Interact.operate(p.be, ol, player);
            h.assertTrue(ol.tripped, "reset while still hot");
            p.run(600);
            Interact.operate(p.be, ol, player);
            h.assertFalse(ol.tripped, "manual reset refused after cooling");
            ol.setting = 4000;
            p.press(start);
            p.run(10);
            h.assertTrue(k1.coil && motor.energy() > e, "no restart after the reset");
            h.succeed();
        });
    }

    /** Star-delta starting: the star contactor gives a third of the power for the timer's delay, then the delta contactor takes over. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void starDeltaStartsAtAThirdThenFullPower(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(3, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        SectionBlockEntity motor = load(level, o.west());
        p.out(Face.LEFT);
        Comp psu = p.add(PSU24, 0, 3), start = p.add(PB_START, 4, 3), stop = p.add(PB_STOP, 7, 3), tm = p.add(TIMER, 11, 2);
        Comp mains = p.add(MAINS, 0, 2), m6 = p.add(MOTOR6, 5, 2), k1 = p.add(CONTACTOR, 0, 0), k2 = p.add(CONTACTOR, 4, 0), k3 = p.add(CONTACTOR, 8, 0);
        tm.setting = 1;
        // control: K1 with seal-in, the timer in parallel, K3 (star) until the delay, K2 (delta) after it, each interlocked by the other's NC
        p.wire(psu, "L+", stop, "11");
        p.wire(stop, "12", start, "13");
        p.wire(start, "14", k1, "A1");
        p.wire(k1, "13", stop, "12");
        p.wire(k1, "14", k1, "A1");
        p.wire(k1, "A2", psu, "M");
        p.wire(tm, "A1", k1, "A1");
        p.wire(tm, "A2", psu, "M");
        p.wire(k1, "A1", tm, "15");
        p.wire(tm, "16", k2, "21");
        p.wire(k2, "22", k3, "A1");
        p.wire(k3, "A2", psu, "M");
        p.wire(tm, "18", k3, "21");
        p.wire(k3, "22", k2, "A1");
        p.wire(k2, "A2", psu, "M");
        // power: mains -> K1 -> motor ends U1 V1 W1; K3 joins the other ends (star), K2 ties each end to the next phase (delta)
        String[] ph = {"1", "2", "3"}, end1 = {"U1", "V1", "W1"}, end2 = {"U2", "V2", "W2"};
        for (int k = 0; k < 3; k++) {
            p.wire(mains, "L" + ph[k], k1, "L" + ph[k]);
            p.wire(k1, "T" + ph[k], m6, end1[k]);
            p.wire(k3, "L" + ph[k], m6, end2[k]);
            p.wire(k1, "T" + ph[k], k2, "L" + ph[k]);
        }
        p.wire(k3, "T1", k3, "T2");
        p.wire(k3, "T2", k3, "T3");
        p.wire(k2, "T1", m6, "W2");
        p.wire(k2, "T2", m6, "U2");
        p.wire(k2, "T3", m6, "V2");
        h.runAtTickTime(2, () -> {
            p.run(5);
            h.assertTrue(motor.energy() == 0, "FE before the start");
            p.press(start);
            p.run(8);
            h.assertTrue(k1.coil && k3.coil && !k2.coil, "star phase: K1 " + k1.coil + " K3 " + k3.coil + " K2 " + k2.coil);
            int e0 = motor.energy();
            p.run(1);
            int star = motor.energy() - e0;
            h.assertTrue(star > 1800 && star < 2200, "star power " + star + " FE/t (a third of 6000)");
            p.run(40);
            h.assertTrue(k1.coil && k2.coil && !k3.coil, "delta phase: K1 " + k1.coil + " K3 " + k3.coil + " K2 " + k2.coil);
            e0 = motor.energy();
            p.run(1);
            int delta = motor.energy() - e0;
            h.assertTrue(delta > 5800 && delta < 6200, "delta power " + delta + " FE/t");
            h.succeed();
        });
    }

    /** With Mekanism Diesel Generators: a small motor takes its FE through the starter's closed poles only, and the overload relay reads it. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void dolStarterRunsAnMdgSmallMotor(GameTestHelper h) {
        var ml = net.neoforged.fml.ModList.get();
        var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse("mekanismdieselgenerators:small_motor_2"));
        if (!ml.isLoaded("mekanismdieselgenerators") || !ml.isLoaded("create") || block == Blocks.AIR) { h.succeed(); return; }
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(6, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        // the small motor to the west of the cabinet, its energy inlet (the back of the motor) towards the cabinet
        BlockPos at = o.west(2);
        p.out(Face.LEFT);
        BlockState st = block.defaultBlockState();
        var facing = st.getBlock().getStateDefinition().getProperty("facing");
        if (facing instanceof net.minecraft.world.level.block.state.properties.DirectionProperty dp) st = st.setValue(dp, Direction.WEST);
        level.setBlock(at, st, Block.UPDATE_ALL);
        block.setPlacedBy(level, at, st, null, ItemStack.EMPTY);
        Comp[] c = dol(p);
        Comp start = c[0], k1 = c[2], ol = c[3];
        ol.setting = 2000;
        h.runAtTickTime(3, () -> {
            h.assertTrue(level.getBlockEntity(at) != null, "no motor at " + at + ": " + level.getBlockState(at));
            p.run(10);
            h.assertFalse(p.be.senseMotor() == null, "the motor output does not see the MDG motor (" + level.getBlockState(o.west()) + ")");
            p.press(start);
            p.run(10);
            h.assertTrue(k1.coil, "K1 not closed");
        });
        for (int t = 20; t < 200; t += 5) h.runAtTickTime(t, () -> p.run(5));
        h.runAtTickTime(220, () -> {
            var m = com.jambonbeurre78.automation.compat.MdgMachines.read(level, at);
            h.assertTrue(m.getOrDefault("RPM", 0.0) > 0 || m.getOrDefault("WINDING_C", 25.0) > 26, "the motor got no FE through K1: " + m);
            h.assertTrue(p.be.comps.stream().filter(x -> x.type == MOTOR).findFirst().get().motorTemp > 0, "the motor output reads no winding temperature");
            h.succeed();
        });
    }

    /** Over a wire between two cabinets: a pushbutton station (wall box) starts a coil in a floor cabinet. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void wiresRunBetweenCabinets(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Panel box = new Panel(level, h.absolutePos(new BlockPos(1, 2, 1)), CabinetKind.WALL_BOX, Direction.SOUTH);
        Panel cab = new Panel(level, h.absolutePos(new BlockPos(5, 2, 1)), CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        Comp psu = cab.add(PSU24, 0, 3), relay = cab.add(RELAY, 0, 2), tb = cab.add(TERMINAL, 5, 2);
        Comp start = box.add(PB_START, 0, 1), lamp = box.add(LAMP_RED, 3, 1);
        cab.wire(psu, "L+", tb, "1");
        cab.wire(box.be, start, "13", cab.be, tb, "2");           // 24 V out to the station
        cab.wire(box.be, start, "14", cab.be, relay, "A1");       // and back to the coil
        cab.wire(relay, "A2", psu, "M");
        cab.wire(psu, "L+", relay, "11");
        cab.wire(cab.be, relay, "14", box.be, lamp, "X1");                 // the relay's contact lights the station's lamp
        cab.wire(box.be, lamp, "X2", cab.be, psu, "M");
        h.assertTrue(box.be.wires.size() == 4 && cab.be.wires.size() >= 7, "wires not stored on both ends");
        h.runAtTickTime(2, () -> {
            cab.run(3);
            h.assertFalse(relay.coil || lamp.coil, "on without a press");
            box.press(start);
            cab.run(3);
            h.assertTrue(relay.coil, "the station's button did not energise the relay");
            cab.run(2);
            h.assertTrue(lamp.coil, "the lamp on the station is not lit");
            cab.run(10);
            h.assertTrue(!relay.coil && !lamp.coil, "still on after release");
            // cutting a wire at one end removes it at the other
            Wire w = box.be.lastWire(lamp.id, 0);
            h.assertTrue(w != null, "no wire on the lamp");
            cab.be.removeWire(w);
            h.assertTrue(box.be.lastWire(lamp.id, 0) == null && cab.be.wires.stream().noneMatch(x -> x.same(w)), "wire not cut at both ends");
            h.succeed();
        });
    }

    /** The cabinets accept the PLC's own cards: a PLC reads a hand-wired pushbutton and drives a hand-wired contactor coil. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void plcInAWiringCabinetReadsAndDrivesByHand(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Panel p = new Panel(level, h.absolutePos(new BlockPos(3, 2, 2)), CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        Comp psu = place(p, ModuleKind.PSU, 0, 1), cpu = place(p, ModuleKind.CPU, 4, 1), di = place(p, ModuleKind.DI8, 0, 2), dq = place(p, ModuleKind.DO8, 6, 2);
        Comp start = p.add(PB_START, 8, 1), k1 = p.add(CONTACTOR, 11, 0);
        // program on the CPU module, like a memory card: %Q0.0 follows %I0.0
        Plc prog = new Plc();
        Plc.cellRow(prog, 0, 0, Plc.NO, Operand.of(Operand.I, 0));
        Plc.cellOut(prog, 0, Plc.COIL, Operand.of(Operand.Q, 0), 0);
        Hardware.writeProgram(cpu.stack, prog);
        p.wire(psu, "L+", cpu, "L+");
        p.wire(psu, "M", cpu, "M");
        p.wire(psu, "L+", start, "13");
        p.wire(start, "14", di, "I0");
        p.wire(di, "1M", psu, "M");
        p.wire(psu, "L+", dq, "2L+");
        p.wire(psu, "M", dq, "2M");
        p.wire(dq, "Q0", k1, "A1");
        p.wire(k1, "A2", psu, "M");
        h.assertTrue(di.terminalName(1).equals("I0.0") && dq.terminalName(2).equals("Q0.0"), "terminal labels: " + di.terminalName(1) + " " + dq.terminalName(2));
        h.runAtTickTime(2, () -> {
            p.run(5);
            h.assertTrue(cpu.powered && cpu.running, "the CPU does not run with its L+ / M wired");
            h.assertFalse(k1.coil, "coil on without the button");
            p.press(start);
            p.run(6);
            h.assertTrue(k1.coil, "the PLC did not drive the coil from the hand-wired button");
            p.run(15);
            h.assertFalse(k1.coil, "the coil follows the button: still on after release");
            // an input works only if it is wired: cut the common of the DI card
            Wire w = p.be.lastWire(di.id, 0);
            h.assertTrue(w != null, "no wire on 1M");
            p.be.removeWire(w);
            p.press(start);
            p.run(10);
            h.assertFalse(k1.coil, "an unpowered DI card still reads its input");
            h.succeed();
        });
    }

    private static Comp place(Panel p, ModuleKind k, int cx, int level) {
        ItemStack s = new ItemStack(Automation.module(k));
        ComponentType t = PlcBridge.typeOf(s);
        Comp c = p.be.place(t, cx, level, s);
        if (c == null) throw new IllegalStateException("no room for " + k);
        return c;
    }

    /** A player at the cabinet: the door opens, devices go in with the item, the wiring tool picks the terminals under the cursor and runs a wire. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void handWiringWithTheTool(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(3, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        var player = com.jambonbeurre78.automation.test.AutomationTests.player(h);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        CabinetKind k = CabinetKind.FLOOR_CABINET;
        // stand two blocks in front of the door (south of it)
        player.setPos(o.getX() + 0.5, o.getY() + 0.2, o.getZ() + 2.5);
        h.runAtTickTime(2, () -> {
            Vec3 door = Geometry.point(o, Direction.SOUTH, k, k.uBase + 6, k.vBase + 6, 0);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, door);
            Interact.useEmpty(p.be, player);
            h.assertTrue(p.be.isOpen(), "the door did not open");
            // put a terminal block and a lamp on the plate where the cursor points
            ItemStack tb = new ItemStack(Electrotech.COMPONENT_ITEMS.get(TERMINAL).get(), 2), lamp = new ItemStack(Electrotech.COMPONENT_ITEMS.get(LAMP_RED).get());
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.point(o, Direction.SOUTH, k, k.cellU(1) + 1, k.levelV(3) + 3, k.terminalDepth()));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tb);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.point(o, Direction.SOUTH, k, k.cellU(3) + 3, k.levelV(3) + 3, k.terminalDepth()));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, lamp);
            h.assertTrue(p.be.comps.size() == 2 && tb.getCount() == 1, "devices not placed: " + p.be.comps.size());
            Comp a = p.be.comps.get(0), l = p.be.comps.get(1);
            // the wiring tool: terminal "1" of the block, then the lamp's X1
            ItemStack tool = new ItemStack(Electrotech.TOOL.get());
            player.getInventory().add(new ItemStack(Electrotech.WIRE_ITEMS[0].get(), 3));
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.terminal(o, Direction.SOUTH, k, a, 0));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tool);
            h.assertTrue(WiringToolItem.pending(tool) != null, "first terminal not taken");
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.terminal(o, Direction.SOUTH, k, l, 0));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tool);
            h.assertTrue(p.be.wires.size() == 1, "no wire after the second terminal");
            Wire w = p.be.wires.get(0);
            h.assertTrue(w.touches(p.be.id(), a.id, 0) && w.touches(p.be.id(), l.id, 0), "wire on the wrong terminals");
            h.assertTrue(player.getInventory().countItem(Electrotech.WIRE_ITEMS[0].get()) == 2, "the wire item was not used");
            // sneak + click on the terminal cuts the wire and gives it back
            player.setShiftKeyDown(true);
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tool);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.terminal(o, Direction.SOUTH, k, a, 0));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tool);
            h.assertTrue(p.be.wires.isEmpty() && player.getInventory().countItem(Electrotech.WIRE_ITEMS[0].get()) == 3, "wire not cut");
            // sneak + click on a device takes it off the plate
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Geometry.point(o, Direction.SOUTH, k, k.cellU(3) + 3, k.levelV(3) + 4.5, k.terminalDepth()));
            Interact.useItem(p.be, player, net.minecraft.world.InteractionHand.MAIN_HAND, tool);
            h.assertTrue(p.be.comps.size() == 1, "device not removed: " + p.be.comps.size());
            h.succeed();
        });
    }

    /** The faces are mapped by hand: FE out only through the mapped face (and device), FE in only where mapped, redstone in and out on terminals. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void remappedFacesRouteFePowerAndRedstone(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(4, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        SectionBlockEntity west = load(level, o.west()), east = load(level, o.east());
        Comp mains = p.add(MAINS, 0, 3), m1 = p.add(MOTOR, 0, 2), m2 = p.add(MOTOR, 0, 1);
        for (int k = 0; k < 3; k++) p.wire(mains, "L" + (k + 1), m1, k == 0 ? "U" : k == 1 ? "V" : "W");
        h.runAtTickTime(2, () -> {
            p.run(5);
            h.assertTrue(west.energy() == 0 && east.energy() == 0, "FE leaves by the default mapping (top only)");
            p.out(Face.LEFT);
            p.run(5);
            h.assertTrue(west.energy() > 0 && east.energy() == 0, "FE out on the left face: west " + west.energy() + " east " + east.energy());
            // moved to the right face, bound to the other motor output (which is not wired): nothing flows
            p.be.setFace(Face.LEFT, FaceMode.NONE, 0, 0);
            p.be.setFace(Face.RIGHT, FaceMode.FE_OUT, m2.id, 0);
            int w = west.energy();
            p.run(5);
            h.assertTrue(east.energy() == 0 && west.energy() == w, "the face bound to another output still got FE");
            p.be.setFace(Face.RIGHT, FaceMode.FE_OUT, m1.id, 0);
            p.run(5);
            h.assertTrue(east.energy() > 0 && west.energy() == w, "FE out on the right face for motor 1: east " + east.energy());
            // current comes in only through FE-in faces (default: the back, north of a south facing cabinet)
            var cap = net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK;
            h.assertTrue(level.getCapability(cap, o, Direction.NORTH) != null, "no inlet on the default FE-in face");
            h.assertTrue(level.getCapability(cap, o, Direction.EAST) == null && level.getCapability(cap, o, Direction.WEST) == null, "inlet on a wall face");
            p.be.setFace(Face.BACK, FaceMode.NONE, 0, 0);
            p.be.setFace(Face.LEFT, FaceMode.FE_IN, 0, 0);
            h.assertTrue(level.getCapability(cap, o, Direction.NORTH) == null && level.getCapability(cap, o, Direction.WEST) != null, "the inlet did not move with the mapping");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void redstoneOnFacesDrivesTerminalsBothWays(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(4, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.FLOOR_CABINET, Direction.SOUTH);
        Comp psu = p.add(PSU24, 0, 3), t = p.add(TERMINAL, 5, 3), t2 = p.add(TERMINAL, 6, 3), lamp = p.add(LAMP_RED, 0, 2), pot = p.add(POT, 3, 2), aq = p.add(TERMINAL, 6, 2);
        p.wire(lamp, "X1", t, "2");
        p.wire(lamp, "X2", psu, "M");
        p.wire(psu, "L+", t2, "1");
        // right face (east): redstone in -> terminal 1 of the first block; top: redstone out <- terminal 1 of the second block
        p.be.setFace(Face.RIGHT, FaceMode.RS_IN, t.id, 0);
        p.be.setFace(Face.TOP, FaceMode.RS_OUT, t2.id, 0);
        h.runAtTickTime(2, () -> {
            p.run(4);
            h.assertFalse(lamp.coil, "lamp lit without redstone");
            level.setBlock(o.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            p.be.markDirty();
            p.run(4);
            h.assertTrue(lamp.coil, "redstone on the face did not put 24 V on the terminal");
            level.setBlock(o.east(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            p.be.markDirty();
            p.run(4);
            h.assertFalse(lamp.coil, "lamp still lit");
            h.assertTrue(level.getSignal(o.above(), Direction.DOWN) == 15, "the terminal on 24 V gives no redstone on the top face");
            p.be.setFace(Face.TOP, FaceMode.NONE, 0, 0);
            h.assertTrue(level.getSignal(o.above(), Direction.DOWN) == 0, "redstone left after the face was unmapped");
            h.succeed();
        });
    }

    private static void cableLine(ServerLevel level, BlockPos from, Direction d, int n, net.minecraft.world.level.block.Block cable) {
        for (int i = 0; i < n; i++) level.setBlock(from.relative(d, i), cable.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** A pushbutton station five blocks away, joined by a control cable, starts the motor: its cores are the wires of the circuit. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void controlCableStationStartsTheMotor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        BlockPos sp = o.offset(5, 1, 0);
        Panel st = new Panel(level, sp, CabinetKind.WALL_BOX, Direction.SOUTH);
        SectionBlockEntity motor = load(level, o.west());
        p.out(Face.LEFT);
        for (Panel x : new Panel[]{p, st}) {
            x.be.setFace(Face.BOTTOM, FaceMode.NONE, 0, 0);
            x.be.setFace(Face.TOP, FaceMode.CONTROL, 0, 0);
        }
        Comp[] c = dol(p);
        Comp k1 = c[2], ol = c[3], stop = c[1];
        ol.setting = 4000;
        Comp cores = p.add(CORES, 10, 2);
        // core 1 carries the live control feed (after the stop button) out, core 2 brings it back to the coil
        p.wire(stop, "12", cores, "1");
        p.wire(cores, "2", k1, "A1");
        Comp sstart = st.add(PB_START, 0, 1), scores = st.add(CORES, 0, 0);
        st.wire(sstart, "13", scores, "1");
        st.wire(sstart, "14", scores, "2");
        // the cable: from above the cabinet's top (y + 2) to above the station
        cableLine(level, o.above(2), Direction.EAST, 6, Electrotech.CONTROL_CABLE.get());
        h.runAtTickTime(2, () -> {
            p.run(6);
            h.assertTrue(motor.energy() == 0 && !k1.coil, "running before the start");
            st.press(sstart);
            p.run(8);
            h.assertTrue(k1.coil, "the station's button, five blocks away, did not start K1");
            p.run(10);
            h.assertTrue(k1.coil && motor.energy() > 0, "K1 not sealed / no FE: " + motor.energy());
            Comp stopB = c[1];
            p.press(stopB);
            p.run(8);
            h.assertFalse(k1.coil, "K1 did not stop");
            // a gap in the cable: the station is cut off
            level.setBlock(o.above(2).east(2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            st.press(sstart);
            p.run(10);
            h.assertFalse(k1.coil, "the station started K1 through a broken cable");
            h.succeed();
        });
    }

    /** A power cable carries the contactor's FE to a motor three blocks away, only while K1 is closed, and never back. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void powerCableCarriesTheMotorFe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(6, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.SOUTH);
        p.out(Face.LEFT);
        cableLine(level, o.west(1), Direction.WEST, 3, Electrotech.POWER_CABLE.get());
        SectionBlockEntity motor = load(level, o.west(4));
        Comp[] c = dol(p);
        Comp start = c[0], stop = c[1], k1 = c[2];
        c[3].setting = 4000;
        h.runAtTickTime(4, () -> {
            h.assertTrue(level.getBlockState(o.west(1)).getValue(CableBlock.SIDE.get(Direction.EAST)), "the cable does not join the cabinet's FE-out face");
            h.assertTrue(level.getBlockState(o.west(3)).getValue(CableBlock.SIDE.get(Direction.WEST)), "the cable does not join the motor side");
            p.press(start);
        });
        for (int t = 5; t < 150; t++) h.runAtTickTime(t, () -> p.be.energyIn.receiveEnergy(CabinetBlockEntity.CAPACITY, false));
        h.runAtTickTime(60, () -> {
            h.assertTrue(k1.coil && motor.energy() > 1000, "no FE at the end of the cable: " + motor.energy() + " cable " + (level.getBlockEntity(o.west(1)) instanceof PowerCableBlockEntity pc ? pc.energy() : -1) + " " + level.getBlockState(o.west(1)) + " K1 " + k1.coil + " cabinet " + p.be.energy() + " c2 " + level.getBlockState(o.west(2)) + " c3 " + level.getBlockState(o.west(3)));
            p.press(stop);
        });
        h.runAtTickTime(100, () -> h.assertFalse(k1.coil, "K1 still closed"));
        h.runAtTickTime(110, () -> {
            int e = motor.energy();
            h.runAfterDelay(20, () -> {
                h.assertTrue(motor.energy() == e, "FE still flows with K1 open");
                h.succeed();
            });
        });
    }

    /** The cabinet keeps its devices, state and wires through a save, and a 2 x 2 cabinet breaks as one. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void cabinetSavesAndBreaksAsOne(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        Panel p = new Panel(level, o, CabinetKind.DOUBLE_CABINET, Direction.EAST);
        Comp psu = p.add(PSU24, 0, 3), t = p.add(TERMINAL, 5, 3);
        p.wire(psu, "L+", t, "1");
        ItemStack s = new ItemStack(Automation.module(ModuleKind.CPU));
        Comp cpu = p.be.place(PLC_CPU, 8, 3, s);
        h.assertTrue(cpu != null, "no CPU placed");
        cpu.pos = 0;
        var tag = p.be.saveWithFullMetadata(level.registryAccess());
        var copy = new CabinetBlockEntity(o, p.be.getBlockState());
        copy.loadWithComponents(tag, level.registryAccess());
        h.assertTrue(copy.comps.size() == 3 && copy.wires.size() == 1, "devices / wires lost in the save");
        h.assertTrue(copy.comps.get(2).type == PLC_CPU && copy.comps.get(2).pos == 0 && !copy.comps.get(2).stack.isEmpty(), "CPU state or item lost");
        // 2 x 2 blocks: right of the origin seen from the east-facing front is south
        BlockPos part = CabinetBlock.partPos(o, Direction.EAST, 1, 1);
        h.assertTrue(level.getBlockState(part).getBlock() instanceof CabinetBlock, "the 2x2 cabinet has no upper right part");
        h.assertTrue(CabinetBlock.originOf(part, level.getBlockState(part)).equals(o), "origin of a part");
        level.destroyBlock(part, true);
        h.runAtTickTime(2, () -> {
            h.assertTrue(level.getBlockState(o).isAir() && level.getBlockState(CabinetBlock.partPos(o, Direction.EAST, 1, 0)).isAir(), "the cabinet did not break as one");
            h.succeed();
        });
    }
}
