package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.List;

/** Recursive-descent parser of the ST subset; stops at the first syntax error. */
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

    private StError err(Lexer.Tok t, String m) { return new StError(t.line(), t.col(), m); }

    private Lexer.Tok expect(String s) {
        Lexer.Tok t = peek();
        if (!t.is(s)) throw err(t, "expected " + s + " but found " + t.text() + (s.equals(";") ? " (missing ; at the end of the line before?)" : ""));
        return take();
    }

    private static final java.util.Set<String> KEYWORDS = java.util.Set.of("IF", "THEN", "ELSIF", "ELSE", "END_IF", "WHILE", "DO",
            "END_WHILE", "REPEAT", "UNTIL", "END_REPEAT", "FOR", "TO", "BY", "END_FOR", "CASE", "OF", "END_CASE", "EXIT", "RETURN",
            "VAR", "END_VAR", "PROGRAM", "END_PROGRAM", "AND", "OR", "XOR", "NOT", "MOD", "AT");

    private String ident() {
        Lexer.Tok t = peek();
        if (t.k() != Lexer.K.IDENT || KEYWORDS.contains(t.up())) throw err(t, "expected a name but found " + t.text());
        if (t.text().startsWith("\"")) throw err(t, "a \"quoted\" name is a PLC tag: declare local variables without quotes");
        return take().text();
    }

    private Ast.Unit unit() {
        String name = "Main";
        boolean prog = accept("PROGRAM");
        if (prog) name = ident();
        List<Ast.Decl> decls = new ArrayList<>();
        while (peek().k() == Lexer.K.IDENT && peek().up().startsWith("VAR")) {
            take();
            while (accept("RETAIN") || accept("CONSTANT") || accept("PERSISTENT")) { }
            while (!peek().is("END_VAR")) {
                if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing END_VAR");
                decls.addAll(decl());
            }
            take();
        }
        List<Ast.Stmt> body = stmts(prog ? "END_PROGRAM" : null);
        if (prog) expect("END_PROGRAM");
        if (peek().k() != Lexer.K.EOF) throw err(peek(), "unexpected " + peek().text());
        return new Ast.Unit(name, decls, body);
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
            if (a.k() != Lexer.K.ADDR) throw err(a, "expected an address like %I0.0 after AT");
            at = a.text();
        }
        expect(":");
        Lexer.Tok tt = peek();
        String type = ident();
        Ast.Expr init = null;
        if (accept(":=")) init = expr();
        expect(";");
        List<Ast.Decl> out = new ArrayList<>();
        for (Lexer.Tok n : names) out.add(new Ast.Decl(n.text(), type, at, init).at(n));
        if (at != null && names.size() > 1) throw err(tt, "AT gives one address: declare one variable per line");
        return out;
    }

    private List<Ast.Stmt> stmts(String... ends) {
        List<Ast.Stmt> out = new ArrayList<>();
        while (true) {
            Lexer.Tok t = peek();
            if (t.k() == Lexer.K.EOF) {
                for (String e : ends) if (e != null) throw err(t, "missing " + e);
                return out;
            }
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
                Lexer.Tok vt = peek();
                Ast.Name v = new Ast.Name(ident(), false).at(vt);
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
                    if (peek().k() == Lexer.K.EOF) throw err(peek(), "missing END_CASE");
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
            case "RETURN" -> {
                take();
                expect(";");
                return new Ast.Return().at(t);
            }
            default -> { }
        }
        if (t.k() == Lexer.K.IDENT && KEYWORDS.contains(u)) throw err(t, "unexpected " + t.text());
        Ast.Expr target = primary();
        if (target instanceof Ast.Call c) {
            expect(";");
            return new Ast.CallStmt(c).at(t);
        }
        Lexer.Tok as = peek();
        if (as.is("=")) throw err(as, "use := to assign (= compares)");
        expect(":=");
        Ast.Expr v = expr();
        expect(";");
        if (!(target instanceof Ast.Name) && !(target instanceof Ast.Member)) throw err(t, "can only assign to a variable");
        return new Ast.Assign(target, v).at(as);
    }

    /** The statements of a CASE branch: up to the next label (a value followed by : or ..), ELSE or END_CASE. */
    private List<Ast.Stmt> caseBody() {
        List<Ast.Stmt> out = new ArrayList<>();
        while (true) {
            Lexer.Tok t = peek();
            if (t.is("END_CASE") || t.is("ELSE") || t.k() == Lexer.K.EOF) return out;
            if (t.k() == Lexer.K.NUM || t.is("-") && peek(1).k() == Lexer.K.NUM) {
                int k = t.is("-") ? 2 : 1;
                Lexer.Tok n = peek(k);
                if (n.is(":") || n.is("..") || n.is(",")) return out;
            }
            if (accept(";")) continue;
            out.add(stmt());
        }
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
            return new Ast.Lit(t.type(), t.value()).at(t);
        }
        if (t.k() == Lexer.K.ADDR) {
            take();
            return new Ast.Name(t.text(), true).at(t);
        }
        if (accept("(")) {
            Ast.Expr e = expr();
            expect(")");
            return e;
        }
        if (t.k() != Lexer.K.IDENT) throw err(t, "expected a value but found " + t.text());
        if (t.text().startsWith("\"")) {
            take();
            return new Ast.Name(t.text().substring(1), false, true).at(t);
        }
        String name = ident();
        if (accept("(")) {
            List<Ast.Arg> args = new ArrayList<>();
            if (!peek().is(")")) {
                do {
                    if (peek().k() == Lexer.K.IDENT && (peek(1).is(":=") || peek(1).is("=>"))) {
                        String an = take().text();
                        boolean out = take().is("=>");
                        args.add(new Ast.Arg(an, out ? primary() : expr(), out));
                    } else args.add(new Ast.Arg(null, expr(), false));
                } while (accept(","));
            }
            expect(")");
            return new Ast.Call(name, args).at(t);
        }
        if (peek().is(".") && peek(1).k() == Lexer.K.IDENT) {
            take();
            return new Ast.Member(name, take().text()).at(t);
        }
        return new Ast.Name(name, false).at(t);
    }
}
