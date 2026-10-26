package com.jambonbeurre78.automation.iec;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Splits ST source into tokens. Comments: (* ... *), // ... and /* ... *\/; pragmas {...} are skipped. Literals: 12, 1_000,
 * 16#FF, 2#1010, 8#17, 1.5, 2.0E3, typed ones (INT#5, REAL#2.5, BYTE#16#FF), T#1m30s, LT#5us, D#2024-01-31, TOD#12:30:15,
 * DT#2024-01-31-12:30:15 and 'text' (with $ escapes).
 */
final class Lexer {
    enum K { IDENT, NUM, STR, ADDR, SYM, EOF }

    /** value: the integer value of a NUM (the bits of an unsigned 64-bit one), dv: the value of a real NUM. */
    record Tok(K k, String text, Type type, long value, double dv, int line, int col) {
        /** Upper-case text, for keywords and case-insensitive names. */
        String up() { return text.toUpperCase(Locale.ROOT); }

        boolean is(String s) { return (k == K.SYM || k == K.IDENT) && up().equals(s); }
    }

    private final String src;
    private int pos, line = 1, col = 1;

    private Lexer(String src) { this.src = src; }

    static List<Tok> lex(String src) {
        Lexer l = new Lexer(src);
        List<Tok> out = new ArrayList<>();
        Tok t;
        do out.add(t = l.next()); while (t.k != K.EOF);
        return out;
    }

    private char ch(int ahead) { return pos + ahead < src.length() ? src.charAt(pos + ahead) : '\0'; }

    private void adv() {
        if (ch(0) == '\n') {
            line++;
            col = 1;
        } else col++;
        pos++;
    }

    private StError err(String key, Object... args) { return new StError(line, col, key, args); }

    private static Tok num(String text, Type t, long v, int l, int c) { return new Tok(K.NUM, text, t, v, 0, l, c); }

    private static Tok real(String text, Type t, double v, int l, int c) { return new Tok(K.NUM, text, t, 0, v, l, c); }

