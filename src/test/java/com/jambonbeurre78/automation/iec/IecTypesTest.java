package com.jambonbeurre78.automation.iec;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Elementary types, literals, wrap-around, implicit widening, strings, times and dates. */
class IecTypesTest {
    static StProgram ok(String src) {
        StProgram p = StProgram.compile(src, IoBridge.NONE);
        assertTrue(p.ok(), () -> "errors: " + p.errors());
        return p;
    }

    static StError err(String src) {
        StProgram p = StProgram.compile(src, IoBridge.NONE);
        assertFalse(p.ok(), "expected an error in: " + src);
        return p.errors().get(0);
    }

    static StProgram run(String src) {
        StProgram p = ok(src);
        p.scan(50);
        assertNull(p.fault(), () -> "fault: " + p.fault());
        return p;
    }

    // ---- integers wrap like a real PLC

    @Test
    void signedIntegersWrapAround() {
        StProgram p = run("""
                VAR s : SINT := 127; i : INT := 32767; d : DINT := 2147483647; l : LINT := 9223372036854775807;
                    s2, i2, d2, l2 : LINT; END_VAR
                s := s + 1; i := i + 1; d := d + 1; l := l + 1;
                s2 := s; i2 := i; d2 := d; l2 := l;
                """);
        assertEquals(-128, p.getLong("s"));
        assertEquals(-32768, p.getLong("i"));
        assertEquals(Integer.MIN_VALUE, p.getLong("d"));
        assertEquals(Long.MIN_VALUE, p.getLong("l"));
        assertEquals(Integer.MIN_VALUE, p.getLong("d2"));
    }

    @Test
    void unsignedIntegersWrapAround() {
        StProgram p = run("""
                VAR a : USINT := 255; b : UINT := 65535; c : UDINT := 4294967295; d : ULINT; e : USINT; END_VAR
                a := a + 1; b := b + 1; c := c + 1; d := d - 1; e := e - 1;
                """);
        assertEquals(0, p.getLong("a"));
        assertEquals(0, p.getLong("b"));
        assertEquals(0, p.getLong("c"));
        assertEquals(-1L, p.getLong("d"), "ULINT 0 - 1 is 2^64 - 1");
        assertEquals(255, p.getLong("e"));
        assertEquals(1.8446744073709552E19, p.get("d"), 1e5);
    }

    @Test
    void unsigned64CompareDivideAndShow() {
        StProgram p = run("""
                VAR big : ULINT := 16#FFFFFFFFFFFFFFFE; small : ULINT := 2; gt, lt : BOOL; q, r : ULINT; END_VAR
                gt := big > small; lt := big < small; q := big / small; r := big MOD 3;
                """);
        assertTrue(p.getBool("gt"));
        assertFalse(p.getBool("lt"));
        assertEquals(Long.divideUnsigned(-2L, 2), p.getLong("q"));
        assertEquals(Long.remainderUnsigned(-2L, 3), p.getLong("r"));
        assertTrue(p.watch().stream().anyMatch(w -> w[0].equals("big") && w[2].equals("18446744073709551614")));
    }

    @Test
    void integerDivisionTruncatesAndModKeepsSign() {
        StProgram p = run("VAR a, b, c, d : DINT; END_VAR a := -7 / 2; b := -7 MOD 3; c := 7 / -2; d := 7 MOD -3;");
        assertEquals(-3, p.getLong("a"));
        assertEquals(-1, p.getLong("b"));
        assertEquals(-3, p.getLong("c"));
        assertEquals(1, p.getLong("d"));
    }

    @Test
    void bitStringsAreUnsignedAndLogical() {
        StProgram p = run("""
                VAR b : BYTE := 16#0F; w : WORD := 16#FFFF; dw : DWORD := 16#80000000; lw : LWORD := 16#8000000000000000;
                    nb : BYTE; xw : WORD; sh : BYTE; shr12 : WORD; rl : BYTE; rr : DWORD; ov : BYTE; END_VAR
                nb := NOT b; xw := w XOR 16#00FF; sh := SHL(b, 4); shr12 := SHR(w, 12);
                rl := ROL(BYTE#16#81, 1); rr := ROR(dw, 31); ov := TO_BYTE(300);
                """);
        assertEquals(0xF0, p.getLong("nb"));
        assertEquals(0xFF00, p.getLong("xw"));
        assertEquals(0xF0, p.getLong("sh"));
        assertEquals(0xF, p.getLong("shr12"));
        assertEquals(0x03, p.getLong("rl"));
        assertEquals(1, p.getLong("rr"));
        assertEquals(44, p.getLong("ov"), "BYTE wraps at 256");
        assertEquals(Long.MIN_VALUE, p.getLong("lw"));
    }

