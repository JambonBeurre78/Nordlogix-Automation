package com.jambonbeurre78.automation.plc;

import static org.junit.jupiter.api.Assertions.*;

import com.jambonbeurre78.automation.station.ProjectFile;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The data types of the tag table (0.31): addresses checked against the type, overlaps, typed ST, formats, files, RETAIN. */
class TagTypesTest {
    private static int op(int area, int i) { return Operand.of(area, i); }

    private static Plc plc(String st) {
        Plc p = new Plc();
        p.blocks.get(1).st = st;
        p.running = true;
        return p;
    }

    private static boolean[] in() { return new boolean[32]; }

    @Test
    void addressesAreCheckedAgainstTheType() {
        assertEquals(op(Operand.M, 3 * 8 + 5), TagType.BOOL.parseAddress("%M3.5"));
        assertEquals(op(Operand.I, 1), TagType.BOOL.parseAddress("%IX0.1"));
        assertEquals(-1, TagType.BOOL.parseAddress("%MW3"));
        assertEquals(op(Operand.M, 16), TagType.BYTE.parseAddress("%MB2"));
        assertEquals(-1, TagType.BYTE.parseAddress("%MB4"), "4 bytes per area");
        assertEquals(-1, TagType.BYTE.parseAddress("%M0.0"));
        assertEquals(op(Operand.QW, 7), TagType.INT.parseAddress("%QW7"));
        assertEquals(-1, TagType.INT.parseAddress("%QD7"));
        assertEquals(op(Operand.MW, 30), TagType.DINT.parseAddress("%MD30"));
        assertEquals(-1, TagType.REAL.parseAddress("%MW30"));
        assertEquals(-1, TagType.REAL.parseAddress("%MD32"), "only 32 word cells");
        assertEquals("%MD30", TagType.REAL.address(op(Operand.MW, 30)));
        assertEquals("%IW4", TagType.WORD.address(op(Operand.IW, 4)));
        assertEquals("%QB1", TagType.BYTE.address(op(Operand.Q, 8)));
        assertEquals("%M0.3", TagType.BOOL.address(op(Operand.M, 3)));
    }

    @Test
    void nextFreeAddressAndOverlaps() {
        Plc p = new Plc();
        p.tags.put(op(Operand.M, 2), new String[]{"Bit", ""});
        p.tags.put(op(Operand.MW, 0), new String[]{"A", ""});
        p.setTagType(op(Operand.MW, 0), TagType.INT);
        assertEquals(op(Operand.MW, 1), p.nextFree(TagType.DINT, Operand.M), "next free word cell");
        assertEquals(op(Operand.M, 8), p.nextFree(TagType.BYTE, Operand.M), "byte 0 holds the tag M0.2");
        assertEquals(op(Operand.I, 0), p.nextFree(TagType.BYTE, Operand.I));
        // a byte tag at %MB0 overlaps the bit tag %M0.2
        p.tags.put(op(Operand.M, 0), new String[]{"Byte0", ""});
        p.setTagType(op(Operand.M, 0), TagType.BYTE);
        assertEquals(java.util.List.of(op(Operand.M, 2)), p.tagOverlaps(op(Operand.M, 0), TagType.BYTE));
        assertEquals(java.util.List.of(op(Operand.M, 0)), p.tagOverlaps(op(Operand.M, 2), TagType.BOOL));
        assertTrue(p.tagOverlaps(op(Operand.MW, 0), TagType.INT).isEmpty());
    }

    @Test
    void oldTagsGetTheTypeOfTheirAddress() {
        Plc p = new Plc();
        p.tags.put(op(Operand.I, 0), new String[]{"Start", ""});
        p.tags.put(op(Operand.MW, 3), new String[]{"Level", ""});
        CompoundTag t = p.programTag();
        for (var e : t.getList("Tags", 10)) ((CompoundTag) e).remove("Type");   // as saved by 0.30
        Plc q = new Plc();
        q.loadProgram(t);
        assertEquals(TagType.BOOL, q.tagType(op(Operand.I, 0)));
        assertEquals(TagType.REAL, q.tagType(op(Operand.MW, 3)));
        assertEquals("%MD3", q.tagAddress(op(Operand.MW, 3)));
    }

    @Test
    void typesAndRetainSurviveTheProgramAndTheFile() {
        Plc p = new Plc();
        p.tags.put(op(Operand.MW, 1), new String[]{"Count", "c"});
        p.setTagType(op(Operand.MW, 1), TagType.DINT);
        p.tagRetain.add(op(Operand.MW, 1));
        p.tags.put(op(Operand.M, 8), new String[]{"Flags", ""});
        p.setTagType(op(Operand.M, 8), TagType.BYTE);
        Plc q = new Plc();
        q.loadProgram(p.programTag());
        assertEquals(TagType.DINT, q.tagType(op(Operand.MW, 1)));
        assertTrue(q.isRetain(op(Operand.MW, 1)));
        assertEquals("%MB1", q.tagAddress(op(Operand.M, 8)));
        String json = ProjectFile.write(p);
        assertTrue(json.contains("\"type\": \"DInt\"") || json.contains("\"type\":\"DInt\""), json);
        Plc r;
        try {
            r = ProjectFile.read(json);
        } catch (ProjectFile.Problems e) {
            throw new AssertionError(e.getMessage());
        }
        assertEquals(TagType.DINT, r.tagType(op(Operand.MW, 1)));
        assertEquals(TagType.BYTE, r.tagType(op(Operand.M, 8)));
        assertTrue(r.isRetain(op(Operand.MW, 1)));
    }

