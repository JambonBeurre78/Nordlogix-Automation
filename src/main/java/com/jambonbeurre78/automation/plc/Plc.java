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

    /** Power reaching the output instruction. A rung without any contact and without output is dead. */
    public boolean rungPower(int rung) {
        boolean a = rowUsed(rung, 0), b = rowUsed(rung, 1);
        if (!a && !b) return false;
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
    }

    public void loadProgram(CompoundTag t) {
        int[] flat = t.getIntArray("Contacts");
        for (int r = 0; r < RUNGS; r++)
            for (int c = 0; c < 2 * COLS; c++) contacts[r][c] = r * 2 * COLS + c < flat.length ? flat[r * 2 * COLS + c] : 0;
        copy(t.getIntArray("OutType"), outType);
        copy(t.getIntArray("OutOp"), outOp);
        copy(t.getIntArray("Preset"), preset);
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
