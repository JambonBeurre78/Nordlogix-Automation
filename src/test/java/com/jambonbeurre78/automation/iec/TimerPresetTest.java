package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.TagType;
import com.jambonbeurre78.automation.station.ProjectFile;
import org.junit.jupiter.api.Test;

/** Changing the T of a timer: TIME literals, a PT changed while the TON runs, a PT bound to a Time tag, ST, project files. */
class TimerPresetTest {
    private static boolean[] in(boolean i0) {
        boolean[] b = new boolean[32];
        b[0] = i0;
        return b;
    }

    private static Plc tonPlc(int preset) {
        Plc p = new Plc();
        p.contacts[0][0] = Plc.cell(Plc.NO, Operand.of(Operand.I, 0));
        Plc.cellOut(p, 0, Plc.TON, Operand.of(Operand.T, 0), preset);
        p.running = true;
        return p;
    }

    private static int scansUntilDone(Plc p, int max) {
        for (int k = 1; k <= max; k++) {
            p.scan(in(true));
            if (p.bit(Operand.of(Operand.T, 0))) return k;
        }
        return -1;
    }

    // ---- TIME literals

    @Test
    void timeLiteralsOfAPresetField() {
        assertEquals(40, IecTime.parse("T#2s"));
        assertEquals(40, IecTime.parse("2s"));
        assertEquals(30, IecTime.parse("1500ms"));
        assertEquals(1800, IecTime.parse("T#1m30s"));
        assertEquals(74460, IecTime.parse("T#1h2m3s4ms"));
        assertEquals(3_723_004L, IecTime.parseMs("T#1h2m3s4ms"));
        assertEquals(1500L, IecTime.parseMs("1500ms"));
        assertEquals(90_000L, IecTime.parseMs("T#1m30s"));
        assertEquals(40, IecTime.parse("2"), "a bare number is seconds");
        assertEquals(-1, IecTime.parse("T#5x"));
    }

    @Test
    void timeValuesOfATimeTag() {
        assertEquals(2000f, TagType.parseValue("T#2s"));
        assertEquals(2000f, TagType.parseValue("2s"));
        assertEquals(1500f, TagType.parseValue("1500ms"));
        assertEquals(90_000f, TagType.parseValue("T#1m30s"));
        assertEquals(1234f, TagType.parseValue("T#1s234ms"), "milliseconds are kept");
        assertEquals(2000f, TagType.parseValue("2", TagType.TIME), "a bare number in a Time tag is seconds");
        assertEquals(2.5f, TagType.parseValue("2.5", TagType.REAL), "other types keep the number");
        assertEquals(255f, TagType.parseValue("16#FF"));
        assertNull(TagType.parseValue("T#5x"));
    }

    // ---- a running TON

    @Test
    void presetChangedWhileTheTimerRuns() {
        Plc p = tonPlc(40);
        for (int k = 0; k < 10; k++) p.scan(in(true));
        assertFalse(p.bit(Operand.of(Operand.T, 0)));
        assertEquals(10, p.timerEt[0]);
        p.preset[0] = IecTime.parse("T#0.25s");   // 5 ticks: reached at once, no restart of the timer
        p.scan(in(true));
        assertTrue(p.bit(Operand.of(Operand.T, 0)), "the new PT is used on the next scan");
        assertEquals(5, p.timerPt[0]);
        p.preset[0] = IecTime.parse("T#2s");
        p.scan(in(true));
        assertFalse(p.bit(Operand.of(Operand.T, 0)), "a longer PT: not done any more");
    }

    @Test
    void presetBoundToATimeTag() {
        Plc p = tonPlc(0);
        int md = Operand.of(Operand.MW, 10);
        p.tags.put(md, new String[]{"Delay", ""});
        p.setTagType(md, TagType.TIME);
        p.preset[0] = Plc.presetBind(md);
        assertEquals(md, Plc.presetOp(p.preset[0]));
        assertEquals(-1, Plc.presetOp(40));
        p.mw[10] = 3000f;   // T#3s
        assertEquals(60, scansUntilDone(p, 100));
        p.scan(in(false));
        p.setValue(md, 500f);   // modified online (tag table, HMI, ST): T#500ms
        assertEquals(10, p.presetNow(0));
        assertEquals(10, scansUntilDone(p, 100));
        p.scan(in(false));
        p.mw[10] = 0f;
        assertEquals(0, p.presetNow(0));
    }

