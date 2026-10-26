package com.jambonbeurre78.automation.iec;

import static com.jambonbeurre78.automation.iec.IecTypesTest.err;
import static com.jambonbeurre78.automation.iec.IecTypesTest.ok;
import static com.jambonbeurre78.automation.iec.IecTypesTest.run;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The standard functions and function blocks, with IEC semantics. */
class IecLibraryTest {
    // ---- numeric functions

    @Test
    void numericFunctions() {
        StProgram p = run("""
                VAR a, b, c, d, e, f, g, h, i, j, k, l : REAL; ex : LREAL; absi : INT; END_VAR
                a := ABS(-2.5); b := SQRT(16.0); c := LN(EXP(2.0)); d := LOG(1000.0); e := SIN(0.0) + COS(0.0);
                f := TAN(0.0); g := ASIN(1.0); h := ACOS(1.0); i := ATAN(1.0); j := ATAN2(1.0, 1.0); k := EXPT(2.0, 10.0); l := 2 ** 3 ** 1;
                ex := EXPT(2.0, 0.5); absi := ABS(-7);
                """);
        assertEquals(2.5, p.get("a"));
        assertEquals(4.0, p.get("b"));
        assertEquals(2.0, p.get("c"), 1e-6);
        assertEquals(3.0, p.get("d"), 1e-6);
        assertEquals(1.0, p.get("e"));
        assertEquals(0.0, p.get("f"));
        assertEquals(Math.PI / 2, p.get("g"), 1e-6);
        assertEquals(0.0, p.get("h"));
        assertEquals(Math.PI / 4, p.get("i"), 1e-6);
        assertEquals(Math.PI / 4, p.get("j"), 1e-6);
        assertEquals(1024.0, p.get("k"));
        assertEquals(8.0, p.get("l"));
        assertEquals(Math.sqrt(2), p.get("ex"), 1e-9);
        assertEquals(7, p.getLong("absi"));
    }

    @Test
    void absOfTheMostNegativeWraps() {
        StProgram p = run("VAR i : INT := -32768; j : INT; s : SINT := -128; t : SINT; END_VAR j := ABS(i); t := ABS(s);");
        assertEquals(-32768, p.getLong("j"));
        assertEquals(-128, p.getLong("t"));
    }

    @Test
    void functionsOnRealsKeepTheirPrecision() {
        StProgram p = run("VAR r : REAL; l : LREAL; x : REAL := 2.0; y : LREAL := 2.0; END_VAR r := SQRT(x); l := SQRT(y);");
        assertEquals((double) (float) Math.sqrt(2), p.get("r"), 0.0);
        assertEquals(Math.sqrt(2), p.get("l"), 0.0);
    }

    @Test
    void mathDomainErrorsStopTheProgram() {
        StProgram p = ok("VAR x : REAL := -1.0; y : REAL; END_VAR y := SQRT(x);");
        p.scan(50);
        assertEquals("nan", p.fault().key);
        StProgram q = ok("VAR x : REAL; y : REAL; END_VAR y := 1.0 / x;");
        q.scan(50);
        assertEquals("div0", q.fault().key);
    }

    @Test
    void roundingFunctions() {
        StProgram p = run("VAR a, b, c, d : DINT; x : REAL := -2.5; END_VAR a := TRUNC(x); b := FLOOR(x); c := CEIL(x); d := ROUND(x);");
        assertEquals(-2, p.getLong("a"));
        assertEquals(-3, p.getLong("b"));
        assertEquals(-2, p.getLong("c"));
        assertEquals(-2, p.getLong("d"), "ROUND is to nearest, ties to even");
    }

    // ---- selection

    @Test
    void minMaxLimitSelectMux() {
        StProgram p = run("""
                VAR a : DINT; b : REAL; c : TIME; d : STRING; e, f, g : INT; h : REAL; sel : BOOL := TRUE; k : INT := 1; w : UDINT; END_VAR
                a := MAX(3, 9, 4); b := MIN(2.5, 1, 7.5); c := MAX(T#1s, T#2s, T#500ms); d := MIN('pear', 'apple', 'fig');
                e := LIMIT(0, 42, 10); f := SEL(sel, 1, 2); g := MUX(k, 10, 20, 30); h := SEL(NOT sel, 1.5, 2.5);
                w := LIMIT(UDINT#10, UDINT#4294967295, UDINT#4000000000);
                """);
        assertEquals(9, p.getLong("a"));
        assertEquals(1.0, p.get("b"));
        assertEquals(2000, p.getLong("c"));
        assertEquals("apple", p.getString("d"));
        assertEquals(10, p.getLong("e"));
        assertEquals(2, p.getLong("f"));
        assertEquals(20, p.getLong("g"));
        assertEquals(1.5, p.get("h"));
        assertEquals(4000000000L, p.getLong("w"));
    }

