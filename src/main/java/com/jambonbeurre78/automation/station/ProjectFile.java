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

    /** Written format. nx-studio-1 files are read too: their Structured Text blocks run in the compatibility mode (stVersion 1). */
    public static final String FORMAT = "nx-studio-2", FORMAT_1 = "nx-studio-1";
    private static final String[] OUT = {"", "COIL", "SET", "RESET", "TON", "TOF", "CTU", "RES"};
    private static final String[] GATE = {"AND", "OR", "XOR"};
    private static final Pattern ADDR = Pattern.compile("%?(MW|IW|QW|[IQMTCDSX])(\\d+)(?:\\.(\\d+))?", Pattern.CASE_INSENSITIVE);

    // ---- write
    public static String write(Plc p) {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        JsonArray tags = new JsonArray();
        for (var e : p.tags.entrySet()) {
            JsonObject t = new JsonObject();
            t.addProperty("name", e.getValue()[0]);
            t.addProperty("address", p.tagAddress(e.getKey()));
            t.addProperty("type", p.tagType(e.getKey()).label);
            if (p.isRetain(e.getKey())) t.addProperty("retain", true);
            if (!e.getValue()[1].isEmpty()) t.addProperty("comment", e.getValue()[1]);
            tags.add(t);
        }
        root.add("tags", tags);
        int keep = p.active;
        p.select(0);
        root.add("networks", writeNets(p));
        if (p.blocks.size() > 1) {
            JsonArray bl = new JsonArray();
            for (int i = 1; i < p.blocks.size(); i++) {
                p.select(i);
                JsonObject o = new JsonObject();
                o.addProperty("name", p.blocks.get(i).name);
                if (p.blocks.get(i).st != null) {
                    o.addProperty("st", p.blocks.get(i).st);
                    o.addProperty("stVersion", p.blocks.get(i).stLegacy ? 1 : 2);
                }
                else o.add("networks", writeNets(p));
                bl.add(o);
            }
            root.add("blocks", bl);
        }
        p.select(keep);
        JsonArray cmps = new JsonArray();
        for (int k = 0; k < Plc.CMPS; k++) {
            if (p.cmpOp[k] == Plc.CMP_NONE) continue;
            JsonObject c = new JsonObject();
            c.addProperty("n", k);
            c.addProperty("a", symbol(p, p.cmpA[k]));
            c.addProperty("op", Plc.CMP_NAME[p.cmpOp[k]]);
            if (p.cmpB[k] >= 0) c.addProperty("b", symbol(p, p.cmpB[k])); else c.addProperty("b", p.cmpBVal[k]);
            cmps.add(c);
        }
        if (!cmps.isEmpty()) root.add("compares", cmps);
        JsonArray calcs = new JsonArray();
        for (int k = 0; k < Plc.CALCS; k++) {
            if (p.calcOp[k] == Plc.CALC_NONE) continue;
            JsonObject c = new JsonObject();
            c.addProperty("dst", symbol(p, p.calcDst[k]));
            c.addProperty("op", Plc.CALC_NAME[p.calcOp[k]]);
            if (p.calcA[k] >= 0) c.addProperty("a", symbol(p, p.calcA[k])); else c.addProperty("a", p.calcAVal[k]);
            if (p.calcOp[k] == Plc.SCALE) {
                JsonArray q = new JsonArray();
                for (float f : p.calcP[k]) q.add(f);
                c.add("scale", q);
            } else if (p.calcB[k] >= 0) c.addProperty("b", symbol(p, p.calcB[k]));
            else c.addProperty("b", p.calcBVal[k]);
            if (p.calcEn[k] >= 0) c.addProperty("enable", symbol(p, p.calcEn[k]));
            calcs.add(c);
        }
        if (!calcs.isEmpty()) root.add("calcs", calcs);
        JsonArray binds = new JsonArray();
        for (String[] b : p.binds) {
            JsonObject o = new JsonObject();
            o.addProperty("peripheral", b[0]);
            o.addProperty("method", b[1]);
            Integer op = address(b[3]);
            o.addProperty("tag", op == null ? b[3] : symbol(p, op));
            o.addProperty("dir", b[2]);
            binds.add(o);
        }
        if (!binds.isEmpty()) root.add("bindings", binds);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
    }

    private static JsonArray writeNets(Plc p) {
        JsonArray nets = new JsonArray();
        for (int r = 0; r < p.rungs; r++) {
            boolean used = p.rowUsed(r, 0) || p.rowUsed(r, 1) || p.outType[r] != Plc.NONE || !p.titles[r].isEmpty()
                    || !p.comments[r].isEmpty() || !p.conds[r].isEmpty();
            if (!used) continue;
            JsonObject n = new JsonObject();
            n.addProperty("n", r + 1);
            if (!p.titles[r].isEmpty()) n.addProperty("title", p.titles[r]);
            if (!p.comments[r].isEmpty()) n.addProperty("comment", p.comments[r]);
            if (!p.conds[r].isEmpty()) n.addProperty("cond", p.conds[r]);
            n.addProperty("lang", p.isFbd(r) ? "FBD" : "LAD");
            if (p.isFbd(r)) {
                n.addProperty("gateA", GATE[p.gate(r, 0)]);
                n.addProperty("gateB", GATE[p.gate(r, 1)]);
                n.addProperty("join", GATE[p.gate(r, 2)]);
            }
            for (int row = 0; row < 2; row++) {
                JsonArray a = new JsonArray();
                for (int c = 0; c < p.cols; c++) {
                    int cell = p.contacts[r][row * p.cols + c];
                    if (Plc.kind(cell) == Plc.EMPTY) continue;
                    int k = Plc.kind(cell);
                    a.add((k == Plc.NC ? "/" : k == Plc.POS ? "P:" : k == Plc.NEG ? "N:" : "") + symbol(p, Plc.op(cell)));
                }
                if (!a.isEmpty() || row == 0) n.add(row == 0 ? "a" : "b", a);
            }
            if (p.outType[r] != Plc.NONE) {
                JsonObject o = new JsonObject();
                int t = p.outType[r];
                o.addProperty("op", t == Plc.CALL ? "CALL" : t == Plc.TP ? "TP" : t == Plc.CTD ? "CTD" : t == Plc.BOX ? "BOX" : OUT[t]);
                if (t == Plc.BOX) o.addProperty("code", p.boxes[r]);
                else o.addProperty("operand", t == Plc.CALL ? p.blockName(p.outOp[r]) : symbol(p, p.outOp[r]));
                if (p.preset[r] < 0 && (t == Plc.TON || t == Plc.TOF || t == Plc.TP || t == Plc.CTU || t == Plc.CTD)) o.addProperty("preset", symbol(p, Plc.presetOp(p.preset[r])));   // bound to a tag
                else if (t == Plc.TON || t == Plc.TOF || t == Plc.TP) o.addProperty("preset", String.format(Locale.ROOT, "%.2fs", p.preset[r] / 20f).replaceAll("\\.?0+s$", "s"));
                else if (t == Plc.CTU || t == Plc.CTD) o.addProperty("preset", p.preset[r]);
                n.add("out", o);
            }
            nets.add(n);
        }
        return nets;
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
        if (root.has("format") && !FORMAT.equals(str(root.get("format"))) && !FORMAT_1.equals(str(root.get("format"))))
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
                com.jambonbeurre78.automation.plc.TagType ty = t.has("type") ? com.jambonbeurre78.automation.plc.TagType.parse(str(t.get("type"))) : null;
                if (t.has("type") && ty == null) err.add(path + ".type: '" + str(t.get("type")) + "' is not a data type (Bool, Byte, Word, DWord, Int, DInt, UInt, UDInt, Real, Time, Char)");
                Integer op = address(str(t.get("address")));
                if (ty != null) {
                    int typed = ty.parseAddress(str(t.get("address")));
                    if (typed >= 0) op = typed;   // %MD3, %MB0...
                    else if (op != null && !ty.fits(op)) op = null;   // the old spelling (%MW3, %M0.0) is read too when it fits
                }
                if (name.isEmpty()) err.add(path + ".name: missing");
                else if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) err.add(path + ".name: '" + name + "' (letters, digits, _ only)");
                if (op == null) err.add(path + ".address: '" + str(t.get("address")) + "' is not an address (%I0.0, %Q1.7, %M3.2, %T0, %C1, %D0, %S0)");
                if (name.isEmpty() || op == null) continue;
                if (p.findTag(name) != null) err.add(path + ".name: '" + name + "' used twice");
                else if (p.tags.containsKey(op)) err.add(path + ".address: " + Operand.address(op) + " already has the tag '" + p.tagName(op) + "'");
                else if (p.tags.size() >= Plc.MAX_TAGS) err.add(path + ": more than " + Plc.MAX_TAGS + " tags");
                else {
                    p.tags.put(op, new String[]{name, Plc.clean(str(t.get("comment")))});
                    p.tagPinned.add(op);
                    if (ty != null) p.setTagType(op, ty);
                    if (t.has("retain") && t.get("retain").getAsBoolean() && (Operand.area(op) == Operand.M || Operand.area(op) == Operand.MW)) p.tagRetain.add(op);
                }
            }
        }
        p.noBlocks();
        if (root.has("blocks")) {
            JsonArray bl = arr(root.get("blocks"), "blocks", err);
            for (int i = 0; bl != null && i < bl.size(); i++) {
                if (!bl.get(i).isJsonObject()) { err.add("blocks[" + i + "]: expected {\"name\", \"networks\"}"); continue; }
                String name = Plc.clean(str(bl.get(i).getAsJsonObject().get("name"))).replace(' ', '_');
                if (name.isEmpty() || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) { err.add("blocks[" + i + "].name: letters, digits, _ only"); continue; }
                if (p.blockIndex(name) >= 0) { err.add("blocks[" + i + "].name: '" + name + "' used twice"); continue; }
                int idx = p.addBlock();
                if (idx < 0) { err.add("blocks[" + i + "]: more than " + (p.maxBlocks - 1) + " function blocks"); break; }
                p.blocks.get(idx).name = name;
            }
        }
        p.select(0);
        readNets(p, root.has("networks") ? arr(root.get("networks"), "networks", err) : new JsonArray(), "networks", err);
        if (root.has("blocks")) {
            JsonArray bl = arr(root.get("blocks"), "blocks", err);
            for (int i = 0; bl != null && i < bl.size(); i++) {
                if (!bl.get(i).isJsonObject()) continue;
                int idx = p.blockIndex(Plc.clean(str(bl.get(i).getAsJsonObject().get("name"))).replace(' ', '_'));
                if (idx <= 0) continue;
                p.select(idx);
                JsonObject bo = bl.get(i).getAsJsonObject();
                if (bo.has("st")) {
                    String src = str(bo.get("st"));
                    if (src.length() > Plc.MAX_ST) err.add("blocks[" + i + "].st: at most " + Plc.MAX_ST + " characters");
                    p.blocks.get(idx).st = Plc.cleanSt(src);
                    p.blocks.get(idx).stLegacy = !bo.has("stVersion") || bo.get("stVersion").getAsInt() < 2;   // no version: written for the first language
                    var c = com.jambonbeurre78.automation.iec.StProgram.compile(p.blocks.get(idx).st, p.stBridge(p.blocks.get(idx)));
                    for (var e : c.errors()) err.add("blocks[" + i + "].st " + e);
                    continue;
                }
                readNets(p, arr(bo.get("networks"), "blocks[" + i + "].networks", err), "blocks[" + i + "].networks", err);
            }
        }
        p.select(0);
        readNumbers(p, root, err);
        if (!err.isEmpty()) throw new Problems(err);
        return p;
    }

    private static void readNets(Plc p, JsonArray nets, String base, List<String> err) {
        boolean[] taken = new boolean[p.rungs];
        int next = 0;
        for (int i = 0; nets != null && i < nets.size(); i++) {
            String path = base + "[" + i + "]";
            if (!nets.get(i).isJsonObject()) {
                err.add(path + ": expected an object");
                continue;
            }
            JsonObject n = nets.get(i).getAsJsonObject();
            int r;
            if (n.has("n")) {
                r = intOf(n.get("n"), -1) - 1;
                if (r < 0 || r >= p.rungs) {
                    err.add(path + ".n: network numbers go from 1 to " + p.rungs);
                    continue;
                }
            } else {
                while (next < p.rungs && taken[next]) next++;
                r = next;
                if (r >= p.rungs) {
                    err.add(path + ": more than " + p.rungs + " networks");
                    continue;
                }
            }
            if (taken[r]) {
                err.add(path + ".n: network " + (r + 1) + " defined twice");
                continue;
            }
            taken[r] = true;
            p.titles[r] = Plc.cleanNote(str(n.get("title")));
            p.comments[r] = Plc.cleanNote(str(n.get("comment")));
            if (n.has("cond")) {
                String cond = str(n.get("cond")).strip();
                if (cond.indexOf(';') >= 0) err.add(path + ".cond: one BOOL expression, no ;");
                else {
                    p.conds[r] = cond;
                    for (var e2 : com.jambonbeurre78.automation.iec.StProgram.compile(Plc.condSource(cond), p.stBridge(p.blocks.get(p.active))).errors()) err.add(path + ".cond " + e2);
                }
            }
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
                if (a.size() > p.cols) err.add(path + "." + key + ": at most " + p.cols + " contacts per row");
                for (int c = 0; c < Math.min(a.size(), p.cols); c++) {
                    String s = str(a.get(c)).trim();
                    int edge = s.toUpperCase(Locale.ROOT).startsWith("P:") ? Plc.POS : s.toUpperCase(Locale.ROOT).startsWith("N:") ? Plc.NEG : 0;
                    if (edge != 0) s = s.substring(2).trim();
                    boolean neg = s.startsWith("/") || s.startsWith("!") || s.toUpperCase(Locale.ROOT).startsWith("NOT ");
                    if (neg) s = s.toUpperCase(Locale.ROOT).startsWith("NOT ") ? s.substring(4).trim() : s.substring(1).trim();
                    Integer op = operand(p, s);
                    if (op == null) {
                        err.add(path + "." + key + "[" + c + "]: unknown tag or address '" + s + "'");
                        continue;
                    }
                    p.contacts[r][row * p.cols + c] = Plc.cell(edge != 0 ? edge : neg ? Plc.NC : Plc.NO, op);
                }
            }
            if (n.has("out")) readOut(p, r, n.get("out"), path + ".out", err);
        }
    }

    /** A numeric source: a number (constant) or a tag / address; returns {operand or -1, constant}. */
    private static float[] numberSource(Plc p, JsonElement e, String path, List<String> err, boolean needNumeric) {
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return new float[]{-1, e.getAsFloat()};
        Integer op = e == null ? null : operand(p, str(e).trim());
        if (op == null) {
            err.add(path + ": a number, or a tag / address of a numeric word (%MW0, %IW0, %QW0): '" + str(e) + "'");
            return null;
        }
        if (needNumeric && !Operand.numeric(op)) {
            err.add(path + ": '" + str(e) + "' is not a numeric word");
            return null;
        }
        return new float[]{op, 0};
    }

    private static void readNumbers(Plc p, JsonObject root, List<String> err) {
        if (root.has("compares")) {
            JsonArray a = arr(root.get("compares"), "compares", err);
            int next = 0;
            for (int i = 0; a != null && i < a.size(); i++) {
                String path = "compares[" + i + "]";
                if (!a.get(i).isJsonObject()) { err.add(path + ": expected an object"); continue; }
                JsonObject c = a.get(i).getAsJsonObject();
                int k = c.has("n") ? intOf(c.get("n"), -1) : next++;
                if (k < 0 || k >= Plc.CMPS) { err.add(path + ".n: 0 to " + (Plc.CMPS - 1) + " (result bit %X" + "n)"); continue; }
                String sym = str(c.get("op")).trim();
                int kind = java.util.Arrays.asList(Plc.CMP_NAME).indexOf(sym);
                if (sym.equals("!=")) kind = Plc.NE;
                if (sym.equals("=")) kind = Plc.EQ;
                if (kind <= 0) { err.add(path + ".op: one of > < >= <= == <>"); continue; }
                float[] av = numberSource(p, c.get("a"), path + ".a", err, true);
                float[] bv = numberSource(p, c.get("b"), path + ".b", err, false);
                if (av == null || bv == null) continue;
                if (av[0] < 0) { err.add(path + ".a: must be a numeric word, not a constant"); continue; }
                p.cmpOp[k] = kind;
                p.cmpA[k] = (int) av[0];
                p.cmpB[k] = (int) bv[0];
                p.cmpBVal[k] = bv[1];
            }
        }
        if (root.has("calcs")) {
            JsonArray a = arr(root.get("calcs"), "calcs", err);
            for (int i = 0; a != null && i < a.size(); i++) {
                String path = "calcs[" + i + "]";
                if (i >= Plc.CALCS) { err.add(path + ": more than " + Plc.CALCS + " calculations"); break; }
                if (!a.get(i).isJsonObject()) { err.add(path + ": expected an object"); continue; }
                JsonObject c = a.get(i).getAsJsonObject();
                Integer dst = operand(p, str(c.get("dst")).trim());
                if (dst == null || !Operand.numeric(dst) || Operand.area(dst) == Operand.IW) { err.add(path + ".dst: a %MW or %QW word"); continue; }
                int op = java.util.Arrays.asList(Plc.CALC_NAME).indexOf(str(c.get("op")).trim().toUpperCase(Locale.ROOT));
                if (op <= 0) { err.add(path + ".op: MOVE, ADD, SUB, MUL, DIV, MIN, MAX or SCALE"); continue; }
                float[] av = numberSource(p, c.get("a"), path + ".a", err, false);
                if (av == null) continue;
                p.calcOp[i] = op;
                p.calcDst[i] = dst;
                p.calcA[i] = (int) av[0];
                p.calcAVal[i] = av[1];
                if (op == Plc.SCALE) {
                    JsonArray q = c.has("scale") ? arr(c.get("scale"), path + ".scale", err) : null;
                    if (q == null || q.size() != 4) { err.add(path + ".scale: [inLow, inHigh, outLow, outHigh]"); p.calcOp[i] = 0; continue; }
                    for (int j = 0; j < 4; j++) p.calcP[i][j] = q.get(j).getAsFloat();
                } else if (op != Plc.MOVE) {
                    float[] bv = numberSource(p, c.get("b"), path + ".b", err, false);
                    if (bv == null) { p.calcOp[i] = 0; continue; }
                    p.calcB[i] = (int) bv[0];
                    p.calcBVal[i] = bv[1];
                }
                if (c.has("enable")) {
                    Integer en = operand(p, str(c.get("enable")).trim());
                    if (en == null) err.add(path + ".enable: unknown bit '" + str(c.get("enable")) + "'");
                    else p.calcEn[i] = en;
                }
            }
        }
        if (root.has("bindings")) {
            JsonArray a = arr(root.get("bindings"), "bindings", err);
            for (int i = 0; a != null && i < a.size(); i++) {
                String path = "bindings[" + i + "]";
                if (p.binds.size() >= Plc.MAX_BINDS) { err.add(path + ": more than " + Plc.MAX_BINDS + " bindings"); break; }
                if (!a.get(i).isJsonObject()) { err.add(path + ": expected an object"); continue; }
                JsonObject b = a.get(i).getAsJsonObject();
                String per = Plc.clean(str(b.get("peripheral"))), met = Plc.clean(str(b.get("method")));
                String dir = str(b.get("dir")).isEmpty() ? "in" : str(b.get("dir")).toLowerCase(Locale.ROOT);
                Integer op = operand(p, str(b.get("tag")).trim());
                if (per.isEmpty() || met.isEmpty()) { err.add(path + ": \"peripheral\" and \"method\" are needed"); continue; }
                if (!dir.equals("in") && !dir.equals("out")) { err.add(path + ".dir: in or out"); continue; }
                if (op == null || !(Operand.numeric(op) || Operand.area(op) == Operand.M)) { err.add(path + ".tag: a %MW word (numbers) or %M bit (booleans)"); continue; }
                if (dir.equals("in") && Operand.area(op) == Operand.IW) { err.add(path + ".tag: IW words are analog hardware inputs"); continue; }
                p.binds.add(new String[]{per, met, dir, Operand.address(op)});
            }
        }
    }

    private static void readOut(Plc p, int r, JsonElement e, String path, List<String> err) {
        String opName = "COIL", operand, boxCode = null;
        JsonElement preset = null;
        if (e.isJsonPrimitive()) operand = str(e);
        else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("op")) opName = str(o.get("op")).toUpperCase(Locale.ROOT);
            operand = o.has("operand") ? str(o.get("operand")) : "";
            preset = o.get("preset");
            if (o.has("code")) boxCode = str(o.get("code"));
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
            case "TP" -> Plc.TP;
            case "CTU" -> Plc.CTU;
            case "CTD" -> Plc.CTD;
            case "RES", "CRES", "CTU_RESET" -> Plc.CRES;
            case "CALL" -> Plc.CALL;
            case "BOX" -> Plc.BOX;
            default -> -1;
        };
        if (t < 0) {
            err.add(path + ".op: COIL, SET, RESET, TON, TOF, TP, CTU, CTD, RES, CALL or BOX");
            return;
        }
        if (t == Plc.BOX) {
            if (boxCode == null || boxCode.isBlank()) {
                err.add(path + ".code: the Structured Text of a BOX output, e.g. \"MyBlock(IN := %I0.0)\"");
                return;
            }
            if (boxCode.length() > Plc.MAX_BOX) err.add(path + ".code: at most " + Plc.MAX_BOX + " characters");
            p.outType[r] = t;
            p.outOp[r] = 0;
            p.boxes[r] = Plc.cleanBox(boxCode);
            for (var e2 : com.jambonbeurre78.automation.iec.StProgram.compile(Plc.boxSource(p.boxes[r]), p.stBridge(p.blocks.get(p.active))).errors()) err.add(path + ".code " + e2);
            return;
        }
        if (t == Plc.CALL) {
            int bi = p.blockIndex(operand.trim());
            if (bi <= 0) {
                err.add(path + ".operand: unknown function block '" + operand + "' (list it under \"blocks\")");
                return;
            }
            p.outType[r] = t;
            p.outOp[r] = bi;
            return;
        }
        Integer op = operand(p, operand.trim());
        if (op == null) {
            err.add(path + ".operand: unknown tag or address '" + operand + "'");
            return;
        }
        p.outType[r] = t;
        p.outOp[r] = op;
        Integer bound = preset != null && preset.isJsonPrimitive() && preset.getAsJsonPrimitive().isString() ? presetTag(p, preset.getAsString(), t) : null;
        if (bound != null) {
            // a tag that holds the preset (a Time word for a timer): "preset": "Delay"
            p.preset[r] = Plc.presetBind(bound);
        } else if (t == Plc.TON || t == Plc.TOF || t == Plc.TP) {
            Integer ticks = time(preset);
            if (ticks == null) err.add(path + ".preset: a time, like \"T#2s\", \"2s\", \"500ms\", \"40t\" (ticks), 2.5 (seconds) or the name of a Time tag");
            else p.preset[r] = Math.max(0, Math.min(ticks, Plc.MAX_PT));
        } else if (t == Plc.CTU || t == Plc.CTD) {
            int v = preset == null ? -1 : intOf(preset, -1);
            if (v < 0) err.add(path + ".preset: a count (whole number) or the name of a tag");
            else p.preset[r] = Math.min(v, Plc.MAX_PV);
        }
    }

    // ---- helpers
    /** An absolute address: %I0.3 (byte.bit) for I, Q, M; %T3, %C1, %D0, %S0 for the others. */
    public static Integer address(String s) {
        if (s == null) return null;
        Matcher m = ADDR.matcher(s.trim());
        if (!m.matches()) return null;
        int area = java.util.Arrays.asList(Operand.AREA).indexOf(m.group(1).toUpperCase(Locale.ROOT));
        int a = Integer.parseInt(m.group(2));
        int idx;
        if (area >= 0 && area <= Operand.M) {
            if (m.group(3) == null) return null;
            int bit = Integer.parseInt(m.group(3));
            if (bit > 7) return null;
            idx = a * 8 + bit;
        } else {
            if (m.group(3) != null) return null;
            idx = a;
        }
        if (area < 0) return null;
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

    /** The numeric operand a preset text names (a tag or an address) when it is not a time, else null. */
    private static Integer presetTag(Plc p, String text, int type) {
        String s = text.trim();
        if (s.isEmpty() || com.jambonbeurre78.automation.iec.IecTime.parse(s) >= 0 || s.toLowerCase(Locale.ROOT).matches("[0-9.]+t?")) return null;
        Integer op = operand(p, s);
        return op != null && Operand.numeric(op) ? op : null;
    }

    private static Integer time(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return null;
        JsonPrimitive p = e.getAsJsonPrimitive();
        try {
            if (p.isNumber()) return Math.round(p.getAsFloat() * 20);
            String s = p.getAsString().trim().toLowerCase(Locale.ROOT);
            int iec = com.jambonbeurre78.automation.iec.IecTime.parse(s);
            if (iec >= 0 && !s.endsWith("t")) return iec;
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
