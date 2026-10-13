package com.jambonbeurre78.automation.plc;

import net.minecraft.nbt.CompoundTag;

/**
 * A small controller: a ladder program (simple mode) and its memory, scanned like a real PLC: inputs frozen at the start
 * of the scan, rungs solved top to bottom (each one sees what the rungs above just wrote), outputs written at the end.
 * <p>
 * A rung is two rows of 6 contacts in series; the second row, when it has a contact, is in parallel with the first
 * (the classic self-holding branch). The rung ends on one output instruction.
 * <p>
 * Times are in game ticks (20 per second): a timer slows down with the server, like the rest of the game.
 */
public final class Plc {
    public static final int RUNGS = 12, COLS = 6;
    /** Contact kinds. */
    public static final int EMPTY = 0, NO = 1, NC = 2;
    /** Output instructions. */
    public static final int NONE = 0, COIL = 1, SET = 2, RESET = 3, TON = 4, TOF = 5, CTU = 6, CRES = 7;
    public static final String[] OUT_NAME = {"", "( )", "(S)", "(R)", "TON", "TOF", "CTU", "RES"};

    // ---- program
    /** [rung][row * COLS + col] = kind << 16 | operand. */
    public final int[][] contacts = new int[RUNGS][2 * COLS];
    public final int[] outType = new int[RUNGS];
    public final int[] outOp = new int[RUNGS];
    /** Timer preset in ticks, counter preset in counts. */
    public final int[] preset = new int[RUNGS];
    /**
     * Network language and gates: bit 0 = FBD, bits 1-2 = gate of row A, bits 3-4 = gate of row B, bits 5-6 = gate
     * joining both rows (each AND, OR or XOR). A LAD network is always AND, AND, OR (two series rows in parallel).
     */
    public final int[] gates = new int[RUNGS];
    /** Network titles. */
    public final String[] titles = new String[RUNGS];
    /** Symbol table: operand to {name, comment}. Sorted by address. */
    public final java.util.TreeMap<Integer, String[]> tags = new java.util.TreeMap<>();
    public static final int AND = 0, OR = 1, XOR = 2;
    public static final String[] GATE_NAME = {"&", ">=1", "X"};
    public static final int MAX_TEXT = 24, MAX_TAGS = 256;

    {
        java.util.Arrays.fill(titles, "");
    }

    // ---- memory
    public boolean running;
    public final boolean[] in = new boolean[32], out = new boolean[32], mem = new boolean[32];
    public final int[] timerEt = new int[16];
    public final boolean[] timerDone = new boolean[16];
    public final int[] timerPt = new int[16];
    public final int[] counter = new int[8];
    public final int[] counterPv = new int[8];
    public final boolean[] counterDone = new boolean[8];
    /** Drives: run and speed 2 commands (coils D / S), running feedback (contact D), actual speed in rpm. */
    public final boolean[] driveRun = new boolean[8], driveFast = new boolean[8], driveRunning = new boolean[8];
    public final int[] driveSpeed = new int[8];
    private final boolean[] lastPower = new boolean[RUNGS];
    public long scans;

    /** Program building from code (demos, tests): contacts of one row as kind, operand, kind, operand... */
    public static void cellRow(Plc p, int rung, int row, int... ko) {
        for (int i = 0; i + 1 < ko.length; i += 2) p.contacts[rung][row * COLS + i / 2] = cell(ko[i], ko[i + 1]);
    }

    public static void cellOut(Plc p, int rung, int type, int op, int preset) {
        p.outType[rung] = type;
        p.outOp[rung] = op;
        p.preset[rung] = preset;
    }

    public static int kind(int cell) { return cell >>> 16; }

    public static int op(int cell) { return cell & 0xffff; }

    public static int cell(int kind, int op) { return kind << 16 | op; }

    public boolean bit(int op) {
        int i = Operand.index(op);
        return switch (Operand.area(op)) {
            case Operand.I -> in[i];
            case Operand.Q -> out[i];
            case Operand.M -> mem[i];
            case Operand.T -> timerDone[i];
            case Operand.C -> counterDone[i];
            case Operand.D -> driveRunning[i];
            case Operand.S -> driveFast[i];
            default -> false;
        };
    }

