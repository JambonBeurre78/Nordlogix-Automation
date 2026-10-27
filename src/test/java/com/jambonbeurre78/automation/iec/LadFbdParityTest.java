package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;

/**
 * The same program written in Structured Text, in LAD and in FBD runs the same code: outputs, memory words and network
 * words are identical on every scan (timers, counters, PID, scaling, DRIVE_CTRL, ROBOT_CTRL).
 */
class LadFbdParityTest {
    private static int i(int n) { return Operand.of(Operand.I, n); }

    private static int m(int n) { return Operand.of(Operand.M, n); }

    private static int mw(int n) { return Operand.of(Operand.MW, n); }

    /** A controller in IEC mode with the tags the scenarios use; block PROGRAM (1) is the one under test. */
    private static Plc base() {
        Plc p = new Plc();
        p.running = true;
        p.tags.put(mw(0), new String[] {"PV", ""});
        p.tags.put(mw(1), new String[] {"Out", ""});
        p.tags.put(mw(2), new String[] {"Tmp", ""});
        p.select(1);
        return p;
    }

    private static Plc st(String src) {
        Plc p = base();
        p.blocks.get(1).st = src;
        return p;
    }

    /** LAD or FBD: a network with its contacts in row A and B, and one output. */
    private static void net(Plc p, int r, boolean fbd, int[] rowA, int[] rowB, int outType, int outOp) {
        Plc.cellRow(p, r, 0, rowA);
        if (rowB != null) Plc.cellRow(p, r, 1, rowB);
        if (fbd) p.gates[r] = 1;
        p.outType[r] = outType;
        p.outOp[r] = outOp;
    }

    private static void box(Plc p, int r, boolean fbd, int[] rowA, String code) {
        net(p, r, fbd, rowA, null, Plc.BOX, 0);
        p.boxes[r] = code;
    }

    private static void cond(Plc p, int r, String c) {
        p.conds[r] = c;
    }

    /** Runs N scans; each scan sets the inputs, then records the outputs and the words. */
    private static List<String> run(Plc p, int scans, IntFunction<boolean[]> bits, Consumer<int[]> words) {
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        List<String> log = new ArrayList<>();
        for (int k = 0; k < scans; k++) {
            if (words != null) words.accept(new int[] {k});
            boolean[] in = bits.apply(k);
            p.scan(in);
            StringBuilder b = new StringBuilder();
            for (int q = 0; q < 8; q++) b.append(p.out[q] ? '1' : '0');
            for (int q = 0; q < 4; q++) b.append(' ').append(p.value(mw(q)));
            for (int q = 8; q < 12; q++) b.append(' ').append(p.value(Operand.of(Operand.QW, q)));
            log.add(b.toString());
        }
        return log;
    }

    private static boolean[] pattern(int k, int[]... groups) {
        boolean[] b = new boolean[32];
        for (int[] g : groups) for (int x : g) b[x] = true;
        return b;
    }

    private static void sameEverywhere(List<String> st, List<String> lad, List<String> fbd) {
        assertEquals(st, lad, "LAD differs from ST");
        assertEquals(st, fbd, "FBD differs from ST");
        assertTrue(new java.util.HashSet<>(st).size() > 1, "the scenario must do something: " + st);
    }