    @Test
    void muxClampsTheSelector() {
        StProgram p = run("VAR k : INT := 7; v, w : INT; END_VAR v := MUX(k, 1, 2, 3); k := -4; w := MUX(k, 1, 2, 3);");
        assertEquals(3, p.getLong("v"));
        assertEquals(1, p.getLong("w"));
    }

    @Test
    void namedArgumentsOfStandardFunctions() {
        StProgram p = run("VAR a : INT; s : STRING; END_VAR a := LIMIT(MN := 0, MX := 10, IN := 99); s := MID(IN := 'abcdef', P := 2, L := 3);");
        assertEquals(10, p.getLong("a"));
        assertEquals("bcd", p.getString("s"));
    }

    @Test
    void comparisonAndArithmeticFunctionsChain() {
        StProgram p = run("""
                VAR a : INT := 1; b : INT := 5; c : INT := 9; asc, notAsc, eq3, ne : BOOL; sum, prod, diff, quo, rem : INT; END_VAR
                asc := LT(a, b, c); notAsc := LT(c, b, a); eq3 := EQ(a, 1, 1); ne := NE(a, b);
                sum := ADD(a, b, c); prod := MUL(a, b, 3); diff := SUB(c, b); quo := DIV(c, 2); rem := MOD(c, 4);
                """);
        assertTrue(p.getBool("asc"));
        assertFalse(p.getBool("notAsc"));
        assertTrue(p.getBool("eq3"));
        assertTrue(p.getBool("ne"));
        assertEquals(15, p.getLong("sum"));
        assertEquals(15, p.getLong("prod"));
        assertEquals(4, p.getLong("diff"));
        assertEquals(4, p.getLong("quo"));
        assertEquals(1, p.getLong("rem"));
    }

    // ---- scaling

    @Test
    void scalingFunctionsLikeSiemens() {
        StProgram p = run("""
                VAR n, s, u : REAL; i : INT; raw : INT; bip, back : INT; END_VAR
                n := NORM_X(MIN := 0.0, VALUE := 25.0, MAX := 100.0);
                s := SCALE_X(MIN := 10.0, VALUE := 0.5, MAX := 20.0);
                i := SCALE_X(MIN := 0, VALUE := 0.25, MAX := 200);
                u := SCALE(13824, 100.0, 0.0, FALSE);
                raw := UNSCALE(50.0, 100.0, 0.0, FALSE);
                bip := UNSCALE(0.0, 100.0, -100.0, TRUE);
                back := UNSCALE(SCALE(-27648, 10.0, -10.0, TRUE), 10.0, -10.0, TRUE);
                """);
        assertEquals(0.25, p.get("n"));
        assertEquals(15.0, p.get("s"));
        assertEquals(50, p.getLong("i"));
        assertEquals(50.0, p.get("u"));
        assertEquals(13824, p.getLong("raw"));
        assertEquals(0, p.getLong("bip"));
        assertEquals(-27648, p.getLong("back"));
        StProgram q = run("VAR n : REAL; x : REAL := 150.0; END_VAR n := NORM_X(0.0, x, 100.0);");
        assertEquals(1.0, q.get("n"), "out of range is limited to 0..1");
    }

    // ---- functions that do not exist or misuse

    @Test
    void functionCallErrors() {
        assertEquals("fn_args", err("VAR a : REAL; END_VAR a := SQRT(1.0, 2.0);").key);
        assertEquals("fn_args_min", err("VAR a : INT; END_VAR a := MAX(1);").key);
        assertEquals("fn_numbers", err("VAR a : REAL; END_VAR a := SQRT(TRUE);").key);
        assertEquals("fn_mix", err("VAR a : INT; s : STRING; END_VAR a := MAX(1, 'x');").key);
        assertEquals("fn_returns", err("VAR a : INT; END_VAR ABS(a);").key);
        assertEquals("fn_strings", err("VAR a : INT; END_VAR a := LEN(5);").key);
        assertEquals("fn_ints", err("VAR s : STRING; END_VAR s := LEFT('abc', 1.5);").key);
        assertEquals("fn_needs", err("VAR a : INT; END_VAR a := LIMIT(MN := 0, IN := 5, MQ := 10);").key);
        assertEquals("fn_bound", err("VAR a : ARRAY[1..2] OF INT; i : INT; n : DINT; END_VAR n := UPPER_BOUND(a, i);").key);
    }

