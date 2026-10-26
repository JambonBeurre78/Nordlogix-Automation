package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Recursive-descent parser of IEC 61131-3 Structured Text; stops at the first syntax error. */
final class Parser {
    private final List<Lexer.Tok> toks;
    private int p;

    private Parser(List<Lexer.Tok> toks) { this.toks = toks; }

    static Ast.Unit parse(String src) { return new Parser(Lexer.lex(src)).unit(); }

    private Lexer.Tok peek() { return toks.get(p); }

    private Lexer.Tok peek(int ahead) { return toks.get(Math.min(p + ahead, toks.size() - 1)); }

    private Lexer.Tok take() { return toks.get(p == toks.size() - 1 ? p : p++); }

    private boolean accept(String s) {
        if (peek().is(s)) {
            p++;
            return true;
        }
        return false;
    }

    private StError err(Lexer.Tok t, String key, Object... args) { return new StError(t.line(), t.col(), key, args); }

    private Lexer.Tok expect(String s) {
        Lexer.Tok t = peek();
        if (!t.is(s)) throw err(t, s.equals(";") ? "expected_found_semi" : "expected_found", s, t.text());
        return take();
    }

    static final Set<String> KEYWORDS = Set.of("IF", "THEN", "ELSIF", "ELSE", "END_IF", "WHILE", "DO",
            "END_WHILE", "REPEAT", "UNTIL", "END_REPEAT", "FOR", "TO", "BY", "END_FOR", "CASE", "OF", "END_CASE", "EXIT", "CONTINUE",
            "RETURN", "VAR", "VAR_INPUT", "VAR_OUTPUT", "VAR_IN_OUT", "VAR_TEMP", "VAR_GLOBAL", "VAR_EXTERNAL", "VAR_RETAIN", "END_VAR",
            "PROGRAM", "END_PROGRAM", "FUNCTION", "END_FUNCTION", "FUNCTION_BLOCK", "END_FUNCTION_BLOCK", "TYPE", "END_TYPE", "STRUCT",
            "END_STRUCT", "ARRAY", "AND", "OR", "XOR", "NOT", "MOD", "AT", "RETAIN", "NON_RETAIN", "PERSISTENT", "CONSTANT");

    private static final Set<String> VARS = Set.of("VAR", "VAR_INPUT", "VAR_OUTPUT", "VAR_IN_OUT", "VAR_TEMP", "VAR_GLOBAL", "VAR_EXTERNAL",
            "VAR_RETAIN");
    private static final Set<String> TOP = Set.of("TYPE", "FUNCTION", "FUNCTION_BLOCK", "PROGRAM");

    private String ident() {
        Lexer.Tok t = peek();
        if (t.k() != Lexer.K.IDENT || KEYWORDS.contains(t.up())) throw err(t, "expected_name", t.text());
        if (t.text().startsWith("\"")) throw err(t, "quoted_name");
        return take().text();
    }

    // ---- the source

    private Ast.Unit unit() {
        Ast.Unit u = new Ast.Unit();
        List<Ast.Decl> loose = new ArrayList<>();
        List<Ast.Stmt> body = new ArrayList<>();
        Lexer.Tok firstLoose = null;
        while (peek().k() != Lexer.K.EOF) {
            Lexer.Tok t = peek();
            String up = t.k() == Lexer.K.IDENT ? t.up() : "";
            switch (up) {
                case "TYPE" -> typeSection(u);
                case "FUNCTION", "FUNCTION_BLOCK" -> u.pous.add(pou(up));
                case "PROGRAM" -> {
                    if (u.program != null) throw err(t, "one_program");
                    u.program = pou("PROGRAM");
                }
                case "VAR_GLOBAL" -> {
                    for (Ast.Section s : sections()) u.globals.addAll(s.decls());
                }
                default -> {
                    if (VARS.contains(up)) {
                        if (firstLoose == null) firstLoose = t;
                        for (Ast.Section s : sections()) loose.addAll(s.decls());
                    } else {
                        if (firstLoose == null) firstLoose = t;
                        body.addAll(stmts(true));
                    }
                }
            }
        }
        if (firstLoose != null) {
            if (u.program != null) throw err(firstLoose, "program_and_loose");
            u.program = new Ast.Pou("PROGRAM", "Main", null, loose, body).at(firstLoose);
        }
        return u;
    }

