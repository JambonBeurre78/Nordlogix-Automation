package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The ST language inside the PLC: typed addresses, compatibility mode, CPU STOP on a fault, restarts, reloads. */
class PlcTypedTest {
    private static Plc plc(String st, boolean legacy) {
        Plc p = new Plc();
        p.blocks.get(1).st = st;   // PROGRAM, called by OB1
        p.blocks.get(1).stLegacy = legacy;
        p.running = true;
        return p;
    }

    private static Plc plc(String st) { return plc(st, false); }

    private static boolean[] in(boolean... b) {
        boolean[] x = new boolean[32];
        System.arraycopy(b, 0, x, 0, b.length);
        return x;
    }

    private static int mw(int i) { return Operand.of(Operand.MW, i); }

    // ---- typed addresses

    @Test
    void wordAddressesAreIntegers() {
        Plc p = plc("VAR x, y : INT; END_VAR %MW0 := 123; %MW1 := %MW0 * 2; x := %IW0 + 1; %QW0 := x; y := %MW1;");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.iw[0] = 41.6f;
        p.scan(in());
        p.iw[0] = 41.6f;
        assertEquals(123f, p.value(mw(0)));
        assertEquals(246f, p.value(mw(1)));
        assertEquals(43f, p.value(Operand.of(Operand.QW, 0)), "41.6 read as INT is 42");
        assertEquals(246, p.blocks.get(1).compiled.getLong("y"));
    }

    @Test
    void wordAddressesWrapToTheirTypeWhenRead() {
        Plc p = plc("VAR a : INT; b : DINT; END_VAR a := %MW0; b := %MD1;");
        p.mw[0] = 70000f;
        p.mw[1] = 70000f;
        p.scan(in());
        assertEquals(32767, p.blocks.get(1).compiled.getLong("a"), "a float too big for INT is limited");
        assertEquals(70000, p.blocks.get(1).compiled.getLong("b"));
    }

    @Test
    void constantsAreCheckedAgainstTheWordType() {
        Plc p = plc("%MW0 := 40000;");
        assertTrue(p.stErrors().get(0).contains("does not fit"), p.stErrors().toString());
        assertTrue(plc("%MD0 := 40000;").stErrors().isEmpty());
        assertTrue(plc("%MW0 := 1.5;").stErrors().get(0).contains("REAL_TO_INT"));
    }

    @Test
    void floatCellsStillReachableAsReal() {
        Plc p = plc("VAR level AT %MD3 : REAL; old AT %MW4 : REAL; sp : REAL; END_VAR level := 2.5; old := level * 2.0; sp := %IW1 / 2.0;");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.iw[1] = 7f;
        p.scan(in());
        assertEquals(2.5f, p.value(mw(3)));
        assertEquals(5.0f, p.value(mw(4)));
    }

    @Test
    void bytesAndBitsOfTheDigitalAreas() {
        Plc p = plc("VAR b : BYTE; END_VAR %QB0 := 16#A5; b := %IB0; %MX1.2 := %IX0.0; %MB2 := b;");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.scan(in(true, false, true));
        assertEquals(0b101, p.blocks.get(1).compiled.getLong("b"));
        assertTrue(p.out[0] && !p.out[1] && p.out[2] && !p.out[3] && !p.out[4] && p.out[5] && !p.out[6] && p.out[7], "16#A5 on Q0.0..Q0.7");
        assertTrue(p.mem[10], "M1.2 follows I0.0");
        assertTrue(p.mem[16] && !p.mem[17] && p.mem[18], "MB2 = 5");
        assertTrue(plc("%IB0 := 1;").stErrors().get(0).contains("read-only"));
        assertTrue(plc("%IX0.0 := TRUE;").stErrors().get(0).contains("read-only"));
    }

    @Test
    void tagsOfNumbersStayReal() {
        Plc p = plc("VAR r : REAL; END_VAR r := \"Level\" * 2.0; \"Level\" := 1.5;");
        p.tags.put(mw(5), new String[] {"Level", ""});
        p.mw[5] = 4.25f;
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.scan(in());
        assertEquals(8.5, p.blocks.get(1).compiled.get("r"), 1e-6);
        assertEquals(1.5f, p.value(mw(5)));
    }

    // ---- compatibility mode

    @Test
    void oldProgramsKeepTheirTypes() {
        String old = "VAR n : INT; big : INT := 100000; END_VAR n := big * 3; %MW0 := 2.5; %MW1 := INT_TO_REAL(n);";
        Plc legacy = plc(old, true);
        assertTrue(legacy.stErrors().isEmpty(), legacy.stErrors().toString());
        legacy.scan(in());
        assertEquals(300000, legacy.blocks.get(1).compiled.getLong("n"), "INT is 32 bits in the compatibility mode");
        assertEquals(2.5f, legacy.value(mw(0)));
        assertFalse(plc(old, false).stErrors().isEmpty(), "the same text does not compile with the IEC types");
    }

