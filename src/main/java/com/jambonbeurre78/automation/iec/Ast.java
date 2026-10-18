package com.jambonbeurre78.automation.iec;

import java.util.List;

/** Syntax tree of an ST program; the checker fills in types and resolutions. */
final class Ast {
    private Ast() {}

    abstract static class Node {
        int line, col;

        <T extends Node> T at(Lexer.Tok t) {
            line = t.line();
            col = t.col();
            @SuppressWarnings("unchecked") T self = (T) this;
            return self;
        }
    }

    // ---- expressions
    abstract static class Expr extends Node {
        Type type;
    }

    static final class Lit extends Expr {
        final double v;

        Lit(Type t, double v) {
            type = t;
            this.v = v;
        }
    }

    /** A variable, a tag or an address. After checking: slot >= 0 = local variable, ref != null = outside. */
    static final class Name extends Expr {
        final String name;
        final boolean address, tag;
        int slot = -1;
        IoBridge.Ref ref;

        Name(String name, boolean address) { this(name, address, false); }

        /** tag: written "Name" (a PLC tag, never a local variable). */
        Name(String name, boolean address, boolean tag) {
            this.name = name;
            this.address = address;
            this.tag = tag;
        }
    }

    /** instance.FIELD: an input or output of a function block instance. */
    static final class Member extends Expr {
        final String inst, field;
        int fb = -1, pin = -1;
        boolean output;
        /** UNIT.SIGNAL of the controller (a named machine) when inst is no block instance. */
        IoBridge.Ref ref;

        Member(String inst, String field) {
            this.inst = inst;
            this.field = field;
        }
    }

    static final class Unary extends Expr {
        final String op;
        final Expr e;

        Unary(String op, Expr e) {
            this.op = op;
            this.e = e;
        }
    }

    static final class Binary extends Expr {
        final String op;
        final Expr a, b;

        Binary(String op, Expr a, Expr b) {
            this.op = op;
            this.a = a;
            this.b = b;
        }
    }

    record Arg(String name, Expr e, boolean out) {}

    /** A function, a function block instance call (in a statement) or an inline block call (R_TRIG(CLK := x)). */
    static final class Call extends Expr {
        final String name;
        final List<Arg> args;
        Funcs.Fn fn;
        int fb = -1;           // instance called
        int[] pins;             // input pin of each argument (outputs: output pin)

        Call(String name, List<Arg> args) {
            this.name = name;
            this.args = args;
        }
    }

    // ---- statements
    abstract static class Stmt extends Node {}

    static final class Assign extends Stmt {
        final Expr target, value;

        Assign(Expr target, Expr value) {
            this.target = target;
            this.value = value;
        }
    }

    static final class CallStmt extends Stmt {
        final Call call;

        CallStmt(Call call) { this.call = call; }
    }

    static final class If extends Stmt {
        final List<Expr> conds;
        final List<List<Stmt>> bodies;
        final List<Stmt> els;

        If(List<Expr> conds, List<List<Stmt>> bodies, List<Stmt> els) {
            this.conds = conds;
            this.bodies = bodies;
            this.els = els;
        }
    }

    static final class While extends Stmt {
        final Expr cond;
        final List<Stmt> body;

        While(Expr cond, List<Stmt> body) {
            this.cond = cond;
            this.body = body;
        }
    }

    static final class Repeat extends Stmt {
        final List<Stmt> body;
        final Expr until;

        Repeat(List<Stmt> body, Expr until) {
            this.body = body;
            this.until = until;
        }
    }

    static final class For extends Stmt {
        final Name var;
        final Expr from, to, by;
        final List<Stmt> body;

        For(Name var, Expr from, Expr to, Expr by, List<Stmt> body) {
            this.var = var;
            this.from = from;
            this.to = to;
            this.by = by;
            this.body = body;
        }
    }

    /** One CASE branch: its labels as ranges (lo..hi, equal for a single value). */
    record Arm(List<Expr[]> labels, List<Stmt> body) {}

    static final class Case extends Stmt {
        final Expr sel;
        final List<Arm> arms;
        final List<Stmt> els;
        double[][][] ranges;   // filled by the checker: constant labels per arm

        Case(Expr sel, List<Arm> arms, List<Stmt> els) {
            this.sel = sel;
            this.arms = arms;
            this.els = els;
        }
    }

    static final class Exit extends Stmt {}

    static final class Return extends Stmt {}

    // ---- declarations
    static final class Decl extends Node {
        final String name, typeName, at;
        final Expr init;

        Decl(String name, String typeName, String at, Expr init) {
            this.name = name;
            this.typeName = typeName;
            this.at = at;
            this.init = init;
        }
    }

    record Unit(String name, List<Decl> decls, List<Stmt> body) {}
}
