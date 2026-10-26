package com.jambonbeurre78.automation.iec;

import static com.jambonbeurre78.automation.iec.IecTypesTest.err;
import static com.jambonbeurre78.automation.iec.IecTypesTest.ok;
import static com.jambonbeurre78.automation.iec.IecTypesTest.run;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Arrays, structures, enumerations, subranges, functions, function blocks, constants, retain. */
class IecStructureTest {
    // ---- arrays

    @Test
    void arraysWithBoundsAndInitialValues() {
        StProgram p = run("""
                VAR a : ARRAY[1..5] OF INT := [10, 20, 30]; z : ARRAY[0..3] OF DINT := [4(7)]; m : ARRAY[-2..2] OF REAL := [1.5, 2.5];
                    sum, i : INT; neg : REAL; lo, hi : DINT; END_VAR
                FOR i := 1 TO 5 DO sum := sum + a[i]; END_FOR
                a[4] := a[1] + a[2]; neg := m[-2] + m[-1];
                lo := LOWER_BOUND(a, 1); hi := UPPER_BOUND(m, 1);
                """);
        assertEquals(60, p.getLong("sum"));
        assertEquals(30, p.getLong("a[4]"));
        assertEquals(7, p.getLong("z[3]"));
        assertEquals(4.0, p.get("neg"));
        assertEquals(1, p.getLong("lo"));
        assertEquals(2, p.getLong("hi"));
        assertEquals(0, p.getLong("a[5]"));
    }

    @Test
    void multiDimensionalArraysAreRowMajor() {
        StProgram p = run("""
                VAR g : ARRAY[1..3, 0..1] OF INT; i, j, total : INT; picked : INT; END_VAR
                FOR i := 1 TO 3 DO FOR j := 0 TO 1 DO g[i, j] := i * 10 + j; END_FOR END_FOR
                FOR i := 1 TO 3 DO total := total + g[i, 1]; END_FOR
                picked := g[2, 0];
                """);
        assertEquals(11 + 21 + 31, p.getLong("total"));
        assertEquals(20, p.getLong("picked"));
        assertEquals(31, p.getLong("g[3,1]"));
    }

    @Test
    void arrayOfArraysAndWholeArrayAssignment() {
        StProgram p = run("""
                VAR a, b : ARRAY[1..3] OF INT := [1, 2, 3]; rows : ARRAY[1..2] OF ARRAY[1..2] OF INT; END_VAR
                b := a; a[1] := 99; rows[2][1] := 7;
                """);
        assertEquals(1, p.getLong("b[1]"), "assignment copies the whole array");
        assertEquals(99, p.getLong("a[1]"));
        assertEquals(7, p.getLong("rows[2][1]"));
    }

    @Test
    void arrayIndexOutOfRangeStopsWithTheLocation() {
        StProgram p = ok("VAR a : ARRAY[1..3] OF INT; i : INT := 4; END_VAR\nREPEAT\n  a[i] := 1;\nUNTIL TRUE END_REPEAT");
        p.scan(50);
        StError f = p.fault();
        assertNotNull(f);
        assertEquals("index_range", f.key);
        assertEquals(3, f.line);
        assertEquals(4, f.col);
        assertTrue(f.getMessage().contains("4") && f.getMessage().contains("1..3"), f.getMessage());
        // a negative index, and reading
        StProgram q = ok("VAR a : ARRAY[0..9] OF INT; i, x : INT := -1; END_VAR x := a[i];");
        q.scan(50);
        assertEquals("index_range", q.fault().key);
    }

