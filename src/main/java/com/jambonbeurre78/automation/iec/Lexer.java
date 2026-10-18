package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Splits ST source into tokens. Comments: (* ... *), // ... and /* ... *\/. */
final class Lexer {
    enum K { IDENT, NUM, ADDR, SYM, EOF }

    record Tok(K k, String text, Type type, double value, int line, int col) {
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

    private StError err(String m) { return new StError(line, col, m); }

    private Tok next() {
        skip();
        int l = line, c = col;
        if (pos >= src.length()) return new Tok(K.EOF, "end of program", null, 0, l, c);
        char h = ch(0);
        if (h == '%') {
            int s = pos;
            adv();
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '.') adv();
            if (pos - s < 3) throw err("bad address");
            return new Tok(K.ADDR, src.substring(s + 1, pos).toUpperCase(Locale.ROOT), null, 0, l, c);
        }
        if (h == '"') {   // "Tag name" as in TIA Portal
            adv();
            int s = pos;
            while (pos < src.length() && ch(0) != '"' && ch(0) != '\n') adv();
            if (ch(0) != '"') throw err("missing closing \"");
            String name = src.substring(s, pos);
            adv();
            return new Tok(K.IDENT, "\"" + name, null, 0, l, c);   // the quote marks a PLC tag
        }
        if (Character.isLetter(h) || h == '_') {
            int s = pos;
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '_') adv();
            String w = src.substring(s, pos);
            String u = w.toUpperCase(Locale.ROOT);
            if (ch(0) == '#') {   // typed literal: T#5s, TIME#1m, INT#3, REAL#2.5, BOOL#1
                adv();
                if (u.equals("T") || u.equals("TIME")) return time(l, c);
                Type ty = Type.parse(u);
                if (ty == null) throw err("unknown literal type " + w);
                Tok n = number(l, c, false);
                return new Tok(K.NUM, n.text, ty, ty.norm(n.value), l, c);
            }
            if (u.equals("TRUE") || u.equals("FALSE")) return new Tok(K.NUM, u, Type.BOOL, u.equals("TRUE") ? 1 : 0, l, c);
            return new Tok(K.IDENT, w, null, 0, l, c);
        }
        if (Character.isDigit(h)) return number(l, c, true);
        String[] two = {":=", "<>", "<=", ">=", "**", "..", "=>"};
        for (String s : two)
            if (src.startsWith(s, pos)) {
                adv();
                adv();
                return new Tok(K.SYM, s, null, 0, l, c);
            }
        if ("+-*/()=<>;:,.&[]".indexOf(h) >= 0) {
            adv();
            return new Tok(K.SYM, String.valueOf(h), null, 0, l, c);
        }
        throw err("unexpected character '" + h + "'");
    }

    private void skip() {
        while (pos < src.length()) {
            char h = ch(0);
            if (Character.isWhitespace(h)) adv();
            else if (h == '/' && ch(1) == '/') while (pos < src.length() && ch(0) != '\n') adv();
            else if (h == '(' && ch(1) == '*' || h == '/' && ch(1) == '*') {
                char close = h == '(' ? ')' : '/';
                int l = line, c = col;
                adv();
                adv();
                while (pos < src.length() && !(ch(0) == '*' && ch(1) == close)) adv();
                if (pos >= src.length()) throw new StError(l, c, "comment never closed");
                adv();
                adv();
            } else break;
        }
    }

    /** A number: 12, 1_000, 16#FF, 2#1010, 8#17, 1.5, 2.0E3. */
    private Tok number(int l, int c, boolean allowReal) {
        int s = pos;
        while (Character.isDigit(ch(0)) || ch(0) == '_') adv();
        String head = src.substring(s, pos).replace("_", "");
        if (ch(0) == '#') {
            adv();
            int base = Integer.parseInt(head);
            if (base != 2 && base != 8 && base != 16) throw err("base must be 2, 8 or 16");
            int s2 = pos;
            while (Character.isLetterOrDigit(ch(0)) || ch(0) == '_') adv();
            try {
                long v = Long.parseLong(src.substring(s2, pos).replace("_", ""), base);
                return new Tok(K.NUM, src.substring(s, pos), Type.INT, (int) v, l, c);
            } catch (NumberFormatException e) {
                throw err("bad base " + base + " number");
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
        double v = Double.parseDouble(t);
        if (real && !allowReal) return new Tok(K.NUM, t, Type.REAL, v, l, c);
        if (!real && Math.abs(v) > Integer.MAX_VALUE) throw err("integer too big (max 2147483647)");
        return new Tok(K.NUM, t, real ? Type.REAL : Type.INT, v, l, c);
    }

    /** T#1h2m3s4ms, T#2.5s, T#500ms, T#1d. */
    private Tok time(int l, int c) {
        int s = pos;
        double ms = 0;
        boolean any = false;
        boolean neg = false;
        if (ch(0) == '-') {
            neg = true;
            adv();
        }
        while (Character.isDigit(ch(0))) {
            int ns = pos;
            while (Character.isDigit(ch(0)) || ch(0) == '.' || ch(0) == '_') adv();
            double n = Double.parseDouble(src.substring(ns, pos).replace("_", ""));
            int us = pos;
            while (Character.isLetter(ch(0))) adv();
            String unit = src.substring(us, pos).toLowerCase(Locale.ROOT);
            double f = switch (unit) {
                case "d" -> 86_400_000;
                case "h" -> 3_600_000;
                case "m" -> 60_000;
                case "s" -> 1000;
                case "ms" -> 1;
                default -> throw err("time unit must be d, h, m, s or ms");
            };
            ms += n * f;
            any = true;
            if (ch(0) == '_') adv();
        }
        if (!any) throw err("bad time literal (example: T#2s, T#1m30s, T#500ms)");
        return new Tok(K.NUM, "T#" + src.substring(s, pos), Type.TIME, Math.round(neg ? -ms : ms), l, c);
    }
}