    private void typeSection(Ast.Unit u) {
        take();
        while (!peek().is("END_TYPE")) {
            if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing", "END_TYPE");
            Lexer.Tok n = peek();
            String name = ident();
            expect(":");
            Ast.TypeSpec spec = typeSpec();
            Ast.Init init = accept(":=") ? init() : null;
            accept(";");
            u.types.add(new Ast.TypeDecl(name, spec, init, n.line(), n.col()));
        }
        take();
    }

    private Ast.Pou pou(String kind) {
        Lexer.Tok t = take();
        Lexer.Tok nt = peek();
        String name = ident();
        Ast.TypeSpec ret = null;
        if (kind.equals("FUNCTION") && accept(":")) ret = typeSpec();
        List<Ast.Decl> decls = new ArrayList<>();
        for (Ast.Section s : sections()) decls.addAll(s.decls());
        String end = "END_" + kind;
        List<Ast.Stmt> body = stmts(end);
        expect(end);
        accept(";");
        return new Ast.Pou(kind, name, ret, decls, body).at(nt.line() > 0 ? nt : t);
    }

    /** VAR [RETAIN | CONSTANT ...] declarations END_VAR, as many sections as follow. */
    private List<Ast.Section> sections() {
        List<Ast.Section> out = new ArrayList<>();
        while (peek().k() == Lexer.K.IDENT && VARS.contains(peek().up())) {
            String kind = take().up();
            boolean retain = kind.equals("VAR_RETAIN"), constant = false;
            if (kind.equals("VAR_RETAIN")) kind = "VAR";
            while (true) {
                if (accept("RETAIN") || accept("PERSISTENT")) retain = true;
                else if (accept("NON_RETAIN")) retain = false;
                else if (accept("CONSTANT")) constant = true;
                else break;
            }
            List<Ast.Decl> ds = new ArrayList<>();
            while (!peek().is("END_VAR")) {
                if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing_end_var");
                for (Ast.Decl d : decl()) {
                    d.retain = retain;
                    d.constant = constant;
                    d.section = kind;
                    ds.add(d);
                }
            }
            take();
            out.add(new Ast.Section(kind, retain, constant, ds));
        }
        return out;
    }

    /** a, b AT %I0.0 : BOOL := TRUE; */
    private List<Ast.Decl> decl() {
        List<Lexer.Tok> names = new ArrayList<>();
        do {
            names.add(peek());
            ident();
        } while (accept(","));
        String at = null;
        if (accept("AT")) {
            Lexer.Tok a = take();
            if (a.k() != Lexer.K.ADDR) throw err(a, "expected_addr");
            at = a.text();
        }
        expect(":");
        Lexer.Tok tt = peek();
        Ast.TypeSpec type = typeSpec();
        Ast.Init init = null;
        if (accept(":=")) init = init();
        expect(";");
        List<Ast.Decl> out = new ArrayList<>();
        for (Lexer.Tok n : names) out.add(new Ast.Decl(n.text(), at, type, init).at(n));
        if (at != null && names.size() > 1) throw err(tt, "at_one");
        return out;
    }

    // ---- types and initial values

    private Ast.TypeSpec typeSpec() {
        Lexer.Tok t = peek();
        if (t.is("ARRAY")) {
            take();
            expect("[");
            List<Ast.Expr[]> dims = new ArrayList<>();
            do {
                Ast.Expr lo = expr();
                expect("..");
                dims.add(new Ast.Expr[] {lo, expr()});
            } while (accept(","));
            expect("]");
            expect("OF");
            return new Ast.ArraySpec(dims, typeSpec()).at(t);
        }
        if (t.is("STRUCT")) {
            take();
            List<Ast.Decl> fields = new ArrayList<>();
            while (!peek().is("END_STRUCT")) {
                if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing", "END_STRUCT");
                fields.addAll(decl());
            }
            take();
            return new Ast.StructSpec(fields).at(t);
        }
        if (t.is("(")) {   // (RED, GREEN := 5, BLUE) [INT]
            take();
            List<String> names = new ArrayList<>();
            List<Ast.Expr> vals = new ArrayList<>();
            do {
                names.add(ident());
                vals.add(accept(":=") ? expr() : null);
            } while (accept(","));
            expect(")");
            String base = peek().k() == Lexer.K.IDENT && !KEYWORDS.contains(peek().up()) ? ident() : null;
            return new Ast.EnumSpec(names, vals, base).at(t);
        }
        String name = ident();
        String u = name.toUpperCase(java.util.Locale.ROOT);
        if (u.equals("STRING") || u.equals("WSTRING")) {
            Ast.Expr len = null;
            if (peek().is("[") || peek().is("(")) {
                String close = take().is("[") ? "]" : ")";
                len = expr();
                expect(close);
            }
            return new Ast.StringSpec(u.equals("WSTRING"), len).at(t);
        }
        if (peek().is("(") && !peek(1).is(")")) {   // INT(0..100)
            take();
            Ast.Expr lo = expr();
            expect("..");
            Ast.Expr hi = expr();
            expect(")");
            return new Ast.RangeSpec(name, lo, hi).at(t);
        }
        return new Ast.TypeRef(name).at(t);
    }