    @Test
    void legacyFlagIsSavedWithTheProgram() {
        Plc p = plc("VAR n : INT; END_VAR n := 1;", true);
        Plc q = new Plc();
        q.loadProgram(p.programTag());
        assertTrue(q.blocks.get(1).stLegacy);
        Plc r = plc("VAR n : INT; END_VAR n := 1;", false);
        q.loadProgram(r.programTag());
        assertFalse(q.blocks.get(1).stLegacy);
        // a save written before the flag existed has an ST text but no StVer: compatibility mode
        CompoundTag old = r.programTag();
        ((CompoundTag) old.getList("Blocks", 10).get(0)).remove("StVer");
        q.loadProgram(old);
        assertTrue(q.blocks.get(1).stLegacy);
    }

    // ---- the CPU goes to STOP on a fault

    @Test
    void aRuntimeFaultStopsTheCpu() {
        Plc p = plc("VAR a : ARRAY[1..3] OF INT; i : INT; END_VAR i := i + 1; a[i] := i; %Q0.0 := TRUE;");
        for (int k = 0; k < 3; k++) {
            p.scan(in());
            assertTrue(p.running);
            assertTrue(p.out[0]);
        }
        p.scan(in());
        assertFalse(p.running, "index 4 of a 3 element array");
        assertFalse(p.out[0], "outputs are off in STOP");
        assertEquals("PROGRAM", p.faultBlock);
        var f = p.blocks.get(1).compiled.fault();
        assertEquals("index_range", f.key);
        assertEquals(1, f.line);
        // the fault is saved with the state, and a restart clears it
        CompoundTag st = new CompoundTag();
        p.saveState(st);
        assertTrue(st.toString().contains("index_range"));
        p.start(false);
        assertTrue(p.running);
        p.scan(in());
        assertTrue(p.running, "warm restart: i started again at 0");
        assertNull(p.faultBlock);
    }

    @Test
    void divisionByZeroAndWatchdogStopTheCpu() {
        Plc p = plc("VAR a, b : INT; END_VAR a := 1 / b;");
        p.scan(in());
        assertFalse(p.running);
        Plc q = plc("VAR x : DINT; END_VAR WHILE TRUE DO x := x + 1; END_WHILE");
        q.scan(in());
        assertFalse(q.running);
        assertEquals("watchdog", q.blocks.get(1).compiled.fault().key);
    }

    // ---- restarts and reloads

    private static final String RETAINED = "VAR RETAIN kept : INT; END_VAR VAR plain : INT; END_VAR kept := kept + 1; plain := plain + 1; %MW0 := plain; ";

    @Test
    void warmAndColdStartsOfAController() {
        Plc p = plc(RETAINED.replace("%MW0 := plain;", "%MD0 := plain; %MX0.0 := TRUE;"));
        for (int i = 0; i < 5; i++) p.scan(in());
        p.stop();
        assertEquals(5, p.blocks.get(1).compiled.getLong("plain"), "STOP keeps the memory");
        p.start(false);
        p.scan(in());
        assertEquals(6, p.blocks.get(1).compiled.getLong("kept"), "RETAIN survives the warm start");
        assertEquals(1, p.blocks.get(1).compiled.getLong("plain"), "the others start again");
        assertTrue(p.mem[0], "ladder memory is kept by a warm start");
        p.stop();
        p.start(true);
        p.scan(in());
        assertEquals(1, p.blocks.get(1).compiled.getLong("kept"), "a cold start resets RETAIN too");
        assertEquals(1, p.blocks.get(1).compiled.getLong("plain"));
    }

    @Test
    void oldProgramsGoOnWhereTheyStopped() {
        Plc p = plc("VAR n : INT; END_VAR n := n + 1;", true);
        for (int i = 0; i < 3; i++) p.scan(in());
        p.stop();
        p.start(false);
        p.scan(in());
        assertEquals(4, p.blocks.get(1).compiled.getLong("n"));
    }