    @Test
    void boolBitwiseAndShortHandOperators() {
        StProgram p = run("VAR a : BOOL := TRUE; b : BOOL; x, y, z, n : BOOL; END_VAR x := a AND b; y := a OR b; z := a XOR b; n := NOT a; b := a & TRUE;");
        assertFalse(p.getBool("x"));
        assertTrue(p.getBool("y"));
        assertTrue(p.getBool("z"));
        assertFalse(p.getBool("n"));
        assertTrue(p.getBool("b"));
    }

    // ---- reals

    @Test
    void realIsAFloatAndLrealADouble() {
        StProgram p = run("""
                VAR r : REAL := 0.1; l : LREAL := 0.1; same : BOOL; w : LREAL; big : REAL := 16777216.0; inc : REAL; END_VAR
                same := l = r; w := r; inc := big + 1.0;
                """);
        assertFalse(p.getBool("same"), "0.1 as a float is not 0.1 as a double");
        assertEquals((double) 0.1f, p.get("w"), 0.0);
        assertEquals(0.1, p.get("l"), 0.0);
        assertEquals(16777216.0, p.get("inc"), 0.0, "a float cannot count past 2^24");
    }

    @Test
    void integerWidensToRealImplicitly() {
        StProgram p = run("VAR i : INT := 7; d : DINT := 9; r : REAL; l : LREAL; r2 : REAL; END_VAR r := i; l := d; r2 := i / 2.0;");
        assertEquals(7.0, p.get("r"));
        assertEquals(9.0, p.get("l"));
        assertEquals(3.5, p.get("r2"));
    }

    @Test
    void realToIntegerConversionRoundsToNearestEven() {
        StProgram p = run("""
                VAR a, b, c, d, e : DINT; s : SINT; END_VAR
                a := REAL_TO_DINT(2.5); b := REAL_TO_DINT(3.5); c := REAL_TO_DINT(-2.5); d := TRUNC(-2.9); e := REAL_TO_DINT(2.4);
                s := REAL_TO_SINT(1000.0);
                """);
        assertEquals(2, p.getLong("a"));
        assertEquals(4, p.getLong("b"));
        assertEquals(-2, p.getLong("c"));
        assertEquals(-2, p.getLong("d"));
        assertEquals(2, p.getLong("e"));
        assertEquals(127, p.getLong("s"), "out of range saturates");
    }

    @Test
    void narrowingConversionWraps() {
        StProgram p = run("VAR d : DINT := 300; s : SINT; u : USINT; w : WORD; l : LINT := -1; ud : UDINT; END_VAR s := DINT_TO_SINT(d); u := DINT_TO_USINT(d); w := DINT_TO_WORD(-1); ud := LINT_TO_UDINT(l);");
        assertEquals(44, p.getLong("s"));
        assertEquals(44, p.getLong("u"));
        assertEquals(0xFFFF, p.getLong("w"));
        assertEquals(4294967295L, p.getLong("ud"));
    }

    // ---- literals

    @Test
    void literalForms() {
        StProgram p = run("""
                VAR a, b, c, d, e : DINT; f : REAL; g : BYTE; h : BOOL; i : LREAL; j : DINT; k : TIME; END_VAR
                a := 16#FF; b := 2#1010; c := 8#17; d := 1_000_000; e := INT#5 + DINT#6;
                f := REAL#2; g := BYTE#16#AB; h := BOOL#1; i := 1.5E3; j := -16#10; k := T#1d2h3m4s5ms;
                """);
        assertEquals(255, p.getLong("a"));
        assertEquals(10, p.getLong("b"));
        assertEquals(15, p.getLong("c"));
        assertEquals(1_000_000, p.getLong("d"));
        assertEquals(11, p.getLong("e"));
        assertEquals(2.0, p.get("f"));
        assertEquals(0xAB, p.getLong("g"));
        assertTrue(p.getBool("h"));
        assertEquals(1500.0, p.get("i"));
        assertEquals(-16, p.getLong("j"));
        assertEquals(((24 + 2) * 3600 + 3 * 60 + 4) * 1000L + 5, p.getLong("k"));
    }