    // ---- function blocks: timers

    private static StProgram timers(String decls, String body) {
        StProgram p = ok("VAR in1 : BOOL; " + decls + " END_VAR " + body);
        return p;
    }

    private static String trace(StProgram p, String[] in, String q) {
        StringBuilder b = new StringBuilder();
        for (String s : in) {
            p.set("in1", s.equals("1"));
            p.scan(100);
            b.append(p.getBool(q) ? 'X' : '.');
        }
        return b.toString();
    }

    @Test
    void tonFollowsTheIecTimingDiagram() {
        StProgram p = timers("t : TON; q : BOOL;", "t(IN := in1, PT := T#300ms); q := t.Q;");
        // 100 ms scans. IN rises at scan 2 (time 0): Q 300 ms later (scan 5), until IN falls. A shorter pulse never makes Q.
        assertEquals(".....XX.....", trace(p, "0 0 1 1 1 1 1 0 1 1 0 0".split(" "), "q"));
    }

    @Test
    void tonElapsedTimeStopsAtPresetAndResets() {
        StProgram p = timers("t : TON;", "t(IN := in1, PT := T#250ms);");
        p.set("in1", true);
        long[] et = new long[6];
        for (int i = 0; i < 6; i++) {
            p.scan(100);
            et[i] = p.getLong("t.ET");
        }
        assertArrayEquals(new long[] {0, 100, 200, 250, 250, 250}, et);
        p.set("in1", false);
        p.scan(100);
        assertEquals(0, p.getLong("t.ET"));
        assertFalse(p.getBool("t.Q"));
    }

    @Test
    void tonWithZeroPresetIsImmediate() {
        StProgram p = timers("t : TON;", "t(IN := in1, PT := T#0ms);");
        p.set("in1", true);
        p.scan(50);
        assertTrue(p.getBool("t.Q"));
    }

    @Test
    void tofHoldsQForPtAfterTheFallingEdge() {
        StProgram p = timers("t : TOF; q : BOOL;", "t(IN := in1, PT := T#200ms); q := t.Q;");
        // IN falls at scan 3 (time 0): Q stays TRUE for 200 ms (scans 3 and 4), FALSE at scan 5; a new rise starts again from TRUE
        assertEquals(".XXXX.XXX...", trace(p, "0 1 1 0 0 0 1 0 0 0 0 0".split(" "), "q"));
    }

    @Test
    void tofRisingAgainBeforeTheDelayEndsKeepsQ() {
        StProgram p = timers("t : TOF; q : BOOL;", "t(IN := in1, PT := T#300ms); q := t.Q;");
        assertEquals("XXXXXXX...", trace(p, "1 0 0 1 0 0 0 0 0 0".split(" "), "q"));
    }

    @Test
    void tpPulseIgnoresTheInputWhileRunning() {
        StProgram p = timers("t : TP; q : BOOL;", "t(IN := in1, PT := T#300ms); q := t.Q;");
        // a rise at scan 1, IN back to 0 and to 1 again inside the pulse: the pulse lasts 300 ms from the first rise anyway
        assertEquals(".XXX.", trace(p, "0 1 0 1 0".split(" "), "q"));
    }

    @Test
    void tpTrace() {
        StProgram p = timers("t : TP; q : BOOL; et : TIME;", "t(IN := in1, PT := T#300ms); q := t.Q; et := t.ET;");
        String got = trace(p, "0 1 0 1 0 0 0 0 1 1 1 1 0 0".split(" "), "q");
        // pulse 1: scans 1..3 (Q for exactly 300 ms), retriggers are ignored; pulse 2 starts at scan 8; IN stays high after it ends: no new pulse
        assertEquals(".XXX....XXX...", got);
        p.set("in1", false);
        p.scan(100);
        assertEquals(0, p.getLong("t.ET"), "ET goes back to 0 once IN is FALSE after the pulse");
    }

    // ---- counters