    private Ast.Init init() {
        Lexer.Tok t = peek();
        if (t.is("[")) {
            take();
            List<Ast.Init> items = new ArrayList<>();
            List<Ast.Expr> rep = new ArrayList<>();
            do {
                if (peek().is("]")) break;
                if (peek().k() == Lexer.K.NUM && peek(1).is("(")) {   // 3(0): repeated
                    Lexer.Tok n = take();
                    take();
                    rep.add(new Ast.Lit(n.type(), n.value(), n.dv(), null).at(n));
                    items.add(init());
                    expect(")");
                    continue;
                }
                rep.add(null);
                items.add(init());
            } while (accept(","));
            expect("]");
            return new Ast.ArrayInit(items, rep).at(t);
        }
        if (t.is("(") && peek(1).k() == Lexer.K.IDENT && peek(2).is(":=")) {
            take();
            List<String> names = new ArrayList<>();
            List<Ast.Init> vals = new ArrayList<>();
            do {
                names.add(ident());
                expect(":=");
                vals.add(init());
            } while (accept(","));
            expect(")");
            return new Ast.StructInit(names, vals).at(t);
        }
        return new Ast.ExprInit(expr()).at(t);
    }

    // ---- statements

    private List<Ast.Stmt> stmts(String... ends) { return stmts(false, ends); }

    /** top: the loose statements of a program written without PROGRAM: they end at a block definition. */
    private List<Ast.Stmt> stmts(boolean top, String... ends) {
        List<Ast.Stmt> out = new ArrayList<>();
        while (true) {
            Lexer.Tok t = peek();
            if (t.k() == Lexer.K.EOF) {
                if (top) return out;
                for (String e : ends) if (e != null) throw err(t, "missing", e);
                return out;
            }
            if (top && t.k() == Lexer.K.IDENT && (TOP.contains(t.up()) || VARS.contains(t.up()))) return out;
            for (String e : ends) if (e != null && t.is(e)) return out;
            if (accept(";")) continue;
            out.add(stmt());
        }
    }