    private Tok next() {
        skip();
        int l = line, c = col;
        if (pos >= src.length()) return new Tok(K.EOF, "end of program", null, 0, 0, l, c);
        char h = ch(0);
        if (h == '%') {
            int s = pos;
            adv();
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '.') adv();
            if (pos - s < 3) throw err("bad_address");
            return new Tok(K.ADDR, src.substring(s + 1, pos).toUpperCase(Locale.ROOT), null, 0, 0, l, c);
        }
        if (h == '"') {   // "Tag name" as in TIA Portal
            adv();
            int s = pos;
            while (pos < src.length() && ch(0) != '"' && ch(0) != '\n') adv();
            if (ch(0) != '"') throw err("missing_quote");
            String name = src.substring(s, pos);
            adv();
            return new Tok(K.IDENT, "\"" + name, null, 0, 0, l, c);   // the quote marks a PLC tag
        }
        if (h == '\'') return string(l, c, Type.STRING);
        if (Character.isLetter(h) || h == '_') {
            int s = pos;
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '_') adv();
            String w = src.substring(s, pos);
            String u = w.toUpperCase(Locale.ROOT);
            if (ch(0) == '#') {   // typed literal: T#5s, INT#3, REAL#2.5, D#2024-01-31; Color#RED stays name, #, name
                Tok lit = typed(u, w, l, c);
                if (lit != null) return lit;
            }
            if (u.equals("TRUE") || u.equals("FALSE")) return num(u, Type.BOOL, u.equals("TRUE") ? 1 : 0, l, c);
            return new Tok(K.IDENT, w, null, 0, 0, l, c);
        }
        if (Character.isDigit(h)) return number(l, c);
        String[] two = {":=", "<>", "<=", ">=", "**", "..", "=>"};
        for (String s : two)
            if (src.startsWith(s, pos)) {
                adv();
                adv();
                return new Tok(K.SYM, s, null, 0, 0, l, c);
            }
        if ("+-*/()=<>;:,.&[]#".indexOf(h) >= 0) {
            adv();
            return new Tok(K.SYM, String.valueOf(h), null, 0, 0, l, c);
        }
        throw err("unexpected_char", h);
    }

    /** At the # after "PREFIX": the literal, or null when the prefix is a user type (an enumeration: Color#RED). */
    private Tok typed(String u, String w, int l, int c) {
        switch (u) {
            case "T", "TIME" -> {
                adv();
                return time(l, c, false);
            }
            case "LT", "LTIME" -> {
                adv();
                return time(l, c, true);
            }
            case "D", "DATE" -> {
                adv();
                return date(l, c, 0);
            }
            case "TOD", "TIME_OF_DAY" -> {
                adv();
                return date(l, c, 1);
            }
            case "DT", "DATE_AND_TIME" -> {
                adv();
                return date(l, c, 2);
            }
            case "STRING", "WSTRING", "CHAR" -> {
                if (ch(1) != '\'') throw err("bad_string_literal");
                adv();
                Tok s = string(l, c, u.equals("WSTRING") ? Type.WSTRING : Type.STRING);
                if (u.equals("CHAR")) {
                    if (s.text.length() != 1) throw new StError(l, c, "char_length");
                    return num("CHAR#'" + s.text + "'", Type.CHAR, s.text.charAt(0) & 0xFF, l, c);
                }
                return s;
            }
            default -> { }
        }
        Type ty = Type.parse(u);
        if (ty == null || !(ty.isNum() || ty.isBit() || ty == Type.BOOL)) return null;
        adv();
        boolean neg = false;
        if (ch(0) == '-' || ch(0) == '+') {
            neg = ch(0) == '-';
            adv();
        }
        if (Character.isLetter(ch(0))) {
            int s = pos;
            while (Character.isLetter(ch(0))) adv();
            String b = src.substring(s, pos).toUpperCase(Locale.ROOT);
            if (ty == Type.BOOL && (b.equals("TRUE") || b.equals("FALSE"))) return num("BOOL#" + b, Type.BOOL, b.equals("TRUE") ? 1 : 0, l, c);
            throw err("unknown_literal", w);
        }
        if (!Character.isDigit(ch(0))) throw err("unknown_literal", w);
        Tok n = number(l, c);
        if (ty.isReal()) {
            double v = n.type == Type.LITREAL ? n.dv : n.type == Type.ULINT ? new BigInteger(Long.toUnsignedString(n.value)).doubleValue() : n.value;
            if (neg) v = -v;
            return real(w + "#" + n.text, ty, ty.normD(v), l, c);
        }
        if (n.type == Type.LITREAL) throw new StError(l, c, "lit_real_for_int", ty.name);
        long v = neg ? -n.value : n.value;
        boolean ok;
        if (ty == Type.BOOL) ok = v == 0 || v == 1;
        else if (n.type == Type.ULINT) ok = ty.unsigned64() && !neg;
        else ok = ty.fits(v) && !(neg && !ty.signed && v != 0);
        if (!ok) throw new StError(l, c, "lit_range", ty.name);
        return num(w + "#" + n.text, ty, v, l, c);
    }

    private Tok string(int l, int c, Type type) {
        adv();   // the opening '
        StringBuilder b = new StringBuilder();
        while (true) {
            if (pos >= src.length() || ch(0) == '\n') throw new StError(l, c, "string_open");
            char h = ch(0);
            if (h == '\'') {
                adv();
                break;
            }
            if (h == '$') {
                adv();
                char e = ch(0);
                adv();
                switch (Character.toUpperCase(e)) {
                    case '$' -> b.append('$');
                    case '\'' -> b.append('\'');
                    case '"' -> b.append('"');
                    case 'L', 'N' -> b.append('\n');
                    case 'P' -> b.append('\f');
                    case 'R' -> b.append('\r');
                    case 'T' -> b.append('\t');
                    default -> {
                        if (Character.digit(e, 16) >= 0 && Character.digit(ch(0), 16) >= 0) {
                            b.append((char) Integer.parseInt("" + e + ch(0), 16));
                            adv();
                        } else throw err("bad_string_escape", "$" + e);
                    }
                }
            } else {
                b.append(h);
                adv();
            }
        }
        return new Tok(K.STR, b.toString(), type, 0, 0, l, c);
    }

    private void skip() {
        while (pos < src.length()) {
            char h = ch(0);
            if (Character.isWhitespace(h)) adv();
            else if (h == '/' && ch(1) == '/') while (pos < src.length() && ch(0) != '\n') adv();
            else if (h == '{') {   // pragma: ignored
                int l = line, c = col;
                while (pos < src.length() && ch(0) != '}') adv();
                if (pos >= src.length()) throw new StError(l, c, "pragma_open");
                adv();
            } else if (h == '(' && ch(1) == '*' || h == '/' && ch(1) == '*') {
                char close = h == '(' ? ')' : '/';
                int l = line, c = col;
                adv();
                adv();
                while (pos < src.length() && !(ch(0) == '*' && ch(1) == close)) adv();
                if (pos >= src.length()) throw new StError(l, c, "comment_open");
                adv();
                adv();
            } else break;
        }
    }

    /** A number: 12, 1_000, 16#FF, 2#1010, 8#17, 1.5, 2.0E3. Integers: LITINT (ULINT when above the LINT range). */
    private Tok number(int l, int c) {
        int s = pos;
        while (Character.isDigit(ch(0)) || ch(0) == '_') adv();
        String head = src.substring(s, pos).replace("_", "");
        if (ch(0) == '#') {
            adv();
            int base;
            try {
                base = Integer.parseInt(head);
            } catch (NumberFormatException e) {
                throw err("base_range");
            }
            if (base != 2 && base != 8 && base != 16) throw err("base_range");
            int s2 = pos;
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '_') adv();
            try {
                BigInteger v = new BigInteger(src.substring(s2, pos).replace("_", ""), base);
                if (v.bitLength() > 64) throw err("int_too_big");
                long lv = v.longValue();
                return num(src.substring(s, pos), lv < 0 ? Type.ULINT : Type.LITINT, lv, l, c);
            } catch (NumberFormatException e) {
                throw err("bad_base_number", base);
            }
        }
        boolean real = false;
        if (ch(0) == '.' && Character.isDigit(ch(1))) {
            real = true;
            adv();
            while (Character.isDigit(ch(0)) || ch(0) == '_') adv();
        }
        if ((ch(0) == 'e' || ch(0) == 'E') && (Character.isDigit(ch(1)) || (ch(1) == '-' || ch(1) == '+') && Character.isDigit(ch(2)))) {
            real = true;
            adv();
            if (ch(0) == '-' || ch(0) == '+') adv();
            while (Character.isDigit(ch(0))) adv();
        }
        String t = src.substring(s, pos).replace("_", "");
        if (real) return real(t, Type.LITREAL, Double.parseDouble(t), l, c);
        BigInteger v = new BigInteger(t);
        if (v.bitLength() > 64) throw err("int_too_big");
        long lv = v.longValue();
        return num(t, lv < 0 ? Type.ULINT : Type.LITINT, lv, l, c);
    }

    /** T#1h2m3s4ms, T#2.5s, T#500ms, T#1d, T#-5s (LT#: also us and ns, in nanoseconds). A TIME is held in ms. */
    private Tok time(int l, int c, boolean ns) {
        int s = pos;
        double total = 0;   // ns
        boolean any = false;
        boolean neg = false;
        if (ch(0) == '-') {
            neg = true;
            adv();
        }
        while (Character.isDigit(ch(0))) {
            int ns0 = pos;
            while (Character.isDigit(ch(0)) || ch(0) == '.' || ch(0) == '_') adv();
            double n;
            try {
                n = Double.parseDouble(src.substring(ns0, pos).replace("_", ""));
            } catch (NumberFormatException e) {
                throw err("bad_time");
            }
            int us = pos;
            while (Character.isLetter(ch(0))) adv();
            String unit = src.substring(us, pos).toLowerCase(Locale.ROOT);
            double f = switch (unit) {
                case "d" -> 86_400e9;
                case "h" -> 3_600e9;
                case "m" -> 60e9;
                case "s" -> 1e9;
                case "ms" -> 1e6;
                case "us" -> 1e3;
                case "ns" -> 1;
                default -> throw err("time_unit");
            };
            total += n * f;
            any = true;
            if (ch(0) == '_') adv();
        }
        if (!any) throw err("bad_time");
        String text = (ns ? "LT#" : "T#") + src.substring(s, pos);
        if (neg) total = -total;
        if (ns) return num(text, Type.LTIME, Math.round(total), l, c);
        long ms = Math.round(total / 1e6);
        if (ms > Integer.MAX_VALUE || ms < Integer.MIN_VALUE) throw new StError(l, c, "lit_range", "TIME");
        return num(text, Type.TIME, ms, l, c);
    }

    /** kind 0 DATE 2024-01-31, 1 TOD 12:30:15.5, 2 DT 2024-01-31-12:30:15. */
    private Tok date(int l, int c, int kind) {
        int s = pos;
        while (Character.isDigit(ch(0)) || ch(0) == '-' || ch(0) == ':' || ch(0) == '.') adv();
        String t = src.substring(s, pos);
        String text = (kind == 0 ? "D#" : kind == 1 ? "TOD#" : "DT#") + t;
        long d = 0, tod = 0;
        if (kind != 1) {
            String[] p = t.split("-", kind == 2 ? 4 : 3);
            if (p.length != (kind == 2 ? 4 : 3)) throw new StError(l, c, "bad_date");
            try {
                d = IecTime.dateMs(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            } catch (NumberFormatException e) {
                throw new StError(l, c, "bad_date");
            }
            if (d == Long.MIN_VALUE) throw new StError(l, c, "bad_date");
            if (kind == 2) tod = IecTime.todMs(p[3]);
        } else tod = IecTime.todMs(t);
        if (tod < 0) throw new StError(l, c, "bad_date");
        return num(text, kind == 0 ? Type.DATE : kind == 1 ? Type.TOD : Type.DT, d + tod, l, c);
    }
}