    @Test
    void constantIndexOutsideTheBoundsIsACompileError() {
        assertEquals("index_const", err("VAR a : ARRAY[1..3] OF INT; END_VAR a[4] := 1;").key);
        assertEquals("index_dims", err("VAR a : ARRAY[1..3, 1..3] OF INT; END_VAR a[1] := 1;").key);
        assertEquals("not_array", err("VAR a : INT; END_VAR a[1] := 1;").key);
        assertEquals("index_type", err("VAR a : ARRAY[1..3] OF INT; r : REAL; END_VAR a[r] := 1;").key);
        assertEquals("array_bounds", err("VAR a : ARRAY[5..1] OF INT; END_VAR").key);
        assertEquals("init_too_many", err("VAR a : ARRAY[1..2] OF INT := [1, 2, 3]; END_VAR").key);
    }

    // ---- structures

    @Test
    void structuresAndTypeDeclarations() {
        StProgram p = run("""
                TYPE Point : STRUCT x, y : INT; name : STRING[10]; END_STRUCT END_TYPE
                TYPE Shape : STRUCT origin : Point; size : REAL := 2.5; open : BOOL; END_STRUCT END_TYPE
                VAR s : Shape; t : Shape; p : Point := (x := 3, y := 4, name := 'home'); d : INT; END_VAR
                s.origin := p; s.origin.x := s.origin.x + 10; s.open := TRUE; t := s; s.size := 9.0; d := t.origin.x + t.origin.y;
                """);
        assertEquals(13, p.getLong("s.origin.x"));
        assertEquals(4, p.getLong("s.origin.y"));
        assertEquals("home", p.getString("s.origin.name"));
        assertEquals(2.5, p.get("t.size"), "start value of a field, and the copy is independent");
        assertEquals(9.0, p.get("s.size"));
        assertEquals(17, p.getLong("d"));
        assertTrue(p.getBool("t.open"));
    }

    @Test
    void arraysOfStructures() {
        StProgram p = run("""
                TYPE Pump : STRUCT speed : REAL; on : BOOL; hours : DINT; END_STRUCT END_TYPE
                VAR pumps : ARRAY[1..4] OF Pump; i : INT; total : REAL; running : INT; END_VAR
                FOR i := 1 TO 4 DO pumps[i].speed := i * 10.0; pumps[i].on := i MOD 2 = 0; pumps[i].hours := pumps[i].hours + i; END_FOR
                FOR i := 1 TO 4 DO total := total + pumps[i].speed; IF pumps[i].on THEN running := running + 1; END_IF END_FOR
                """);
        assertEquals(100.0, p.get("total"));
        assertEquals(2, p.getLong("running"));
        assertEquals(3, p.getLong("pumps[3].hours"));
    }

    @Test
    void structuresInArraysOfStructuresInStructures() {
        StProgram p = run("""
                TYPE Cell : STRUCT v : INT; END_STRUCT END_TYPE
                TYPE Row : STRUCT cells : ARRAY[1..3] OF Cell; END_STRUCT END_TYPE
                VAR rows : ARRAY[1..2] OF Row; i : INT; END_VAR
                rows[2].cells[3].v := 42; i := rows[2].cells[3].v + 1;
                """);
        assertEquals(43, p.getLong("i"));
        assertEquals(42, p.getLong("rows[2].cells[3].v"));
    }

    @Test
    void structureErrors() {
        assertEquals("no_field", err("TYPE P : STRUCT x : INT; END_STRUCT END_TYPE VAR a : P; END_VAR a.z := 1;").key);
        assertEquals("struct_dup_field", err("TYPE P : STRUCT x : INT; x : INT; END_STRUCT END_TYPE").key);
        assertEquals("mismatch", err("TYPE P : STRUCT x : INT; END_STRUCT END_TYPE TYPE Q : STRUCT x : INT; END_STRUCT END_TYPE VAR a : P; b : Q; END_VAR a := b;").key);
        assertEquals("unknown_type", err("VAR a : Nope; END_VAR").key);
        assertEquals("type_cycle", err("TYPE A : STRUCT b : B; END_STRUCT END_TYPE TYPE B : STRUCT a : A; END_STRUCT END_TYPE VAR x : A; END_VAR").key);
    }

    // ---- enumerations and subranges

