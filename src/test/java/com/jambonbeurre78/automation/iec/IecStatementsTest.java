package com.jambonbeurre78.automation.iec;

import static com.jambonbeurre78.automation.iec.IecTypesTest.err;
import static com.jambonbeurre78.automation.iec.IecTypesTest.ok;
import static com.jambonbeurre78.automation.iec.IecTypesTest.run;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Statements, comments, error messages with their place, runtime faults. */
class IecStatementsTest {
    @Test
    void ifElsifElse() {
        StProgram p = run("""
                VAR x : INT := 15; r : INT; END_VAR
                IF x < 10 THEN r := 1; ELSIF x < 20 THEN r := 2; ELSIF x < 30 THEN r := 3; ELSE r := 4; END_IF
                """);
        assertEquals(2, p.getLong("r"));
    }

    @Test
    void caseWithListsRangesAndElse() {
        String body = """
                VAR x : INT; r : INT; END_VAR
                CASE x OF
                  1, 3, 5: r := 10;
                  10..19: r := 20;
                  -5..-1, 100: r := 30;
                  50 .. 60, 70: r := 40;
                ELSE r := 99;
                END_CASE
                """;
        StProgram p = ok(body);
        int[][] cases = {{1, 10}, {3, 10}, {4, 99}, {10, 20}, {19, 20}, {20, 99}, {-5, 30}, {-1, 30}, {0, 99}, {100, 30}, {55, 40}, {70, 40}, {71, 99}};
        for (int[] c : cases) {
            p.set("x", c[0]);
            p.scan(50);
            assertEquals(c[1], p.getLong("r"), "x = " + c[0]);
        }
    }

    @Test
    void caseOnCharsEnumsAndBytes() {
        StProgram p = run("""
                TYPE Mode : (OFF, ON); END_TYPE
                VAR c : CHAR := 'b'; m : Mode := ON; b : BYTE := 16#20; r1, r2, r3 : INT; END_VAR
                CASE c OF 'a': r1 := 1; 'b'..'d': r1 := 2; END_CASE
                CASE m OF OFF: r2 := 1; ON: r2 := 2; END_CASE
                CASE b OF 16#00..16#1F: r3 := 1; 16#20..16#7F: r3 := 2; END_CASE
                """);
        assertEquals(2, p.getLong("r1"));
        assertEquals(2, p.getLong("r2"));
        assertEquals(2, p.getLong("r3"));
    }

    @Test
    void forLoopsWithBy() {
        StProgram p = run("""
                VAR i, up, skip, none, last : INT; down : DINT; END_VAR
                FOR i := 1 TO 5 DO up := up + i; END_FOR
                FOR i := 5 TO 1 BY -1 DO down := down * 10 + i; END_FOR
                FOR i := 0 TO 10 BY 5 DO skip := skip + 1; END_FOR
                FOR i := 3 TO 1 DO none := none + 1; END_FOR
                last := i;
                """);
        assertEquals(15, p.getLong("up"));
        assertEquals(54321, p.getLong("down"));
        assertEquals(3, p.getLong("skip"));
        assertEquals(0, p.getLong("none"));
        assertEquals(3, p.getLong("last"), "after a loop the counter is the first value outside it (here: unchanged, the loop did not run)");
    }

    @Test
    void forLoopOverTheWholeRangeOfASmallType() {
        StProgram p = run("VAR i : SINT; n : INT; END_VAR FOR i := 120 TO 127 DO n := n + 1; END_FOR");
        assertEquals(8, p.getLong("n"), "a counter at the top of its type still ends");
    }