    @Test
    void literalsMustFitTheirType() {
        assertEquals("lit_range", err("VAR a : SINT; END_VAR a := SINT#200;").key);
        assertEquals("lit_range", err("VAR a : BYTE; END_VAR a := BYTE#-1;").key);
        assertEquals("const_range", err("VAR a : SINT; END_VAR a := 200;").key);
        assertEquals("const_range", err("VAR a : USINT; END_VAR a := -1;").key);
        assertEquals("lit_real_for_int", err("VAR a : INT; END_VAR a := INT#1.5;").key);
        assertEquals("int_too_big", err("VAR a : ULINT; END_VAR a := 18446744073709551616;").key);
        assertEquals("bad_date", err("VAR a : DATE; END_VAR a := D#2024-02-31;").key);
    }

    @Test
    void untypedLiteralsAdaptToTheirContext() {
        StProgram p = run("VAR a : SINT := 100; b : LREAL := 1; c : UINT := 65535; d : REAL; x : LINT := 5000000000; END_VAR a := a + 20; d := 1 / 4;");
        assertEquals(120, p.getLong("a"));
        assertEquals(1.0, p.get("b"));
        assertEquals(65535, p.getLong("c"));
        assertEquals(0.0, p.get("d"), "integer literals divide as integers");
        assertEquals(5_000_000_000L, p.getLong("x"));
    }

    // ---- implicit widening only

    @Test
    void implicitWideningFollowsIec() {
        ok("VAR s : SINT; i : INT; d : DINT; l : LINT; u : USINT; ui : UINT; ud : UDINT; ul : ULINT; r : REAL; lr : LREAL; b : BYTE; w : WORD; dw : DWORD; lw : LWORD; END_VAR "
                + "i := s; d := i; l := d; ui := u; ud := ui; ul := ud; i := u; d := ui; l := ud; r := i; lr := r; lr := d; w := b; dw := w; lw := dw;");
        for (String bad : new String[] {
                "VAR i : INT; d : DINT; END_VAR i := d;", "VAR u : UINT; i : INT; END_VAR u := i;", "VAR i : INT; u : UINT; END_VAR i := u;",
                "VAR d : DINT; r : REAL; END_VAR r := d;", "VAR r : REAL; i : INT; END_VAR i := r;", "VAR l : LREAL; r : REAL; END_VAR r := l;",
                "VAR b : BOOL; i : INT; END_VAR b := i;", "VAR b : BOOL; i : INT; END_VAR i := b;", "VAR w : WORD; i : INT; END_VAR i := w;",
                "VAR t : TIME; i : DINT; END_VAR t := i;", "VAR b : BYTE; w : WORD; END_VAR b := w;"})
            assertEquals("mismatch", err(bad).key, bad);
    }

    @Test
    void mismatchSuggestsTheConversion() {
        assertTrue(err("VAR i : INT; d : DINT; END_VAR i := d;").getMessage().contains("DINT_TO_INT"));
        assertTrue(err("VAR i : INT; r : REAL; END_VAR i := r;").getMessage().contains("REAL_TO_INT"));
    }

    @Test
    void mixedOperandsBecomeTheWiderType() {
        StProgram p = run("""
                VAR i : INT := -1; u : UINT := 65535; d : DINT; s : SINT := 100; sum : INT; l : LINT; r : REAL; lr : LREAL := 0.5; mix : LREAL; ui : UDINT := 4294967295; END_VAR
                d := i + u; sum := s + s; l := ui + i; r := i * 2.5; mix := r + lr;
                """);
        assertEquals(65534, p.getLong("d"), "INT + UINT is DINT");
        assertEquals(-56, p.getLong("sum"), "SINT + SINT wraps in an INT only after the widening: 200 -> 200");
        assertEquals(4294967294L, p.getLong("l"));
        assertEquals(-2.5, p.get("r"));
        assertEquals(-2.0, p.get("mix"));
    }