    @Test
    void enumerations() {
        StProgram p = run("""
                TYPE Color : (RED, GREEN := 5, BLUE); END_TYPE
                VAR c : Color; d : Color := Color#BLUE; n : INT; same, other : BOOL; hits : INT; END_VAR
                c := GREEN; n := TO_INT(c); same := c = Color#GREEN; other := d <> c;
                CASE c OF RED: hits := 1; GREEN: hits := 2; BLUE: hits := 3; END_CASE
                """);
        assertEquals(5, p.getLong("c"));
        assertEquals(6, p.getLong("d"), "BLUE follows GREEN := 5");
        assertEquals(5, p.getLong("n"));
        assertTrue(p.getBool("same") && p.getBool("other"));
        assertEquals(2, p.getLong("hits"));
        assertTrue(p.watch().stream().anyMatch(w -> w[0].equals("c") && w[2].equals("Color#GREEN")));
    }

    @Test
    void enumerationErrors() {
        assertEquals("mismatch", err("TYPE Color : (RED, GREEN); END_TYPE VAR c : Color; END_VAR c := 1;").key);
        assertEquals("mismatch", err("TYPE A : (X, Y); END_TYPE TYPE B : (P, Q); END_TYPE VAR a : A; END_VAR a := P;").key);
        assertEquals("no_enum_value", err("TYPE Color : (RED); END_TYPE VAR c : Color; END_VAR c := Color#PINK;").key);
        assertEquals("enum_dup", err("TYPE Color : (RED, RED); END_TYPE VAR c : Color; END_VAR").key);
        assertEquals("op_between", err("TYPE Color : (RED, GREEN); END_TYPE VAR c : Color; b : BOOL; END_VAR b := c < RED;").key);
    }

    @Test
    void enumerationFromIntegerByConversion() {
        StProgram p = run("TYPE Mode : (OFF, MANUAL, AUTO); END_TYPE VAR m : Mode; END_VAR m := INT_TO_Mode(2);");
        assertEquals(2, p.getLong("m"));
    }

    @Test
    void subranges() {
        StProgram p = run("""
                TYPE Percent : INT(0..100); END_TYPE
                VAR p : Percent := 50; q : INT(1..10) := 5; sum : INT; END_VAR
                p := p + 25; q := q * 2; sum := p + q;
                """);
        assertEquals(75, p.getLong("p"));
        assertEquals(10, p.getLong("q"));
        assertEquals(85, p.getLong("sum"));
    }

    @Test
    void subrangeViolationsAreRefusedOrFaulted() {
        assertEquals("const_range", err("VAR p : INT(0..100); END_VAR p := 101;").key);
        assertEquals("range_bounds", err("VAR p : INT(10..1); END_VAR").key);
        assertEquals("range_bounds", err("VAR p : SINT(0..200); END_VAR").key);
        StProgram p = ok("VAR p : INT(0..100) := 90; n : INT := 20; END_VAR\np := p + n;");
        p.scan(50);
        assertEquals("range_fault", p.fault().key);
        assertEquals(2, p.fault().line);
        assertEquals(90, p.getLong("p"), "the faulty assignment did not happen");
    }

    // ---- functions

    @Test
    void userFunctions() {
        StProgram p = run("""
                FUNCTION Clamp : REAL
                VAR_INPUT x : REAL; lo : REAL; hi : REAL := 100.0; END_VAR
                VAR_TEMP tmp : REAL; END_VAR
                tmp := x;
                IF tmp < lo THEN tmp := lo; END_IF
                IF tmp > hi THEN tmp := hi; END_IF
                Clamp := tmp;
                END_FUNCTION
                FUNCTION Twice : DINT VAR_INPUT n : DINT; END_VAR Twice := n * 2; END_FUNCTION
                VAR a, b, c : REAL; d, e : DINT; END_VAR
                a := Clamp(150.0, 0.0); b := Clamp(x := -5.0, lo := 0.0, hi := 10.0); c := Clamp(3.0, 1.0, 2.0);
                d := Twice(Twice(5)); e := Twice(n := Twice(2)) + 1;
                """);
        assertEquals(100.0, p.get("a"), "hi defaults to 100");
        assertEquals(0.0, p.get("b"));
        assertEquals(2.0, p.get("c"));
        assertEquals(20, p.getLong("d"));
        assertEquals(9, p.getLong("e"));
    }