    @Test
    void whileRepeatExitContinue() {
        StProgram p = run("""
                VAR i, a, b, c, d, e : INT; END_VAR
                WHILE i < 10 DO i := i + 1; IF i = 3 THEN CONTINUE; END_IF a := a + 1; IF i = 7 THEN EXIT; END_IF END_WHILE
                i := 0; REPEAT i := i + 1; b := b + i; UNTIL i >= 4 END_REPEAT
                i := 0; REPEAT i := i + 1; IF i MOD 2 = 0 THEN CONTINUE; END_IF c := c + 1; UNTIL i >= 6 END_REPEAT
                FOR i := 1 TO 3 DO FOR e := 1 TO 10 DO IF e = 2 THEN EXIT; END_IF d := d + 1; END_FOR END_FOR
                """);
        assertEquals(6, p.getLong("a"), "i = 1..7 except 3");
        assertEquals(10, p.getLong("b"));
        assertEquals(3, p.getLong("c"));
        assertEquals(3, p.getLong("d"), "EXIT leaves only the inner loop");
    }

    @Test
    void returnLeavesTheProgram() {
        StProgram p = run("VAR n : INT; END_VAR n := 1; IF n = 1 THEN RETURN; END_IF n := 2;");
        assertEquals(1, p.getLong("n"));
        StProgram q = run("VAR n, i : INT; END_VAR FOR i := 1 TO 10 DO n := i; IF i = 4 THEN RETURN; END_IF END_FOR n := 100;");
        assertEquals(4, q.getLong("n"));
    }

    @Test
    void commentsAndPragmas() {
        StProgram p = run("""
                (* block comment
                   over lines *)
                VAR a : INT; // line comment
                    b : INT; /* c style */ END_VAR
                {attribute 'qualified_only'}
                a := 1; (* inline *) b := a + 1; // the end
                {pragma ignored} a := a + b;
                """);
        assertEquals(3, p.getLong("a"));
        assertEquals("comment_open", err("VAR a : INT; END_VAR (* never closed").key);
        assertEquals("pragma_open", err("VAR a : INT; END_VAR {oops").key);
    }

    @Test
    void caseInsensitiveKeywordsAndNames() {
        StProgram p = run("var Total : int; end_var if TOTAL = 0 then total := Total + 5; end_if");
        assertEquals(5, p.getLong("TOTAL"));
    }

    // ---- errors with their position

    @Test
    void errorsPointAtTheFaultyToken() {
        StError e = err("VAR x : INT; END_VAR\nx := 1;\nx := y + 2;");
        assertEquals(3, e.line);
        assertEquals(6, e.col);
        assertEquals("unknown_var", e.key);
        StError m = err("VAR x : INT;\n  r : REAL; END_VAR\n  x := r;");
        assertEquals(3, m.line);
        assertEquals("mismatch", m.key);
        StError s = err("VAR x : INT; END_VAR\nx := 1\ny := 2;");
        assertEquals(3, s.line, "a missing ; is reported where the next statement starts");
        assertEquals("expected_found_semi", s.key);
    }

    @Test
    void manyErrorsAreListedInOrder() {
        StProgram p = StProgram.compile("VAR a : INT; b : REAL; END_VAR\na := b;\nb := TRUE;\na := foo;\n", IoBridge.NONE);
        assertEquals(3, p.errors().size());
        assertEquals(2, p.errors().get(0).line);
        assertEquals(3, p.errors().get(1).line);
        assertEquals(4, p.errors().get(2).line);
    }

    @Test
    void typeErrorsOfConditionsAndOperands() {
        assertEquals("needs_bool", err("VAR x : INT; END_VAR IF x THEN x := 1; END_IF").key);
        assertEquals("needs_bool", err("VAR x : INT; END_VAR WHILE x DO END_WHILE").key);
        assertEquals("needs_bool", err("VAR x : INT; END_VAR REPEAT UNTIL x END_REPEAT").key);
        assertEquals("use_assign", err("VAR x : INT; END_VAR x = 3;").key);
        assertEquals("exit_outside", err("EXIT;").key);
        assertEquals("continue_outside", err("CONTINUE;").key);
        assertEquals("for_counter", err("VAR r : REAL; END_VAR FOR r := 1 TO 2 DO END_FOR").key);
        assertEquals("mismatch", err("VAR i : INT; l : LINT; END_VAR FOR i := 1 TO l DO END_FOR").key);
        assertEquals("for_by0", err("VAR i : INT; END_VAR FOR i := 1 TO 2 BY 0 DO END_FOR").key);
        assertEquals("case_sel", err("VAR r : REAL; END_VAR CASE r OF 1: ; END_CASE").key);
        assertEquals("case_labels", err("VAR x, y : INT; END_VAR CASE x OF y: ; END_CASE").key);
        assertEquals("case_range", err("VAR x : INT; END_VAR CASE x OF 5..1: ; END_CASE").key);
        assertEquals("negate_bool", err("VAR b : BOOL; END_VAR b := -b;").key);
        assertEquals("not_type", err("VAR r : REAL; END_VAR r := NOT r;").key);
        assertEquals("declared_twice", err("VAR a : INT; A : INT; END_VAR").key);
        assertEquals("assign_var", err("VAR a : INT; END_VAR 5 := a;").key);
    }

