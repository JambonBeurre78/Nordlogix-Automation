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
    /** Size of the ladder editor for the controllers made from now on (server config; the saved programs say their own). */
    public static int RUNGS = 30, COLS = 6;
    public static final int MIN_RUNGS = 30, MAX_RUNGS = 255, MIN_COLS = 6, MAX_COLS = 10, MIN_BLOCKS = 11, MAX_BLOCKS_LIMIT = 64;
    /** Networks, contacts per row and program blocks of this controller. */
    public final int rungs = RUNGS, cols = COLS, maxBlocks = MAX_BLOCKS;
    /** Contact kinds. */
    public static final int EMPTY = 0, NO = 1, NC = 2, POS = 3, NEG = 4;
    public static final String[] CONTACT_NAME = {"", "-| |-", "-|/|-", "-|P|-", "-|N|-"};
    /** Output instructions. */
    public static final int NONE = 0, COIL = 1, SET = 2, RESET = 3, TON = 4, TOF = 5, CTU = 6, CRES = 7, CALL = 8, TP = 9, CTD = 10, BOX = 11;
    public static final String[] OUT_NAME = {"", "( )", "(S)", "(R)", "TON", "TOF", "CTU", "RES", "CALL", "TP", "CTD", "BOX"};
    /** Longest text of a BOX output (Structured Text statements run while the network has power). */
    public static final int MAX_BOX = 1200;
    /** Longest network title / comment (texts of the networks are free text, long ones wrap in the editor). */
    public static final int MAX_NOTE = 1000;

    // ---- program
    /**
     * Program blocks: blocks.get(0) is the main block (OB1), the others are function blocks (FC) it calls with a CALL
     * output. The arrays below are the ACTIVE block's (the one shown / edited: {@link #select(int)}); a scan always runs
     * OB1 and swaps them while it runs a called block. Memory (bits, words, timers, counters) is shared by all blocks.
     */
    public static int MAX_BLOCKS = 11;
    public static final int MAX_CALL_DEPTH = 6;

    /** One block of the program: its networks. */
    public static final class Block {
        public String name;
        public final int rungs, cols;
        public final int[][] contacts;
        public final int[] outType, outOp, preset, gates;
        public final String[] titles;
        /** Network comments (free text) and conditions (a BOOL Structured Text expression ANDed with the power of the contacts). */
        public final String[] comments, conds;
        public transient com.jambonbeurre78.automation.iec.StProgram[] condProg;
        transient int[] condKey;
        /** Last value of each condition (the scan's, or the engineering tool's own evaluation while monitoring). */
        public final boolean[] condOk;
        /** BOX outputs: Structured Text run when the network has power (a call of a function block, a function, the standard library). */
        public final String[] boxes;
        public transient com.jambonbeurre78.automation.iec.StProgram[] boxProg;
        transient int[] boxKey;
        java.util.Map<Integer, java.util.Map<String, Object>> boxStates = new java.util.HashMap<>();
        public final boolean[] lastPower;
        /** Edge contacts (P / N): the operand on the previous scan, and this scan's pulse. */
        public final boolean[][] edgeMem, edgeQ;
        boolean edgeSeeded;
        /** Structured Text source: non-null makes this an ST block (its networks are unused). */
        @javax.annotation.Nullable public String st;
        /** The compiled program (built on the first call after a change, null until then). */
        public transient com.jambonbeurre78.automation.iec.StProgram compiled;
        /** Saved state waiting for the compiled program (Long, Double or String values). */
        java.util.Map<String, Object> stState;
        /** A program written for the first versions of the language (32-bit INT, REAL word addresses): compiled in the compatible mode. */
        public boolean stLegacy;
        /** Pending restart of the program: 0 none, 1 warm, 2 cold (applied on the next scan). */
        int restart;
        /** Cache of the check "does this source define types or blocks" (the library of the other blocks). */
        transient String libFor;
        transient boolean isLib;
        /** What the compiled program was built with (sources of the library blocks), to recompile when one changes. */
        transient int libKey;

        public Block(String name, int rungs, int cols) {
            this.name = name;
            this.rungs = rungs;
            this.cols = cols;
            contacts = new int[rungs][2 * cols];
            outType = new int[rungs];
            outOp = new int[rungs];
            preset = new int[rungs];
            gates = new int[rungs];
            titles = new String[rungs];
            comments = new String[rungs];
            conds = new String[rungs];
            condProg = new com.jambonbeurre78.automation.iec.StProgram[rungs];
            condKey = new int[rungs];
            condOk = new boolean[rungs];
            boxes = new String[rungs];
            boxProg = new com.jambonbeurre78.automation.iec.StProgram[rungs];
            boxKey = new int[rungs];
            lastPower = new boolean[rungs];
            edgeMem = new boolean[rungs][2 * cols];
            edgeQ = new boolean[rungs][2 * cols];
            java.util.Arrays.fill(titles, "");
            java.util.Arrays.fill(comments, "");
            java.util.Arrays.fill(conds, "");
            java.util.Arrays.fill(boxes, "");
        }

        public boolean empty() {
            if (st != null && !st.isBlank()) return false;
            for (int r = 0; r < rungs; r++) {
                if (outType[r] != NONE || !titles[r].isEmpty() || !boxes[r].isEmpty() || !comments[r].isEmpty() || !conds[r].isEmpty()) return false;
                for (int c : contacts[r]) if (c != 0) return false;
            }
            return true;
        }
    }

    public final java.util.List<Block> blocks = new java.util.ArrayList<>();
    public int active;
    /** [rung][row * cols + col] = kind << 16 | operand. */
    public int[][] contacts;
    public int[] outType, outOp;
    /** Timer preset in ticks, counter preset in counts. */
    public int[] preset;
    /**
     * Network language and gates: bit 0 = FBD, bits 1-2 = gate of row A, bits 3-4 = gate of row B, bits 5-6 = gate
     * joining both rows (each AND, OR or XOR). A LAD network is always AND, AND, OR (two series rows in parallel).
     */
    public int[] gates;
    /** Network titles. */
    public String[] titles;
    /** Texts of the BOX outputs of the active block. */
    public String[] boxes;
    /** Comments and conditions of the networks of the active block. */
    public String[] comments, conds;
    private boolean[] lastPower;

    {
        blocks.add(new Block("Main", rungs, cols));
        select(0);
        addDefaultBlocks();
    }

    /** Only OB1, without the default calls (a program read from a file says what it has). */
    public void noBlocks() {
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        Block ob = blocks.get(0);
        for (int r = rungs - 2; r < rungs; r++) { ob.outType[r] = NONE; ob.outOp[r] = 0; ob.titles[r] = ""; }
        select(0);
    }

    /** Index of the block called name (case-insensitive), -1 if none; OB1 is also "Main". */
    public int blockIndex(String name) {
        for (int i = 0; i < blocks.size(); i++) if (blocks.get(i).name.equalsIgnoreCase(name)) return i;
        return -1;
    }

    /** A fresh program: OB1 ends by calling PROGRAM (the logic) and then OUTPUT (what drives the outputs), both empty blocks. */
    public void addDefaultBlocks() {
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        blocks.add(new Block("PROGRAM", rungs, cols));
        blocks.add(new Block("OUTPUT", rungs, cols));
        Block ob = blocks.get(0);
        ob.outType[rungs - 2] = CALL;
        ob.outOp[rungs - 2] = 1;
        ob.titles[rungs - 2] = "Call PROGRAM";
        ob.outType[rungs - 1] = CALL;
        ob.outOp[rungs - 1] = 2;
        ob.titles[rungs - 1] = "Call OUTPUT";
        select(0);
    }

    /** Makes block i the active one (the arrays above). */
    public void select(int i) {
        if (i < 0 || i >= blocks.size()) i = 0;
        active = i;
        Block bl = blocks.get(i);
        contacts = bl.contacts;
        outType = bl.outType;
        outOp = bl.outOp;
        preset = bl.preset;
        gates = bl.gates;
        titles = bl.titles;
        boxes = bl.boxes;
        comments = bl.comments;
        conds = bl.conds;
        lastPower = bl.lastPower;
    }

    /** Adds a function block "FCn"; returns its index or -1 when full. */
    public int addBlock() {
        if (blocks.size() >= maxBlocks) return -1;
        int n = 1;
        outer:
        while (true) {
            for (Block b : blocks) if (b.name.equals("FC" + n)) { n++; continue outer; }
            break;
        }
        blocks.add(new Block("FC" + n, rungs, cols));
        return blocks.size() - 1;
    }

    /** Deletes function block i (not the main block): calls to it are cleared, calls to the later ones follow their renumbering. */
    public void removeBlock(int i) {
        if (i <= 0 || i >= blocks.size()) return;
        blocks.remove(i);
        for (Block b : blocks)
            for (int r = 0; r < rungs; r++)
                if (b.outType[r] == CALL) {
                    if (b.outOp[r] == i) { b.outType[r] = NONE; b.outOp[r] = 0; }
                    else if (b.outOp[r] > i) b.outOp[r]--;
                }
        select(Math.min(active, blocks.size() - 1));
    }

    public String blockName(int i) {
        return i >= 0 && i < blocks.size() ? blocks.get(i).name : "?";
    }

    /** Symbol table: operand to {name, comment}. Sorted by address. */
    public final java.util.TreeMap<Integer, String[]> tags = new java.util.TreeMap<>();
    /** Data type chosen in the tag table (a tag without an entry has the type of its address) and the RETAIN flag (kept by RUN cold). */
    public final java.util.HashMap<Integer, TagType> tagTypes = new java.util.HashMap<>();
    public final java.util.HashSet<Integer> tagRetain = new java.util.HashSet<>();
    /** Tags the user made on purpose (tag table, file, stored program): tidyTags never drops them, used or not. */
    public final java.util.HashSet<Integer> tagPinned = new java.util.HashSet<>();
    public static final int AND = 0, OR = 1, XOR = 2;
    public static final String[] GATE_NAME = {"&", ">=1", "X"};
    public static final int MAX_TEXT = 24, MAX_TAGS = 256;



    /**
     * Comparisons: result bit X[k] = A op B (A a numeric operand, B a numeric operand or a constant). Evaluated every scan
     * after the calculations, so any contact can use %X0..%X15.
     */
    public static final int CMPS = 16, CALCS = 8;
    public static final int CMP_NONE = 0, GT = 1, LT = 2, GE = 3, LE = 4, EQ = 5, NE = 6;
    public static final String[] CMP_NAME = {"", ">", "<", ">=", "<=", "==", "<>"};
    public final int[] cmpOp = new int[CMPS], cmpA = new int[CMPS], cmpB = new int[CMPS];
    public final float[] cmpBVal = new float[CMPS];
    /** Calculations: dst = A op B, optionally only while bit `calcEn` is true (-1: always). */
    public static final int CALC_NONE = 0, MOVE = 1, ADD = 2, SUB = 3, MUL = 4, DIV = 5, MIN = 6, MAX = 7, SCALE = 8;
    public static final String[] CALC_NAME = {"", "MOVE", "ADD", "SUB", "MUL", "DIV", "MIN", "MAX", "SCALE"};
    public final int[] calcOp = new int[CALCS], calcDst = new int[CALCS], calcA = new int[CALCS], calcB = new int[CALCS], calcEn = new int[CALCS];
    public final float[] calcAVal = new float[CALCS], calcBVal = new float[CALCS];
    /** SCALE: A from [p0, p1] to [p2, p3]. */
    public final float[][] calcP = new float[CALCS][4];
    /** ComputerCraft bindings: a value of a peripheral read into (IN) or written from (OUT) a tag, relayed by a bridge computer. */
    public static final int MAX_BINDS = 16;
    public final java.util.List<String[]> binds = new java.util.ArrayList<>();   // {peripheral, method, dir ("in"/"out"), tag op as text}

    {
        java.util.Arrays.fill(cmpB, -1);
        java.util.Arrays.fill(calcA, -1);
        java.util.Arrays.fill(calcB, -1);
        java.util.Arrays.fill(calcEn, -1);
    }

    // ---- memory
    public boolean running;
    public final float[] mw = new float[32], iw = new float[32], qw = new float[32];
    public final boolean[] x = new boolean[CMPS];
    public final boolean[] in = new boolean[32], out = new boolean[32], mem = new boolean[32];
    public final int[] timerEt = new int[16];
    public final boolean[] timerDone = new boolean[16];
    public final int[] timerPt = new int[16];
    public final int[] counter = new int[8];
    public final int[] counterPv = new int[8];
    public final boolean[] counterDone = new boolean[8];
    /** Counters driven down (CTD): RES loads PV into them, like LD in TIA. */
    private final boolean[] counterDown = new boolean[8];
    /** Drives: run and speed 2 commands (coils D / S), running feedback (contact D), actual speed in rpm. */
    public final boolean[] driveRun = new boolean[8], driveFast = new boolean[8], driveRunning = new boolean[8];
    public final int[] driveSpeed = new int[8];
    public long scans;

    /** Program building from code (demos, tests): contacts of one row as kind, operand, kind, operand... */
    public static void cellRow(Plc p, int rung, int row, int... ko) {
        for (int i = 0; i + 1 < ko.length; i += 2) p.contacts[rung][row * p.cols + i / 2] = cell(ko[i], ko[i + 1]);
    }

    public static void cellOut(Plc p, int rung, int type, int op, int preset) {
        p.outType[rung] = type;
        p.outOp[rung] = op;
        p.preset[rung] = preset;
    }

    /** The longest timer preset (a day) in ticks, and the highest counter preset. */
    public static final int MAX_PT = 20 * 3600 * 24, MAX_PV = 20 * 3600;

    /** A preset below zero is not a constant but the tag that holds it (a Time word for a timer, a number for a counter): -(operand + 1). */
    public static int presetBind(int op) { return -op - 1; }

    /** The operand a preset is bound to, -1 for a constant. */
    public static int presetOp(int preset) { return preset < 0 ? -preset - 1 : -1; }

    /** The preset of a network as the scan uses it: ticks of a timer (a bound Time tag is in milliseconds), counts of a counter. */
    public int presetNow(int r) {
        int v = preset[r], t = outType[r];
        boolean timer = t == TON || t == TOF || t == TP;
        if (v >= 0) return v;
        int op = presetOp(v);
        if (!Operand.valid(op) || !Operand.numeric(op)) return 0;
        float f = value(op);
        if (!Float.isFinite(f) || f <= 0) return 0;
        return timer ? (int) Math.min(MAX_PT, Math.round(f / 50.0)) : (int) Math.min(MAX_PV, Math.round(f));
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
            case Operand.X -> x[i];
            default -> false;
        };
    }

    /** Value of a numeric operand (0 for anything else). */
    public float value(int op) {
        int i = Operand.index(op);
        return switch (Operand.area(op)) {
            case Operand.MW -> mw[i];
            case Operand.IW -> iw[i];
            case Operand.QW -> qw[i];
            default -> 0f;
        };
    }

    public void setValue(int op, float v) {
        int i = Operand.index(op);
        switch (Operand.area(op)) {
            case Operand.MW -> mw[i] = v;
            case Operand.QW -> qw[i] = v;
            default -> { }
        }
    }

    private float operandOrConst(int op, float c) {
        return op >= 0 && Operand.numeric(op) ? value(op) : c;
    }

    /** One pass of the calculations, then of the comparisons (values read after the writes of this scan). */
    private void solveNumbers() {
        for (int k = 0; k < CALCS; k++) {
            int o = calcOp[k];
            if (o == CALC_NONE || !Operand.numeric(calcDst[k]) || Operand.area(calcDst[k]) == Operand.IW) continue;
            if (calcEn[k] >= 0 && Operand.valid(calcEn[k]) && !bit(calcEn[k])) continue;
            float a = operandOrConst(calcA[k], calcAVal[k]), b = operandOrConst(calcB[k], calcBVal[k]), r;
            switch (o) {
                case MOVE -> r = a;
                case ADD -> r = a + b;
                case SUB -> r = a - b;
                case MUL -> r = a * b;
                case DIV -> r = b == 0 ? 0 : a / b;
                case MIN -> r = Math.min(a, b);
                case MAX -> r = Math.max(a, b);
                case SCALE -> {
                    float[] q = calcP[k];
                    r = q[1] == q[0] ? q[2] : q[2] + (Math.max(Math.min(a, Math.max(q[0], q[1])), Math.min(q[0], q[1])) - q[0]) / (q[1] - q[0]) * (q[3] - q[2]);
                }
                default -> r = 0;
            }
            setValue(calcDst[k], Float.isFinite(r) ? r : 0);
        }
        for (int k = 0; k < CMPS; k++) {
            if (cmpOp[k] == CMP_NONE || !Operand.numeric(cmpA[k])) {
                x[k] = false;
                continue;
            }
            float a = value(cmpA[k]), b = operandOrConst(cmpB[k], cmpBVal[k]);
            x[k] = switch (cmpOp[k]) {
                case GT -> a > b;
                case LT -> a < b;
                case GE -> a >= b;
                case LE -> a <= b;
                case EQ -> Math.abs(a - b) < 1e-6f;
                case NE -> Math.abs(a - b) >= 1e-6f;
                default -> false;
            };
        }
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
        return k == NC ? !b : b;
    }

    /** A contact in its place: an edge contact passes only on the scan of the edge. */
    public boolean closedAt(int rung, int idx) {
        int cell = contacts[rung][idx], k = kind(cell);
        return k == POS || k == NEG ? blocks.get(active).edgeQ[rung][idx] : closed(cell);
    }

    /** Updates the edge contacts of a network (once per scan, before it is solved). */
    private void edges(int rung) {
        Block bl = blocks.get(active);
        for (int i = 0; i < 2 * cols; i++) {
            int k = kind(contacts[rung][i]);
            if (k != POS && k != NEG) continue;
            boolean now = bit(op(contacts[rung][i]));
            if (!bl.edgeSeeded) bl.edgeMem[rung][i] = now;   // first scan after loading: no false edge
            bl.edgeQ[rung][i] = k == POS ? now && !bl.edgeMem[rung][i] : !now && bl.edgeMem[rung][i];
            bl.edgeMem[rung][i] = now;
        }
    }

    public boolean rowUsed(int rung, int row) {
        for (int c = 0; c < cols; c++) if (kind(contacts[rung][row * cols + c]) != EMPTY) return true;
        return false;
    }

    /** Power after column `col` of a row (col = -1: the left rail). */
    public boolean powerAfter(int rung, int row, int col) {
        boolean p = true;
        for (int c = 0; c <= col; c++) p &= closedAt(rung, row * cols + c);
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
        for (int c = 0; c < cols; c++) {
            int cell = contacts[rung][row * cols + c];
            if (kind(cell) == EMPTY) continue;
            boolean x = closedAt(rung, row * cols + c);
            v = g == AND ? v && x : g == OR ? v || x : v ^ x;
        }
        return v;
    }

    /** Output of a row's box (FBD) or power at the end of a row (LAD). */
    public boolean rowValue(int rung, int row) {
        return rowGate(rung, row);
    }

    /** Power reaching the output instruction: the contacts, and the condition of the network when it has one. A network with neither is dead. */
    public boolean rungPower(int rung) {
        boolean cond = !conds[rung].isBlank();
        if (!cond) return contactPower(rung);
        if (!rowUsed(rung, 0) && !rowUsed(rung, 1)) return condValue(rung);
        return contactPower(rung) && condValue(rung);
    }

    /** Whether the network has a condition (a BOOL expression in series with the contacts). */
    public boolean hasCond(int rung) {
        return !conds[rung].isBlank();
    }

    /** The condition text as a program: one BOOL variable gets the expression. */
    public static String condSource(String cond) {
        return "VAR c__ : BOOL; END_VAR\nc__ := " + cond.strip() + ";";
    }

    /** Evaluates the condition of a network of the active block now (compiled once per text; a fault or an error reads FALSE). */
    public boolean condValue(int rung) {
        Block b = blocks.get(active);
        String text = b.conds[rung];
        if (text.isBlank()) return true;
        StBridge io = new StBridge(b);
        int key = text.hashCode() * 31 + io.libraryKey();
        var prog = b.condProg[rung];
        if (prog == null || b.condKey[rung] != key) {
            prog = com.jambonbeurre78.automation.iec.StProgram.compile(condSource(text), io);
            b.condProg[rung] = prog;
            b.condKey[rung] = key;
        }
        boolean v = false;
        if (prog.ok() && text.indexOf(';') < 0) {
            prog.scan(50);
            if (prog.fault() != null) stFault = true;
            else v = prog.getBool("c__");
        }
        b.condOk[rung] = v;
        return v;
    }

    /** Power of the contacts alone (see rungPower). */
    public boolean contactPower(int rung) {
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
        boolean p = a && powerAfter(rung, 0, cols - 1);
        if (b) p |= powerAfter(rung, 1, cols - 1);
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
        solveNumbers();
        int keep = active;
        stFault = false;
        select(0);
        solveBlock(0);
        select(keep);
        if (stFault) {
            // a runtime fault of a Structured Text block (index out of range, division by zero, endless loop): the CPU goes to STOP
            for (Block b : blocks) {
                if (b.compiled != null && b.compiled.fault() != null) faultBlock = b.name;
                for (int r = 0; r < b.rungs; r++) if (b.boxProg[r] != null && b.boxProg[r].fault() != null) faultBlock = b.name + " #" + (r + 1);
            }
            stop();
        }
        return out;
    }

    /** A network without any contact: a CALL on it is unconditional. */
    private boolean rungEmpty(int r) {
        for (int c : contacts[r]) if (c != 0) return false;
        return true;
    }

    /** Solves the networks of the active block, top to bottom; a CALL output runs another block. */
    private void solveBlock(int depth) {
        Block me = blocks.get(active);
        if (me.st != null) {
            runSt(me);
            return;
        }
        if (me.restart != 0) {
            for (int r = 0; r < rungs; r++) {
                var bp = me.boxProg[r];
                if (bp != null) {
                    if (me.restart == 2) bp.coldStart();
                    else bp.warmStart();
                }
            }
            me.restart = 0;
        }
        for (int r = 0; r < rungs; r++) {
            if (outType[r] == NONE) continue;
            edges(r);
            boolean p = (outType[r] == CALL || outType[r] == BOX) && rungEmpty(r) && conds[r].isBlank() || rungPower(r);
            int op = outOp[r];
            int i = Operand.index(op);
            int pr = presetNow(r);
            switch (outType[r]) {
                case COIL -> setBit(op, p);
                case SET -> { if (p) setBit(op, true); }
                case RESET -> { if (p) setBit(op, false); }
                case TON -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = pr;
                    if (p) {
                        if (timerEt[i] < pr) timerEt[i]++;
                        timerDone[i] = timerEt[i] >= pr;
                    } else {
                        timerEt[i] = 0;
                        timerDone[i] = false;
                    }
                }
                case TOF -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = pr;
                    if (p) {
                        timerDone[i] = true;
                        timerEt[i] = 0;
                    } else if (timerDone[i]) {
                        if (++timerEt[i] >= pr) timerDone[i] = false;
                    }
                }
                case TP -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = pr;
                    if (timerDone[i]) {
                        if (++timerEt[i] >= pr) timerDone[i] = false;
                    } else if (p && !lastPower[r]) {
                        timerDone[i] = pr > 0;
                        timerEt[i] = 0;
                    } else if (!p) timerEt[i] = 0;
                }
                case CTU -> {
                    if (Operand.area(op) != Operand.C) break;
                    counterPv[i] = pr;
                    if (p && !lastPower[r]) counter[i]++;
                    counterDone[i] = counter[i] >= pr;
                }
                case CTD -> {
                    if (Operand.area(op) != Operand.C) break;
                    counterPv[i] = pr;
                    counterDown[i] = true;
                    if (p && !lastPower[r]) counter[i]--;
                    counterDone[i] = counter[i] <= 0;
                }
                case CRES -> {
                    if (Operand.area(op) != Operand.C) break;
                    if (p) {
                        // a down counter is loaded with its preset (LD), an up counter cleared (R)
                        counter[i] = counterDown[i] ? counterPv[i] : 0;
                        counterDone[i] = counterDown[i] ? counter[i] <= 0 : false;
                    }
                }
                case BOX -> {
                    if (p) runBox(me, r);
                }
                case CALL -> {
                    int callee = op;
                    if (p && depth < MAX_CALL_DEPTH && callee > 0 && callee < blocks.size() && callee != active) {
                        int saved = active;
                        select(callee);
                        solveBlock(depth + 1);
                        select(saved);
                    }
                }
                default -> { }
            }
            lastPower[r] = p;
        }
        me.edgeSeeded = true;
    }

    // ---- Structured Text blocks
    /** Source of an ST block: the default text of a new one. */
    public static final String ST_TEMPLATE = """
            (* Structured Text. Tags and %I0.0 / %Q0.0 / %M0.0 / %MW0 / %IW0 / %QW0 are the PLC's. *)
            VAR
              edge : R_TRIG;
              count : INT;
            END_VAR
            edge(CLK := %I0.0);
            IF edge.Q THEN
              count := count + 1;
            END_IF
            %Q0.0 := count MOD 2 = 1;
            """;
    public static final int MAX_ST = 12_000;

    /** Compiles an ST block if needed (keeping its variables by name) and runs one scan of it. */
    private void runSt(Block b) {
        StBridge io = new StBridge(b);
        // the names of the PLCs decide how UNIT.KEY is typed: a new name (a remote PLC found, a rename) recompiles the block
        int key = io.libraryKey() * 31 + peerNames.hashCode() * 17 + remoteNames.hashCode();
        if (b.compiled == null || !b.compiled.source.equals(b.st) || b.libKey != key) {
            java.util.Map<String, Object> keep = b.compiled != null ? b.compiled.saveState() : b.stState;
            b.compiled = com.jambonbeurre78.automation.iec.StProgram.compile(b.st, io);
            b.libKey = key;
            if (keep != null) b.compiled.loadState(keep);
            b.stState = null;
        }
        if (b.restart != 0) {
            if (!b.stLegacy) {
                if (b.restart == 2) b.compiled.coldStart();
                else b.compiled.warmStart();
            } else b.compiled.clearFault();
            b.restart = 0;
        }
        b.compiled.scan(50);
        if (b.compiled.fault() != null) stFault = true;
    }

    /** Runs the Structured Text of a BOX output (its own small program: its instances and variables are kept from scan to scan). */
    private void runBox(Block b, int r) {
        String text = b.boxes[r];
        if (text.isBlank()) return;
        StBridge io = new StBridge(b);
        int key = text.hashCode() * 31 + io.libraryKey();
        var prog = b.boxProg[r];
        if (prog == null || b.boxKey[r] != key) {
            java.util.Map<String, Object> keep = prog != null ? prog.saveState() : b.boxStates.remove(r);
            prog = com.jambonbeurre78.automation.iec.StProgram.compile(boxSource(text), io);
            b.boxProg[r] = prog;
            b.boxKey[r] = key;
            if (keep != null) prog.loadState(keep);
        }
        prog.scan(50);
        if (prog.fault() != null) stFault = true;
    }

    /**
     * The values a box shows while monitoring: every variable and instance pin of its program, by upper-case name
     * ("TON_1.Q"). On the controller the program is the one that runs; in the engineering tool, which does not scan, the same
     * program is compiled to read the state that came with the online data.
     */
    public java.util.Map<String, String> boxValues(int block, int r) {
        if (block < 0 || block >= blocks.size()) return java.util.Map.of();
        Block b = blocks.get(block);
        if (r < 0 || r >= b.rungs || b.boxes[r].isBlank()) return java.util.Map.of();
        StBridge io = new StBridge(b);
        int key = b.boxes[r].hashCode() * 31 + io.libraryKey();
        var prog = b.boxProg[r];
        if (prog == null || b.boxKey[r] != key) {
            java.util.Map<String, Object> keep = prog != null ? prog.saveState() : b.boxStates.get(r);
            prog = com.jambonbeurre78.automation.iec.StProgram.compile(boxSource(b.boxes[r]), io);
            b.boxProg[r] = prog;
            b.boxKey[r] = key;
            if (keep != null) prog.loadState(keep);
        }
        return prog.ok() ? prog.liveMap() : java.util.Map.of();
    }

    private transient java.util.Map<String, com.jambonbeurre78.automation.iec.StProgram> pinProgs;

    /**
     * The current value of an expression of a pin as text ("TRUE", "12.5", "T#2s"), or "" when it does not compile or fails.
     * `type` is the type of the pin (REAL when unknown). Expressions are free of side effects; programs are cached.
     */
    public String evalPin(String expr, String type) {
        String e = expr.strip();
        if (e.isEmpty() || e.indexOf(';') >= 0) return "";
        if (pinProgs == null) pinProgs = new java.util.LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, com.jambonbeurre78.automation.iec.StProgram> en) { return size() > 120; }
        };
        String t = type == null || type.isBlank() || type.startsWith("ANY") ? "REAL" : type;
        String src = "VAR v__ : " + t + "; END_VAR\nv__ := " + e + ";";
        var prog = pinProgs.get(src);
        if (prog == null) {
            prog = com.jambonbeurre78.automation.iec.StProgram.compile(src, stBridge());
            pinProgs.put(src, prog);
        }
        if (!prog.ok()) return "";
        prog.scan(50);
        return prog.fault() != null ? "" : prog.liveMap().getOrDefault("V__", "");
    }

    /** The text of a BOX as a program: a lone call may miss its final ;. */
    public static String boxSource(String text) {
        String t = text.stripTrailing();
        if (t.isEmpty()) return t;
        char c = t.charAt(t.length() - 1);
        String up = t.toUpperCase(java.util.Locale.ROOT);
        return c == ';' || up.endsWith("END_VAR") || up.endsWith("END_IF") || up.endsWith("END_CASE") || up.endsWith("END_FOR") || up.endsWith("END_WHILE")
                || up.endsWith("END_REPEAT") ? text : text + ";";
    }

    /** Set when a Structured Text block faulted during the scan: the CPU goes to STOP at the end of it. */
    private boolean stFault;
    /** The block that stopped the CPU with a fault (until the next start), for the engineering tool. */
    @javax.annotation.Nullable public transient String faultBlock;

    /** Compiles every ST block without running it: the errors, for the engineering tool and the download check. */
    public java.util.List<String> stErrors() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Block b : blocks) {
            if (b.st == null) continue;
            var c = com.jambonbeurre78.automation.iec.StProgram.compile(b.st, new StBridge(b));
            for (var e : c.errors()) out.add(b.name + " " + e);
        }
        for (Block b : blocks)
            for (int r = 0; r < b.rungs; r++) {
                if (!b.conds[r].isBlank()) {
                    if (b.conds[r].indexOf(';') >= 0) out.add(b.name + " #" + (r + 1) + " cond: ;");
                    else for (var e : com.jambonbeurre78.automation.iec.StProgram.compile(condSource(b.conds[r]), new StBridge(b)).errors()) out.add(b.name + " #" + (r + 1) + " cond " + e);
                }
                if (b.outType[r] != BOX || b.boxes[r].isBlank()) continue;
                var c = com.jambonbeurre78.automation.iec.StProgram.compile(boxSource(b.boxes[r]), new StBridge(b));
                for (var e : c.errors()) out.add(b.name + " #" + (r + 1) + " " + e);
            }
        return out;
    }

    /** The bridge of a block (its mode, the library of the other blocks). */
    public com.jambonbeurre78.automation.iec.IoBridge stBridge(@javax.annotation.Nullable Block b) { return new StBridge(b); }

    public com.jambonbeurre78.automation.iec.IoBridge stBridge() { return new StBridge(blocks.get(Math.max(0, Math.min(active, blocks.size() - 1)))); }

    /** Game time for the clocks of Structured Text (GAME_TOD, GAME_DAY): ticks of the world, set by the cabinet before each scan. */
    public transient long dayTime;

    /**
     * Start the CPU. A warm start (RUN) gives the non-retentive variables of the Structured Text blocks their start value and
     * keeps the RETAIN ones; a cold start (RUN cold) resets everything, the ladder memory (M bits, MW, counters) too.
     * Blocks of the first language version (compatibility mode) go on where they stopped, like before.
     */
    public void start(boolean cold) {
        for (Block b : blocks) b.restart = cold ? 2 : 1;
        if (cold) {
            boolean[] keepBit = new boolean[mem.length];
            float[] keepMw = new float[mw.length];
            for (int op : tagRetain) {
                if (!tags.containsKey(op)) continue;
                int i = Operand.index(op), a = Operand.area(op), n = tagType(op).isByte() ? 8 : 1;
                for (int k = 0; k < n; k++)
                    if (a == Operand.M && i + k < mem.length) keepBit[i + k] = mem[i + k];
                if (a == Operand.MW) keepMw[i] = mw[i];
            }
            java.util.Arrays.fill(mem, false);
            java.util.Arrays.fill(mw, 0f);
            System.arraycopy(keepBit, 0, mem, 0, mem.length);
            System.arraycopy(keepMw, 0, mw, 0, mw.length);
            java.util.Arrays.fill(x, false);
            java.util.Arrays.fill(counter, 0);
            java.util.Arrays.fill(counterDone, false);
            for (Block b : blocks) {
                for (boolean[] e : b.edgeMem) java.util.Arrays.fill(e, false);
                b.edgeSeeded = false;
            }
        }
        faultBlock = null;
        running = true;
    }

    /** The named machines of the network, as Structured Text sees them (UNIT.KEY); set by the cabinet before each scan. */
    public interface External {
        double get(String unit, String key);

        void set(String unit, String key, double value);
    }

    @javax.annotation.Nullable public transient External external;
    /** Network level 1 is on (config network.enabled): a program may write the exported tags of another PLC, and NAME_Q / NAME_R keys exist. */
    public static boolean NETWORK_WRITES;
    /** Whether a key is a machine signal (the I/O list of a coupler); anything else after a dot is another PLC's tag. */
    public static boolean machineKey(String key) {
        String k = key.toUpperCase(java.util.Locale.ROOT);
        return BOOL_SIGNALS.contains(k) || COMMANDS.contains(k) || k.matches(".*_(LVL|MB|FLOW)") || java.util.Set.of("RATE", "RATE_MAX",
                "RPM", "SHAFT_RPM", "ENERGY", "WINDING_C", "TEMP", "LOAD", "KW", "FUEL_MB", "FUEL_LVL", "FUEL_RATE", "ITEMS", "STATE",
                "FLUID_MB", "FLUID_LVL").contains(k);
    }

    /** Names (upper case) of the PLCs of the network: NAME.Tag reads another PLC, not a machine. */
    public transient java.util.Set<String> peerNames = java.util.Set.of();
    /** Names (upper case) of the PLCs of the other sub-networks (across the patch cabinet tunnels): NAME.Tag is theirs even when Tag looks like a machine signal. */
    public transient java.util.Set<String> remoteNames = java.util.Set.of();
    /** Signals that are BOOL (the others are REAL) and the ones a program may write (commands). */
    public static final java.util.Set<String> BOOL_SIGNALS = java.util.Set.of("RUNNING", "POWERED", "REMOTE", "RUN_CMD", "TRIPPED", "BROKEN",
            "START_CMD", "RUN", "START", "RESET", "ONLINE"),
            COMMANDS = java.util.Set.of("RUN", "RATE_SP", "START", "THROTTLE", "SPEED", "RESET");

    private static final java.util.regex.Pattern TYPED = java.util.regex.Pattern.compile("([IQM])([XBWD])(\\d+)(?:\\.(\\d))?");
    private static final java.util.regex.Pattern LIB_WORDS = java.util.regex.Pattern.compile("(?i)\\b(FUNCTION|FUNCTION_BLOCK|TYPE)\\b");

    /** The PLC as seen from Structured Text: absolute addresses and tags. */
    final class StBridge implements com.jambonbeurre78.automation.iec.IoBridge {
        private final Block self;

        StBridge(@javax.annotation.Nullable Block self) { this.self = self; }

        @Override public boolean legacy() { return self != null && self.stLegacy; }

        /** The other ST blocks that define types, functions or function blocks. */
        @Override public java.util.List<String> library() {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (Block b : blocks) if (b != self && b.st != null && defines(b)) l.add(b.st);
            return l;
        }

        int libraryKey() {
            int h = 1;
            for (String s : library()) h = h * 31 + s.hashCode();
            return h;
        }

        private boolean defines(Block b) {
            if (b.libFor != b.st) {
                b.libFor = b.st;
                b.isLib = LIB_WORDS.matcher(b.st).find();
            }
            return b.isLib;
        }

        @Override public long clock(int which) {
            return switch (which) {
                case 0 -> System.currentTimeMillis();
                case 1 -> (dayTime % 24000 * 3600 + 6 * 3_600_000L) % 86_400_000L;   // tick 0 of the day is 06:00
                default -> dayTime / 24000;
            };
        }

        @Override
        public Ref address(String a) { return address(a, null); }

        @Override
        public Ref address(String a, com.jambonbeurre78.automation.iec.Type want) {
            String u = a.toUpperCase(java.util.Locale.ROOT);
            var m = TYPED.matcher(u);
            if (m.matches()) {
                char area = m.group(1).charAt(0), size = m.group(2).charAt(0);
                int n = Integer.parseInt(m.group(3));
                int ar = area == 'I' ? Operand.I : area == 'Q' ? Operand.Q : Operand.M;
                switch (size) {
                    case 'X' -> {
                        if (m.group(4) == null) return null;
                        int op = parseAddress(area + m.group(3) + "." + m.group(4));
                        return op < 0 ? null : bitRef(op);
                    }
                    case 'B' -> {
                        return n < 4 && m.group(4) == null ? new ByteRef(ar, n) : null;
                    }
                    default -> {
                        if (m.group(4) != null) return null;
                        int wa = area == 'I' ? Operand.IW : area == 'Q' ? Operand.QW : Operand.MW;
                        if (n >= Operand.SIZE[wa]) return null;
                        return numRef(Operand.of(wa, n), want, size == 'D');
                    }
                }
            }
            int op = parseAddress(u);
            if (op < 0) return null;
            return Operand.numeric(op) ? numRef(op, want, false) : bitRef(op);
        }

        @Override
        public Ref tag(String name) {
            int dot = name.indexOf('.');
            if (dot > 0) return external(name.substring(0, dot).toUpperCase(java.util.Locale.ROOT), name.substring(dot + 1).toUpperCase(java.util.Locale.ROOT));
            Integer op = findTag(name);
            if (op == null) return null;
            TagType tt = tagType(op);   // the data type of the tag table
            if (tt.isByte() && tt.fits(op)) return new ByteRef(Operand.area(op), Operand.index(op) / 8);
            return Operand.numeric(op) ? new NumRef(op, tt.iec) : bitRef(op);
        }

        /** UNIT.KEY: a signal of a named machine (network coupler), read live; commands are written back to it. */
        private Ref external(String unit, String key) {
            // another PLC: an address gives its type, a tag name is a BOOL; a machine: its BOOL signals, the rest REAL
            boolean plc = unit.matches("PLC_\\d+") || peerNames.contains(unit) || remoteNames.contains(unit) || unit.startsWith("IP_") || !machineKey(key);
            int ad = plc ? parseAddress(key) : -1;
            // network level 1: NAME_Q / LINK_Q is the quality of a remote tag (BOOL), NAME_R reads / writes a numeric tag by name (REAL)
            boolean quality = plc && NETWORK_WRITES && (key.endsWith("_Q"));
            boolean real = plc && NETWORK_WRITES && key.endsWith("_R") && key.length() > 2;
            boolean bool = quality || !real && (plc ? ad < 0 || !Operand.numeric(ad) : BOOL_SIGNALS.contains(key));
            com.jambonbeurre78.automation.iec.Type t = bool ? com.jambonbeurre78.automation.iec.Type.BOOL : com.jambonbeurre78.automation.iec.Type.REAL;
            boolean cmd = !plc && COMMANDS.contains(key) || plc && NETWORK_WRITES && !quality;
            return new Ref() {
                @Override public com.jambonbeurre78.automation.iec.Type type() { return t; }
                @Override public double get() { return external == null ? 0 : external.get(unit, key); }
                @Override public boolean writable() { return cmd; }
                @Override public void set(double v) { if (external != null) external.set(unit, key, v); }
            };
        }

        /** Word areas: INT (or DINT) like a real PLC; REAL when the program asks for the float cell (x AT %MD0 : REAL) or in compatibility mode. */
        private Ref numRef(int op, @javax.annotation.Nullable com.jambonbeurre78.automation.iec.Type want, boolean dword) {
            boolean real = legacy() || want != null && want.isReal();
            return new NumRef(op, real ? com.jambonbeurre78.automation.iec.Type.REAL : dword ? com.jambonbeurre78.automation.iec.Type.DINT : com.jambonbeurre78.automation.iec.Type.INT);
        }

        private Ref bitRef(int op) {
            int area = Operand.area(op);
            boolean writable = area == Operand.Q || area == Operand.M || area == Operand.D || area == Operand.S;
            return new Ref() {
                @Override public com.jambonbeurre78.automation.iec.Type type() { return com.jambonbeurre78.automation.iec.Type.BOOL; }
                @Override public double get() { return bit(op) ? 1 : 0; }
                @Override public boolean writable() { return writable; }
                @Override public void set(double v) { setBit(op, v != 0); }
            };
        }
    }

    /** A cell of the word areas (MW, IW, QW) seen as REAL, INT or DINT. */
    final class NumRef implements com.jambonbeurre78.automation.iec.IoBridge.Ref {
        private final int op;
        private final com.jambonbeurre78.automation.iec.Type t;

        NumRef(int op, com.jambonbeurre78.automation.iec.Type t) {
            this.op = op;
            this.t = t;
        }

        @Override public com.jambonbeurre78.automation.iec.Type type() { return t; }

        @Override public double get() { return value(op); }

        @Override public long getL() {
            double v = Math.rint(value(op));
            return v <= t.min() ? t.min() : v >= t.max() ? t.max() : (long) v;
        }

        @Override public boolean writable() { return Operand.area(op) != Operand.IW; }

        @Override public void set(double v) { setValue(op, (float) v); }

        @Override public void setL(long v) { setValue(op, (float) v); }
    }

    /** Bits 8n..8n+7 of the I, Q or M bits as one BYTE (bit 0 is the least significant). */
    final class ByteRef implements com.jambonbeurre78.automation.iec.IoBridge.Ref {
        private final int area, n;

        ByteRef(int area, int n) {
            this.area = area;
            this.n = n;
        }

        @Override public com.jambonbeurre78.automation.iec.Type type() { return com.jambonbeurre78.automation.iec.Type.BYTE; }

        @Override public double get() { return getL(); }

        @Override public long getL() {
            long v = 0;
            for (int i = 0; i < 8; i++) if (bit(Operand.of(area, n * 8 + i))) v |= 1L << i;
            return v;
        }

        @Override public boolean writable() { return area != Operand.I; }

        @Override public void set(double v) { setL((long) v); }

        @Override public void setL(long v) {
            for (int i = 0; i < 8; i++) setBit(Operand.of(area, n * 8 + i), (v >> i & 1) != 0);
        }
    }

    /** "I0.3" (byte.bit) or "I3", "MW2", "T1"... (no %): the operand, -1 when there is none. */
    public static int parseAddress(String a) {
        a = a.toUpperCase(java.util.Locale.ROOT);
        for (int area = Operand.AREA.length - 1; area >= 0; area--) {
            String n = Operand.AREA[area];
            if (!a.startsWith(n) || a.length() == n.length()) continue;
            String rest = a.substring(n.length());
            if (!rest.matches("\\d+(\\.\\d)?")) continue;
            int i;
            if (rest.contains(".")) {
                if (area > Operand.M) return -1;
                int dot = rest.indexOf('.');
                i = Integer.parseInt(rest.substring(0, dot)) * 8 + Integer.parseInt(rest.substring(dot + 1));
                if (rest.charAt(dot + 1) > '7') return -1;
            } else i = Integer.parseInt(rest);
            if (i >= Operand.SIZE[area]) return -1;
            return Operand.of(area, i);
        }
        return -1;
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
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        select(0);
        blocks.get(0).name = "Main";
        for (int[] r : contacts) java.util.Arrays.fill(r, 0);
        java.util.Arrays.fill(outType, 0);
        java.util.Arrays.fill(outOp, 0);
        java.util.Arrays.fill(preset, 0);
        java.util.Arrays.fill(cmpOp, 0); java.util.Arrays.fill(cmpA, 0); java.util.Arrays.fill(cmpB, -1); java.util.Arrays.fill(cmpBVal, 0);
        java.util.Arrays.fill(calcOp, 0); java.util.Arrays.fill(calcDst, 0); java.util.Arrays.fill(calcA, -1); java.util.Arrays.fill(calcB, -1);
        java.util.Arrays.fill(calcEn, -1); java.util.Arrays.fill(calcAVal, 0); java.util.Arrays.fill(calcBVal, 0);
        for (float[] q : calcP) java.util.Arrays.fill(q, 0);
        binds.clear();
        java.util.Arrays.fill(mw, 0); java.util.Arrays.fill(x, false);
        java.util.Arrays.fill(gates, 0);
        java.util.Arrays.fill(titles, "");
        java.util.Arrays.fill(comments, "");
        java.util.Arrays.fill(conds, "");
        java.util.Arrays.fill(boxes, "");
        java.util.Arrays.fill(blocks.get(0).boxProg, null);
        addDefaultBlocks();
        tags.clear();
        tagTypes.clear();
        tagRetain.clear();
        tagPinned.clear();
        java.util.Arrays.fill(mem, false);
        java.util.Arrays.fill(counter, 0);
        java.util.Arrays.fill(counterDone, false);
        stop();
    }

    // ---- NBT
    private static void saveBlock(Block b, CompoundTag t) {
        int[] flat = new int[b.rungs * 2 * b.cols];
        for (int r = 0; r < b.rungs; r++) System.arraycopy(b.contacts[r], 0, flat, r * 2 * b.cols, 2 * b.cols);
        t.putIntArray("Contacts", flat);
        t.putInt("Rungs", b.rungs);
        t.putInt("Cols", b.cols);
        t.putIntArray("OutType", b.outType.clone());
        t.putIntArray("OutOp", b.outOp.clone());
        t.putIntArray("Preset", b.preset.clone());
        t.putIntArray("Gates", b.gates.clone());
        net.minecraft.nbt.ListTag ti = new net.minecraft.nbt.ListTag();
        for (String x : b.titles) ti.add(net.minecraft.nbt.StringTag.valueOf(x));
        t.put("Titles", ti);
        saveTexts(t, "Comments", b.comments);
        saveTexts(t, "Conds", b.conds);
        boolean anyBox = false;
        for (String x : b.boxes) anyBox |= !x.isEmpty();
        if (anyBox) {
            net.minecraft.nbt.ListTag bx = new net.minecraft.nbt.ListTag();
            for (String x : b.boxes) bx.add(net.minecraft.nbt.StringTag.valueOf(x));
            t.put("Boxes", bx);
        }
        if (b.st != null) {
            t.putString("St", b.st);
            t.putInt("StVer", b.stLegacy ? 1 : 2);
        }
    }

    private static void saveTexts(CompoundTag t, String key, String[] texts) {
        boolean any = false;
        for (String x : texts) any |= !x.isEmpty();
        if (!any) return;
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        for (String x : texts) l.add(net.minecraft.nbt.StringTag.valueOf(x));
        t.put(key, l);
    }

    private static void loadTexts(CompoundTag t, String key, String[] texts) {
        net.minecraft.nbt.ListTag l = t.getList(key, net.minecraft.nbt.Tag.TAG_STRING);
        for (int r = 0; r < texts.length; r++) texts[r] = r < l.size() ? cleanNote(l.getString(r)) : "";
    }

    private static void loadBlock(Block b, CompoundTag t) {
        int[] flat = t.getIntArray("Contacts");
        // a program saved with another editor size (older versions: 30 networks of 6 contacts) is put into this one
        int oldR = t.contains("Rungs") ? t.getInt("Rungs") : 30, oldC = t.contains("Cols") ? t.getInt("Cols") : 6;
        for (int r = 0; r < b.rungs; r++) {
            java.util.Arrays.fill(b.contacts[r], 0);
            if (r >= oldR) continue;
            for (int row = 0; row < 2; row++)
                for (int c = 0; c < Math.min(oldC, b.cols); c++) {
                    int src = r * 2 * oldC + row * oldC + c;
                    b.contacts[r][row * b.cols + c] = src < flat.length ? flat[src] : 0;
                }
        }
        copy(t.getIntArray("OutType"), b.outType);
        copy(t.getIntArray("OutOp"), b.outOp);
        copy(t.getIntArray("Preset"), b.preset);
        copy(t.getIntArray("Gates"), b.gates);
        net.minecraft.nbt.ListTag ti = t.getList("Titles", net.minecraft.nbt.Tag.TAG_STRING);
        for (int r = 0; r < b.rungs; r++) b.titles[r] = r < ti.size() ? cleanNote(ti.getString(r)) : "";
        loadTexts(t, "Comments", b.comments);
        loadTexts(t, "Conds", b.conds);
        java.util.Arrays.fill(b.condProg, null);
        net.minecraft.nbt.ListTag bx = t.getList("Boxes", net.minecraft.nbt.Tag.TAG_STRING);
        for (int r = 0; r < b.rungs; r++) {
            b.boxes[r] = r < bx.size() ? cleanBox(bx.getString(r)) : "";
            b.boxProg[r] = null;
        }
        b.st = t.contains("St") ? cleanSt(t.getString("St")) : null;
        b.stLegacy = b.st != null && t.getInt("StVer") < 2;   // saved before the IEC types: compatibility mode
    }

    /** A title or comment of a network: no control characters, at most MAX_NOTE long. */
    public static String cleanNote(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (b.length() >= MAX_NOTE) break;
            if (c >= 32 && c != 127) b.append(c);
        }
        return b.toString();
    }

    /** The text of a BOX: no control characters, at most MAX_BOX long. */
    public static String cleanBox(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (b.length() >= MAX_BOX) break;
            if (c == '\t') b.append(' ');
            else if (c == '\n' || c >= 32 && c != 127) b.append(c);
        }
        return b.toString();
    }

    /** ST text as typed, without control characters other than new lines and tabs, at most MAX_ST long. */
    public static String cleanSt(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (b.length() >= MAX_ST) break;
            if (c == '\t') b.append("  ");
            else if (c == '\n' || c >= 32 && c != 127) b.append(c);
        }
        return b.toString();
    }

    public void saveProgram(CompoundTag t) {
        saveBlock(blocks.get(0), t);
        net.minecraft.nbt.ListTag fcs = new net.minecraft.nbt.ListTag();
        for (int i = 1; i < blocks.size(); i++) {
            CompoundTag c = new CompoundTag();
            c.putString("Name", blocks.get(i).name);
            saveBlock(blocks.get(i), c);
            fcs.add(c);
        }
        if (!fcs.isEmpty()) t.put("Blocks", fcs);
        t.putIntArray("CmpOp", cmpOp.clone());
        t.putIntArray("CmpA", cmpA.clone());
        t.putIntArray("CmpB", cmpB.clone());
        t.putIntArray("CmpBV", bits(cmpBVal));
        t.putIntArray("CalcOp", calcOp.clone());
        t.putIntArray("CalcDst", calcDst.clone());
        t.putIntArray("CalcA", calcA.clone());
        t.putIntArray("CalcB", calcB.clone());
        t.putIntArray("CalcEn", calcEn.clone());
        t.putIntArray("CalcAV", bits(calcAVal));
        t.putIntArray("CalcBV", bits(calcBVal));
        float[] pf = new float[CALCS * 4];
        for (int k = 0; k < CALCS; k++) System.arraycopy(calcP[k], 0, pf, k * 4, 4);
        t.putIntArray("CalcP", bits(pf));
        net.minecraft.nbt.ListTag bl = new net.minecraft.nbt.ListTag();
        for (String[] b : binds) {
            CompoundTag c = new CompoundTag();
            c.putString("P", b[0]); c.putString("M", b[1]); c.putString("D", b[2]); c.putString("T", b[3]);
            bl.add(c);
        }
        t.put("Binds", bl);
        net.minecraft.nbt.ListTag tg = new net.minecraft.nbt.ListTag();
        for (var e : tags.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putInt("Op", e.getKey());
            c.putString("Name", e.getValue()[0]);
            c.putString("Comment", e.getValue()[1]);
            if (tagTypes.containsKey(e.getKey())) c.putString("Type", tagTypes.get(e.getKey()).label);
            if (tagRetain.contains(e.getKey())) c.putBoolean("Retain", true);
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
        for (var e : t.getList("Blocks", net.minecraft.nbt.Tag.TAG_COMPOUND)) ((CompoundTag) e).remove("Titles");
        return t;
    }

    /** Gives every operand of the program a default symbol. */
    public void autoTagAll() {
        for (Block b : blocks)
            for (int r = 0; r < rungs; r++) {
                for (int c : b.contacts[r]) if (kind(c) != EMPTY) autoTag(op(c));
                if (b.outType[r] != NONE && b.outType[r] != CALL && b.outType[r] != BOX) autoTag(b.outOp[r]);
                if (b.preset[r] < 0) autoTag(presetOp(b.preset[r]));   // the tag that holds a PT / PV
            }
    }

    /** Whether the program uses the operand. */
    public boolean uses(int op) {
        for (Block b : blocks)
            for (int r = 0; r < rungs; r++) {
                for (int c : b.contacts[r]) if (kind(c) != EMPTY && op(c) == op) return true;
                if (b.outType[r] != NONE && b.outType[r] != CALL && b.outType[r] != BOX && b.outOp[r] == op) return true;
                if (b.preset[r] < 0 && presetOp(b.preset[r]) == op && b.outType[r] != NONE) return true;
            }
        return false;
    }

    /** Symbols for every operand used, and default symbols ("Tag_n", no comment) no longer used are dropped. */
    public void tidyTags() {
        tags.entrySet().removeIf(e -> e.getValue()[0].matches("Tag_\\d+") && e.getValue()[1].isEmpty() && !tagPinned.contains(e.getKey()) && !uses(e.getKey()));
        tagPinned.removeIf(o -> !tags.containsKey(o));
        tagTypes.keySet().removeIf(o -> !tags.containsKey(o));
        tagRetain.removeIf(o -> !tags.containsKey(o));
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

    /** The data type of a tag: the chosen one, else the one of its address (Bool for bits, Real for word cells). */
    public TagType tagType(int op) {
        TagType t = tags.containsKey(op) ? tagTypes.get(op) : null;
        return t != null ? t : TagType.inferred(op);
    }

    /** The value of a tag in its data type (a byte tag: the 8 bits as a number). */
    public float tagValue(int op) { return tagValue(op, tagType(op)); }

    /** The same for a type given by the caller (the live PLC knows no table of types: the offline project has it). */
    public float tagValue(int op, TagType t) {
        if (t.isByte() && t.fits(op)) {
            int v = 0;
            for (int i = 0; i < 8; i++) if (bit(Operand.of(Operand.area(op), Operand.index(op) + i))) v |= 1 << i;
            return v;
        }
        return Operand.numeric(op) ? value(op) : bit(op) ? 1 : 0;
    }

    /** The value formatted by the type of the tag (REAL with decimals, TIME as T#.., hex for WORD). */
    public String tagText(int op) { return tagType(op).format(tagValue(op)); }

    public boolean isRetain(int op) { return tags.containsKey(op) && tagRetain.contains(op); }

    /** The address of a tag as the tag table shows it (%MD3 for a DInt, %MB0 for a byte...). */
    public String tagAddress(int op) { return tagType(op).address(op); }

    /** Removes a tag with its type and flags. */
    public void removeTag(int op) {
        tags.remove(op);
        tagTypes.remove(op);
        tagRetain.remove(op);
        tagPinned.remove(op);
    }

    /** Sets the type of an existing tag (Real / Bool, the default of the address, is stored as no entry). */
    public void setTagType(int op, TagType t) {
        if (!tags.containsKey(op)) return;
        if (t == TagType.inferred(op)) tagTypes.remove(op);
        else tagTypes.put(op, t);
    }

    /** The other tags that share a cell with a tag of this type at this address (a byte covers 8 bits of its area). */
    public java.util.List<Integer> tagOverlaps(int op, TagType t) {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int o : tags.keySet()) if (o != op && TagType.overlap(t, op, tagType(o), o)) l.add(o);
        return l;
    }

    /** The first free address for a tag of this type in the I, Q or M family (nothing tagged or covered), -1 if there is none. */
    public int nextFree(TagType t, int family) {
        int area = t.isWord() ? TagType.wordArea(family) : family;
        for (int i = 0; i < Operand.SIZE[area]; i++) {
            int op = Operand.of(area, i);
            if (t.fits(op) && !tags.containsKey(op) && tagOverlaps(op, t).isEmpty()) return op;
        }
        return -1;
    }

    public String tagComment(int op) {
        String[] t = tags.get(op);
        return t == null ? "" : t[1];
    }

    /** A tag whose comment contains "#shared" is open to the cabinets above in the chain (data only flows downstream otherwise). */
    public boolean isShared(int op) {
        return shareMode(op) > 0;
    }

    public static final int SHARE_NONE = 0, SHARE_READ = 1, SHARE_RW = 2;

    /**
     * How far a tag is exported to the other PLCs: "#shared" (read only) or "#shared:rw" / "#shared rw" / "#rw" (another PLC may also write it).
     * A tag without the marker is private (the default).
     */
    public int shareMode(int op) {
        String c = tagComment(op).toLowerCase(java.util.Locale.ROOT);
        if (c.contains("#shared:rw") || c.contains("#shared rw") || c.contains("#rw")) return SHARE_RW;
        return c.contains("#shared") ? SHARE_READ : SHARE_NONE;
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
        int keep = active;
        // variables of ST blocks live on through a new download of the program (by block and variable name)
        java.util.Map<String, java.util.Map<String, Object>> stKeep = new java.util.HashMap<>();
        for (Block b : blocks) {
            var m = b.compiled != null ? b.compiled.saveState() : b.stState;
            if (m != null) stKeep.put(b.name, m);
        }
        java.util.Map<String, java.util.Map<Integer, java.util.Map<String, Object>>> boxKeep = new java.util.HashMap<>();
        for (Block b : blocks) {
            java.util.Map<Integer, java.util.Map<String, Object>> bk = new java.util.HashMap<>(b.boxStates);
            for (int r = 0; r < b.rungs; r++) if (b.boxProg[r] != null) bk.put(r, b.boxProg[r].saveState());
            if (!bk.isEmpty()) boxKeep.put(b.name, bk);
        }
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        loadBlock(blocks.get(0), t);
        net.minecraft.nbt.ListTag fcs = t.getList("Blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < fcs.size() && blocks.size() < maxBlocks; i++) {
            Block b = new Block(clean(fcs.getCompound(i).getString("Name")).isEmpty() ? "FC" + (i + 1) : clean(fcs.getCompound(i).getString("Name")), rungs, cols);
            loadBlock(b, fcs.getCompound(i));
            blocks.add(b);
        }
        select(Math.min(keep, blocks.size() - 1));
        for (Block b : blocks) {
            if (b.st != null) b.stState = stKeep.get(b.name);
            var bk = boxKeep.get(b.name);
            if (bk != null) b.boxStates.putAll(bk);
            CompoundTag waiting = pendingState.get(b.name);
            if (waiting != null) applyBlockState(b, waiting);
        }
        pendingState.clear();
        blocks.get(0).compiled = null;
        copy(t.getIntArray("CmpOp"), cmpOp);
        copyOr(t.getIntArray("CmpA"), cmpA, 0);
        copyOr(t.getIntArray("CmpB"), cmpB, -1);
        floats(t.getIntArray("CmpBV"), cmpBVal);
        copy(t.getIntArray("CalcOp"), calcOp);
        copy(t.getIntArray("CalcDst"), calcDst);
        copyOr(t.getIntArray("CalcA"), calcA, -1);
        copyOr(t.getIntArray("CalcB"), calcB, -1);
        copyOr(t.getIntArray("CalcEn"), calcEn, -1);
        floats(t.getIntArray("CalcAV"), calcAVal);
        floats(t.getIntArray("CalcBV"), calcBVal);
        float[] pf = new float[CALCS * 4];
        floats(t.getIntArray("CalcP"), pf);
        for (int k = 0; k < CALCS; k++) System.arraycopy(pf, k * 4, calcP[k], 0, 4);
        binds.clear();
        net.minecraft.nbt.ListTag bl = t.getList("Binds", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < bl.size() && binds.size() < MAX_BINDS; i++) {
            CompoundTag c = bl.getCompound(i);
            binds.add(new String[]{clean(c.getString("P")), clean(c.getString("M")), c.getString("D").equals("out") ? "out" : "in", c.getString("T")});
        }
        tags.clear();
        tagTypes.clear();
        tagRetain.clear();
        tagPinned.clear();
        net.minecraft.nbt.ListTag tg = t.getList("Tags", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < tg.size() && tags.size() < MAX_TAGS; i++) {
            CompoundTag c = tg.getCompound(i);
            int op = c.getInt("Op");
            if (!Operand.valid(op)) continue;
            tags.put(op, new String[]{clean(c.getString("Name")), clean(c.getString("Comment"))});
            tagPinned.add(op);   // a stored symbol is deliberate: a download must keep it
            TagType ty = c.contains("Type") ? TagType.parse(c.getString("Type")) : null;   // old projects: the type comes from the address
            if (ty != null && ty.fits(op) && ty != TagType.inferred(op)) tagTypes.put(op, ty);
            if (c.getBoolean("Retain")) tagRetain.add(op);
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
        t.putIntArray("Mw", bits(mw));
        t.putIntArray("Iw", bits(iw));
        t.putIntArray("Qw", bits(qw));
        t.putInt("X", pack(x));
        if (faultBlock != null) t.putString("FaultBlock", faultBlock);
        net.minecraft.nbt.ListTag sts = new net.minecraft.nbt.ListTag();
        for (Block b : blocks) {
            java.util.Map<String, Object> m = b.compiled != null ? b.compiled.saveState() : b.stState;
            boolean edge = false;
            for (int r = 0; r < b.rungs; r++) for (int c = 0; c < 2 * b.cols; c++) edge |= kind(b.contacts[r][c]) >= POS;
            CompoundTag boxes = new CompoundTag();
            for (int r = 0; r < b.rungs; r++) {
                java.util.Map<String, Object> bm = b.boxProg[r] != null ? b.boxProg[r].saveState() : b.boxStates.get(r);
                if (bm != null && bm.size() > 1) boxes.put(Integer.toString(r), varsToTag(bm));
            }
            if (m == null && !edge && boxes.isEmpty()) continue;
            CompoundTag c = new CompoundTag();
            c.putString("Block", b.name);
            if (m != null) c.put("Vars", varsToTag(m));
            if (!boxes.isEmpty()) c.put("Boxes", boxes);
            if (b.compiled != null && b.compiled.fault() != null) {
                var fe = b.compiled.fault();
                c.putString("Fault", fe.toString());
                // key and arguments too, so the engineering tool shows the fault in the player's language
                c.putString("FaultKey", fe.key);
                c.putInt("FaultLine", fe.line);
                c.putInt("FaultCol", fe.col);
                if (fe.where != null) c.putString("FaultWhere", fe.where);
                net.minecraft.nbt.ListTag fa = new net.minecraft.nbt.ListTag();
                for (Object o : fe.args) fa.add(net.minecraft.nbt.StringTag.valueOf(String.valueOf(o)));
                c.put("FaultArgs", fa);
            }
            if (edge) {
                int[] e = new int[b.rungs];
                for (int r = 0; r < b.rungs; r++) e[r] = pack(b.edgeMem[r]);
                c.putIntArray("Edges", e);
            }
            sts.add(c);
        }
        if (!sts.isEmpty()) t.put("BlockState", sts);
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
        floats(t.getIntArray("Mw"), mw);
        floats(t.getIntArray("Iw"), iw);
        floats(t.getIntArray("Qw"), qw);
        unpack(t.getInt("X"), x);
        faultBlock = t.contains("FaultBlock") ? t.getString("FaultBlock") : null;
        net.minecraft.nbt.ListTag sts = t.getList("BlockState", net.minecraft.nbt.Tag.TAG_COMPOUND);
        pendingState.clear();
        for (int i = 0; i < sts.size(); i++) {
            CompoundTag c = sts.getCompound(i);
            int bi = blockIndex(c.getString("Block"));
            // the program of a loaded controller comes from its CPU a moment later: the state of blocks not there yet waits for it
            if (bi < 0) pendingState.put(c.getString("Block"), c);
            else applyBlockState(blocks.get(bi), c);
        }
    }

    /** State of blocks read before their program (world load): applied when the program arrives. */
    private final java.util.Map<String, CompoundTag> pendingState = new java.util.HashMap<>();

    private void applyBlockState(Block b, CompoundTag c) {
        if (c.contains("Vars")) {
            java.util.Map<String, Object> m = varsFromTag(c.getCompound("Vars"));
            if (b.compiled != null) b.compiled.loadState(m);
            else b.stState = m;
        }
        if (c.contains("Boxes")) {
            CompoundTag bt = c.getCompound("Boxes");
            for (String k : bt.getAllKeys()) {
                try {
                    int r = Integer.parseInt(k);
                    if (r < 0 || r >= b.rungs) continue;
                    java.util.Map<String, Object> bm = varsFromTag(bt.getCompound(k));
                    if (b.boxProg[r] != null) b.boxProg[r].loadState(bm);
                    else b.boxStates.put(r, bm);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int[] e = c.getIntArray("Edges");
        for (int r = 0; r < b.rungs && r < e.length; r++) unpack(e[r], b.edgeMem[r]);
        b.edgeSeeded = false;
    }

    private static CompoundTag varsToTag(java.util.Map<String, Object> m) {
        CompoundTag v = new CompoundTag();
        m.forEach((k, o) -> {
            if (o instanceof Long l) v.putLong(k, l);
            else if (o instanceof Double d) v.putDouble(k, d);
            else if (o instanceof String str) v.putString(k, str);
        });
        return v;
    }

    /** The saved variables of an ST block (Long, Double or String values; saves of the first versions hold doubles only). */
    public static java.util.Map<String, Object> varsFromTag(CompoundTag vt) {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        for (String k : vt.getAllKeys()) {
            net.minecraft.nbt.Tag tg = vt.get(k);
            if (tg == null) continue;
            switch (tg.getId()) {
                case net.minecraft.nbt.Tag.TAG_LONG -> m.put(k, vt.getLong(k));
                case net.minecraft.nbt.Tag.TAG_STRING -> m.put(k, vt.getString(k));
                case net.minecraft.nbt.Tag.TAG_DOUBLE -> m.put(k, vt.getDouble(k));
                default -> { }
            }
        }
        return m;
    }

    private static int[] bits(float[] f) {
        int[] o = new int[f.length];
        for (int i = 0; i < f.length; i++) o[i] = Float.floatToIntBits(f[i]);
        return o;
    }

    private static void floats(int[] src, float[] dst) {
        for (int i = 0; i < dst.length; i++) dst[i] = i < src.length ? Float.intBitsToFloat(src[i]) : 0f;
    }

    private static void copyOr(int[] src, int[] dst, int def) {
        for (int i = 0; i < dst.length; i++) dst[i] = i < src.length ? src[i] : def;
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
