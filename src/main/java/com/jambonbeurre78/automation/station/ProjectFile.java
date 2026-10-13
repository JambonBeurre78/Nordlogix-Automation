package com.jambonbeurre78.automation.station;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The project as a text file anyone (or any AI) can read and write: JSON with symbolic operands. The format is
 * documented in the README.md written next to every project file (resource mcautomation_ai/README.md).
 */
public final class ProjectFile {
    private ProjectFile() {}

    public static final String FORMAT = "nx-studio-1";
    private static final String[] OUT = {"", "COIL", "SET", "RESET", "TON", "TOF", "CTU", "RES"};
    private static final String[] GATE = {"AND", "OR", "XOR"};
    private static final Pattern ADDR = Pattern.compile("%?([IQMTCDS])(\\d+)(?:\\.(\\d+))?", Pattern.CASE_INSENSITIVE);

    // ---- write
    public static String write(Plc p) {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        JsonArray tags = new JsonArray();
        for (var e : p.tags.entrySet()) {
            JsonObject t = new JsonObject();
            t.addProperty("name", e.getValue()[0]);
            t.addProperty("address", Operand.address(e.getKey()));
            if (!e.getValue()[1].isEmpty()) t.addProperty("comment", e.getValue()[1]);
            tags.add(t);
        }
        root.add("tags", tags);
        JsonArray nets = new JsonArray();
        for (int r = 0; r < Plc.RUNGS; r++) {
            boolean used = p.rowUsed(r, 0) || p.rowUsed(r, 1) || p.outType[r] != Plc.NONE || !p.titles[r].isEmpty();
            if (!used) continue;
            JsonObject n = new JsonObject();
            n.addProperty("n", r + 1);
            if (!p.titles[r].isEmpty()) n.addProperty("title", p.titles[r]);
            n.addProperty("lang", p.isFbd(r) ? "FBD" : "LAD");
            if (p.isFbd(r)) {
                n.addProperty("gateA", GATE[p.gate(r, 0)]);
                n.addProperty("gateB", GATE[p.gate(r, 1)]);
                n.addProperty("join", GATE[p.gate(r, 2)]);
            }
            for (int row = 0; row < 2; row++) {
                JsonArray a = new JsonArray();
                for (int c = 0; c < Plc.COLS; c++) {
                    int cell = p.contacts[r][row * Plc.COLS + c];
                    if (Plc.kind(cell) == Plc.EMPTY) continue;
                    a.add((Plc.kind(cell) == Plc.NC ? "/" : "") + symbol(p, Plc.op(cell)));
                }
                if (!a.isEmpty() || row == 0) n.add(row == 0 ? "a" : "b", a);
            }
            if (p.outType[r] != Plc.NONE) {
                JsonObject o = new JsonObject();
                int t = p.outType[r];
                o.addProperty("op", OUT[t]);
                o.addProperty("operand", symbol(p, p.outOp[r]));
                if (t == Plc.TON || t == Plc.TOF) o.addProperty("preset", String.format(Locale.ROOT, "%.2fs", p.preset[r] / 20f).replaceAll("\\.?0+s$", "s"));
                if (t == Plc.CTU) o.addProperty("preset", p.preset[r]);
                n.add("out", o);
            }
            nets.add(n);
        }
        root.add("networks", nets);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    private static String symbol(Plc p, int op) {
        String n = p.tagName(op);
        return n.isEmpty() ? Operand.address(op) : n;
    }

    // ---- read
    public static final class Problems extends Exception {
        public final List<String> list;

        Problems(List<String> list) {
            super(String.join("\n", list));
            this.list = list;
        }
    }

    /** Parses a project; every problem is listed (path: message), nothing is applied if there is one. */
    public static Plc read(String text) throws Problems {
        List<String> err = new ArrayList<>();
        Plc p = new Plc();
        JsonObject root;
        try {
            JsonElement e = JsonParser.parseString(text);
            if (!e.isJsonObject()) throw new IllegalStateException("the file must be one JSON object");
            root = e.getAsJsonObject();
        } catch (Exception ex) {
            throw new Problems(List.of("JSON: " + ex.getMessage()));
        }
        if (root.has("format") && !FORMAT.equals(str(root.get("format"))))
            err.add("format: expected \"" + FORMAT + "\"");
        // tags first: the networks use their names
        if (root.has("tags")) {
            JsonArray tags = arr(root.get("tags"), "tags", err);
            for (int i = 0; tags != null && i < tags.size(); i++) {
                String path = "tags[" + i + "]";
                if (!tags.get(i).isJsonObject()) {
                    err.add(path + ": expected {\"name\", \"address\", \"comment\"}");
                    continue;
                }
                JsonObject t = tags.get(i).getAsJsonObject();
                String name = Plc.clean(str(t.get("name"))).replace(' ', '_');
                Integer op = address(str(t.get("address")));
                if (name.isEmpty()) err.add(path + ".name: missing");
                else if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) err.add(path + ".name: '" + name + "' (letters, digits, _ only)");
                if (op == null) err.add(path + ".address: '" + str(t.get("address")) + "' is not an address (%I0.0, %Q1.7, %M3.2, %T0, %C1, %D0, %S0)");
                if (name.isEmpty() || op == null) continue;
                if (p.findTag(name) != null) err.add(path + ".name: '" + name + "' used twice");
                else if (p.tags.containsKey(op)) err.add(path + ".address: " + Operand.address(op) + " already has the tag '" + p.tagName(op) + "'");
                else if (p.tags.size() >= Plc.MAX_TAGS) err.add(path + ": more than " + Plc.MAX_TAGS + " tags");
                else p.tags.put(op, new String[]{name, Plc.clean(str(t.get("comment")))});
            }
        }
        JsonArray nets = root.has("networks") ? arr(root.get("networks"), "networks", err) : new JsonArray();
        boolean[] taken = new boolean[Plc.RUNGS];
        int next = 0;
        for (int i = 0; nets != null && i < nets.size(); i++) {
            String path = "networks[" + i + "]";
            if (!nets.get(i).isJsonObject()) {
                err.add(path + ": expected an object");
                continue;
            }
            JsonObject n = nets.get(i).getAsJsonObject();
            int r;
            if (n.has("n")) {
                r = intOf(n.get("n"), -1) - 1;
                if (r < 0 || r >= Plc.RUNGS) {
                    err.add(path + ".n: network numbers go from 1 to " + Plc.RUNGS);
                    continue;
                }
            } else {
                while (next < Plc.RUNGS && taken[next]) next++;
                r = next;
                if (r >= Plc.RUNGS) {
                    err.add(path + ": more than " + Plc.RUNGS + " networks");
                    continue;
                }
            }
            if (taken[r]) {
                err.add(path + ".n: network " + (r + 1) + " defined twice");
                continue;
            }
            taken[r] = true;
            p.titles[r] = Plc.clean(str(n.get("title")));
            String lang = n.has("lang") ? str(n.get("lang")).toUpperCase(Locale.ROOT) : "LAD";
            boolean fbd = lang.equals("FBD");
            if (!fbd && !lang.equals("LAD")) err.add(path + ".lang: LAD or FBD");
            if (fbd) {
                int bits = 1;
                String[] keys = {"gateA", "gateB", "join"};
                String[] def = {"AND", "AND", "OR"};
                for (int w = 0; w < 3; w++) {
                    String g = n.has(keys[w]) ? str(n.get(keys[w])).toUpperCase(Locale.ROOT) : def[w];
                    int gi = gate(g);
                    if (gi < 0) err.add(path + "." + keys[w] + ": AND, OR or XOR (also &, >=1, X)");
                    else bits = Plc.withGate(bits, w, gi);
                }
                p.gates[r] = bits;
            } else if (n.has("gateA") || n.has("gateB") || n.has("join")) {
                err.add(path + ": gates need \"lang\": \"FBD\" (a LAD network is row a in series, in parallel with row b)");
            }
            for (int row = 0; row < 2; row++) {
                String key = row == 0 ? "a" : "b";
                if (!n.has(key)) continue;
                JsonArray a = arr(n.get(key), path + "." + key, err);
                if (a == null) continue;
                if (a.size() > Plc.COLS) err.add(path + "." + key + ": at most " + Plc.COLS + " contacts per row");
                for (int c = 0; c < Math.min(a.size(), Plc.COLS); c++) {
                    String s = str(a.get(c)).trim();
                    boolean neg = s.startsWith("/") || s.startsWith("!") || s.toUpperCase(Locale.ROOT).startsWith("NOT ");
                    if (neg) s = s.toUpperCase(Locale.ROOT).startsWith("NOT ") ? s.substring(4).trim() : s.substring(1).trim();
                    Integer op = operand(p, s);
                    if (op == null) {
                        err.add(path + "." + key + "[" + c + "]: unknown tag or address '" + s + "'");
                        continue;
                    }
                    p.contacts[r][row * Plc.COLS + c] = Plc.cell(neg ? Plc.NC : Plc.NO, op);
                }
            }
            if (n.has("out")) readOut(p, r, n.get("out"), path + ".out", err);
        }
        if (!err.isEmpty()) throw new Problems(err);
        return p;
    }