    private Ast.Stmt stmt() {
        Lexer.Tok t = peek();
        String u = t.k() == Lexer.K.IDENT ? t.up() : "";
        switch (u) {
            case "IF" -> {
                take();
                List<Ast.Expr> conds = new ArrayList<>();
                List<List<Ast.Stmt>> bodies = new ArrayList<>();
                conds.add(expr());
                expect("THEN");
                bodies.add(stmts("ELSIF", "ELSE", "END_IF"));
                List<Ast.Stmt> els = List.of();
                while (true) {
                    if (accept("ELSIF")) {
                        conds.add(expr());
                        expect("THEN");
                        bodies.add(stmts("ELSIF", "ELSE", "END_IF"));
                    } else if (accept("ELSE")) {
                        els = stmts("END_IF");
                    } else break;
                }
                expect("END_IF");
                accept(";");
                return new Ast.If(conds, bodies, els).at(t);
            }
            case "WHILE" -> {
                take();
                Ast.Expr c = expr();
                expect("DO");
                List<Ast.Stmt> b = stmts("END_WHILE");
                expect("END_WHILE");
                accept(";");
                return new Ast.While(c, b).at(t);
            }
            case "REPEAT" -> {
                take();
                List<Ast.Stmt> b = stmts("UNTIL");
                expect("UNTIL");
                Ast.Expr c = expr();
                expect("END_REPEAT");
                accept(";");
                return new Ast.Repeat(b, c).at(t);
            }
            case "FOR" -> {
                take();
                Ast.Expr v = primary();
                expect(":=");
                Ast.Expr from = expr();
                expect("TO");
                Ast.Expr to = expr();
                Ast.Expr by = accept("BY") ? expr() : null;
                expect("DO");
                List<Ast.Stmt> b = stmts("END_FOR");
                expect("END_FOR");
                accept(";");
                return new Ast.For(v, from, to, by, b).at(t);
            }
            case "CASE" -> {
                take();
                Ast.Expr sel = expr();
                expect("OF");
                List<Ast.Arm> arms = new ArrayList<>();
                List<Ast.Stmt> els = List.of();
                while (!peek().is("END_CASE") && !peek().is("ELSE")) {
                    if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing_end_case");
                    List<Ast.Expr[]> labels = new ArrayList<>();
                    do {
                        Ast.Expr lo = expr();
                        Ast.Expr hi = accept("..") ? expr() : lo;
                        labels.add(new Ast.Expr[] {lo, hi});
                    } while (accept(","));
                    expect(":");
                    arms.add(new Ast.Arm(labels, caseBody()));
                }
                if (accept("ELSE")) els = stmts("END_CASE");
                expect("END_CASE");
                accept(";");
                return new Ast.Case(sel, arms, els).at(t);
            }
            case "EXIT" -> {
                take();
                expect(";");
                return new Ast.Exit().at(t);
            }
            case "CONTINUE" -> {
                take();
                expect(";");
                return new Ast.Continue().at(t);
            }
            case "RETURN" -> {
                take();
                expect(";");
                return new Ast.Return().at(t);
            }
            default -> { }
        }
        if (t.k() == Lexer.K.IDENT && KEYWORDS.contains(u)) throw err(t, "unexpected", t.text());
        Ast.Expr target = primary();
        if (target instanceof Ast.Call c) {
            expect(";");
            return new Ast.CallStmt(c).at(t);
        }
        Lexer.Tok as = peek();
        if (as.is("=")) throw err(as, "use_assign");
        expect(":=");
        Ast.Expr v = expr();
        expect(";");
        if (!(target instanceof Ast.Name) && !(target instanceof Ast.Member) && !(target instanceof Ast.Addr) && !(target instanceof Ast.Index))
            throw err(t, "assign_var");
        return new Ast.Assign(target, v).at(as);
    }

    /** The statements of a CASE branch: up to the next label (a constant followed by : , or ..), ELSE or END_CASE. */
    private List<Ast.Stmt> caseBody() {
        List<Ast.Stmt> out = new ArrayList<>();
        while (true) {
            Lexer.Tok t = peek();
            if (t.is("END_CASE") || t.is("ELSE") || t.k() == Lexer.K.EOF) return out;
            if (looksLikeLabel()) return out;
            if (accept(";")) continue;
            out.add(stmt());
        }
    }

    private boolean looksLikeLabel() {
        Lexer.Tok t = peek();
        int k = 0;
        if (t.is("-") && peek(1).k() == Lexer.K.NUM) k = 1;
        t = peek(k);
        boolean labelStart = t.k() == Lexer.K.NUM || t.k() == Lexer.K.STR
                || t.k() == Lexer.K.IDENT && !KEYWORDS.contains(t.up()) && !t.text().startsWith("\"");
        if (!labelStart) return false;
        int n = k + 1;
        if (t.k() == Lexer.K.IDENT && peek(n).is("#") && peek(n + 1).k() == Lexer.K.IDENT) n += 2;
        else if (t.k() == Lexer.K.IDENT && peek(n).is(".") && peek(n + 1).k() == Lexer.K.IDENT && (peek(n + 2).is(":") || peek(n + 2).is(",") || peek(n + 2).is(".."))) n += 2;
        Lexer.Tok a = peek(n);
        return a.is(":") || a.is("..") || a.is(",");
    }

    // ---- expressions, lowest priority first
    Ast.Expr expr() { return or(); }

    private Ast.Expr or() {
        Ast.Expr a = xor();
        while (peek().is("OR")) {
            Lexer.Tok t = take();
            a = new Ast.Binary("OR", a, xor()).at(t);
        }
        return a;
    }

    private Ast.Expr xor() {
        Ast.Expr a = and();
        while (peek().is("XOR")) {
            Lexer.Tok t = take();
            a = new Ast.Binary("XOR", a, and()).at(t);
        }
        return a;
    }