    @Test
    void functionsReturnEarlyAndLoop() {
        StProgram p = run("""
                FUNCTION Fact : LINT
                VAR_INPUT n : INT; END_VAR
                VAR i : INT; END_VAR
                Fact := 1;
                IF n < 2 THEN RETURN; END_IF
                FOR i := 2 TO n DO Fact := Fact * i; END_FOR
                END_FUNCTION
                VAR a, b, c : LINT; END_VAR
                a := Fact(0); b := Fact(5); c := Fact(20);
                """);
        assertEquals(1, p.getLong("a"));
        assertEquals(120, p.getLong("b"));
        assertEquals(2432902008176640000L, p.getLong("c"));
    }

    @Test
    void functionOutputsAndInOutParameters() {
        StProgram p = run("""
                FUNCTION DivMod : BOOL
                VAR_INPUT a, b : DINT; END_VAR
                VAR_OUTPUT q, r : DINT; END_VAR
                IF b = 0 THEN DivMod := FALSE; RETURN; END_IF
                q := a / b; r := a MOD b; DivMod := TRUE;
                END_FUNCTION
                FUNCTION Swap VAR_IN_OUT x, y : INT; END_VAR VAR t : INT; END_VAR t := x; x := y; y := t; END_FUNCTION
                FUNCTION AddAll : DINT VAR_IN_OUT arr : ARRAY[1..3] OF INT; END_VAR VAR i : INT; END_VAR
                  FOR i := 1 TO 3 DO AddAll := AddAll + arr[i]; arr[i] := 0; END_FOR
                END_FUNCTION
                TYPE Pair : STRUCT a, b : INT; END_STRUCT END_TYPE
                VAR ok1, ok2 : BOOL; quo, rem, qz : DINT; p : Pair := (a := 1, b := 2); v : ARRAY[1..3] OF INT := [1, 2, 3]; s : DINT; t : INT := 5; END_VAR
                ok1 := DivMod(17, 5, q => quo, r => rem); ok2 := DivMod(1, 0, q => qz);
                Swap(p.a, p.b); Swap(v[1], v[3]); t := 6; s := AddAll(v);
                """);
        assertTrue(p.getBool("ok1"));
        assertFalse(p.getBool("ok2"));
        assertEquals(3, p.getLong("quo"));
        assertEquals(2, p.getLong("rem"));
        assertEquals(2, p.getLong("p.a"));
        assertEquals(1, p.getLong("p.b"));
        assertEquals(6, p.getLong("s"));
        assertEquals(0, p.getLong("v[1]"), "AddAll zeroed the caller's array");
    }

    @Test
    void functionsHaveNoMemory() {
        StProgram p = run("""
                FUNCTION Count : INT VAR n : INT; END_VAR n := n + 1; Count := n; END_FUNCTION
                VAR a, b : INT; END_VAR a := Count(); b := Count();
                """);
        assertEquals(1, p.getLong("a"));
        assertEquals(1, p.getLong("b"), "locals of a function start again at every call");
    }

    @Test
    void functionsCannotRecurse() {
        assertEquals("recursion", err("FUNCTION A : INT A := B(); END_FUNCTION FUNCTION B : INT B := A(); END_FUNCTION VAR x : INT; END_VAR x := A();").key);
    }