    private static void readOut(Plc p, int r, JsonElement e, String path, List<String> err) {
        String opName = "COIL", operand;
        JsonElement preset = null;
        if (e.isJsonPrimitive()) operand = str(e);
        else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("op")) opName = str(o.get("op")).toUpperCase(Locale.ROOT);
            operand = str(o.get("operand"));
            preset = o.get("preset");
        } else {
            err.add(path + ": a tag name, or {\"op\", \"operand\", \"preset\"}");
            return;
        }
        int t = switch (opName) {
            case "COIL", "=", "ASSIGN", "( )" -> Plc.COIL;
            case "SET", "S" -> Plc.SET;
            case "RESET", "R" -> Plc.RESET;
            case "TON" -> Plc.TON;
            case "TOF" -> Plc.TOF;
            case "CTU" -> Plc.CTU;
            case "RES", "CRES", "CTU_RESET" -> Plc.CRES;
            default -> -1;
        };
        if (t < 0) {
            err.add(path + ".op: COIL, SET, RESET, TON, TOF, CTU or RES");
            return;
        }
        Integer op = operand(p, operand.trim());
        if (op == null) {
            err.add(path + ".operand: unknown tag or address '" + operand + "'");
            return;
        }
        p.outType[r] = t;
        p.outOp[r] = op;
        if (t == Plc.TON || t == Plc.TOF) {
            Integer ticks = time(preset);
            if (ticks == null) err.add(path + ".preset: a time, like \"2s\", \"500ms\", \"40t\" (ticks) or 2.5 (seconds)");
            else p.preset[r] = Math.max(0, Math.min(ticks, 20 * 3600));
        } else if (t == Plc.CTU) {
            int v = preset == null ? -1 : intOf(preset, -1);
            if (v < 0) err.add(path + ".preset: a count (whole number)");
            else p.preset[r] = Math.min(v, 20 * 3600);
        }
    }

    // ---- helpers
    /** An absolute address: %I0.3 (byte.bit) for I, Q, M; %T3, %C1, %D0, %S0 for the others. */
    public static Integer address(String s) {
        if (s == null) return null;
        Matcher m = ADDR.matcher(s.trim());
        if (!m.matches()) return null;
        int area = "IQMTCDS".indexOf(Character.toUpperCase(m.group(1).charAt(0)));
        int a = Integer.parseInt(m.group(2));
        int idx;
        if (area <= Operand.M) {
            if (m.group(3) == null) return null;
            int bit = Integer.parseInt(m.group(3));
            if (bit > 7) return null;
            idx = a * 8 + bit;
        } else {
            if (m.group(3) != null) return null;
            idx = a;
        }
        int op = Operand.of(area, idx);
        return idx < Operand.SIZE[area] ? op : null;
    }

    private static Integer operand(Plc p, String s) {
        if (s.isEmpty()) return null;
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1);
        Integer t = p.findTag(s);
        if (t != null) return t;
        return s.startsWith("%") ? address(s) : null;
    }

    private static int gate(String g) {
        return switch (g) {
            case "AND", "&" -> Plc.AND;
            case "OR", ">=1" -> Plc.OR;
            case "XOR", "X" -> Plc.XOR;
            default -> -1;
        };
    }

    private static Integer time(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return null;
        JsonPrimitive p = e.getAsJsonPrimitive();
        try {
            if (p.isNumber()) return Math.round(p.getAsFloat() * 20);
            String s = p.getAsString().trim().toLowerCase(Locale.ROOT);
            if (s.endsWith("ms")) return Math.round(Float.parseFloat(s.substring(0, s.length() - 2).trim()) / 50f);
            if (s.endsWith("s")) return Math.round(Float.parseFloat(s.substring(0, s.length() - 1).trim()) * 20);
            if (s.endsWith("t")) return Integer.parseInt(s.substring(0, s.length() - 1).trim());
            return Math.round(Float.parseFloat(s) * 20);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static int intOf(JsonElement e, int def) {
        try {
            return e != null && e.isJsonPrimitive() ? e.getAsInt() : def;
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return def;
        }
    }

    private static String str(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static JsonArray arr(JsonElement e, String path, List<String> err) {
        if (e != null && e.isJsonArray()) return e.getAsJsonArray();
        err.add(path + ": expected a list [ ... ]");
        return null;
    }
}