    @Test
    void operandsOfDifferentFamiliesAreRefused() {
        assertEquals("op_between", err("VAR b : BOOL; i : INT; x : BOOL; END_VAR x := b = i;").key);
        assertEquals("op_between", err("VAR d : DINT; r : REAL; x : REAL; END_VAR x := d + r;").key);
        assertEquals("op_between", err("VAR t : TIME; i : INT; x : TIME; END_VAR x := t + i;").key);
        assertEquals("op_between", err("VAR a : BYTE; i : INT; x : INT; END_VAR x := a + i;").key);
    }

    // ---- time

    @Test
    void timeArithmetic() {
        StProgram p = run("""
                VAR a, b, c, d, e : TIME; neg : TIME; gt, le : BOOL; ms : DINT; r : REAL; sum : TIME; END_VAR
                a := T#1h30m + T#15m; b := T#10s * 3; c := T#10s / 4; d := T#2s * 1.5; e := T#1m - T#90s;
                neg := -T#5s; gt := T#2m > T#119s; le := T#1s <= T#1s; ms := TIME_TO_DINT(T#2s500ms); r := TIME_TO_REAL(T#1s);
                sum := T#1s + T#500ms + T#250ms;
                """);
        assertEquals(6_300_000, p.getLong("a"));
        assertEquals(30_000, p.getLong("b"));
        assertEquals(2_500, p.getLong("c"));
        assertEquals(3_000, p.getLong("d"));
        assertEquals(-30_000, p.getLong("e"));
        assertEquals(-5_000, p.getLong("neg"));
        assertTrue(p.getBool("gt"));
        assertTrue(p.getBool("le"));
        assertEquals(2500, p.getLong("ms"));
        assertEquals(1000.0, p.get("r"));
        assertEquals(1750, p.getLong("sum"));
        assertTrue(p.watch().stream().anyMatch(w -> w[0].equals("a") && w[2].equals("T#1h45m")));
    }

    @Test
    void timeWrapsLikeA32BitDuration() {
        StProgram p = run("VAR t : TIME := T#24d; l : LTIME; END_VAR t := t + T#24d; l := TIME_TO_LTIME(T#1s) + LT#500us;");
        assertEquals((int) (2L * 24 * 86_400_000), p.getLong("t"));
        assertEquals(1_000_500_000L, p.getLong("l"));
        StProgram q = run("VAR t : TIME; l : LTIME := LT#1s; END_VAR t := LTIME_TO_TIME(l);");
        assertEquals(1000, q.getLong("t"));
    }

    @Test
    void timeAndNumbersDoNotMixImplicitly() {
        assertEquals("mismatch", err("VAR t : TIME; END_VAR t := 5;").key);
        assertTrue(err("VAR t : TIME; END_VAR t := 5;").getMessage().contains("T#5s"));
        assertEquals("op_between", err("VAR t : TIME; x : TIME; END_VAR x := t + 5;").key);
    }

    // ---- date and time of day

    @Test
    void dateAndTimeOfDay() {
        StProgram p = run("""
                VAR d : DATE := D#2024-03-15; t : TOD := TOD#23:30:00; dt : DT; later : TOD; span : TIME; dow : INT; d0 : DATE; t0 : TOD; next : DT; dow0 : INT; END_VAR
                dt := CONCAT_DATE_TOD(d, t);
                later := t + T#1h;
                span := DT#2024-03-16-00:30:00 - dt;
                dow := DAY_OF_WEEK(d);
                d0 := DT_TO_DATE(dt); t0 := DT_TO_TOD(dt);
                next := dt + T#1h; dow0 := DAY_OF_WEEK(D#1970-01-01);
                """);
        assertEquals(0, p.getLong("later") - 30 * 60_000, "23:30 + 1h wraps to 00:30");
        assertEquals(3_600_000, p.getLong("span"));
        assertEquals(5, p.getLong("dow"), "2024-03-15 is a Friday");
        assertEquals(4, p.getLong("dow0"), "1970-01-01 is a Thursday");
        assertEquals(java.time.LocalDate.of(2024, 3, 15).toEpochDay() * 86_400_000L, p.getLong("d0"));
        assertEquals(23 * 3_600_000L + 30 * 60_000L, p.getLong("t0"));
        assertTrue(p.watch().stream().anyMatch(w -> w[0].equals("next") && w[2].equals("DT#2024-03-16-00:30:00")));
        assertTrue(p.watch().stream().anyMatch(w -> w[0].equals("d") && w[2].equals("D#2024-03-15")));
    }