    @Test
    void functionCallErrors() {
        String f = "FUNCTION F : INT VAR_INPUT a : INT; b : INT; END_VAR VAR_OUTPUT o : INT; END_VAR F := a + b; o := a; END_FUNCTION ";
        assertEquals("no_input", err(f + "VAR x : INT; END_VAR x := F(c := 1);").key);
        assertEquals("no_output", err(f + "VAR x : INT; END_VAR x := F(1, 2, z => x);").key);
        assertEquals("too_many_inputs", err(f + "VAR x : INT; END_VAR x := F(1, 2, 3);").key);
        assertEquals("arg_positional_after_named", err(f + "VAR x : INT; END_VAR x := F(a := 1, 2);").key);
        assertEquals("arg_dup", err(f + "VAR x : INT; END_VAR x := F(a := 1, a := 2);").key);
        assertEquals("prefixed", err(f + "VAR x : INT; r : REAL; END_VAR x := F(r, 1);").key);
        assertEquals("unknown_fn", err("VAR x : INT; END_VAR x := Nothing(1);").key);
        assertEquals("input_write", err("FUNCTION F : INT VAR_INPUT a : INT; END_VAR a := 1; END_FUNCTION").key);
        assertEquals("fb_in_function", err("FUNCTION F : INT VAR t : TON; END_VAR END_FUNCTION").key);
    }

    // ---- function blocks

    private static final String COUNTER = """
            FUNCTION_BLOCK Counter
            VAR_INPUT up : BOOL; step : INT := 1; END_VAR
            VAR_OUTPUT value : INT; high : BOOL; END_VAR
            VAR prev : BOOL; END_VAR
            IF up AND NOT prev THEN value := value + step; END_IF
            prev := up;
            high := value >= 3;
            END_FUNCTION_BLOCK
            """;

    @Test
    void functionBlocksKeepTheirOwnMemory() {
        StProgram p = run(COUNTER + """
                VAR a, b : Counter; btn : BOOL; x, y : INT; END_VAR
                a(up := btn); b(up := btn, step := 5);
                """);
        for (int i = 0; i < 3; i++) {
            p.set("btn", true);
            p.scan(50);
            p.set("btn", false);
            p.scan(50);
        }
        assertEquals(3, p.getLong("a.value"));
        assertEquals(15, p.getLong("b.value"));
        assertTrue(p.getBool("a.high"));
        assertEquals(1, p.getLong("a.step"), "inputs keep their start value");
    }

    @Test
    void functionBlockOutputsReadOutAndAssignedWithArrow() {
        StProgram p = run(COUNTER + """
                VAR a : Counter; btn : BOOL := TRUE; v : INT; h : BOOL; w : DINT; END_VAR
                a(up := btn, value => v, high => h); w := a.value * 2;
                """);
        assertEquals(1, p.getLong("v"));
        assertFalse(p.getBool("h"));
        assertEquals(2, p.getLong("w"));
    }

    @Test
    void functionBlockInstancesInArraysAndStructures() {
        StProgram p = run(COUNTER + """
                TYPE Unit : STRUCT c : Counter; name : STRING; END_STRUCT END_TYPE
                VAR cs : ARRAY[1..3] OF Counter; u : Unit; i : INT; tick : BOOL; total : INT; END_VAR
                tick := NOT tick;
                FOR i := 1 TO 3 DO cs[i](up := tick, step := i); END_FOR
                u.c(up := tick, step := 10);
                total := cs[1].value + cs[2].value + cs[3].value;
                """);
        p.scan(50);
        p.scan(50);   // tick: TRUE (scan 1), FALSE, TRUE (scan 3)
        assertEquals(12, p.getLong("total"));
        assertEquals(20, p.getLong("u.c.value"));
        assertEquals(6, p.getLong("cs[3].value"));
    }