    @Test
    void ctuCountsRisingEdgesAndSaturates() {
        StProgram p = ok("VAR cu, r : BOOL; c : CTU; c2 : CTU_DINT; END_VAR c(CU := cu, R := r, PV := 3); c2(CU := cu, R := r, PV := 3);");
        for (int i = 0; i < 4; i++) {
            p.set("cu", true);
            p.scan(50);
            p.set("cu", false);
            p.scan(50);
        }
        assertEquals(4, p.getLong("c.CV"));
        assertTrue(p.getBool("c.Q"));
        p.set("r", true);
        p.scan(50);
        assertEquals(0, p.getLong("c.CV"));
        assertFalse(p.getBool("c.Q"));
        // R wins over CU, and holding CU does not count again
        p.set("cu", true);
        p.scan(50);
        assertEquals(0, p.getLong("c.CV"), "R has priority");
        p.set("r", false);
        p.scan(50);
        assertEquals(0, p.getLong("c.CV"), "CU was already TRUE: no edge");
        // saturation at 32767 for INT, not for DINT
        p.set("c.CV", 32766);
        p.set("c2.CV", 32766);
        for (int i = 0; i < 3; i++) {
            p.set("cu", false);
            p.scan(50);
            p.set("cu", true);
            p.scan(50);
        }
        assertEquals(32767, p.getLong("c.CV"));
        assertEquals(32769, p.getLong("c2.CV"));
    }

    @Test
    void ctdLoadsAndCountsDown() {
        StProgram p = ok("VAR cd, ld : BOOL; c : CTD; END_VAR c(CD := cd, LD := ld, PV := 2);");
        p.set("ld", true);
        p.scan(50);
        assertEquals(2, p.getLong("c.CV"));
        assertFalse(p.getBool("c.Q"));
        p.set("ld", false);
        for (int i = 0; i < 3; i++) {
            p.set("cd", true);
            p.scan(50);
            p.set("cd", false);
            p.scan(50);
        }
        assertEquals(-1, p.getLong("c.CV"));
        assertTrue(p.getBool("c.Q"));
        p.set("ld", true);
        p.set("cd", true);
        p.scan(50);
        assertEquals(2, p.getLong("c.CV"), "LD wins over CD");
    }

    @Test
    void ctudUpDownResetLoad() {
        StProgram p = ok("VAR cu, cd, r, ld : BOOL; c : CTUD; END_VAR c(CU := cu, CD := cd, R := r, LD := ld, PV := 3);");
        java.util.function.BiConsumer<Boolean, Boolean> pulse = (u, d) -> {
            p.set("cu", u);
            p.set("cd", d);
            p.scan(50);
            p.set("cu", false);
            p.set("cd", false);
            p.scan(50);
        };
        pulse.accept(true, false);
        pulse.accept(true, false);
        pulse.accept(true, false);
        assertEquals(3, p.getLong("c.CV"));
        assertTrue(p.getBool("c.QU"));
        assertFalse(p.getBool("c.QD"));
        pulse.accept(false, true);
        assertEquals(2, p.getLong("c.CV"));
        pulse.accept(true, true);
        assertEquals(2, p.getLong("c.CV"), "simultaneous edges cancel");
        p.set("r", true);
        p.scan(50);
        assertEquals(0, p.getLong("c.CV"));
        assertTrue(p.getBool("c.QD"));
        p.set("r", false);
        p.set("ld", true);
        p.scan(50);
        assertEquals(3, p.getLong("c.CV"));
    }

    // ---- bistables and edges

    @Test
    void srAndRsDominance() {
        StProgram p = ok("VAR s, r : BOOL; a : SR; b : RS; END_VAR a(S1 := s, R := r); b(S := s, R1 := r);");
        p.set("s", true);
        p.set("r", true);
        p.scan(50);
        assertTrue(p.getBool("a.Q1"), "SR: set dominates");
        assertFalse(p.getBool("b.Q1"), "RS: reset dominates");
        p.set("r", false);
        p.scan(50);
        assertTrue(p.getBool("a.Q1") && p.getBool("b.Q1"));
        p.set("s", false);
        p.scan(50);
        assertTrue(p.getBool("a.Q1") && p.getBool("b.Q1"), "latched");
        p.set("r", true);
        p.scan(50);
        assertFalse(p.getBool("a.Q1") || p.getBool("b.Q1"));
    }

