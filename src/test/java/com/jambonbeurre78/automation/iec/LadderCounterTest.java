package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import org.junit.jupiter.api.Test;

/** Ladder CTD like TIA: counts down on each rising edge, Q at CV <= 0, RES loads PV (LD). */
class LadderCounterTest {
    private static boolean[] in(boolean cd, boolean ld) {
        boolean[] b = new boolean[32];
        b[0] = cd;
        b[1] = ld;
        return b;
    }

    @Test
    void ctdCountsDownAndLoads() {
        Plc p = new Plc();
        int c0 = Operand.of(Operand.C, 0);
        p.contacts[0][0] = Plc.cell(Plc.NO, Operand.of(Operand.I, 0));
        p.outType[0] = Plc.CTD;
        p.outOp[0] = c0;
        p.preset[0] = 3;
        p.contacts[1][0] = Plc.cell(Plc.NO, Operand.of(Operand.I, 1));
        p.outType[1] = Plc.CRES;
        p.outOp[1] = c0;
        p.running = true;
        p.scan(in(false, true));               // LD: CV = PV
        p.scan(in(false, false));
        assertEquals(3, p.counter[0]);
        assertFalse(p.bit(c0));
        for (int k = 0; k < 3; k++) {
            p.scan(in(true, false));
            p.scan(in(false, false));
        }
        assertEquals(0, p.counter[0]);
        assertTrue(p.bit(c0));
        p.scan(in(false, true));               // load again
        assertEquals(3, p.counter[0]);
        assertFalse(p.bit(c0));
    }
}
