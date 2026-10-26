package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.station.ProjectFile;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** Ladder / FBD: BOX outputs that call functions and function blocks, and the size of the editor. */
class LadderBoxTest {
    private static boolean[] in(boolean... b) {
        boolean[] x = new boolean[32];
        System.arraycopy(b, 0, x, 0, b.length);
        return x;
    }

    private static int i(int n) { return Operand.of(Operand.I, n); }

    /** PROGRAM block: network 0 = contact I0.0 -> BOX(code). */
    private static Plc withBox(String code) {
        Plc p = new Plc();
        p.running = true;
        p.select(1);
        Plc.cellRow(p, 0, 0, Plc.NO, i(0));
        p.outType[0] = Plc.BOX;
        p.boxes[0] = code;
        return p;
    }

    @Test
    void aBoxCallsAStandardBlockWhileTheNetworkHasPower() {
        Plc p = withBox("TON(IN := %I0.1, PT := T#100ms, Q => %Q0.0)");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        boolean[] q = new boolean[6];
        for (int k = 0; k < 6; k++) {
            p.scan(in(true, true));
            q[k] = p.out[0];
        }
        assertArrayEquals(new boolean[] {false, false, true, true, true, true}, q, "IEC TON: Q one PT after the rise");
        // no power: the block is not executed, its outputs stay as they were (like a function block box in LAD)
        p.scan(in(false, true));
        assertTrue(p.out[0]);
    }

    @Test
    void aBoxCallsAUserBlockOfAnotherBlock() {
        Plc p = withBox("Lamp(on := %I0.1, lit => %Q0.1)");
        p.blocks.get(2).st = "FUNCTION_BLOCK Lamp VAR_INPUT on : BOOL; END_VAR VAR_OUTPUT lit : BOOL; END_VAR VAR e : R_TRIG; END_VAR "
                + "e(CLK := on); IF e.Q THEN lit := NOT lit; END_IF END_FUNCTION_BLOCK";
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        boolean[] seen = new boolean[5];
        boolean[] btn = {false, true, true, false, true};
        for (int k = 0; k < 5; k++) {
            p.scan(in(true, btn[k]));
            seen[k] = p.out[1];
        }
        assertArrayEquals(new boolean[] {false, true, true, true, false}, seen, "the lamp toggles on each press");
    }

    @Test
    void aBoxCallsFunctionsAndTheLibrary() {
        Plc p = withBox("%MD0 := Twice(LIMIT(0, %MD1, 50)) + REAL_TO_DINT(SQRT(16.0))");
        p.blocks.get(2).st = "FUNCTION Twice : DINT VAR_INPUT n : DINT; END_VAR Twice := n * 2; END_FUNCTION";
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.mw[1] = 70f;
        p.scan(in(true));
        assertEquals(104f, p.value(Operand.of(Operand.MW, 0)));
    }

    @Test
    void aBoxWithoutContactsRunsAlways() {
        Plc p = new Plc();
        p.running = true;
        p.select(1);
        p.outType[3] = Plc.BOX;
        p.boxes[3] = "%MD2 := %MD2 + 1;";
        p.scan(in());
        p.scan(in());
        assertEquals(2f, p.value(Operand.of(Operand.MW, 2)));
    }

    @Test
    void boxErrorsAreListedWithTheirNetwork() {
        Plc p = withBox("Nothing(1)");
        assertEquals(1, p.stErrors().size());
        assertTrue(p.stErrors().get(0).contains("PROGRAM #1"), p.stErrors().toString());
        var res = com.jambonbeurre78.automation.station.Compiler.check(p);
        assertTrue(res.errors > 0);
        Plc q = withBox("");
        assertTrue(com.jambonbeurre78.automation.station.Compiler.check(q).errors > 0, "an empty BOX is an error");
    }

    @Test
    void aBoxFaultStopsTheCpu() {
        Plc p = withBox("%MD0 := 10 / %MD1;");
        p.scan(in(true));
        assertFalse(p.running);
        assertEquals("PROGRAM #1", p.faultBlock);
        p.mw[1] = 5f;
        p.start(false);
        p.scan(in(true));
        assertTrue(p.running);
        assertEquals(2f, p.value(Operand.of(Operand.MW, 0)));
    }

    @Test
    void boxStateSurvivesTheWorldAndARestartResetsIt() {
        Plc p = withBox("TON(IN := TRUE, PT := T#10s)");
        for (int k = 0; k < 4; k++) p.scan(in(true));
        CompoundTag prog = p.programTag(), state = new CompoundTag();
        p.saveState(state);
        Plc q = new Plc();
        q.loadProgram(prog);
        q.loadState(state);
        q.running = true;
        assertEquals("TON(IN := TRUE, PT := T#10s)", q.blocks.get(1).boxes[0]);
        q.scan(in(true));
        var tonState = q.blocks.get(1).boxProg[0].saveState();
        assertEquals(200L, tonState.values().stream().filter(v -> v instanceof Long l && l == 200L).findFirst().orElse(-1L), "ET kept: 4 scans before, the 5th adds 50");
        q.stop();
        q.start(false);
        q.scan(in(true));
        assertTrue(q.blocks.get(1).boxProg[0].saveState().values().stream().noneMatch(v -> v instanceof Long l && l == 200L), "a warm restart resets a box instance");
    }