    private Ast.Expr and() {
        Ast.Expr a = eq();
        while (peek().is("AND") || peek().is("&")) {
            Lexer.Tok t = take();
            a = new Ast.Binary("AND", a, eq()).at(t);
        }
        return a;
    }

    private Ast.Expr eq() {
        Ast.Expr a = rel();
        while (peek().is("=") || peek().is("<>")) {
            Lexer.Tok t = take();
            a = new Ast.Binary(t.text(), a, rel()).at(t);
        }
        return a;
    }

    private Ast.Expr rel() {
        Ast.Expr a = add();
        while (peek().is("<") || peek().is(">") || peek().is("<=") || peek().is(">=")) {
            Lexer.Tok t = take();
            a = new Ast.Binary(t.text(), a, add()).at(t);
        }
        return a;
    }

    private Ast.Expr add() {
        Ast.Expr a = mul();
        while (peek().is("+") || peek().is("-")) {
            Lexer.Tok t = take();
            a = new Ast.Binary(t.text(), a, mul()).at(t);
        }
        return a;
    }

    private Ast.Expr mul() {
        Ast.Expr a = unary();
        while (peek().is("*") || peek().is("/") || peek().is("MOD")) {
            Lexer.Tok t = take();
            a = new Ast.Binary(t.up(), a, unary()).at(t);
        }
        return a;
    }

    private Ast.Expr unary() {
        Lexer.Tok t = peek();
        if (accept("-")) return new Ast.Unary("-", unary()).at(t);
        if (accept("+")) return unary();
        if (accept("NOT")) return new Ast.Unary("NOT", unary()).at(t);
        return power();
    }

    private Ast.Expr power() {
        Ast.Expr a = primary();
        if (peek().is("**")) {
            Lexer.Tok t = take();
            return new Ast.Binary("**", a, unary()).at(t);
        }
        return a;
    }

    private Ast.Expr primary() {
        Lexer.Tok t = peek();
        if (t.k() == Lexer.K.NUM) {
            take();
            return new Ast.Lit(t.type(), t.value(), t.dv(), null).at(t);
        }
        if (t.k() == Lexer.K.STR) {
            take();
            return new Ast.Lit(t.type(), 0, 0, t.text()).at(t);
        }
        Ast.Expr e;
        if (t.k() == Lexer.K.ADDR) {
            take();
            e = new Ast.Addr(t.text()).at(t);
        } else if (accept("(")) {
            Ast.Expr in = expr();
            expect(")");
            return in;
        } else {
            if (t.k() != Lexer.K.IDENT) throw err(t, "expected_value", t.text());
            if ((t.is("MOD") || t.is("AND") || t.is("OR") || t.is("XOR")) && peek(1).is("(")) {   // MOD(a, b), AND(a, b, c): the function forms
                take();
                e = new Ast.Name(t.text(), false).at(t);
            } else if (t.text().startsWith("\"")) {
                take();
                e = new Ast.Name(t.text().substring(1), true).at(t);
            } else {
                String name = ident();
                if (peek().is("#") && peek(1).k() == Lexer.K.IDENT) {   // Color#RED
                    take();
                    return new Ast.EnumLit(name, take().text()).at(t);
                }
                e = new Ast.Name(name, false).at(t);
            }
        }
        // postfix: .field  [index, ...]  (arguments)
        while (true) {
            Lexer.Tok n = peek();
            if (n.is(".") && peek(1).k() == Lexer.K.IDENT) {
                take();
                Lexer.Tok f = take();
                e = new Ast.Member(e, f.text()).at(f);
            } else if (n.is("[")) {
                take();
                List<Ast.Expr> idx = new ArrayList<>();
                do idx.add(expr()); while (accept(","));
                expect("]");
                e = new Ast.Index(e, idx).at(n);
            } else if (n.is("(") && !(e instanceof Ast.Addr)) {
                take();
                List<Ast.Arg> args = new ArrayList<>();
                if (!peek().is(")")) {
                    do {
                        Lexer.Tok at = peek();
                        if (peek().k() == Lexer.K.IDENT && (peek(1).is(":=") || peek(1).is("=>"))) {
                            String an = take().text();
                            boolean out = take().is("=>");
                            args.add(new Ast.Arg(an, out ? primary() : expr(), out, at));
                        } else args.add(new Ast.Arg(null, expr(), false, at));
                    } while (accept(","));
                }
                expect(")");
                e = new Ast.Call(e, args).at(t);
            } else break;
        }
        return e;
    }
}