    @Test
    void clocksComeFromTheBridge() {
        IoBridge io = new IoBridge() {
            @Override public Ref address(String a) { return null; }

            @Override public long clock(int which) { return which == 0 ? 86_400_000L * 365 : which == 1 ? 6 * 3_600_000L : 12; }
        };
        StProgram p = StProgram.compile("VAR n : DT; g : TOD; day : DINT; END_VAR n := DT_NOW(); g := GAME_TOD(); day := GAME_DAY();", io);
        assertTrue(p.ok(), () -> p.errors().toString());
        p.scan(50);
        assertEquals(86_400_000L * 365, p.getLong("n"));
        assertEquals(6 * 3_600_000L, p.getLong("g"));
        assertEquals(12, p.getLong("day"));
    }

    // ---- strings

    @Test
    void stringFunctions() {
        StProgram p = run("""
                VAR s : STRING := 'Hello World'; n : INT; l, r, m, c, ins, del, rep : STRING; f1, f2 : INT; up : STRING; END_VAR
                n := LEN(s); l := LEFT(s, 5); r := RIGHT(s, 5); m := MID(s, 7, 3);
                c := CONCAT('a', 'b', 'c'); ins := INSERT('abef', 'cd', 2); del := DELETE('abcdef', 2, 3); rep := REPLACE('abcdef', 'XY', 2, 3);
                f1 := FIND('Hello World', 'World'); f2 := FIND('abc', 'z'); up := UPPER('abC');
                """);
        assertEquals(11, p.getLong("n"));
        assertEquals("Hello", p.getString("l"));
        assertEquals("World", p.getString("r"));
        assertEquals("llo Wor", p.getString("m"));
        assertEquals("abc", p.getString("c"));
        assertEquals("abcdef", p.getString("ins"));
        assertEquals("abef", p.getString("del"));
        assertEquals("abXYef", p.getString("rep"));
        assertEquals(7, p.getLong("f1"));
        assertEquals(0, p.getLong("f2"));
        assertEquals("ABC", p.getString("up"));
    }

    @Test
    void stringEdgeCases() {
        StProgram p = run("""
                VAR a, b, c, d, e : STRING; END_VAR
                a := LEFT('abc', 10); b := LEFT('abc', 0); c := RIGHT('abc', 10); d := MID('abc', 5, 10); e := DELETE('abc', 1, 10);
                """);
        assertEquals("abc", p.getString("a"));
        assertEquals("", p.getString("b"));
        assertEquals("abc", p.getString("c"));
        assertEquals("", p.getString("d"));
        assertEquals("abc", p.getString("e"));
    }

    @Test
    void stringsAreBounded() {
        StProgram p = run("VAR short : STRING[5]; long : STRING; w : WSTRING[3]; x : STRING(4); END_VAR short := 'abcdefgh'; long := 'abc'; w := 'wxyz'; x := 'toolong';");
        assertEquals("abcde", p.getString("short"));
        assertEquals("abc", p.getString("long"));
        assertEquals("wxy", p.getString("w"));
        assertEquals("tool", p.getString("x"));
        StProgram q = run("VAR s : STRING; i : INT; END_VAR s := 'x'; i := 1; WHILE i < 100 DO s := CONCAT(s, 'ab'); i := i + 1; END_WHILE");
        assertEquals(80, q.getString("s").length(), "the default length is 80");
    }