    @Test
    void retainSurvivesRunCold() {
        Plc p = new Plc();
        p.tags.put(op(Operand.MW, 1), new String[]{"Keep", ""});
        p.tags.put(op(Operand.MW, 2), new String[]{"Lose", ""});
        p.tagRetain.add(op(Operand.MW, 1));
        p.tags.put(op(Operand.M, 1), new String[]{"KeepBit", ""});
        p.tagRetain.add(op(Operand.M, 1));
        p.mw[1] = 5;
        p.mw[2] = 6;
        p.mem[1] = true;
        p.mem[2] = true;
        p.start(true);
        assertEquals(5f, p.mw[1]);
        assertEquals(0f, p.mw[2]);
        assertTrue(p.mem[1]);
        assertFalse(p.mem[2]);
    }

    @Test
    void stSeesTypedTags() {
        // an Int tag wraps like an INT, a Byte tag is the 8 bits, a Real tag is a float
        Plc p = plc("VAR r : REAL; END_VAR Count := Count + 1; Flags := 16#A5; Level := 2.5; r := Level * 2.0;");
        p.tags.put(op(Operand.MW, 0), new String[]{"Count", ""});
        p.setTagType(op(Operand.MW, 0), TagType.INT);
        p.tags.put(op(Operand.M, 8), new String[]{"Flags", ""});
        p.setTagType(op(Operand.M, 8), TagType.BYTE);
        p.tags.put(op(Operand.MW, 1), new String[]{"Level", ""});
        p.mw[0] = 32767f;
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.scan(in());
        assertEquals(-32768f, p.value(op(Operand.MW, 0)), "INT wraps");
        assertEquals(0xA5, (int) p.tagValue(op(Operand.M, 8)));
        assertTrue(p.mem[8] && !p.mem[9] && p.mem[10] && !p.mem[11] && !p.mem[12] && p.mem[13] && !p.mem[14] && p.mem[15]);
        assertEquals(2.5f, p.value(op(Operand.MW, 1)));
    }

    @Test
    void aTagOfTheWrongTypeIsRefusedWithAClearMessage() {
        Plc p = plc("VAR r : REAL; END_VAR r := Count;");   // DINT to REAL needs a conversion
        p.tags.put(op(Operand.MW, 0), new String[]{"Count", ""});
        p.setTagType(op(Operand.MW, 0), TagType.DINT);
        assertFalse(p.stErrors().isEmpty());
        assertTrue(p.stErrors().get(0).contains("DINT") && p.stErrors().get(0).contains("REAL"), p.stErrors().toString());
        Plc q = plc("VAR r : REAL; END_VAR r := DINT_TO_REAL(Count);");
        q.tags.put(op(Operand.MW, 0), new String[]{"Count", ""});
        q.setTagType(op(Operand.MW, 0), TagType.DINT);
        assertTrue(q.stErrors().isEmpty(), q.stErrors().toString());
        Plc w = plc("Level := 3;");   // an INT tag takes no REAL
        w.tags.put(op(Operand.MW, 0), new String[]{"Level", ""});
        w.setTagType(op(Operand.MW, 0), TagType.INT);
        assertTrue(w.stErrors().isEmpty(), w.stErrors().toString());
        Plc z = plc("Level := 1.5;");
        z.tags.put(op(Operand.MW, 0), new String[]{"Level", ""});
        z.setTagType(op(Operand.MW, 0), TagType.INT);
        assertFalse(z.stErrors().isEmpty());
        assertTrue(z.stErrors().get(0).contains("Real tag") || z.stErrors().get(0).contains("REAL_TO_INT"), z.stErrors().toString());
    }

    @Test
    void valuesAreFormattedByType() {
        assertEquals("16#00FF", TagType.WORD.format(255));
        assertEquals("16#A5", TagType.BYTE.format(0xA5));
        assertEquals("12.50", TagType.REAL.format(12.5f));
        assertEquals("3.0", TagType.REAL.format(3f));
        assertEquals("T#1m30s", TagType.TIME.format(90_000f));
        assertEquals("-5", TagType.INT.format(-5));
        assertEquals("65535", TagType.UINT.format(70000));
        assertEquals("'A'", TagType.CHAR.format(65));
        assertEquals("TRUE", TagType.BOOL.format(1));
        assertEquals(90_000f, TagType.parseValue("T#1m30s"));
        assertEquals(255f, TagType.parseValue("16#FF"));
        assertEquals(-3.5f, TagType.parseValue("-3.5"));
        assertNull(TagType.parseValue("abc"));
    }

    @Test
    void aRealOutputGoesToAWordAddress() {
        // the PID writes a REAL: %QW8 is an INT cell, the output pin gives it the float view instead of "cannot put a REAL into an INT"
        Plc p = plc("VAR pid : PID; END_VAR pid(PV := 10.0, SP := 50.0, KP := 2.0, TI := 0.0, MIN := 0.0, MAX := 100.0, OUT => %QW8);");
        assertTrue(p.stErrors().isEmpty(), p.stErrors().toString());
        p.scan(in());
        assertTrue(p.value(op(Operand.QW, 8)) > 0, "PID output reached %QW8");
    }
}