    @Test
    void edgeDetectorsFireForOneScan() {
        StProgram p = ok("VAR clk : BOOL; rt : R_TRIG; ft : F_TRIG; END_VAR rt(CLK := clk); ft(CLK := clk);");
        StringBuilder r = new StringBuilder(), f = new StringBuilder();
        for (String s : "0 1 1 0 0 1 0".split(" ")) {
            p.set("clk", s.equals("1"));
            p.scan(50);
            r.append(p.getBool("rt.Q") ? 'R' : '.');
            f.append(p.getBool("ft.Q") ? 'F' : '.');
        }
        assertEquals(".R...R.", r.toString());
        assertEquals("...F..F", f.toString());
    }

    // ---- extras

    @Test
    void blinkAlternates() {
        StProgram p = ok("VAR en : BOOL; b : BLINK; END_VAR b(ENABLE := en, TIMEHIGH := T#200ms, TIMELOW := T#300ms);");
        StringBuilder got = new StringBuilder();
        p.set("en", true);
        for (int i = 0; i < 12; i++) {
            p.scan(100);
            got.append(p.getBool("b.OUT") ? 'X' : '.');
        }
        assertEquals("XX...XX...XX", got.toString());
        p.set("en", false);
        p.scan(100);
        assertFalse(p.getBool("b.OUT"));
        p.set("en", true);
        p.scan(100);
        assertTrue(p.getBool("b.OUT"), "starts with the high time");
    }

    @Test
    void pidDirectionAndAntiWindup() {
        // reverse acting: the output rises while the process value is above the setpoint
        StProgram p = ok("VAR pv : REAL := 60.0; c : PID; END_VAR c(PV := pv, SP := 50.0, KP := 2.0, TI := 0.0, MIN := 0.0, MAX := 100.0, REVERSE := TRUE);");
        p.scan(50);
        assertEquals(20.0, p.get("c.OUT"), 1e-4);
        assertEquals(10.0, p.get("c.ERR"), 1e-4);
        // anti-windup: saturated for a long time, the integral does not grow, so the output leaves the limit at once when the error flips
        StProgram w = ok("VAR pv : REAL; c : PID; END_VAR c(PV := pv, SP := 100.0, KP := 1.0, TI := 1.0, MIN := 0.0, MAX := 10.0);");
        for (int i = 0; i < 400; i++) w.scan(50);
        assertEquals(10.0, w.get("c.OUT"), 1e-4);
        w.set("pv", 100.0);
        w.scan(50);
        assertTrue(w.get("c.OUT") < 10.0 - 1e-6 || w.get("c.OUT") <= 1.0, "output " + w.get("c.OUT"));
    }

    @Test
    void firstScanAndScanTime() {
        StProgram p = ok("VAR n : INT; first : BOOL; dt : TIME; END_VAR IF FIRST_SCAN() THEN n := n + 1; END_IF dt := SCAN_TIME(); first := FIRST_SCAN();");
        p.scan(40);
        p.scan(40);
        assertEquals(1, p.getLong("n"));
        assertEquals(40, p.getLong("dt"));
        assertFalse(p.getBool("first"));
        p.warmStart();
        p.scan(50);
        assertEquals(1, p.getLong("n"), "n was reset by the warm start, then counted once");
    }

    // ---- DRIVE_CTRL: control word of a drive on the network card, status word unpacked
    @Test
    void driveCtrlPacksTheControlWordAndUnpacksTheStatus() {
        StProgram p = run("""
                VAR d : DRIVE_CTRL; ctrl, code : INT; ready, running, atSpeed, fault, braking, warn : BOOL; END_VAR
                d(RUN := TRUE, REVERSE := TRUE, RESET := FALSE, PRESET := 5, STATUS := 16#0B07);
                ctrl := d.CTRL; ready := d.READY; running := d.RUNNING; atSpeed := d.AT_SPEED; fault := d.FAULT; braking := d.BRAKING;
                warn := d.WARNING; code := d.FAULT_CODE;
                """);
        assertEquals(1 | 2 | 5 << 4, p.getLong("ctrl"));
        assertEquals(1.0, p.get("ready"));
        assertEquals(1.0, p.get("running"));
        assertEquals(1.0, p.get("atSpeed"));
        assertEquals(0.0, p.get("fault"));
        assertEquals(0.0, p.get("braking"));
        assertEquals(0.0, p.get("warn"));
        assertEquals(11, p.getLong("code"));
    }
}