    @Test
    void stringEscapesComparisonsAndPlus() {
        StProgram p = run("""
                VAR s : STRING := 'it$'s $$5$N'; t : STRING; eq, lt, ne : BOOL; u : STRING; END_VAR
                t := 'a' + 'b'; eq := 'abc' = 'abc'; lt := 'abc' < 'abd'; ne := 'a' <> 'b'; u := STRING#'x';
                """);
        assertEquals("it's $5\n", p.getString("s"));
        assertEquals("ab", p.getString("t"));
        assertTrue(p.getBool("eq") && p.getBool("lt") && p.getBool("ne"));
        assertEquals("x", p.getString("u"));
        assertEquals("bad_string_escape", err("VAR s : STRING; END_VAR s := 'a$zb';").key);
        assertEquals("string_open", err("VAR s : STRING; END_VAR s := 'abc;").key);
    }

    @Test
    void charType() {
        StProgram p = run("""
                VAR c : CHAR := 'A'; d : CHAR := CHAR#'z'; code : INT; s : STRING; same : BOOL; back : CHAR; n : INT; END_VAR
                code := CHAR_TO_INT(c); s := c; same := c = 'A'; back := INT_TO_CHAR(66); n := STRING_TO_INT('  42 ');
                """);
        assertEquals(65, p.getLong("code"));
        assertEquals("A", p.getString("s"));
        assertTrue(p.getBool("same"));
        assertEquals('B', p.getLong("back"));
        assertEquals('z', p.getLong("d"));
        assertEquals(42, p.getLong("n"));
    }

    @Test
    void conversionsToAndFromStrings() {
        StProgram p = run("""
                VAR a, b, c, d, e, f : STRING; i : DINT; r : REAL; ok1, ok2 : BOOL; t : TIME; END_VAR
                a := DINT_TO_STRING(-42); b := REAL_TO_STRING(2.5); c := BOOL_TO_STRING(TRUE); d := TIME_TO_STRING(T#1m30s);
                e := BYTE_TO_STRING(BYTE#16#FF); f := TO_STRING(7);
                i := STRING_TO_DINT('16#FF'); r := STRING_TO_REAL('3.25'); ok1 := STRING_TO_BOOL('TRUE'); ok2 := STRING_TO_BOOL('0'); t := STRING_TO_TIME('T#2s');
                """);
        assertEquals("-42", p.getString("a"));
        assertEquals("2.5", p.getString("b"));
        assertEquals("TRUE", p.getString("c"));
        assertEquals("T#1m30s", p.getString("d"));
        assertEquals("255", p.getString("e"));
        assertEquals("7", p.getString("f"));
        assertEquals(255, p.getLong("i"));
        assertEquals(3.25, p.get("r"));
        assertTrue(p.getBool("ok1"));
        assertFalse(p.getBool("ok2"));
        assertEquals(2000, p.getLong("t"));
    }

    // ---- BOOL and conversion table

    @Test
    void boolConversions() {
        StProgram p = run("VAR a, b : INT; c : REAL; d, e : BOOL; END_VAR a := BOOL_TO_INT(TRUE); b := BOOL_TO_INT(FALSE); c := BOOL_TO_REAL(TRUE); d := INT_TO_BOOL(5); e := REAL_TO_BOOL(0.0);");
        assertEquals(1, p.getLong("a"));
        assertEquals(0, p.getLong("b"));
        assertEquals(1.0, p.get("c"));
        assertTrue(p.getBool("d"));
        assertFalse(p.getBool("e"));
    }

    @Test
    void conversionPrefixIsTheTypeOfTheArgument() {
        assertEquals("mismatch", err("VAR r : REAL; i : INT; END_VAR i := INT_TO_REAL(r);").key);
        assertEquals("mismatch", err("VAR d : DINT; r : REAL; END_VAR r := INT_TO_REAL(d);").key);
        assertEquals("unknown_fn", err("VAR i : INT; END_VAR i := FOO_TO_INT(i);").key);
    }

    @Test
    void toConversionsAcceptAnySource() {
        StProgram p = run("VAR a : INT; b : REAL; c : DINT; d : LINT := 5; END_VAR a := TO_INT(3.7); b := TO_REAL(d); c := ANY_TO_DINT(BYTE#16#10);");
        assertEquals(4, p.getLong("a"));
        assertEquals(5.0, p.get("b"));
        assertEquals(16, p.getLong("c"));
    }
}