    @Test
    void worldReloadKeepsRetainAndEverythingElse() {
        Plc p = plc("VAR RETAIN kept : DINT; r : REAL; s : STRING; big : ULINT; END_VAR VAR plain : INT; arr : ARRAY[1..2] OF LINT; END_VAR "
                + "kept := kept + 1; plain := plain + 2; r := r + 0.5; s := CONCAT(s, 'x'); big := 16#FFFFFFFFFFFFFFF0; arr[2] := -5000000000;");
        for (int i = 0; i < 4; i++) p.scan(in());
        CompoundTag prog = p.programTag(), state = new CompoundTag();
        p.saveState(state);
        Plc q = new Plc();
        q.loadProgram(prog);
        q.loadState(state);
        q.scan(in());
        var c = q.blocks.get(1).compiled;
        assertEquals(5, c.getLong("kept"));
        assertEquals(10, c.getLong("plain"));
        assertEquals(2.5, c.get("r"), 1e-9);
        assertEquals("xxxxx", c.getString("s"));
        assertEquals(0xFFFFFFFFFFFFFFF0L, c.getLong("big"));
        assertEquals(-5000000000L, c.getLong("arr[2]"));
        // a reload while running is not a restart: it just goes on; a warm restart afterwards keeps only RETAIN
        q.stop();
        q.start(false);
        q.scan(in());
        assertEquals(6, q.blocks.get(1).compiled.getLong("kept"));
        assertEquals(2, q.blocks.get(1).compiled.getLong("plain"));
    }

    @Test
    void stateLoadedBeforeTheProgramWaitsForIt() {
        // a world load: the cabinet reads its saved state first, its program (from the CPU) a tick later
        Plc a = new Plc();
        a.select(0);
        int idx = a.addBlock();
        a.blocks.get(idx).st = "VAR RETAIN kept : DINT; END_VAR VAR plain : DINT; END_VAR kept := kept + 1; plain := plain + 1;";
        a.outType[0] = Plc.CALL;
        a.outOp[0] = idx;
        a.running = true;
        for (int i = 0; i < 7; i++) a.scan(in());
        CompoundTag prog = a.programTag(), state = new CompoundTag();
        a.saveState(state);
        Plc b = new Plc();          // default blocks: no FC1 yet
        b.loadState(state);
        b.loadProgram(prog);
        b.scan(in());
        assertEquals(8, b.blocks.get(idx).compiled.getLong("kept"));
        assertEquals(8, b.blocks.get(idx).compiled.getLong("plain"));
        assertTrue(b.running);
    }

    @Test
    void functionBlocksOfAnotherBlockAreAvailable() {
        Plc p = plc("VAR g : Gate; END_VAR g(open := %I0.0); %Q0.0 := g.state;");
        p.blocks.get(2).st = "FUNCTION_BLOCK Gate VAR_INPUT open : BOOL; END_VAR VAR_OUTPUT state : BOOL; END_VAR VAR t : TON; END_VAR t(IN := open, PT := T#100ms); state := t.Q; END_FUNCTION_BLOCK";
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        boolean[] seen = new boolean[4];
        for (int i = 0; i < 4; i++) {
            p.scan(in(true));
            seen[i] = p.out[0];
        }
        assertArrayEquals(new boolean[] {false, false, true, true}, seen);
        // editing the library block recompiles its users
        p.blocks.get(2).st = "FUNCTION_BLOCK Gate VAR_INPUT open : BOOL; END_VAR VAR_OUTPUT state : BOOL; END_VAR state := NOT open; END_FUNCTION_BLOCK";
        p.scan(in(true));
        assertFalse(p.out[0]);
    }

    @Test
    void clocksOfTheController() {
        Plc p = plc("VAR t : TOD; d : DINT; END_VAR t := GAME_TOD(); d := GAME_DAY();");
        p.dayTime = 24000L * 3 + 6000;   // day 3, 6000 ticks after sunrise = noon
        p.scan(in());
        assertEquals(12 * 3_600_000L, p.blocks.get(1).compiled.getLong("t"));
        assertEquals(3, p.blocks.get(1).compiled.getLong("d"));
    }

    // ---- the demo programs of the mod

    @Test
    void refineryDemosWorkInBothModes() throws Exception {
        for (String f : new String[] {"refinery_plc1_crude.json", "refinery_plc2_conversion.json"}) {
            String text = new String(PlcTypedTest.class.getResourceAsStream("/mcautomation_ai/examples/" + f).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            Plc p = com.jambonbeurre78.automation.station.ProjectFile.read(text);
            p.peerNames = java.util.Set.of("CRUDE", "CONV");
            assertTrue(p.blocks.get(1).stLegacy, "files without stVersion are compatibility mode: " + f);
            assertTrue(p.stErrors().isEmpty(), f + ": " + p.stErrors());
            p.blocks.get(1).stLegacy = false;
            assertTrue(p.stErrors().isEmpty(), f + " with the IEC types: " + p.stErrors());
        }
    }
}