    @Test
    void functionBlocksUsingFunctionsAndOtherBlocks() {
        StProgram p = run("""
                FUNCTION Scale : REAL VAR_INPUT x, k : REAL; END_VAR Scale := x * k; END_FUNCTION
                FUNCTION_BLOCK Averager
                VAR_INPUT sample : REAL; END_VAR
                VAR_OUTPUT avg : REAL; END_VAR
                VAR sum : REAL; n : INT; edge : R_TRIG; END_VAR
                edge(CLK := TRUE);
                sum := sum + sample; n := n + 1;
                avg := Scale(sum, 1.0) / n;
                END_FUNCTION_BLOCK
                FUNCTION_BLOCK Station
                VAR_INPUT v : REAL; END_VAR
                VAR_OUTPUT out : REAL; END_VAR
                VAR a : Averager; delay : TON; END_VAR
                a(sample := v); delay(IN := TRUE, PT := T#100ms);
                out := a.avg;
                END_FUNCTION_BLOCK
                VAR st : Station; r : REAL; END_VAR
                st(v := 10.0); st(v := 20.0); st(v := 30.0); r := st.out;
                """);
        assertEquals(20.0, p.get("r"), 1e-6);
        assertEquals(60.0, p.get("st.a.sum"), 1e-6);
    }

    @Test
    void inOutOfFunctionBlocksAndInstancesPassedByReference() {
        StProgram p = run("""
                FUNCTION_BLOCK Filler
                VAR_IN_OUT level : REAL; END_VAR
                VAR_INPUT rate : REAL; END_VAR
                level := level + rate;
                END_FUNCTION_BLOCK
                FUNCTION Reset VAR_IN_OUT c : CTU; END_VAR c(CU := FALSE, R := TRUE, PV := 5); END_FUNCTION
                VAR f : Filler; tank : REAL := 1.0; cnt : CTU; up : BOOL; END_VAR
                f(level := tank, rate := 2.5); f(level := tank, rate := 2.5);
                up := TRUE; cnt(CU := up, R := FALSE, PV := 5); up := FALSE; cnt(CU := up, R := FALSE, PV := 5);
                """);
        assertEquals(6.0, p.get("tank"));
        assertEquals(1, p.getLong("cnt.CV"));
        ok("FUNCTION Reset VAR_IN_OUT c : CTU; END_VAR c(CU := FALSE, R := TRUE, PV := 5); END_FUNCTION VAR cnt : CTU; END_VAR Reset(cnt);").scan(50);
    }

    @Test
    void blockCallErrors() {
        assertEquals("recursive_block", err("FUNCTION_BLOCK A VAR x : A; END_VAR END_FUNCTION_BLOCK VAR a : A; END_VAR").key);
        assertEquals("no_pin", err(COUNTER + "VAR a : Counter; x : INT; END_VAR x := a.prev;").key);
        assertEquals("block_output", err(COUNTER + "VAR a : Counter; END_VAR a.value := 3;").key);
        assertEquals("block_use", err(COUNTER + "VAR a : Counter; x : INT; END_VAR x := a;").key);
        assertEquals("inline_in_block", err("FUNCTION_BLOCK B VAR_INPUT x : BOOL; END_VAR VAR y : BOOL; END_VAR y := R_TRIG(CLK := x); END_FUNCTION_BLOCK VAR b : B; END_VAR").key);
        assertEquals("not_instance", err("VAR x : INT; END_VAR x.y(1);").key);
    }

    @Test
    void inlineBlockCallsKeepTheirOwnInstance() {
        StProgram p = run("VAR btn : BOOL; n1, n2 : INT; END_VAR IF R_TRIG(CLK := btn) THEN n1 := n1 + 1; END_IF IF R_TRIG(CLK := btn) THEN n2 := n2 + 10; END_IF");
        p.set("btn", true);
        p.scan(50);
        p.scan(50);
        assertEquals(1, p.getLong("n1"));
        assertEquals(10, p.getLong("n2"));
        assertEquals(2, p.instances().stream().filter(i -> i.hidden).count());
    }

    // ---- program forms, library

