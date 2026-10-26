package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The ST engine inside the PLC: called from OB1, on the PLC's I/O, state saved with the PLC. */
class PlcStTest {
    private static Plc plc(String st) {
        Plc p = new Plc();
        p.blocks.get(1).st = st;   // PROGRAM, called by OB1
        p.blocks.get(1).stLegacy = true;   // the first language: INT is 32 bits, %MW are REAL
        p.tags.put(Operand.of(Operand.I, 0), new String[] {"Start_PB", ""});
        p.running = true;
        return p;
    }

    private static boolean[] in(boolean i0) {
        boolean[] b = new boolean[32];
        b[0] = i0;
        return b;
    }

    @Test
    void stBlockDrivesOutputs() {
        Plc p = plc("VAR e : R_TRIG; n : INT; END_VAR e(CLK := \"Start_PB\"); IF e.Q THEN n := n + 1; END_IF %Q0.1 := n >= 2; %MW0 := INT_TO_REAL(n);");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        for (boolean b : new boolean[] {false, true, false, true}) p.scan(in(b));
        assertTrue(p.bit(Operand.of(Operand.Q, 1)));
        assertEquals(2f, p.value(Operand.of(Operand.MW, 0)));
    }

    @Test
    void stStateSurvivesSaveAndLoad() {
        String src = "VAR e : R_TRIG; n : INT; END_VAR e(CLK := %I0.0); IF e.Q THEN n := n + 1; END_IF %MW1 := INT_TO_REAL(n);";
        Plc a = plc(src);
        for (boolean b : new boolean[] {false, true, false, true}) a.scan(in(b));
        CompoundTag prog = a.programTag(), state = new CompoundTag();
        a.saveState(state);
        Plc b = new Plc();
        b.loadProgram(prog);
        b.loadState(state);
        assertEquals(src, b.blocks.get(1).st);
        b.scan(in(true));   // input still on after loading: no new count
        assertEquals(2f, b.value(Operand.of(Operand.MW, 1)));
        b.scan(in(false));
        b.scan(in(true));
        assertEquals(3f, b.value(Operand.of(Operand.MW, 1)));
    }

    @Test
    void ladderEdgeContactAndPulse() {
        Plc p = new Plc();
        p.running = true;
        p.select(1);
        Plc.cellRow(p, 0, 0, Plc.POS, Operand.of(Operand.I, 0));
        Plc.cellOut(p, 0, Plc.CTU, Operand.of(Operand.C, 0), 99);
        Plc.cellRow(p, 1, 0, Plc.NO, Operand.of(Operand.I, 1));
        Plc.cellOut(p, 1, Plc.TP, Operand.of(Operand.T, 0), 3);
        p.select(0);
        boolean[] i = new boolean[32];
        i[0] = true;
        p.scan(i);        // fresh: no false edge
        assertEquals(0, p.counter[0]);
        i[0] = false;
        p.scan(i);
        i[0] = true;
        p.scan(i);
        p.scan(i);
        assertEquals(1, p.counter[0], "-|P|- passes once per rising edge");
        i[1] = true;
        p.scan(i);
        assertTrue(p.bit(Operand.of(Operand.T, 0)));
        i[1] = false;      // TP keeps going for its 3 ticks
        p.scan(i);
        p.scan(i);
        assertTrue(p.bit(Operand.of(Operand.T, 0)));
        p.scan(i);
        assertFalse(p.bit(Operand.of(Operand.T, 0)));
    }

    @Test
    void stErrorsAreReportedNotThrown() {
        Plc p = plc("VAR x : INT; END_VAR x := ;");
        assertFalse(p.stErrors().isEmpty());
        p.scan(in(true));   // a broken block does nothing
        assertTrue(p.running);
    }

    @Test
    void addresses() {
        assertEquals(Operand.of(Operand.I, 11), Plc.parseAddress("I1.3"));
        assertEquals(Operand.of(Operand.MW, 2), Plc.parseAddress("MW2"));
        assertEquals(Operand.of(Operand.IW, 0), Plc.parseAddress("iw0"));
        assertEquals(-1, Plc.parseAddress("MW99"));
        assertEquals(-1, Plc.parseAddress("I0.8"));
    }

    /** The refinery demo's two programs load and compile (machine signals by name, other PLC's tags, PID, SR, TON, CASE). */
    @Test
    void refineryProgramsCompile() throws Exception {
        for (String f : new String[] {"refinery_plc1_crude.json", "refinery_plc2_conversion.json"}) {
            String text = new String(PlcStTest.class.getResourceAsStream("/mcautomation_ai/examples/" + f).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            Plc p = com.jambonbeurre78.automation.station.ProjectFile.read(text);
            p.peerNames = java.util.Set.of("CRUDE", "CONV");
            assertTrue(p.stErrors().isEmpty(), f + ": " + p.stErrors());
            assertTrue(p.blocks.size() == 2 && p.blocks.get(1).st != null, f);
        }
    }

    /** The crude unit's sequence on a simulated plant: start lever, levels rising, step 50; the stop lever brings it back to 0. */
    @Test
    void crudeUnitSequence() throws Exception {
        String text = new String(PlcStTest.class.getResourceAsStream("/mcautomation_ai/examples/refinery_plc1_crude.json").readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        Plc p = com.jambonbeurre78.automation.station.ProjectFile.read(text);
        p.running = true;
        java.util.Map<String, Double> plant = new java.util.HashMap<>();
        p.external = new Plc.External() {
            public double get(String u, String k) { return plant.getOrDefault(u + "." + k, 0.0); }
            public void set(String u, String k, double v) { plant.put(u + "." + k, v); }
        };
        boolean[] in = new boolean[32];
        in[0] = true;                       // start lever
        int stepAt50 = -1;
        for (int t = 0; t < 2000; t++) {
            // a crude simulation: each running unit fills the next one's feed
            if (p.driveRun[0])   // the crude pump's drive command
                plant.merge("SEP.CRUDE_LVL", 0.5, (a, b) -> Math.min(100, a + b));
            if (plant.getOrDefault("SEP.RUN", 0.0) != 0) plant.merge("FURNACE.FEED_LVL", 0.5, (a, b) -> Math.min(100, a + b));
            if (plant.getOrDefault("FURNACE.RUN", 0.0) != 0) plant.merge("COLUMN.FEED_LVL", 0.5, (a, b) -> Math.min(100, a + b));
            plant.put("FURNACE.FUEL_GAS_LVL", 50.0);
            p.scan(in);
            if (stepAt50 < 0 && p.value(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0)) == 50f) stepAt50 = t;
        }
        assertTrue(stepAt50 > 0, "never reached step 50");
        assertTrue(stepAt50 >= 18 * 20, "steps too fast (timers): " + stepAt50);
        assertEquals(1.0, plant.get("COLUMN.RUN"));
        assertTrue(plant.get("SEP.RATE_SP") >= 10 && plant.get("SEP.RATE_SP") <= 100, "PID output " + plant.get("SEP.RATE_SP"));
        in[0] = false;
        in[1] = true;                       // stop lever
        for (int t = 0; t < 20 * 25; t++) p.scan(in);
        assertEquals(0f, p.value(com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 0)));
        assertEquals(0.0, plant.get("SEP.RUN"));
        assertEquals(0.0, plant.get("COLUMN.RUN"));
    }
}
