package com.jambonbeurre78.automation.robot;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * The programs of a robot: up to {@link #PROGRAMS} programs of {@link #STEPS} steps. A step is an operation, one argument
 * (point number, input number, ticks or step number, 1-based) and, for a pick, an item filter and a count. Data only: the
 * interpreter is {@link RobotLogic}. A program whose steps are all empty is "not set" and runs the default one.
 */
public final class RobotProgram {
    public static final int PROGRAMS = 4, STEPS = 16, MAX_FILTER = 48, MAX_TICKS = 1200;

    public enum Op {
        /** An empty slot (ends the program like END). */
        NONE,
        /** Move to point `arg`, take up to `count` items matching `filter` into the gripper. */
        PICK,
        /** Move to point `arg`, put the gripper content there. */
        PLACE,
        /** Wait until input `arg` (1-4) is on (control word bits 12-15; input 1 is also the redstone signal on the base). */
        WAIT_INPUT,
        /** Wait `arg` ticks. */
        WAIT_TICKS,
        /** Go to step `arg`. */
        JUMP,
        /** Stop the program (the run bit restarts it from step 1). */
        END,
        /** Like PICK, but when nothing matches the filter the robot does not wait: it skips the next two steps (usually PLACE and a JUMP back: a sort sweep tries each filter until it is exhausted). */
        PICK_SKIP,
        /** Move the arm to the HOME position (no transfer). */
        HOME
    }

    public static final class Step {
        public Op op = Op.NONE;
        public int arg;
        /** An item id ("minecraft:iron_ore", or just "iron_ore"), a tag ("#c:ores") or empty for any item. */
        public String filter = "";
        /** Items to take (1..64); 0 = a full stack. */
        public int count;

        public Step() {}

        public Step(Op op, int arg, String filter, int count) {
            this.op = op;
            this.arg = arg;
            this.filter = filter;
            this.count = count;
        }

        public boolean moves() { return op == Op.PICK || op == Op.PLACE || op == Op.PICK_SKIP || op == Op.HOME; }

        public void clamp() {
            if (op == null) op = Op.NONE;
            if (filter == null) filter = "";
            if (filter.length() > MAX_FILTER) filter = filter.substring(0, MAX_FILTER);
            count = Math.max(0, Math.min(64, count));
            switch (op) {
                case PICK, PLACE, PICK_SKIP -> arg = Math.max(1, Math.min(RobotConfig.POINTS, arg));
                case WAIT_INPUT -> arg = Math.max(1, Math.min(4, arg));
                case WAIT_TICKS -> arg = Math.max(1, Math.min(MAX_TICKS, arg));
                case JUMP -> arg = Math.max(1, Math.min(STEPS, arg));
                default -> arg = 0;
            }
            if (op != Op.PICK && op != Op.PICK_SKIP) {
                filter = "";
                count = 0;
            }
        }

        public Step copy() { return new Step(op, arg, filter, count); }
    }

    public final Step[][] steps = new Step[PROGRAMS][STEPS];

    public RobotProgram() {
        for (Step[] p : steps) for (int i = 0; i < STEPS; i++) p[i] = new Step();
    }

    /** True when the program has no step at all. */
    public boolean isEmpty(int program) {
        for (Step s : steps[program]) if (s.op != Op.NONE) return false;
        return true;
    }

    /** The default program: pick P1, place P2, repeat. */
    private static final Step[] DEFAULT = defaultSteps();

    public static Step[] defaultSteps() {
        Step[] p = new Step[STEPS];
        for (int i = 0; i < STEPS; i++) p[i] = new Step();
        p[0] = new Step(Op.PICK, 1, "", 0);
        p[1] = new Step(Op.PLACE, 2, "", 0);
        p[2] = new Step(Op.JUMP, 1, "", 0);
        return p;
    }

    /** The steps a program runs: its own, or the default one while it has none. Null for a program number out of range. */
    public Step[] effective(int program) {
        if (program < 0 || program >= PROGRAMS) return null;
        return isEmpty(program) ? DEFAULT : steps[program];
    }

    public void clamp() {
        for (Step[] p : steps) for (Step s : p) s.clamp();
    }

    public RobotProgram copy() {
        RobotProgram r = new RobotProgram();
        r.load(save());
        return r;
    }

    public ListTag save() {
        ListTag out = new ListTag();
        for (Step[] p : steps) {
            ListTag l = new ListTag();
            for (Step s : p) {
                CompoundTag t = new CompoundTag();
                t.putByte("Op", (byte) s.op.ordinal());
                t.putInt("A", s.arg);
                if (!s.filter.isEmpty()) t.putString("F", s.filter);
                t.putByte("N", (byte) s.count);
                l.add(t);
            }
            CompoundTag w = new CompoundTag();
            w.put("S", l);
            out.add(w);
        }
        return out;
    }

    public void load(ListTag in) {
        Op[] ops = Op.values();
        for (int i = 0; i < PROGRAMS; i++) {
            ListTag l = i < in.size() ? in.getCompound(i).getList("S", Tag.TAG_COMPOUND) : new ListTag();
            for (int j = 0; j < STEPS; j++) {
                Step s = new Step();
                if (j < l.size()) {
                    CompoundTag t = l.getCompound(j);
                    int o = t.getByte("Op");
                    s.op = o >= 0 && o < ops.length ? ops[o] : Op.NONE;
                    s.arg = t.getInt("A");
                    s.filter = t.getString("F");
                    s.count = t.getByte("N");
                }
                s.clamp();
                steps[i][j] = s;
            }
        }
    }
}