    @Test
    void programWithTypesFunctionsAndGlobals() {
        StProgram p = run("""
                VAR_GLOBAL CONSTANT limit : INT := 10; END_VAR
                VAR_GLOBAL total : INT; END_VAR
                FUNCTION Bump : INT VAR_INPUT n : INT; END_VAR total := total + n; Bump := total; END_FUNCTION
                PROGRAM Plant
                VAR r : INT; END_VAR
                r := Bump(limit); r := Bump(limit);
                END_PROGRAM
                """);
        assertEquals("Plant", p.name());
        assertEquals(20, p.getLong("r"));
        assertEquals(20, p.getLong("total"));
    }

    @Test
    void errorsOnProgramLayout() {
        assertEquals("one_program", err("PROGRAM A END_PROGRAM PROGRAM B END_PROGRAM").key);
        assertEquals("program_and_loose", err("PROGRAM A END_PROGRAM VAR x : INT; END_VAR").key);
    }

    @Test
    void libraryBlocksOfTheController() {
        String lib = "TYPE Pt : STRUCT x : INT; END_STRUCT END_TYPE FUNCTION Dbl : INT VAR_INPUT n : INT; END_VAR Dbl := n * 2; END_FUNCTION "
                + "FUNCTION_BLOCK Latch VAR_INPUT s, r : BOOL; END_VAR VAR_OUTPUT q : BOOL; END_VAR q := (s OR q) AND NOT r; END_FUNCTION_BLOCK "
                + "FUNCTION Broken : INT Broken := nothing; END_FUNCTION";
        IoBridge io = new IoBridge() {
            @Override public Ref address(String a) { return null; }

            @Override public List<String> library() { return List.of(lib); }
        };
        StProgram p = StProgram.compile("VAR l : Latch; pt : Pt; r : INT; END_VAR pt.x := 4; r := Dbl(pt.x); l(s := TRUE, r := FALSE);", io);
        assertTrue(p.ok(), () -> p.errors().toString());
        p.scan(50);
        assertEquals(8, p.getLong("r"));
        assertTrue(p.getBool("l.q"));
        // a block of the library with errors is an error only where it is used
        StProgram bad = StProgram.compile("VAR r : INT; END_VAR r := Broken();", io);
        assertEquals("lib_errors", bad.errors().get(0).key);
        // the program's own definitions win over the library
        StProgram own = StProgram.compile("FUNCTION Dbl : INT VAR_INPUT n : INT; END_VAR Dbl := n * 3; END_FUNCTION VAR r : INT; END_VAR r := Dbl(2);", io);
        own.scan(50);
        assertEquals(6, own.getLong("r"));
    }

    // ---- constants and globals

    @Test
    void constantsCannotBeWrittenAndFoldAtCompileTime() {
        StProgram p = run("""
                VAR CONSTANT n : INT := 4; scale : REAL := 2.5; name : STRING := 'plc'; END_VAR
                VAR a : ARRAY[1..n] OF INT; two : INT := n * 2; r : REAL; s : STRING; END_VAR
                a[n] := 7; r := scale * 2.0; s := name;
                """);
        assertEquals(7, p.getLong("a[4]"));
        assertEquals(8, p.getLong("two"));
        assertEquals(5.0, p.get("r"));
        assertEquals("plc", p.getString("s"));
        assertEquals("const_write", err("VAR CONSTANT k : INT := 1; END_VAR k := 2;").key);
        assertEquals("const_write", err("VAR CONSTANT k : INT := 1; END_VAR VAR t : INT; END_VAR FOR k := 1 TO 3 DO t := t + 1; END_FOR").key);
        assertEquals("const_init", err("VAR CONSTANT k : INT; END_VAR").key);
    }

    // ---- RETAIN and restarts

    private static final String RET = """
            VAR RETAIN kept : INT := 5; keptArr : ARRAY[1..2] OF INT; keptStr : STRING := 'a'; END_VAR
            VAR plain : INT := 7; arr : ARRAY[1..2] OF INT; t : TON; tr : TON; END_VAR
            VAR RETAIN rt : TON; END_VAR
            """;

