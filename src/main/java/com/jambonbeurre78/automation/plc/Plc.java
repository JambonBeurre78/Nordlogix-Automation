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
    public static final int RUNGS = 30, COLS = 6;
    /** Contact kinds. */
    public static final int EMPTY = 0, NO = 1, NC = 2, POS = 3, NEG = 4;
    public static final String[] CONTACT_NAME = {"", "-| |-", "-|/|-", "-|P|-", "-|N|-"};
    /** Output instructions. */
    public static final int NONE = 0, COIL = 1, SET = 2, RESET = 3, TON = 4, TOF = 5, CTU = 6, CRES = 7, CALL = 8, TP = 9, CTD = 10;
    public static final String[] OUT_NAME = {"", "( )", "(S)", "(R)", "TON", "TOF", "CTU", "RES", "CALL", "TP", "CTD"};

    // ---- program
    /**
     * Program blocks: blocks.get(0) is the main block (OB1), the others are function blocks (FC) it calls with a CALL
     * output. The arrays below are the ACTIVE block's (the one shown / edited: {@link #select(int)}); a scan always runs
     * OB1 and swaps them while it runs a called block. Memory (bits, words, timers, counters) is shared by all blocks.
     */
    public static final int MAX_BLOCKS = 11, MAX_CALL_DEPTH = 6;

    /** One block of the program: its networks. */
    public static final class Block {
        public String name;
        public final int[][] contacts = new int[RUNGS][2 * COLS];
        public final int[] outType = new int[RUNGS], outOp = new int[RUNGS], preset = new int[RUNGS], gates = new int[RUNGS];
        public final String[] titles = new String[RUNGS];
        public final boolean[] lastPower = new boolean[RUNGS];
        /** Edge contacts (P / N): the operand on the previous scan, and this scan's pulse. */
        public final boolean[][] edgeMem = new boolean[RUNGS][2 * COLS], edgeQ = new boolean[RUNGS][2 * COLS];
        boolean edgeSeeded;
        /** Structured Text source: non-null makes this an ST block (its networks are unused). */
        @javax.annotation.Nullable public String st;
        /** The compiled program (built on the first call after a change, null until then). */
        public transient com.jambonbeurre78.automation.iec.StProgram compiled;
        /** Saved state waiting for the compiled program. */
        java.util.Map<String, Double> stState;

        public Block(String name) {
            this.name = name;
            java.util.Arrays.fill(titles, "");
        }

        public boolean empty() {
            if (st != null && !st.isBlank()) return false;
            for (int r = 0; r < RUNGS; r++) {
                if (outType[r] != NONE || !titles[r].isEmpty()) return false;
                for (int c : contacts[r]) if (c != 0) return false;
            }
            return true;
        }
    }

    public final java.util.List<Block> blocks = new java.util.ArrayList<>();
    public int active;
    /** [rung][row * COLS + col] = kind << 16 | operand. */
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
    private boolean[] lastPower;

    {
        blocks.add(new Block("Main"));
        select(0);
        addDefaultBlocks();
    }

    /** Only OB1, without the default calls (a program read from a file says what it has). */
    public void noBlocks() {
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        Block ob = blocks.get(0);
        for (int r = RUNGS - 2; r < RUNGS; r++) { ob.outType[r] = NONE; ob.outOp[r] = 0; ob.titles[r] = ""; }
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
        blocks.add(new Block("PROGRAM"));
        blocks.add(new Block("OUTPUT"));
        Block ob = blocks.get(0);
        ob.outType[RUNGS - 2] = CALL;
        ob.outOp[RUNGS - 2] = 1;
        ob.titles[RUNGS - 2] = "Call PROGRAM";
        ob.outType[RUNGS - 1] = CALL;
        ob.outOp[RUNGS - 1] = 2;
        ob.titles[RUNGS - 1] = "Call OUTPUT";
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
        lastPower = bl.lastPower;
    }

    /** Adds a function block "FCn"; returns its index or -1 when full. */
    public int addBlock() {
        if (blocks.size() >= MAX_BLOCKS) return -1;
        int n = 1;
        outer:
        while (true) {
            for (Block b : blocks) if (b.name.equals("FC" + n)) { n++; continue outer; }
            break;
        }
        blocks.add(new Block("FC" + n));
        return blocks.size() - 1;
    }

    /** Deletes function block i (not the main block): calls to it are cleared, calls to the later ones follow their renumbering. */
    public void removeBlock(int i) {
        if (i <= 0 || i >= blocks.size()) return;
        blocks.remove(i);
        for (Block b : blocks)
            for (int r = 0; r < RUNGS; r++)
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
    public final float[] mw = new float[32], iw = new float[8], qw = new float[8];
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
        for (int i = 0; i < 2 * COLS; i++) {
            int k = kind(contacts[rung][i]);
            if (k != POS && k != NEG) continue;
            boolean now = bit(op(contacts[rung][i]));
            if (!bl.edgeSeeded) bl.edgeMem[rung][i] = now;   // first scan after loading: no false edge
            bl.edgeQ[rung][i] = k == POS ? now && !bl.edgeMem[rung][i] : !now && bl.edgeMem[rung][i];
            bl.edgeMem[rung][i] = now;
        }
    }

    public boolean rowUsed(int rung, int row) {
        for (int c = 0; c < COLS; c++) if (kind(contacts[rung][row * COLS + c]) != EMPTY) return true;
        return false;
    }

    /** Power after column `col` of a row (col = -1: the left rail). */
    public boolean powerAfter(int rung, int row, int col) {
        boolean p = true;
        for (int c = 0; c <= col; c++) p &= closedAt(rung, row * COLS + c);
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
            boolean x = closedAt(rung, row * COLS + c);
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
        solveNumbers();
        int keep = active;
        select(0);
        solveBlock(0);
        select(keep);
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
        for (int r = 0; r < RUNGS; r++) {
            if (outType[r] == NONE) continue;
            edges(r);
            boolean p = outType[r] == CALL && rungEmpty(r) || rungPower(r);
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
                case TP -> {
                    if (Operand.area(op) != Operand.T) break;
                    timerPt[i] = preset[r];
                    if (timerDone[i]) {
                        if (++timerEt[i] >= preset[r]) timerDone[i] = false;
                    } else if (p && !lastPower[r]) {
                        timerDone[i] = preset[r] > 0;
                        timerEt[i] = 0;
                    } else if (!p) timerEt[i] = 0;
                }
                case CTU -> {
                    if (Operand.area(op) != Operand.C) break;
                    counterPv[i] = preset[r];
                    if (p && !lastPower[r]) counter[i]++;
                    counterDone[i] = counter[i] >= preset[r];
                }
                case CTD -> {
                    if (Operand.area(op) != Operand.C) break;
                    counterPv[i] = preset[r];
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
        StBridge io = new StBridge();
        if (b.compiled == null || !b.compiled.source.equals(b.st)) {
            java.util.Map<String, Double> keep = b.compiled != null ? b.compiled.saveState() : b.stState;
            b.compiled = com.jambonbeurre78.automation.iec.StProgram.compile(b.st, io);
            if (keep != null) b.compiled.loadState(keep);
            b.stState = null;
        }
        b.compiled.scan(50);
    }

    /** Compiles every ST block without running it: the errors, for the engineering tool and the download check. */
    public java.util.List<String> stErrors() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Block b : blocks) {
            if (b.st == null) continue;
            var c = com.jambonbeurre78.automation.iec.StProgram.compile(b.st, new StBridge());
            for (var e : c.errors()) out.add(b.name + " " + e);
        }
        return out;
    }

    public com.jambonbeurre78.automation.iec.IoBridge stBridge() { return new StBridge(); }

    /** The named machines of the network, as Structured Text sees them (UNIT.KEY); set by the cabinet before each scan. */
    public interface External {
        double get(String unit, String key);

        void set(String unit, String key, double value);
    }

    @javax.annotation.Nullable public transient External external;
    /** Whether a key is a machine signal (the I/O list of a coupler); anything else after a dot is another PLC's tag. */
    public static boolean machineKey(String key) {
        String k = key.toUpperCase(java.util.Locale.ROOT);
        return BOOL_SIGNALS.contains(k) || COMMANDS.contains(k) || k.matches(".*_(LVL|MB|FLOW)") || java.util.Set.of("RATE", "RATE_MAX",
                "RPM", "SHAFT_RPM", "ENERGY", "WINDING_C", "TEMP", "LOAD", "KW", "FUEL_MB", "FUEL_LVL", "FUEL_RATE", "ITEMS", "STATE",
                "FLUID_MB", "FLUID_LVL").contains(k);
    }

    /** Names (upper case) of the PLCs of the network: NAME.Tag reads another PLC, not a machine. */
    public transient java.util.Set<String> peerNames = java.util.Set.of();
    /** Signals that are BOOL (the others are REAL) and the ones a program may write (commands). */
    public static final java.util.Set<String> BOOL_SIGNALS = java.util.Set.of("RUNNING", "POWERED", "REMOTE", "RUN_CMD", "TRIPPED", "BROKEN",
            "START_CMD", "RUN", "START", "RESET", "ONLINE"),
            COMMANDS = java.util.Set.of("RUN", "RATE_SP", "START", "THROTTLE", "SPEED", "RESET");

    /** The PLC as seen from Structured Text: absolute addresses and tags. */
    final class StBridge implements com.jambonbeurre78.automation.iec.IoBridge {
        @Override
        public Ref address(String a) {
            int op = parseAddress(a);
            return op < 0 ? null : ref(op);
        }

        @Override
        public Ref tag(String name) {
            int dot = name.indexOf('.');
            if (dot > 0) return external(name.substring(0, dot).toUpperCase(java.util.Locale.ROOT), name.substring(dot + 1).toUpperCase(java.util.Locale.ROOT));
            Integer op = findTag(name);
            return op == null ? null : ref(op);
        }

        /** UNIT.KEY: a signal of a named machine (network coupler), read live; commands are written back to it. */
        private Ref external(String unit, String key) {
            // another PLC: an address gives its type, a tag name is a BOOL; a machine: its BOOL signals, the rest REAL
            boolean plc = unit.matches("PLC_\\d+") || peerNames.contains(unit) || !machineKey(key);
            int ad = plc ? parseAddress(key) : -1;
            boolean bool = plc ? ad < 0 || !Operand.numeric(ad) : BOOL_SIGNALS.contains(key);
            com.jambonbeurre78.automation.iec.Type t = bool ? com.jambonbeurre78.automation.iec.Type.BOOL : com.jambonbeurre78.automation.iec.Type.REAL;
            boolean cmd = !plc && COMMANDS.contains(key);
            return new Ref() {
                @Override public com.jambonbeurre78.automation.iec.Type type() { return t; }
                @Override public double get() { return external == null ? 0 : external.get(unit, key); }
                @Override public boolean writable() { return cmd; }
                @Override public void set(double v) { if (external != null) external.set(unit, key, v); }
            };
        }

        private Ref ref(int op) {
            boolean num = Operand.numeric(op);
            int area = Operand.area(op);
            boolean writable = num ? area != Operand.IW : area == Operand.Q || area == Operand.M || area == Operand.D || area == Operand.S;
            return new Ref() {
                @Override public com.jambonbeurre78.automation.iec.Type type() {
                    return num ? com.jambonbeurre78.automation.iec.Type.REAL : com.jambonbeurre78.automation.iec.Type.BOOL;
                }
                @Override public double get() { return num ? value(op) : bit(op) ? 1 : 0; }
                @Override public boolean writable() { return writable; }
                @Override public void set(double v) {
                    if (num) setValue(op, (float) v);
                    else setBit(op, v != 0);
                }
            };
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
        addDefaultBlocks();
        tags.clear();
        java.util.Arrays.fill(mem, false);
        java.util.Arrays.fill(counter, 0);
        java.util.Arrays.fill(counterDone, false);
        stop();
    }

    // ---- NBT
    private static void saveBlock(Block b, CompoundTag t) {
        int[] flat = new int[RUNGS * 2 * COLS];
        for (int r = 0; r < RUNGS; r++) System.arraycopy(b.contacts[r], 0, flat, r * 2 * COLS, 2 * COLS);
        t.putIntArray("Contacts", flat);
        t.putIntArray("OutType", b.outType.clone());
        t.putIntArray("OutOp", b.outOp.clone());
        t.putIntArray("Preset", b.preset.clone());
        t.putIntArray("Gates", b.gates.clone());
        net.minecraft.nbt.ListTag ti = new net.minecraft.nbt.ListTag();
        for (String x : b.titles) ti.add(net.minecraft.nbt.StringTag.valueOf(x));
        t.put("Titles", ti);
        if (b.st != null) t.putString("St", b.st);
    }

    private static void loadBlock(Block b, CompoundTag t) {
        int[] flat = t.getIntArray("Contacts");
        for (int r = 0; r < RUNGS; r++)
            for (int c = 0; c < 2 * COLS; c++) b.contacts[r][c] = r * 2 * COLS + c < flat.length ? flat[r * 2 * COLS + c] : 0;
        copy(t.getIntArray("OutType"), b.outType);
        copy(t.getIntArray("OutOp"), b.outOp);
        copy(t.getIntArray("Preset"), b.preset);
        copy(t.getIntArray("Gates"), b.gates);
        net.minecraft.nbt.ListTag ti = t.getList("Titles", net.minecraft.nbt.Tag.TAG_STRING);
        for (int r = 0; r < RUNGS; r++) b.titles[r] = r < ti.size() ? clean(ti.getString(r)) : "";
        b.st = t.contains("St") ? cleanSt(t.getString("St")) : null;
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
            for (int r = 0; r < RUNGS; r++) {
                for (int c : b.contacts[r]) if (kind(c) != EMPTY) autoTag(op(c));
                if (b.outType[r] != NONE && b.outType[r] != CALL) autoTag(b.outOp[r]);
            }
    }

    /** Whether the program uses the operand. */
    public boolean uses(int op) {
        for (Block b : blocks)
            for (int r = 0; r < RUNGS; r++) {
                for (int c : b.contacts[r]) if (kind(c) != EMPTY && op(c) == op) return true;
                if (b.outType[r] != NONE && b.outType[r] != CALL && b.outOp[r] == op) return true;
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

    /** A tag whose comment contains "#shared" is open to the cabinets above in the chain (data only flows downstream otherwise). */
    public boolean isShared(int op) {
        return tagComment(op).toLowerCase().contains("#shared");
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
        java.util.Map<String, java.util.Map<String, Double>> stKeep = new java.util.HashMap<>();
        for (Block b : blocks) {
            var m = b.compiled != null ? b.compiled.saveState() : b.stState;
            if (m != null) stKeep.put(b.name, m);
        }
        while (blocks.size() > 1) blocks.remove(blocks.size() - 1);
        loadBlock(blocks.get(0), t);
        net.minecraft.nbt.ListTag fcs = t.getList("Blocks", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < fcs.size() && blocks.size() < MAX_BLOCKS; i++) {
            Block b = new Block(clean(fcs.getCompound(i).getString("Name")).isEmpty() ? "FC" + (i + 1) : clean(fcs.getCompound(i).getString("Name")));
            loadBlock(b, fcs.getCompound(i));
            blocks.add(b);
        }
        select(Math.min(keep, blocks.size() - 1));
        for (Block b : blocks) if (b.st != null) b.stState = stKeep.get(b.name);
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
        t.putIntArray("Mw", bits(mw));
        t.putIntArray("Iw", bits(iw));
        t.putIntArray("Qw", bits(qw));
        t.putInt("X", pack(x));
        net.minecraft.nbt.ListTag sts = new net.minecraft.nbt.ListTag();
        for (Block b : blocks) {
            java.util.Map<String, Double> m = b.compiled != null ? b.compiled.saveState() : b.stState;
            boolean edge = false;
            for (int r = 0; r < RUNGS; r++) for (int c = 0; c < 2 * COLS; c++) edge |= kind(b.contacts[r][c]) >= POS;
            if (m == null && !edge) continue;
            CompoundTag c = new CompoundTag();
            c.putString("Block", b.name);
            if (m != null) {
                CompoundTag v = new CompoundTag();
                m.forEach(v::putDouble);
                c.put("Vars", v);
            }
            if (b.compiled != null && b.compiled.fault() != null) {
                var fe = b.compiled.fault();
                c.putString("Fault", fe.toString());
                // key and arguments too, so the engineering tool shows the fault in the player's language
                c.putString("FaultKey", fe.key);
                c.putInt("FaultLine", fe.line);
                c.putInt("FaultCol", fe.col);
                net.minecraft.nbt.ListTag fa = new net.minecraft.nbt.ListTag();
                for (Object o : fe.args) fa.add(net.minecraft.nbt.StringTag.valueOf(String.valueOf(o)));
                c.put("FaultArgs", fa);
            }
            if (edge) {
                int[] e = new int[RUNGS];
                for (int r = 0; r < RUNGS; r++) e[r] = pack(b.edgeMem[r]);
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
        net.minecraft.nbt.ListTag sts = t.getList("BlockState", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < sts.size(); i++) {
            CompoundTag c = sts.getCompound(i);
            int bi = blockIndex(c.getString("Block"));
            if (bi < 0) continue;
            Block b = blocks.get(bi);
            if (c.contains("Vars")) {
                java.util.Map<String, Double> m = new java.util.HashMap<>();
                CompoundTag vt = c.getCompound("Vars");
                for (String k : vt.getAllKeys()) m.put(k, vt.getDouble(k));
                if (b.compiled != null) b.compiled.loadState(m);
                else b.stState = m;
            }
            int[] e = c.getIntArray("Edges");
            for (int r = 0; r < RUNGS && r < e.length; r++) unpack(e[r], b.edgeMem[r]);
            b.edgeSeeded = false;
        }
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
