package com.jambonbeurre78.automation.iec;

import java.util.List;

/** Syntax tree of an ST source: pure syntax, names are resolved by the compiler. */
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

        <T extends Node> T at(Node n) {
            line = n.line;
            col = n.col;
            @SuppressWarnings("unchecked") T self = (T) this;
            return self;
        }
    }

    // ---- expressions
    abstract static class Expr extends Node {}

    /** A literal: type, integer value or real value or text. */
    static final class Lit extends Expr {
        final Type type;
        final long v;
        final double d;
        final String s;

        Lit(Type type, long v, double d, String s) {
            this.type = type;
            this.v = v;
            this.d = d;
            this.s = s;
        }
    }

    /** A variable, a function name or (quoted) a PLC tag. */
    static final class Name extends Expr {
        final String name;
        final boolean tag;

        Name(String name, boolean tag) {
            this.name = name;
            this.tag = tag;
        }
    }

    /** A direct address %I0.0 (text without the %). */
    static final class Addr extends Expr {
        final String text;

        Addr(String text) { this.text = text; }
    }

    /** base.field: a structure field, a block pin, or UNIT.SIGNAL of a named machine. */
    static final class Member extends Expr {
        final Expr base;
        final String field;

        Member(Expr base, String field) {
            this.base = base;
            this.field = field;
        }
    }

    static final class Index extends Expr {
        final Expr base;
        final List<Expr> idx;

        Index(Expr base, List<Expr> idx) {
            this.base = base;
            this.idx = idx;
        }
    }

    /** Type#NAME: an enumeration value. */
    static final class EnumLit extends Expr {
        final String type, name;

        EnumLit(String type, String name) {
            this.type = type;
            this.name = name;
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

    record Arg(String name, Expr e, boolean out, Lexer.Tok at) {}

    /** A function, a block instance call or an inline block call (R_TRIG(CLK := x)). */
    static final class Call extends Expr {
        final Expr callee;
        final List<Arg> args;

        Call(Expr callee, List<Arg> args) {
            this.callee = callee;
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
        final Expr var;
        final Expr from, to, by;
        final List<Stmt> body;

        For(Expr var, Expr from, Expr to, Expr by, List<Stmt> body) {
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

        Case(Expr sel, List<Arm> arms, List<Stmt> els) {
            this.sel = sel;
            this.arms = arms;
            this.els = els;
        }
    }

    static final class Exit extends Stmt {}

    static final class Continue extends Stmt {}

    static final class Return extends Stmt {}

    // ---- types and declarations
    abstract static class TypeSpec extends Node {}

    /** A type by name (elementary, user type or block). */
    static final class TypeRef extends TypeSpec {
        final String name;

        TypeRef(String name) { this.name = name; }
    }

    static final class ArraySpec extends TypeSpec {
        final List<Expr[]> dims;
        final TypeSpec elem;

        ArraySpec(List<Expr[]> dims, TypeSpec elem) {
            this.dims = dims;
            this.elem = elem;
        }
    }

    static final class StringSpec extends TypeSpec {
        final boolean wide;
        final Expr len;

        StringSpec(boolean wide, Expr len) {
            this.wide = wide;
            this.len = len;
        }
    }

    static final class StructSpec extends TypeSpec {
        final List<Decl> fields;

        StructSpec(List<Decl> fields) { this.fields = fields; }
    }

    static final class EnumSpec extends TypeSpec {
        final List<String> names;
        final List<Expr> values;   // null entries: next value
        final String base;

        EnumSpec(List<String> names, List<Expr> values, String base) {
            this.names = names;
            this.values = values;
            this.base = base;
        }
    }

    /** INT(0..100). */
    static final class RangeSpec extends TypeSpec {
        final String base;
        final Expr lo, hi;

        RangeSpec(String base, Expr lo, Expr hi) {
            this.base = base;
            this.lo = lo;
            this.hi = hi;
        }
    }

    /** An initial value: an expression, an array [1, 2, 3(0)] or a structure (a := 1, b := 2). */
    abstract static class Init extends Node {}

    static final class ExprInit extends Init {
        final Expr e;

        ExprInit(Expr e) { this.e = e; }
    }

    static final class ArrayInit extends Init {
        final List<Init> items;
        final List<Expr> repeat;   // null: once

        ArrayInit(List<Init> items, List<Expr> repeat) {
            this.items = items;
            this.repeat = repeat;
        }
    }

    static final class StructInit extends Init {
        final List<String> names;
        final List<Init> values;

        StructInit(List<String> names, List<Init> values) {
            this.names = names;
            this.values = values;
        }
    }

    static final class Decl extends Node {
        final String name, at;
        final TypeSpec type;
        final Init init;
        boolean retain, constant;
        /** Section the declaration was written in: VAR, VAR_INPUT, ... */
        String section = "VAR";

        Decl(String name, String at, TypeSpec type, Init init) {
            this.name = name;
            this.at = at;
            this.type = type;
            this.init = init;
        }
    }

    record Section(String kind, boolean retain, boolean constant, List<Decl> decls) {}

    /** TYPE name : spec := init; */
    record TypeDecl(String name, TypeSpec spec, Init init, int line, int col) {}

    /** A FUNCTION, FUNCTION_BLOCK or PROGRAM. */
    static final class Pou extends Node {
        final String kind, name;
        final TypeSpec ret;
        final List<Decl> decls;
        final List<Stmt> body;

        Pou(String kind, String name, TypeSpec ret, List<Decl> decls, List<Stmt> body) {
            this.kind = kind;
            this.name = name;
            this.ret = ret;
            this.decls = decls;
            this.body = body;
        }
    }

    /** A whole source: types, blocks, and the program (explicit, or the loose variables and statements). */
    static final class Unit {
        final List<TypeDecl> types = new java.util.ArrayList<>();
        final List<Pou> pous = new java.util.ArrayList<>();
        final List<Decl> globals = new java.util.ArrayList<>();
        Pou program;
    }
}