    @Test
    void warmStartKeepsRetainAndResetsTheRest() {
        StProgram p = run(RET + "kept := kept + 1; keptArr[2] := 9; keptStr := 'b'; plain := plain + 1; arr[1] := 4; t(IN := TRUE, PT := T#10s); rt(IN := TRUE, PT := T#10s);");
        p.scan(50);
        long keptBefore = p.getLong("kept");
        assertEquals(7, keptBefore, "5 + one per scan");
        p.warmStart();
        assertEquals(keptBefore, p.getLong("kept"), "RETAIN survives a warm start");
        assertEquals(9, p.getLong("keptArr[2]"));
        assertEquals("b", p.getString("keptStr"));
        assertEquals(7, p.getLong("plain"), "the others get their start value");
        assertEquals(0, p.getLong("arr[1]"));
        assertEquals(0, p.getLong("t.ET"), "a block instance without RETAIN restarts");
        assertTrue(p.getLong("rt.ET") > 0, "a RETAIN instance keeps its memory");
    }

    @Test
    void coldStartResetsEverything() {
        StProgram p = run(RET + "kept := kept + 1; keptArr[2] := 9; keptStr := 'b'; plain := plain + 1; rt(IN := TRUE, PT := T#10s);");
        p.coldStart();
        assertEquals(5, p.getLong("kept"));
        assertEquals(0, p.getLong("keptArr[2]"));
        assertEquals("a", p.getString("keptStr"));
        assertEquals(7, p.getLong("plain"));
        assertEquals(0, p.getLong("rt.ET"));
    }

    @Test
    void restartClearsAFault() {
        StProgram p = ok("VAR a : ARRAY[1..2] OF INT; i : INT := 3; END_VAR a[i] := 1;");
        p.scan(50);
        assertNotNull(p.fault());
        p.scan(50);
        assertEquals(1, p.scans(), "a program with a fault does not run");
        p.warmStart();
        assertNull(p.fault());
        assertEquals(3, p.getLong("i"));
        p.set("i", 2);
        p.scan(50);
        assertNull(p.fault());
        assertEquals(1, p.getLong("a[2]"));
    }

    @Test
    void worldReloadKeepsEverythingAndNoFalseEdges() {
        String src = RET + "VAR btn : BOOL; e : R_TRIG; hits : INT; END_VAR e(CLK := btn); IF e.Q THEN hits := hits + 1; END_IF kept := kept + 1; plain := plain + 2; keptStr := 'x'; arr[2] := 3; t(IN := btn, PT := T#1s);";
        StProgram a = ok(src);
        a.set("btn", true);
        for (int i = 0; i < 5; i++) a.scan(50);
        var saved = a.saveState();
        StProgram b = ok(src);
        b.loadState(saved);
        assertEquals(a.getLong("kept"), b.getLong("kept"));
        assertEquals(a.getLong("plain"), b.getLong("plain"));
        assertEquals("x", b.getString("keptStr"));
        assertEquals(3, b.getLong("arr[2]"));
        assertEquals(a.getLong("t.ET"), b.getLong("t.ET"));
        b.scan(50);
        assertEquals(1, b.getLong("hits"), "the button stayed pressed: no new edge after the reload");
        assertEquals(a.getLong("kept") + 1, b.getLong("kept"));
    }

    @Test
    void stateOfOlderVersionsStillLoads() {
        StProgram p = ok("VAR n : INT; r : REAL; t : TON; END_VAR");
        java.util.Map<String, Object> old = new java.util.HashMap<>();
        old.put("v.N", 12.0);          // doubles only, as the first versions saved
        old.put("v.R", 2.5);
        old.put("fb.T.in.PT", 3000.0);
        old.put("fb.T.out.ET", 40.0);
        p.loadState(old);
        assertEquals(12, p.getLong("n"));
        assertEquals(2.5, p.get("r"));
        assertEquals(3000, p.getLong("t.PT"));
        assertEquals(40, p.getLong("t.ET"));
    }
}