    private void setBit(int op, boolean v) {
        int i = Operand.index(op);
        switch (Operand.area(op)) {
            case Operand.Q -> out[i] = v;
            case Operand.M -> mem[i] = v;
            case Operand.D -> driveRun[i] = v;
            case Operand.S -> driveFast[i] = v;
            default -> { }
        }
    }

    public boolean closed(int cell) {
        int k = kind(cell);
        if (k == EMPTY) return true;
        boolean b = bit(op(cell));
        return k == NO ? b : !b;
    }

    public boolean rowUsed(int rung, int row) {
        for (int c = 0; c < COLS; c++) if (kind(contacts[rung][row * COLS + c]) != EMPTY) return true;
        return false;
    }

    /** Power after column `col` of a row (col = -1: the left rail). */
    public boolean powerAfter(int rung, int row, int col) {
        boolean p = true;
        for (int c = 0; c <= col; c++) p &= closed(contacts[rung][row * COLS + c]);
        return p;
    }

    public boolean isFbd(int rung) {
        return (gates[rung] & 1) != 0;
    }

    /** Gate of row A (0), row B (1) or the one joining them (2); a LAD network is AND, AND, OR. */
    public int gate(int rung, int which) {
        if (!isFbd(rung)) return which == 2 ? OR : AND;
        int g = gates[rung] >>> (1 + 2 * which) & 3;
        if (which == 2) g = new int[]{OR, AND, XOR, OR}[g];
        return Math.min(g, XOR);
    }

    public static int withGate(int bits, int which, int gate) {
        int v = which == 2 ? (gate == OR ? 0 : gate == AND ? 1 : 2) : gate;
        int sh = 1 + 2 * which;
        return bits & ~(3 << sh) | v << sh;
    }

    /** Whether the network can be drawn in LAD (series rows, in parallel). */
    public boolean ladCompatible(int rung) {
        return gate(rung, 0) == AND && gate(rung, 1) == AND && gate(rung, 2) == OR;
    }

    private boolean rowGate(int rung, int row) {
        int g = gate(rung, row);
        boolean v = g == AND;
        for (int c = 0; c < COLS; c++) {
            int cell = contacts[rung][row * COLS + c];
            if (kind(cell) == EMPTY) continue;
            boolean x = closed(cell);
            v = g == AND ? v && x : g == OR ? v || x : v ^ x;
        }
        return v;
    }

    /** Output of a row's box (FBD) or power at the end of a row (LAD). */
    public boolean rowValue(int rung, int row) {
        return rowGate(rung, row);
    }

    /** Power reaching the output instruction. A rung without any contact and without output is dead. */
    public boolean rungPower(int rung) {
        boolean a = rowUsed(rung, 0), b = rowUsed(rung, 1);
        if (!a && !b) return false;
        if (isFbd(rung)) {
            if (!b) return rowGate(rung, 0);
            if (!a) return rowGate(rung, 1);
            boolean x = rowGate(rung, 0), y = rowGate(rung, 1);
            return switch (gate(rung, 2)) {
                case AND -> x && y;
                case XOR -> x ^ y;
                default -> x || y;
            };
        }
        boolean p = a && powerAfter(rung, 0, COLS - 1);
        if (b) p |= powerAfter(rung, 1, COLS - 1);
        return p;
    }