    @Test
    void downloadingAProgramKeepsTheStateOfItsBoxes() {
        Plc p = withBox("TON(IN := TRUE, PT := T#10s)");
        for (int k = 0; k < 3; k++) p.scan(in(true));
        Plc copy = new Plc();
        copy.loadProgram(p.programTag());
        p.copyProgramFrom(copy);
        p.scan(in(true));
        long et = p.blocks.get(1).boxProg[0].saveState().values().stream().filter(v -> v instanceof Long l && l >= 100 && l <= 300).mapToLong(v -> (Long) v).max().orElse(-1);
        assertEquals(150L, et);
    }

    @Test
    void boxesAreSavedInProjectFiles() throws Exception {
        Plc p = withBox("TON(IN := %I0.1, PT := T#2s, Q => %Q0.0)");
        String text = ProjectFile.write(p);
        assertTrue(text.contains("\"BOX\"") && text.contains("TON(IN := %I0.1"), text);
        assertTrue(text.contains("nx-studio-2"));
        Plc q = ProjectFile.read(text);
        assertEquals(Plc.BOX, q.blocks.get(1).outType[0]);
        assertEquals(p.blocks.get(1).boxes[0], q.blocks.get(1).boxes[0]);
        // a wrong code is reported when the file is read
        String bad = text.replace("TON(IN", "NOTON(IN");
        var e = assertThrows(ProjectFile.Problems.class, () -> ProjectFile.read(bad));
        assertTrue(e.list.get(0).contains("code"), e.list.toString());
        // files of the first format still load
        String old = text.replace("nx-studio-2", "nx-studio-1");
        assertEquals(Plc.BOX, ProjectFile.read(old).blocks.get(1).outType[0]);
    }

    // ---- editor size

    @Test
    void programsOfAnotherSizeLoadIntoTheCurrentOne() {
        int r0 = Plc.RUNGS, c0 = Plc.COLS, b0 = Plc.MAX_BLOCKS;
        try {
            Plc small = new Plc();
            assertEquals(30, small.rungs);
            assertEquals(6, small.cols);
            small.select(1);
            Plc.cellRow(small, 2, 0, Plc.NO, i(0), Plc.NC, i(1), Plc.POS, i(2));
            Plc.cellRow(small, 2, 1, Plc.NO, i(3));
            small.outType[2] = Plc.COIL;
            small.outOp[2] = Operand.of(Operand.Q, 4);
            small.titles[29] = "last";
            CompoundTag saved = small.programTag();
            Plc.RUNGS = 100;
            Plc.COLS = 9;
            Plc.MAX_BLOCKS = 40;
            Plc big = new Plc();
            assertEquals(100, big.rungs);
            assertEquals(9, big.cols);
            assertEquals(40, big.maxBlocks);
            big.loadProgram(saved);
            big.select(1);
            assertEquals(Plc.cell(Plc.NO, i(0)), big.contacts[2][0]);
            assertEquals(Plc.cell(Plc.NC, i(1)), big.contacts[2][1]);
            assertEquals(Plc.cell(Plc.POS, i(2)), big.contacts[2][2]);
            assertEquals(Plc.cell(Plc.NO, i(3)), big.contacts[2][9], "the second row starts at column 9 of the wider editor");
            assertEquals("last", big.titles[29]);
            assertEquals("", big.titles[99]);
            // and the wider program runs: contact in column 8
            big.running = true;
            Plc.cellRow(big, 3, 0, Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(0), Plc.NO, i(5));
            big.outType[3] = Plc.COIL;
            big.outOp[3] = Operand.of(Operand.Q, 7);
            big.scan(in(true, false, false, false, false, true));
            assertTrue(big.out[7], "the 9th contact conducts");
            big.scan(in(true));
            assertFalse(big.out[7]);
            // saved wider, loaded narrower: what does not fit is dropped, nothing crashes
            CompoundTag wide = big.programTag();
            Plc.RUNGS = 30;
            Plc.COLS = 6;
            Plc.MAX_BLOCKS = 11;
            Plc narrow = new Plc();
            narrow.loadProgram(wide);
            narrow.select(1);
            assertEquals(Plc.cell(Plc.NO, i(0)), narrow.contacts[2][0]);
            assertEquals(Plc.cell(Plc.NO, i(3)), narrow.contacts[2][6]);
            assertEquals(30, narrow.rungs);
        } finally {
            Plc.RUNGS = r0;
            Plc.COLS = c0;
            Plc.MAX_BLOCKS = b0;
        }
    }

    @Test
    void theNumberOfBlocksFollowsTheConfig() {
        int b0 = Plc.MAX_BLOCKS;
        try {
            Plc.MAX_BLOCKS = 14;
            Plc p = new Plc();
            int added = 0;
            while (p.addBlock() >= 0) added++;
            assertEquals(14 - 3, added);
            Plc.MAX_BLOCKS = 40;
            Plc q = new Plc();
            added = 0;
            while (q.addBlock() >= 0) added++;
            assertEquals(40 - 3, added);
        } finally {
            Plc.MAX_BLOCKS = b0;
        }
    }
}
