package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The box library of LAD / FBD: every box compiles with sample values, and its text is read back as the same pins. */
class BlockCatalogTest {
    @Test
    void everyStandardBoxCompiles() {
        List<String> bad = new java.util.ArrayList<>();
        for (BlockCatalog.Entry e : BlockCatalog.standard()) {
            BoxCall c = BoxCall.of(e, 0);
            if (e.kind() == BlockCatalog.Kind.FUNC) c.target = "r__";
            String src = source(e, c);
            var prog = StProgram.compile(src, new com.jambonbeurre78.automation.plc.Plc().stBridge());
            if (!prog.errors().isEmpty()) bad.add(e.name() + ": " + src + " -> " + prog.errors().get(0));
        }
        assertTrue(bad.isEmpty(), String.join("\n", bad));
        assertTrue(BlockCatalog.standard().size() > 100);
    }

    /** A program that holds the box: functions and conditions assign their result to a variable. */
    private static String source(BlockCatalog.Entry e, BoxCall c) {
        String t = fill(e, c);
        return switch (e.kind()) {
            case FB, FUNC -> e.kind() == BlockCatalog.Kind.FUNC ? "VAR r__ : " + e.outputs().get(0).type() + "; END_VAR\n" + t : t;
            case COND -> "VAR r__ : BOOL; END_VAR r__ := " + t + ";";
        };
    }

    private static String fill(BlockCatalog.Entry e, BoxCall c) {
        for (BlockCatalog.Pin p : e.inputs()) if (c.in.getOrDefault(p.name(), "").isBlank()) c.in.put(p.name(), BlockCatalog.sample(p.type()));
        if (e.variadic()) c.in.put(BlockCatalog.nextInput(new java.util.ArrayList<>(c.in.keySet())), BlockCatalog.sample(e.inputs().get(0).type()));
        return c.format(e);
    }

    @Test
    void textRoundTrip() {
        for (BlockCatalog.Entry e : BlockCatalog.standard()) {
            BoxCall c = BoxCall.of(e, 4);
            if (e.kind() == BlockCatalog.Kind.FUNC) c.target = "%MD2";
            String t = fill(e, c);
            BoxCall back = BoxCall.parse(t, e.kind() == BlockCatalog.Kind.COND, e);
            assertNotNull(back, t);
            assertEquals(t, back.format(e), e.name());
            assertEquals(c.in, back.in, e.name());
        }
    }

    @Test
    void pinsAreReadFromTheText() {
        var e = BlockCatalog.find("TON");
        BoxCall c = BoxCall.parse("VAR t1 : TON; END_VAR t1(IN := %I0.0, PT := T#2s, Q => %Q0.0);", false, e);
        assertEquals("t1", c.instance);
        assertEquals("TON", c.type);
        assertEquals("%I0.0", c.in.get("IN"));
        assertEquals("%Q0.0", c.out.get("Q"));
        BoxCall f = BoxCall.parse("arr[f(1)] := ADD(IN1 := a, IN2 := \"Tag\");", false, BlockCatalog.find("ADD"));
        assertEquals("arr[f(1)]", f.target);
        assertEquals("\"Tag\"", f.in.get("IN2"));
        assertNull(BoxCall.parse("%Q0.0 := TRUE; %Q0.1 := FALSE;", false, null), "two statements are free text");
        assertNull(BoxCall.parse("Twice(5)", false, null), "positional arguments are free text");
    }

    @Test
    void userBlocksListTheirPins() {
        var l = BlockCatalog.user(List.of("FUNCTION_BLOCK Lamp VAR_INPUT on : BOOL; lvl, x : REAL; END_VAR VAR_OUTPUT lit : BOOL; END_VAR END_FUNCTION_BLOCK "
                + "FUNCTION Twice : DINT VAR_INPUT n : DINT; END_VAR Twice := n * 2; END_FUNCTION"));
        assertEquals(2, l.size());
        assertEquals(BlockCatalog.Kind.FB, l.get(0).kind());
        assertEquals(List.of("on", "lvl", "x"), l.get(0).inputs().stream().map(BlockCatalog.Pin::name).toList());
        assertEquals("lit", l.get(0).outputs().get(0).name());
        assertEquals(BlockCatalog.Kind.FUNC, l.get(1).kind());
        assertEquals("DINT", l.get(1).outputs().get(0).type());
    }

    @Test
    void searchFindsByNameAndDescription() {
        var all = BlockCatalog.standard();
        assertEquals("TON", BlockCatalog.search("ton", all).get(0).name());
        assertTrue(BlockCatalog.search("latch", all).stream().anyMatch(x -> x.name().equals("SR")));
        assertTrue(BlockCatalog.search("scale", all).stream().anyMatch(x -> x.name().equals("SCALE_X")));
    }
}