    /** One scan; `inputs` are the input module signals. Returns the outputs to write. */
    public boolean[] scan(boolean[] inputs) {
        System.arraycopy(inputs, 0, in, 0, Math.min(inputs.length, in.length));
        if (!running) {
            java.util.Arrays.fill(out, false);
            java.util.Arrays.fill(driveRun, false);
            return out;
        }
        scans++;
        for (int r = 0; r < RUNGS; r++) {
            if (outType[r] == NONE) continue;
            boolean p = rungPower(r);
            int op = outOp[r];
            int i = Operand.index(op);
            switch (outType[r]) {
                case COIL -> setBit(op, p);
                case SET -> { if (p) setBit(op, true); }
                case RESET -> { if (p) setBit(op, false); }
                case TON -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = preset[r];
                    if (p) {
                        if (timerEt[i] < preset[r]) timerEt[i]++;
                        timerDone[i] = timerEt[i] >= preset[r];
                    } else {
                        timerEt[i] = 0;
                        timerDone[i] = false;
                    }
                }
                case TOF -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = preset[r];
                    if (p) {
                        timerDone[i] = true;
                        timerEt[i] = 0;
                    } else if (timerDone[i]) {
                        if (++timerEt[i] >= preset[r]) timerDone[i] = false;
                    }
                }
                case CTU -> {
                    if (Operand.area(op) != Operand.C) break;
                    counterPv[i] = preset[r];
                    if (p && !lastPower[r]) counter[i]++;
                    counterDone[i] = counter[i] >= preset[r];
                }
                case CRES -> {
                    if (Operand.area(op) != Operand.C) break;
                    if (p) {
                        counter[i] = 0;
                        counterDone[i] = false;
                    }
                }
                default -> { }
            }
            lastPower[r] = p;
        }
        return out;
    }

    /** STOP: outputs off, memory kept (like a real CPU going to STOP), timers reset. */
    public void stop() {
        running = false;
        java.util.Arrays.fill(out, false);
        java.util.Arrays.fill(driveRun, false);
        java.util.Arrays.fill(driveFast, false);
        java.util.Arrays.fill(timerEt, 0);
        java.util.Arrays.fill(timerDone, false);
    }

    public void clearProgram() {
        for (int[] r : contacts) java.util.Arrays.fill(r, 0);
        java.util.Arrays.fill(outType, 0);
        java.util.Arrays.fill(outOp, 0);
        java.util.Arrays.fill(preset, 0);
        java.util.Arrays.fill(gates, 0);
        java.util.Arrays.fill(titles, "");
        tags.clear();
        java.util.Arrays.fill(mem, false);
        java.util.Arrays.fill(counter, 0);
        java.util.Arrays.fill(counterDone, false);
        stop();
    }

    // ---- NBT
    public void saveProgram(CompoundTag t) {
        int[] flat = new int[RUNGS * 2 * COLS];
        for (int r = 0; r < RUNGS; r++) System.arraycopy(contacts[r], 0, flat, r * 2 * COLS, 2 * COLS);
        t.putIntArray("Contacts", flat);
        t.putIntArray("OutType", outType.clone());
        t.putIntArray("OutOp", outOp.clone());
        t.putIntArray("Preset", preset.clone());
        t.putIntArray("Gates", gates.clone());
        net.minecraft.nbt.ListTag ti = new net.minecraft.nbt.ListTag();
        for (String x : titles) ti.add(net.minecraft.nbt.StringTag.valueOf(x));
        t.put("Titles", ti);
        net.minecraft.nbt.ListTag tg = new net.minecraft.nbt.ListTag();
        for (var e : tags.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putInt("Op", e.getKey());
            c.putString("Name", e.getValue()[0]);
            c.putString("Comment", e.getValue()[1]);
            tg.add(c);
        }
        t.put("Tags", tg);
    }

    /** The program part only, to compare an offline project with the one in a CPU. */
    public CompoundTag programTag() {
        CompoundTag t = new CompoundTag();
        saveProgram(t);
        return t;
    }

    /** The code only (no titles, no symbols): what the online / offline comparison looks at. */
    public CompoundTag codeTag() {
        CompoundTag t = programTag();
        t.remove("Titles");
        t.remove("Tags");
        return t;
    }

    /** Gives every operand of the program a default symbol. */
    public void autoTagAll() {
        for (int r = 0; r < RUNGS; r++) {
            for (int c : contacts[r]) if (kind(c) != EMPTY) autoTag(op(c));
            if (outType[r] != NONE) autoTag(outOp[r]);
        }
    }

    /** Whether the program uses the operand. */
    public boolean uses(int op) {
        for (int r = 0; r < RUNGS; r++) {
            for (int c : contacts[r]) if (kind(c) != EMPTY && op(c) == op) return true;
            if (outType[r] != NONE && outOp[r] == op) return true;
        }
        return false;
    }

    /** Symbols for every operand used, and default symbols ("Tag_n", no comment) no longer used are dropped. */
    public void tidyTags() {
        tags.entrySet().removeIf(e -> e.getValue()[0].matches("Tag_\\d+") && e.getValue()[1].isEmpty() && !uses(e.getKey()));
        autoTagAll();
    }

    public void copyProgramFrom(Plc o) {
        loadProgram(o.programTag());
    }

    // ---- symbols
    public String tagName(int op) {
        String[] t = tags.get(op);
        return t == null ? "" : t[0];
    }

    public String tagComment(int op) {
        String[] t = tags.get(op);
        return t == null ? "" : t[1];
    }

    @javax.annotation.Nullable
    public Integer findTag(String name) {
        for (var e : tags.entrySet()) if (e.getValue()[0].equalsIgnoreCase(name)) return e.getKey();
        return null;
    }

    /** Gives an operand a default symbol ("Tag_1", "Tag_2"...) the first time it is used, like the engineering tool. */
    public void autoTag(int op) {
        if (!Operand.valid(op) || tags.containsKey(op) || tags.size() >= MAX_TAGS) return;
        int n = 1;
        while (findTag("Tag_" + n) != null) n++;
        tags.put(op, new String[]{"Tag_" + n, ""});
    }

    public static String clean(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= 32 && c != 127 && c != '"' && b.length() < MAX_TEXT) b.append(c);
        return b.toString().trim();
    }

    public void loadProgram(CompoundTag t) {
        int[] flat = t.getIntArray("Contacts");
        for (int r = 0; r < RUNGS; r++)
            for (int c = 0; c < 2 * COLS; c++) contacts[r][c] = r * 2 * COLS + c < flat.length ? flat[r * 2 * COLS + c] : 0;
        copy(t.getIntArray("OutType"), outType);
        copy(t.getIntArray("OutOp"), outOp);
        copy(t.getIntArray("Preset"), preset);
        copy(t.getIntArray("Gates"), gates);
        net.minecraft.nbt.ListTag ti = t.getList("Titles", net.minecraft.nbt.Tag.TAG_STRING);
        for (int r = 0; r < RUNGS; r++) titles[r] = r < ti.size() ? clean(ti.getString(r)) : "";
        tags.clear();
        net.minecraft.nbt.ListTag tg = t.getList("Tags", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < tg.size() && tags.size() < MAX_TAGS; i++) {
            CompoundTag c = tg.getCompound(i);
            int op = c.getInt("Op");
            if (Operand.valid(op)) tags.put(op, new String[]{clean(c.getString("Name")), clean(c.getString("Comment"))});
        }
    }

    public void saveState(CompoundTag t) {
        t.putBoolean("Run", running);
        t.putInt("In", pack(in));
        t.putInt("Out", pack(out));
        t.putInt("Mem", pack(mem));
        t.putInt("TDone", pack(timerDone) | pack(counterDone) << 16);
        t.putInt("Drv", pack(driveRun) | pack(driveFast) << 8 | pack(driveRunning) << 16);
        t.putIntArray("DSpd", driveSpeed.clone());
        t.putIntArray("TEt", timerEt.clone());
        t.putIntArray("TPt", timerPt.clone());
        t.putIntArray("Cv", counter.clone());
        t.putIntArray("Pv", counterPv.clone());
        t.putLong("Scans", scans);
    }

    public void loadState(CompoundTag t) {
        running = t.getBoolean("Run");
        unpack(t.getInt("In"), in);
        unpack(t.getInt("Out"), out);
        unpack(t.getInt("Mem"), mem);
        int d = t.getInt("TDone");
        unpack(d, timerDone);
        unpack(d >>> 16, counterDone);
        int v = t.getInt("Drv");
        unpack(v, driveRun);
        unpack(v >>> 8, driveFast);
        unpack(v >>> 16, driveRunning);
        copy(t.getIntArray("DSpd"), driveSpeed);
        copy(t.getIntArray("TEt"), timerEt);
        copy(t.getIntArray("TPt"), timerPt);
        copy(t.getIntArray("Cv"), counter);
        copy(t.getIntArray("Pv"), counterPv);
        scans = t.getLong("Scans");
    }

    private static int pack(boolean[] b) {
        int v = 0;
        for (int i = 0; i < b.length; i++) if (b[i]) v |= 1 << i;
        return v;
    }

    private static void unpack(int v, boolean[] b) {
        for (int i = 0; i < b.length; i++) b[i] = (v >>> i & 1) != 0;
    }

    private static void copy(int[] src, int[] dst) {
        for (int i = 0; i < dst.length; i++) dst[i] = i < src.length ? src[i] : 0;
    }
}