    @Test
    void counterPresetBoundToATag() {
        Plc p = new Plc();
        p.contacts[0][0] = Plc.cell(Plc.NO, Operand.of(Operand.I, 0));
        Plc.cellOut(p, 0, Plc.CTU, Operand.of(Operand.C, 0), Plc.presetBind(Operand.of(Operand.MW, 2)));
        p.running = true;
        p.mw[2] = 2f;
        for (int k = 0; k < 2; k++) {
            p.scan(in(true));
            p.scan(in(false));
        }
        assertTrue(p.bit(Operand.of(Operand.C, 0)));
        p.mw[2] = 5f;
        p.scan(in(false));
        assertFalse(p.bit(Operand.of(Operand.C, 0)), "PV raised online");
    }

    @Test
    void boundPresetSurvivesSaveAndLoad() {
        Plc p = tonPlc(0);
        p.preset[0] = Plc.presetBind(Operand.of(Operand.MW, 10));
        Plc back = new Plc();
        back.loadProgram(p.programTag());
        assertEquals(Plc.presetBind(Operand.of(Operand.MW, 10)), back.preset[0]);
        assertEquals(0, back.presetNow(0));
        back.mw[10] = 1000f;
        assertEquals(20, back.presetNow(0));
    }

    // ---- ST

    @Test
    void stTimerWithLiteralAndTimeTag() {
        Plc p = new Plc();
        int md = Operand.of(Operand.MW, 4);
        p.tags.put(md, new String[]{"Delay", ""});
        p.setTagType(md, TagType.TIME);
        p.blocks.get(1).st = "VAR a, b : TON; END_VAR a(IN := %I0.0, PT := T#2s); b(IN := %I0.0, PT := Delay); %Q0.0 := a.Q; %Q0.1 := b.Q;";
        p.running = true;
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.mw[4] = 500f;
        int doneB = -1, doneA = -1;
        for (int k = 1; k <= 60; k++) {
            p.scan(in(true));
            if (doneB < 0 && p.bit(Operand.of(Operand.Q, 1))) doneB = k;
            if (doneA < 0 && p.bit(Operand.of(Operand.Q, 0))) doneA = k;
        }
        assertTrue(doneB > 0 && doneB <= 12, "PT from the Time tag: " + doneB);
        assertTrue(doneA >= 38 && doneA <= 42, "PT := T#2s: " + doneA);
        // modify the Time variable online: the running timer takes it
        p.scan(in(false));
        p.setValue(md, 1000f);
        int again = -1;
        for (int k = 1; k <= 60 && again < 0; k++) {
            p.scan(in(true));
            if (p.bit(Operand.of(Operand.Q, 1))) again = k;
        }
        assertTrue(again >= 18 && again <= 22, "after the online change: " + again);
    }

    // ---- project files

    @Test
    void projectFileKeepsConstantAndBoundPresets() throws Exception {
        Plc p = tonPlc(40);
        p.tags.put(Operand.of(Operand.MW, 3), new String[]{"Delay", ""});
        p.contacts[1][0] = Plc.cell(Plc.NO, Operand.of(Operand.I, 1));
        Plc.cellOut(p, 1, Plc.TON, Operand.of(Operand.T, 1), Plc.presetBind(Operand.of(Operand.MW, 3)));
        Plc back = ProjectFile.read(ProjectFile.write(p));
        assertEquals(40, back.preset[0]);
        assertEquals(Plc.presetBind(Operand.of(Operand.MW, 3)), back.preset[1]);
        // a typed T# in a file
        String json = ProjectFile.write(p).replace("\"preset\": \"2s\"", "\"preset\": \"T#1m30s\"");
        assertEquals(1800, ProjectFile.read(json).preset[0]);
    }

    @Test
    void tidyKeepsTheTagOfABoundPreset() {
        Plc p = tonPlc(0);
        int md = Operand.of(Operand.MW, 10);
        p.tags.put(md, new String[]{"Tag_9", ""});
        p.setTagType(md, TagType.TIME);
        p.preset[0] = Plc.presetBind(md);
        p.tidyTags();
        assertTrue(p.tags.containsKey(md), "a default-named tag used as PT is kept on a download");
        assertEquals(TagType.TIME, p.tagType(md));
    }
}