    @Test
    void startStopLatch() {
        IntFunction<boolean[]> in = k -> pattern(k, k >= 2 && k < 5 ? new int[] {0} : k == 8 ? new int[] {1} : new int[] {});
        var s = run(st("%M0.0 := (%I0.0 OR %M0.0) AND NOT %I0.1; %Q0.0 := %M0.0;"), 12, in, null);
        List<List<String>> r = new ArrayList<>();
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            net(p, 0, fbd, new int[] {Plc.NO, i(0), Plc.NC, i(1)}, new int[] {Plc.NO, m(0), Plc.NC, i(1)}, Plc.COIL, m(0));
            net(p, 1, fbd, new int[] {Plc.NO, m(0)}, null, Plc.COIL, Operand.of(Operand.Q, 0));
            r.add(run(p, 12, in, null));
        }
        sameEverywhere(s, r.get(0), r.get(1));
    }

    @Test
    void timersOnOffPulse() {
        IntFunction<boolean[]> in = k -> pattern(k, k >= 1 && k < 9 ? new int[] {0, 1} : k >= 12 && k < 14 ? new int[] {0, 1} : new int[] {1});
        for (String fb : new String[] {"TON", "TOF", "TP"}) {
            var s = run(st("VAR t : " + fb + "; END_VAR IF %I0.1 THEN t(IN := %I0.0, PT := T#200ms); END_IF %Q0.0 := t.Q;"), 20, in, null);
            List<List<String>> r = new ArrayList<>();
            for (boolean fbd : new boolean[] {false, true}) {
                Plc p = base();
                box(p, 0, fbd, new int[] {Plc.NO, i(1)}, fb + "(IN := %I0.0, PT := T#200ms, Q => %Q0.0)");
                r.add(run(p, 20, in, null));
            }
            sameEverywhere(s, r.get(0), r.get(1));
        }
    }

    @Test
    void timerWithANamedInstanceBox() {
        IntFunction<boolean[]> in = k -> pattern(k, k >= 2 ? new int[] {0} : new int[] {});
        var s = run(st("VAR ton_1 : TON; END_VAR ton_1(IN := %I0.0, PT := T#150ms); %Q0.0 := ton_1.Q;"), 10, in, null);
        BoxCall c = BoxCall.of(BlockCatalog.find("TON"), 0);
        c.in.put("IN", "%I0.0");
        c.in.put("PT", "T#150ms");
        c.out.put("Q", "%Q0.0");
        Plc p = base();
        box(p, 0, false, new int[] {}, c.format(BlockCatalog.find("TON")));
        assertTrue(p.boxes[0].startsWith("VAR ton_1 : TON; END_VAR"), p.boxes[0]);
        assertEquals(s, run(p, 10, in, null));
    }

    @Test
    void counters() {
        IntFunction<boolean[]> in = k -> pattern(k, (k % 2 == 1 ? new int[] {0} : new int[] {}), k == 9 ? new int[] {1} : new int[] {});
        // CTU: Q at PV, CV to a memory word; R clears
        var s = run(st("VAR c : CTU; END_VAR c(CU := %I0.0, R := %I0.1, PV := 3); %Q0.0 := c.Q; %MW3 := c.CV;"), 14, k -> {
            boolean[] b = in.apply(k);
            b[1] = k == 9;
            return b;
        }, null);
        List<List<String>> r = new ArrayList<>();
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            box(p, 0, fbd, new int[] {}, "CTU(CU := %I0.0, R := %I0.1, PV := 3, Q => %Q0.0, CV => %MW3)");
            r.add(run(p, 14, k -> {
                boolean[] b = in.apply(k);
                b[1] = k == 9;
                return b;
            }, null));
        }
        sameEverywhere(s, r.get(0), r.get(1));
        // CTD and CTUD
        var s2 = run(st("VAR c : CTUD; END_VAR c(CU := %I0.0, CD := %I0.1, R := FALSE, LD := FALSE, PV := 2); %Q0.0 := c.QU; %Q0.1 := c.QD; %MW3 := c.CV;"), 14,
                k -> pattern(k, k % 4 == 1 ? new int[] {0} : k % 4 == 3 ? new int[] {1} : new int[] {}), null);
        Plc p = base();
        box(p, 0, false, new int[] {}, "CTUD(CU := %I0.0, CD := %I0.1, R := FALSE, LD := FALSE, PV := 2, QU => %Q0.0, QD => %Q0.1, CV => %MW3)");
        assertEquals(s2, run(p, 14, k -> pattern(k, k % 4 == 1 ? new int[] {0} : k % 4 == 3 ? new int[] {1} : new int[] {}), null));
    }

    @Test
    void pidStep() {
        Consumer<int[]> pv = null;
        String stSrc = "VAR p : PID; END_VAR p(PV := \"PV\", SP := 50.0, KP := 2.0, TI := 10.0, TD := 0.5, MIN := 0.0, MAX := 100.0); \"Out\" := p.OUT;";
        String call = "PID(PV := \"PV\", SP := 50.0, KP := 2.0, TI := 10.0, TD := 0.5, MIN := 0.0, MAX := 100.0, OUT => \"Out\")";
        List<List<String>> r = new ArrayList<>();
        Plc ps = st(stSrc);
        var s = run(ps, 30, k -> pattern(k), w -> ps.mw[0] = 20f + w[0] * 2f);
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            box(p, 0, fbd, new int[] {}, call);
            r.add(run(p, 30, k -> pattern(k), w -> p.mw[0] = 20f + w[0] * 2f));
        }
        sameEverywhere(s, r.get(0), r.get(1));
    }

    @Test
    void scalingAndMathWithAConditionAndTwoBoxes() {
        String stSrc = "IF %MW0 > 5 THEN \"Tmp\" := NORM_X(MIN := 0.0, VALUE := \"PV\", MAX := 1000.0); \"Out\" := SCALE_X(MIN := 0.0, VALUE := \"Tmp\", MAX := 100.0); %MW3 := ADD(IN1 := %MW0, IN2 := 2); END_IF";
        // %MW0 is the REAL tag PV: INT view of the same cell for the condition
        Plc ps = st(stSrc);
        var s = run(ps, 12, k -> pattern(k), w -> ps.mw[0] = w[0] * 100f);
        List<List<String>> r = new ArrayList<>();
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            box(p, 0, fbd, new int[] {}, "\"Tmp\" := NORM_X(MIN := 0.0, VALUE := \"PV\", MAX := 1000.0);");
            cond(p, 0, "GT(IN1 := %MW0, IN2 := 5)");
            box(p, 1, fbd, new int[] {}, "\"Out\" := SCALE_X(MIN := 0.0, VALUE := \"Tmp\", MAX := 100.0);");
            cond(p, 1, "GT(IN1 := %MW0, IN2 := 5)");
            box(p, 2, fbd, new int[] {}, "%MW3 := ADD(IN1 := %MW0, IN2 := 2);");
            cond(p, 2, "%MW0 > 5");
            r.add(run(p, 12, k -> pattern(k), w -> p.mw[0] = w[0] * 100f));
        }
        sameEverywhere(s, r.get(0), r.get(1));
    }

    @Test
    void driveControlWord() {
        String stSrc = "VAR d : DRIVE_CTRL; END_VAR d(RUN := %I0.0, REVERSE := %I0.1, RESET := %I0.2, PRESET := 3, STATUS := %IW8); "
                + "%QW8 := d.CTRL; %Q0.1 := d.RUNNING; %Q0.2 := d.FAULT; %Q0.3 := d.AT_SPEED;";
        String call = "DRIVE_CTRL(RUN := %I0.0, REVERSE := %I0.1, RESET := %I0.2, PRESET := 3, STATUS := %IW8, CTRL => %QW8, RUNNING => %Q0.1, FAULT => %Q0.2, AT_SPEED => %Q0.3)";
        IntFunction<boolean[]> in = k -> pattern(k, k >= 2 && k < 8 ? new int[] {0} : new int[] {}, k >= 5 && k < 7 ? new int[] {1} : new int[] {}, k == 10 ? new int[] {2} : new int[] {});
        Consumer<Plc> unused = null;
        Plc ps = st(stSrc);
        var s = run(ps, 14, in, w -> ps.iw[8] = w[0] < 3 ? 1f : w[0] < 8 ? 7f : w[0] < 10 ? (8f + 256f * 2f) : 1f);
        List<List<String>> r = new ArrayList<>();
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            box(p, 0, fbd, new int[] {}, call);
            r.add(run(p, 14, in, w -> p.iw[8] = w[0] < 3 ? 1f : w[0] < 8 ? 7f : w[0] < 10 ? (8f + 256f * 2f) : 1f));
        }
        sameEverywhere(s, r.get(0), r.get(1));
    }

    @Test
    void robotControlWord() {
        String stSrc = "VAR r : ROBOT_CTRL; END_VAR r(RUN := %I0.0, RESET := %I0.1, PROGRAM := 2, STEP := %I0.2, INPUTS := 5, STATUS := %IW8, STEPW := %IW9); "
                + "%QW8 := r.CTRL; %Q0.1 := r.RUNNING; %Q0.2 := r.FAULT; %Q0.3 := r.HOLDING; %MW3 := r.STEP_NO;";
        String call = "ROBOT_CTRL(RUN := %I0.0, RESET := %I0.1, PROGRAM := 2, STEP := %I0.2, INPUTS := 5, STATUS := %IW8, STEPW := %IW9, CTRL => %QW8, "
                + "RUNNING => %Q0.1, FAULT => %Q0.2, HOLDING => %Q0.3, STEP_NO => %MW3)";
        IntFunction<boolean[]> in = k -> pattern(k, k >= 1 && k < 9 ? new int[] {0} : new int[] {}, k == 6 ? new int[] {2} : new int[] {});
        Consumer<int[]> feed = null;
        Plc ps = st(stSrc);
        var s = run(ps, 12, in, w -> {
            ps.iw[8] = w[0] < 2 ? 1f : w[0] < 7 ? (2f + 32f) : 1f + 8f + 256f * 3f;
            ps.iw[9] = w[0] % 5 + 1;
        });
        List<List<String>> r = new ArrayList<>();
        for (boolean fbd : new boolean[] {false, true}) {
            Plc p = base();
            box(p, 0, fbd, new int[] {}, call);
            r.add(run(p, 12, in, w -> {
                p.iw[8] = w[0] < 2 ? 1f : w[0] < 7 ? (2f + 32f) : 1f + 8f + 256f * 3f;
                p.iw[9] = w[0] % 5 + 1;
            }));
        }
        sameEverywhere(s, r.get(0), r.get(1));
    }

    @Test
    void aNetworkWithOnlyAConditionAndEdgeAndLatchBoxes() {
        // SR latch box and an R_TRIG box behind a condition-only network
        IntFunction<boolean[]> in = k -> pattern(k, k == 2 ? new int[] {0} : new int[] {}, k == 6 ? new int[] {1} : new int[] {});
        var s = run(st("VAR sr : SR; e : R_TRIG; END_VAR sr(S1 := %I0.0, R := %I0.1); %Q0.0 := sr.Q1; e(CLK := %Q0.0); %Q0.1 := e.Q;"), 10, in, null);
        Plc p = base();
        box(p, 0, false, new int[] {}, "SR(S1 := %I0.0, R := %I0.1, Q1 => %Q0.0)");
        box(p, 1, true, new int[] {}, "R_TRIG(CLK := %Q0.0, Q => %Q0.1)");
        assertEquals(s, run(p, 10, in, null));
        // a network with a condition and no contact: the coil follows the condition
        Plc c = base();
        net(c, 0, false, new int[] {}, null, Plc.COIL, Operand.of(Operand.Q, 4));
        cond(c, 0, "%I0.0 AND NOT %I0.1");
        var rc = run(c, 4, k -> pattern(k, k == 1 ? new int[] {0} : k == 2 ? new int[] {0, 1} : new int[] {}), null);
        assertEquals(List.of('0', '1', '0', '0'), rc.stream().map(x -> x.charAt(4)).toList());
    }

    @Test
    void conditionsAndCommentsSurviveSaveLoadAndTheProjectFile() throws Exception {
        Plc p = base();
        box(p, 3, false, new int[] {Plc.NO, i(0)}, "%MW3 := 1;");
        cond(p, 3, "%MW0 > 5");
        p.comments[3] = "x".repeat(900);
        p.titles[3] = "A long title of a network, well above twenty-four characters";
        var tag = p.programTag();
        Plc q = new Plc();
        q.loadProgram(tag);
        q.select(1);
        assertEquals("%MW0 > 5", q.conds[3]);
        assertEquals(900, q.comments[3].length());
        assertTrue(q.titles[3].startsWith("A long title of a network, well above"));
        String json = com.jambonbeurre78.automation.station.ProjectFile.write(p);
        assertTrue(json.contains("\"cond\": \"%MW0 > 5\"") && json.contains("\"comment\""), json);
        Plc back = com.jambonbeurre78.automation.station.ProjectFile.read(json);
        back.select(1);
        assertEquals("%MW0 > 5", back.conds[3]);
        assertEquals(900, back.comments[3].length());
    }

    @Test
    void monitoringValuesOfBoxesAndPins() {
        Plc p = base();
        box(p, 0, false, new int[] {}, "VAR ton_1 : TON; END_VAR ton_1(IN := %I0.0, PT := T#150ms, Q => %Q0.0);");
        for (int k = 0; k < 6; k++) p.scan(pattern(k, new int[] {0}));
        var v = p.boxValues(1, 0);
        assertEquals("TRUE", v.get("TON_1.IN"), v.toString());
        assertEquals("TRUE", v.get("TON_1.Q"), v.toString());
        assertTrue(v.containsKey("TON_1.ET"), v.toString());
        p.mw[0] = 12.5f;
        assertEquals("12.5", p.evalPin("\"PV\"", "REAL"));
        assertEquals("TRUE", p.evalPin("GT(IN1 := \"PV\", IN2 := 5)", "BOOL"));
        assertEquals("", p.evalPin("nonsense(", "REAL"));
    }
}
