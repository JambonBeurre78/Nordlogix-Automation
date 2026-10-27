package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A box of a ladder / FBD network as pins, and its text. The text is plain Structured Text, so the runtime has only one
 * language: {@code VAR t1 : TON; END_VAR t1(IN := %I0.0, PT := T#2s, Q => %Q0.0);} (function block, named instance),
 * {@code TON(IN := ..., Q => ...);} (anonymous instance), {@code %MD0 := ADD(IN1 := a, IN2 := b);} (function, result target)
 * or {@code GT(IN1 := a, IN2 := b)} (a condition). {@link #parse} reads those forms back; any other text is left to the
 * free Structured Text editor.
 */
public final class BoxCall {
    /** Name of the block (or function). */
    public String type;
    /** Instance name of a function block ("" = anonymous). */
    public String instance = "";
    /** Target of the result of a function ("" = none yet). */
    public String target = "";
    /** Input pins, in call order: name to value text (an expression). */
    public final Map<String, String> in = new LinkedHashMap<>();
    /** Output pins of a function block: name to the target they are written to. */
    public final Map<String, String> out = new LinkedHashMap<>();
    /** The box is a condition (a BOOL function without a target). */
    public boolean cond;

    private static final Pattern PREFIX = Pattern.compile("(?is)^\\s*VAR\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*;\\s*END_VAR\\s*(.*)$");
    private static final Pattern CALL = Pattern.compile("(?s)^([A-Za-z_][A-Za-z0-9_]*)\\s*\\((.*)\\)$");

    public BoxCall(String type) {
        this.type = type;
    }

    /** A new box with the recommended values of the standard block (or sample-free empty pins). */
    public static BoxCall of(BlockCatalog.Entry e, int network) {
        BoxCall c = new BoxCall(e.name());
        c.cond = e.kind() == BlockCatalog.Kind.COND;
        if (e.kind() == BlockCatalog.Kind.FB) c.instance = e.name().toLowerCase(Locale.ROOT) + "_" + (network + 1);
        for (BlockCatalog.Pin p : e.pins()) {
            if (p.out()) {
                if (e.kind() == BlockCatalog.Kind.FB && !p.def().isEmpty()) c.out.put(p.name(), p.def());
            } else c.in.put(p.name(), p.def());
        }
        return c;
    }

    /** Reads the text of a box; null when it is not one of the forms above (positional arguments, several statements ...). */
    public static BoxCall parse(String text, boolean asCond, BlockCatalog.Entry hint) {
        String t = text.strip();
        if (t.endsWith(";")) t = t.substring(0, t.length() - 1).strip();
        if (t.isEmpty()) return null;
        String inst = "", declType = "";
        Matcher pm = PREFIX.matcher(t);
        if (pm.matches()) {
            inst = pm.group(1);
            declType = pm.group(2);
            t = pm.group(3).strip();
            if (t.endsWith(";")) t = t.substring(0, t.length() - 1).strip();
        }
        String target = "";
        int as = topLevel(t, ":=");
        if (as >= 0) {
            target = t.substring(0, as).strip();
            t = t.substring(as + 2).strip();
            if (target.isEmpty() || !inst.isEmpty()) return null;
        }
        Matcher cm = CALL.matcher(t);
        if (!cm.matches()) return null;
        String callee = cm.group(1);
        String body = cm.group(2);
        if (!balanced(body)) return null;
        BoxCall c = new BoxCall(inst.isEmpty() ? callee : declType);
        if (!inst.isEmpty() && !callee.equals(inst)) return null;
        c.instance = inst;
        c.target = target;
        c.cond = asCond && target.isEmpty();
        boolean positional = BlockCatalog.positional(c.type);
        List<String> parts = new ArrayList<>();
        if (!body.isBlank()) splitArgs(body, parts);
        int pos = 0;
        for (String a : parts) {
            int op = topLevel(a, "=>");
            int ip = topLevel(a, ":=");
            if (op >= 0 && (ip < 0 || op < ip)) {
                String n = a.substring(0, op).strip();
                if (!ident(n)) return null;
                c.out.put(n, a.substring(op + 2).strip());
            } else if (ip >= 0) {
                String n = a.substring(0, ip).strip();
                if (!ident(n)) return null;
                c.in.put(n, a.substring(ip + 2).strip());
            } else if (positional && hint != null) {
                List<BlockCatalog.Pin> ins = hint.inputs();
                String n = pos < ins.size() ? ins.get(pos).name() : "IN" + (pos - 1);
                pos++;
                c.in.put(n, a.strip());
            } else return null;
        }
        return c;
    }

    /** The text of the box. */
    public String format(BlockCatalog.Entry hint) {
        StringBuilder args = new StringBuilder();
        boolean positional = BlockCatalog.positional(type);
        List<String> order = new ArrayList<>();
        if (hint != null) for (BlockCatalog.Pin p : hint.pins()) if (!p.out()) order.add(p.name());
        for (String n : in.keySet()) if (!order.contains(n)) order.add(n);
        for (String n : order) {
            String v = in.getOrDefault(n, "").strip();
            if (positional) {
                if (args.length() > 0) args.append(", ");
                args.append(v.isEmpty() ? "0" : v);
                continue;
            }
            if (v.isEmpty()) continue;
            if (args.length() > 0) args.append(", ");
            args.append(n).append(" := ").append(v);
        }
        List<String> outs = new ArrayList<>();
        if (hint != null && hint.kind() == BlockCatalog.Kind.FB) for (BlockCatalog.Pin p : hint.pins()) if (p.out()) outs.add(p.name());
        for (String n : out.keySet()) if (!outs.contains(n)) outs.add(n);
        for (String n : outs) {
            String v = out.getOrDefault(n, "").strip();
            if (v.isEmpty()) continue;
            if (args.length() > 0) args.append(", ");
            args.append(n).append(" => ").append(v);
        }
        boolean fb = hint != null ? hint.kind() == BlockCatalog.Kind.FB : !instance.isEmpty() || !out.isEmpty();
        if (fb) {
            String head = instance.isBlank() ? type : instance.strip();
            return (instance.isBlank() ? "" : "VAR " + head + " : " + type + "; END_VAR ") + head + "(" + args + ");";
        }
        if (cond) return type + "(" + args + ")";
        return (target.isBlank() ? "" : target.strip() + " := ") + type + "(" + args + ");";
    }

    private static boolean ident(String s) {
        return s.matches("[A-Za-z_][A-Za-z0-9_]*");
    }

    /** Index of the first occurrence of `op` outside quotes, brackets and parentheses, or -1. */
    static int topLevel(String s, String op) {
        int depth = 0;
        char q = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (q != 0) {
                if (c == '$' && q == '\'') i++;
                else if (c == q) q = 0;
                continue;
            }
            if (c == '\'' || c == '"') q = c;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (depth == 0 && s.startsWith(op, i)) return i;
        }
        return -1;
    }

    private static boolean balanced(String s) {
        int depth = 0;
        char q = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (q != 0) {
                if (c == '$' && q == '\'') i++;
                else if (c == q) q = 0;
                continue;
            }
            if (c == '\'' || c == '"') q = c;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') {
                if (--depth < 0) return false;
            } else if (c == ';') return false;
        }
        return depth == 0 && q == 0;
    }

    private static void splitArgs(String s, List<String> out) {
        int depth = 0, from = 0;
        char q = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (q != 0) {
                if (c == '$' && q == '\'') i++;
                else if (c == q) q = 0;
                continue;
            }
            if (c == '\'' || c == '"') q = c;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (c == ',' && depth == 0) {
                out.add(s.substring(from, i));
                from = i + 1;
            }
        }
        out.add(s.substring(from));
    }
}