    @Test
    void constantExpressionsAreFolded() {
        assertEquals("div0", err("VAR x : INT; END_VAR x := 1 / 0;").key);
        assertEquals("mod0", err("VAR x : INT; END_VAR x := 5 MOD 0;").key);
        StProgram p = ok("VAR x : INT := 2 * 3 + 4; y : REAL := 1.0 / 4.0; z : TIME := T#1s * 3; END_VAR");
        assertEquals(10, p.getLong("x"));
        assertEquals(0.25, p.get("y"));
        assertEquals(3000, p.getLong("z"));
        assertEquals("init_const", err("VAR a : INT; b : INT := a; END_VAR").key);
    }

    // ---- faults

    @Test
    void divisionByZeroStopsWithTheLocation() {
        StProgram p = ok("VAR a, b : INT; END_VAR\na := 5;\nb := a / b;");
        p.scan(50);
        assertEquals("div0", p.fault().key);
        assertEquals(3, p.fault().line);
        assertEquals(8, p.fault().col);
        StProgram q = ok("VAR a, b : INT := 1; z : INT; END_VAR b := a MOD z;");
        q.scan(50);
        assertEquals("mod0", q.fault().key);
    }

    @Test
    void faultInsideABlockNamesIt() {
        StProgram p = ok("""
                FUNCTION Div : INT VAR_INPUT a, b : INT; END_VAR
                  Div := a / b;
                END_FUNCTION
                VAR r : INT; END_VAR
                r := Div(1, 0);
                """);
        p.scan(50);
        assertEquals("div0", p.fault().key);
        assertEquals(2, p.fault().line);
        assertEquals("Div", p.fault().where);
        assertTrue(p.fault().toString().contains("Div"), p.fault().toString());
    }

    @Test
    void watchdogStopsEndlessLoops() {
        StProgram p = ok("VAR x : DINT; END_VAR WHILE TRUE DO x := x + 1; END_WHILE");
        p.scan(50);
        assertEquals("watchdog", p.fault().key);
        assertTrue(p.lastSteps() <= StProgram.STEP_LIMIT + 1);
        StProgram q = ok("VAR x : DINT; END_VAR REPEAT x := x + 1; UNTIL FALSE END_REPEAT");
        q.scan(50);
        assertEquals("watchdog", q.fault().key);
    }

    @Test
    void aFaultedProgramStaysStoppedUntilCleared() {
        StProgram p = ok("VAR a, z, n : INT; END_VAR n := n + 1; a := 1 / z;");
        p.scan(50);
        long scans = p.scans();
        p.scan(50);
        assertEquals(scans, p.scans());
        p.set("z", 1);
        p.clearFault();
        p.scan(50);
        assertNull(p.fault());
        assertEquals(1, p.getLong("a"));
    }

    @Test
    void callsAreNotNestedWithoutLimit() {
        // function frames are static, so deep call chains are only the length of the source
        StringBuilder src = new StringBuilder();
        for (int i = 0; i < 70; i++) src.append("FUNCTION F").append(i).append(" : INT ").append(i == 0 ? "F0 := 1;" : "F" + i + " := F" + (i - 1) + "() + 1;").append(" END_FUNCTION\n");
        src.append("VAR r : INT; END_VAR r := F69();");
        StProgram p = ok(src.toString());
        p.scan(50);
        assertEquals("too_deep", p.fault().key);
    }
}
