package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StProgramTest {
    private static StProgram ok(String src) {
        StProgram p = StProgram.compile(src, IoBridge.NONE);
        assertTrue(p.ok(), () -> "errors: " + p.errors());
        return p;
    }

    private static String err(String src) {
        StProgram p = StProgram.compile(src, IoBridge.NONE);
        assertFalse(p.ok(), "expected an error");
        return p.errors().get(0).toString();
    }

    // ---- the required tests

    @Test
    void rTrigOnlyOnce() {
        StProgram p = ok("VAR clk : BOOL; q : BOOL; n : INT; END_VAR q := R_TRIG(CLK := clk); IF q THEN n := n + 1; END_IF");
        boolean[] in = {false, true, true, true};
        int trues = 0;
        for (boolean b : in) {
            p.set("clk", b);
            p.scan(50);
            if (p.getBool("q")) trues++;
        }
        assertEquals(1, trues);
        assertEquals(1, p.get("n"));
    }

    @Test
    void fTrigOnlyOnce() {
        StProgram p = ok("VAR clk : BOOL := TRUE; e : F_TRIG; q : BOOL; n : INT; END_VAR e(CLK := clk); q := e.Q; IF q THEN n := n + 1; END_IF");
        int trues = 0;
        for (boolean b : new boolean[] {true, false, false}) {
            p.set("clk", b);
            p.scan(50);
            if (p.getBool("q")) trues++;
        }
        assertEquals(1, trues);
    }

    @Test
    void srSetWins() {
        StProgram p = ok("VAR s, r, q : BOOL; ff : SR; END_VAR ff(S1 := s, R := r); q := ff.Q1;");
        p.set("s", true);
        p.set("r", true);
        p.scan(50);
        assertTrue(p.getBool("q"));
        p.scan(50);
        assertTrue(p.getBool("q"));
    }

    @Test
    void rsResetWins() {
        StProgram p = ok("VAR s, r, q : BOOL; ff : RS; END_VAR ff(S := s, R1 := r); q := ff.Q1;");
        p.set("s", true);
        p.scan(50);
        assertTrue(p.getBool("q"));
        p.set("r", true);
        p.scan(50);
        assertFalse(p.getBool("q"));
    }

    @Test
    void reloadRestoresStateWithoutFalseEdge() {
        String src = "VAR btn : BOOL; edge : BOOL; c : CTU; n : INT; END_VAR edge := R_TRIG(CLK := btn); c(CU := btn, PV := 10); n := c.CV;";
        StProgram a = ok(src);
        for (boolean b : new boolean[] {false, true, false, true}) {   // two presses
            a.set("btn", b);
            a.scan(50);
        }
        assertEquals(2, a.get("n"));
        Map<String, Object> saved = new HashMap<>(a.saveState());
        // the world reloads: a new program object, its state from the save, the button still held
        StProgram b = ok(src);
        b.loadState(saved);
        assertTrue(b.getBool("btn"));
        b.scan(50);
        assertFalse(b.getBool("edge"), "no false edge after loading");
        assertEquals(2, b.get("n"), "counter restored, not counted again");
        b.set("btn", false);
        b.scan(50);
        b.set("btn", true);
        b.scan(50);
        assertTrue(b.getBool("edge"));
        assertEquals(3, b.get("n"));
    }

    @Test
    void freshEdgeDetectorFiresOnTheFirstScanLikeAnIecBlock() {
        StProgram p = ok("VAR btn : BOOL := TRUE; q : BOOL; END_VAR q := R_TRIG(CLK := btn);");
        p.scan(50);
        assertTrue(p.getBool("q"), "the memory of R_TRIG starts FALSE");
        p.scan(50);
        assertFalse(p.getBool("q"));
    }

    // ---- language

    @Test
    void operatorsAndPriority() {
        StProgram p = ok("""
                VAR a : INT; b : REAL; c : BOOL; d : INT; e : INT; f : REAL; g : BOOL; END_VAR
                a := 2 + 3 * 4 - 10 / 3;      (* 2 + 12 - 3 = 11 *)
                b := 7 / 2.0;                  // 3.5
                c := NOT (a > 5) OR a = 11 AND b <> 3.0;
                d := 17 MOD 5 + ABS(-3);
                e := MAX(1, 9, 4) - MIN(5, 2) + LIMIT(0, 42, 10);
                f := SQRT(16.0) + INT_TO_REAL(a) + 2 ** 3;
                g := (5 XOR 3) = 6;
                """);
        p.scan(50);
        assertEquals(11, p.get("a"));
        assertEquals(3.5, p.get("b"), 1e-6);
        assertTrue(p.getBool("c"));
        assertEquals(5, p.get("d"));
        assertEquals(17, p.get("e"));
        assertEquals(23.0, p.get("f"), 1e-5);
        assertTrue(p.getBool("g"));
    }

    @Test
    void bitsSelectionConversions() {
        StProgram p = ok("""
                VAR a, b, e, f, g : INT; c, d : DWORD; r : REAL; s : BOOL; END_VAR
                a := SHL(1, 4); b := SHR(256, 4); c := ROL(16#80000000, 1); d := ROR(1, 1);
                e := SEL(TRUE, 1, 2); f := MUX(2, 10, 20, 30); g := REAL_TO_INT(2.6) + BOOL_TO_INT(TRUE);
                r := INT_TO_REAL(7) / 2; s := INT_TO_BOOL(3);
                """);
        p.scan(50);
        assertEquals(16, p.get("a"));
        assertEquals(16, p.get("b"));
        assertEquals(1, p.get("c"));
        assertEquals(0x80000000L, p.getLong("d"));
        assertEquals(2, p.get("e"));
        assertEquals(30, p.get("f"));
        assertEquals(4, p.get("g"));
        assertEquals(3.5, p.get("r"), 1e-6);
        assertTrue(p.getBool("s"));
    }

    @Test
    void loopsAndCase() {
        StProgram p = ok("""
                VAR i, sum, w, k, cs : INT; END_VAR
                sum := 0;
                FOR i := 1 TO 10 DO sum := sum + i; END_FOR
                w := 0;
                WHILE w < 100 DO w := w + 7; IF w > 50 THEN EXIT; END_IF END_WHILE
                k := 0;
                REPEAT k := k + 1; UNTIL k >= 3 END_REPEAT
                CASE sum OF
                  1..10: cs := 1;
                  55, 56: cs := 2;
                ELSE cs := 3;
                END_CASE
                """);
        p.scan(50);
        assertEquals(55, p.get("sum"));
        assertEquals(56, p.get("w"));
        assertEquals(3, p.get("k"));
        assertEquals(2, p.get("cs"));
    }

    @Test
    void timersCountTime() {
        // IEC timing: the scan where IN rises is time 0; every output changes exactly PT after its edge
        StProgram p = ok("""
                VAR go : BOOL; t1 : TON; t2 : TOF; t3 : TP; a, b, c : BOOL; END_VAR
                t1(IN := go, PT := T#200ms); t2(IN := go, PT := T#100ms); t3(IN := go, PT := T#150ms);
                a := t1.Q; b := t2.Q; c := t3.Q;
                """);
        p.set("go", true);
        StringBuilder ton = new StringBuilder(), tp = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            p.scan(50);
            ton.append(p.getBool("a") ? 'X' : '.');
            tp.append(p.getBool("c") ? 'X' : '.');
            assertTrue(p.getBool("b"), "TOF is TRUE while IN is TRUE");
        }
        assertEquals("....XX", ton.toString(), "TON after 200 ms");
        assertEquals("XXX...", tp.toString(), "TP pulse of 150 ms (3 scans)");
        p.set("go", false);
        StringBuilder tof = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            p.scan(50);
            tof.append(p.getBool("b") ? 'X' : '.');
        }
        assertEquals("XX..", tof.toString(), "TOF 100 ms after IN falls");
        assertFalse(p.getBool("a"));
        p.set("go", true);   // a new pulse
        p.scan(50);
        assertTrue(p.getBool("c"));
    }

    @Test
    void counters() {
        StProgram p = ok("""
                VAR up, down, rst, ld : BOOL; c : CTUD; d : CTD; cv, dv : INT; qu, qd : BOOL; END_VAR
                c(CU := up, CD := down, R := rst, LD := ld, PV := 2); cv := c.CV; qu := c.QU;
                d(CD := down, LD := ld, PV := 2); dv := d.CV; qd := d.Q;
                """);
        p.scan(50);
        for (int i = 0; i < 2; i++) {
            p.set("up", true);
            p.scan(50);
            p.set("up", false);
            p.scan(50);
        }
        assertEquals(2, p.get("cv"));
        assertTrue(p.getBool("qu"));
        p.set("ld", true);
        p.scan(50);
        p.set("ld", false);
        assertEquals(2, p.get("dv"));
        for (int i = 0; i < 2; i++) {
            p.set("down", true);
            p.scan(50);
            p.set("down", false);
            p.scan(50);
        }
        assertEquals(0, p.get("dv"));
        assertTrue(p.getBool("qd"));
    }

    @Test
    void ioBridgeAndAt() {
        boolean[] q = new boolean[8];
        double[] mw = new double[4];
        IoBridge io = new IoBridge() {
            @Override
            public Ref address(String a) {
                if (a.equals("I0.0")) return new Ref() {
                    public Type type() { return Type.BOOL; }
                    public double get() { return 1; }
                    public boolean writable() { return false; }
                };
                if (a.startsWith("Q0.")) {
                    int i = a.charAt(3) - '0';
                    return new Ref() {
                        public Type type() { return Type.BOOL; }
                        public double get() { return q[i] ? 1 : 0; }
                        public void set(double v) { q[i] = v != 0; }
                    };
                }
                if (a.equals("MW1")) return new Ref() {
                    public Type type() { return Type.REAL; }
                    public double get() { return mw[1]; }
                    public void set(double v) { mw[1] = v; }
                };
                return null;
            }

            @Override
            public Ref tag(String name) { return name.equalsIgnoreCase("Start_PB") ? address("I0.0") : null; }
        };
        StProgram p = StProgram.compile("VAR lamp AT %Q0.2 : BOOL; END_VAR lamp := \"Start_PB\"; %Q0.3 := %I0.0 AND lamp; %MW1 := 2.5 * 2;", io);
        assertTrue(p.ok(), () -> p.errors().toString());
        p.scan(50);
        assertTrue(q[2]);
        assertTrue(q[3]);
        assertEquals(5.0, mw[1], 1e-6);
        StProgram bad = StProgram.compile("%I0.0 := TRUE;", io);
        assertTrue(bad.errors().get(0).getMessage().contains("read-only"));
    }

    // ---- errors never crash

    @Test
    void compileErrorsHaveLines() {
        assertTrue(err("VAR x : INT; END_VAR\nx := 1\ny := 2;").startsWith("line 3"), "missing ;");
        assertTrue(err("VAR x : INT; END_VAR x := 1.5;").contains("REAL_TO_INT"));
        assertTrue(err("VAR x : BOOL; END_VAR x := 1;").contains("INT"));
        assertTrue(err("y := 3;").contains("unknown variable y"));
        assertTrue(err("VAR t : TON; END_VAR t(IN := TRUE, XX := T#1s);").contains("no input XX"));
        assertTrue(err("VAR x : INT; END_VAR IF x THEN x := 1; END_IF").contains("BOOL condition"));
        assertTrue(err("VAR x : INT; END_VAR x = 3;").contains(":="));
        assertTrue(err("VAR x : INT; END_VAR (* never closed").contains("comment"));
        assertTrue(err("VAR x : FOO; END_VAR").contains("unknown type"));
    }

    @Test
    void runtimeErrorsStopTheProgramOnly() {
        StProgram p = ok("VAR x, y : INT; END_VAR x := 10 / y;");
        p.scan(50);
        assertNotNull(p.fault());
        assertTrue(p.fault().getMessage().contains("division by zero"));
        StProgram loop = ok("VAR x : INT; END_VAR WHILE TRUE DO x := x + 1; END_WHILE");
        loop.scan(50);
        assertNotNull(loop.fault());
        assertTrue(loop.fault().getMessage().contains("watchdog"));
        assertTrue(loop.lastSteps() <= StProgram.STEP_LIMIT + 1);
    }

    @Test
    void scanOrderIsTheProgramOrder() {
        StProgram p = ok("VAR a, b : INT; END_VAR b := a; a := a + 1;");
        p.scan(50);
        p.scan(50);
        assertEquals(1, p.get("b"));
        assertEquals(2, p.get("a"));
    }

    @Test
    void watchShowsBlockState() {
        StProgram p = ok("VAR btn : BOOL; e : R_TRIG; END_VAR e(CLK := btn);");
        p.set("btn", true);
        p.scan(50);
        String s = p.watch().stream().filter(r -> r[0].equals("e")).findFirst().orElseThrow()[2];
        assertTrue(s.contains("Q=TRUE") && s.contains("M=1"), s);
    }

    @Test
    void programWrapperAndTypedLiterals() {
        StProgram p = ok("PROGRAM Pump\nVAR t : TIME := T#1m30s; i : INT := 16#FF; r : REAL := REAL#2; END_VAR\nt := t + T#500ms;\nEND_PROGRAM");
        p.scan(50);
        assertEquals("Pump", p.name());
        assertEquals(90_500, p.get("t"));
        assertEquals(255, p.get("i"));
        assertEquals(2.0, p.get("r"), 1e-6);
    }

    @Test
    void pidHoldsALevel() {
        // a tank drained by the process, filled by a pump the PID drives (OUT = pump %)
        StProgram p = ok("""
                VAR lvl : REAL := 20.0; pump : REAL; ctl : PID; END_VAR
                ctl(PV := lvl, SP := 50.0, KP := 4.0, TI := 5.0, MIN := 0.0, MAX := 100.0);
                pump := ctl.OUT;
                lvl := lvl + pump * 0.01 - 0.3;
                """);
        for (int i = 0; i < 2000; i++) p.scan(50);
        assertEquals(50.0, p.get("lvl"), 1.0);
        assertEquals(30.0, p.get("pump"), 3.0);
    }

    @Test
    void pidManualIsBumpless() {
        StProgram p = ok("VAR man : BOOL := TRUE; o : REAL; c : PID; END_VAR c(PV := 40.0, SP := 50.0, KP := 2.0, TI := 10.0, MAN := man, MAN_OUT := 60.0); o := c.OUT;");
        p.scan(50);
        assertEquals(60.0, p.get("o"), 1e-6);
        p.set("man", false);
        p.scan(50);
        assertEquals(60.0, p.get("o"), 1.0, "no jump when going back to auto");
    }

    @Test
    void namedMachineSignals() {
        java.util.Map<String, Double> plant = new java.util.HashMap<>(java.util.Map.of("SEP.CRUDE_LVL", 80.0, "SEP.RUN", 0.0));
        IoBridge io = new IoBridge() {
            @Override public Ref address(String a) { return null; }

            @Override
            public Ref tag(String name) {
                String k = name.toUpperCase(java.util.Locale.ROOT);
                if (!k.startsWith("SEP.")) return null;
                boolean cmd = k.equals("SEP.RUN");
                return new Ref() {
                    public Type type() { return cmd ? Type.BOOL : Type.REAL; }
                    public double get() { return plant.getOrDefault(k, 0.0); }
                    public boolean writable() { return cmd; }
                    public void set(double v) { plant.put(k, v); }
                };
            }
        };
        StProgram p = StProgram.compile("SEP.RUN := SEP.CRUDE_LVL > 20.0;", io);
        assertTrue(p.ok(), () -> p.errors().toString());
        p.scan(50);
        assertEquals(1.0, plant.get("SEP.RUN"));
        StProgram bad = StProgram.compile("SEP.CRUDE_LVL := 3.0;", io);
        assertTrue(bad.errors().get(0).getMessage().contains("measure"), bad.errors().toString());
    }
}
