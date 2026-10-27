package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import com.jambonbeurre78.automation.robot.RobotProgram.Step;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The graphical view of a robot program in NX Studio (a chain of blocks, top to bottom) works on the very same data as the
 * step list: a program is its {@link Step} array. This class holds the editing operations of the chain (insert, delete, move
 * a block, with the JUMP targets following the blocks), the links the chain draws (next block, jump, skip), a one line text
 * form of a block and its parser (keyboard entry), and the problems the chain shows. No game or screen code.
 */
public final class RobotSequence {
    private RobotSequence() {}

    /** A link drawn between two blocks. */
    public enum LinkKind { NEXT, JUMP, SKIP }

    public record Link(int from, int to, LinkKind kind) {}

    /** The number of blocks: up to the last step that is not empty. */
    public static int length(Step[] s) {
        int n = s.length;
        while (n > 0 && s[n - 1].op == Op.NONE) n--;
        return n;
    }

    /** True when a block can be inserted (the last slot is free). */
    public static boolean canInsert(Step[] s) { return s[s.length - 1].op == Op.NONE; }

    /** A new block of the given type with a usable default argument. */
    public static Step fresh(Op op) {
        Step st = new Step(op, switch (op) {
            case PICK, PLACE, PICK_SKIP, WAIT_INPUT, JUMP -> 1;
            case WAIT_TICKS -> 20;
            default -> 0;
        }, "", 0);
        st.clamp();
        return st;
    }

    /** Renumbers the JUMP targets: old step number (1-based) to new number. */
    private interface Renumber { int map(int oldNo); }

    private static void renumber(Step[] s, Renumber r) {
        for (Step st : s) if (st.op == Op.JUMP) st.arg = Math.max(1, Math.min(s.length, r.map(st.arg)));
    }

    /** Inserts a block at index `at` (0..length), the blocks below move down, the jumps follow. False when the program is full. */
    public static boolean insert(Step[] s, int at, Step step) {
        if (!canInsert(s) || at < 0 || at > s.length - 1) return false;
        renumber(s, no -> no - 1 >= at ? no + 1 : no);
        System.arraycopy(s, at, s, at + 1, s.length - 1 - at);
        s[at] = step.copy();
        s[at].clamp();
        return true;
    }

    /** Removes the block at `at`; the blocks below move up, a jump to the removed block now goes to the next one. */
    public static boolean delete(Step[] s, int at) {
        if (at < 0 || at >= s.length || s[at].op == Op.NONE) return false;
        renumber(s, no -> no - 1 > at ? no - 1 : no);
        System.arraycopy(s, at + 1, s, at, s.length - 1 - at);
        s[s.length - 1] = new Step();
        return true;
    }

    /** Moves the block at `from` so that it ends at index `to`; the jumps keep pointing at the same blocks. */
    public static boolean move(Step[] s, int from, int to) {
        int n = length(s);
        if (from < 0 || from >= n || to < 0 || to >= n || from == to) return false;
        renumber(s, no -> {
            int i = no - 1, j;
            if (i == from) j = to;
            else if (from < to && i > from && i <= to) j = i - 1;
            else if (from > to && i >= to && i < from) j = i + 1;
            else j = i;
            return j + 1;
        });
        Step m = s[from];
        if (from < to) System.arraycopy(s, from + 1, s, from, to - from);
        else System.arraycopy(s, to, s, to + 1, from - to);
        s[to] = m;
        return true;
    }

    /** The links of the chain: each block to the next one (not after a JUMP or an END), jumps and the skip of a PICK_SKIP. */
    public static List<Link> links(Step[] s) {
        List<Link> l = new ArrayList<>();
        int n = length(s);
        for (int i = 0; i < n; i++) {
            Step st = s[i];
            if (st.op != Op.JUMP && st.op != Op.END && i + 1 < n) l.add(new Link(i, i + 1, LinkKind.NEXT));
            if (st.op == Op.JUMP) l.add(new Link(i, st.arg - 1, LinkKind.JUMP));
            if (st.op == Op.PICK_SKIP) l.add(new Link(i, i + 3, LinkKind.SKIP));
        }
        return l;
    }

    /** What is wrong with a program (shown as a red mark on the block), as {index, message key suffix} pairs. */
    public static List<int[]> problems(Step[] s) {
        List<int[]> p = new ArrayList<>();
        int n = length(s);
        for (int i = 0; i < n; i++) {
            Step st = s[i];
            if (st.op == Op.NONE) p.add(new int[] {i, 1});                         // empty block inside the chain: the program ends here
            if (st.op == Op.JUMP && (st.arg > n || s[st.arg - 1].op == Op.NONE)) p.add(new int[] {i, 2});   // jump to nothing
            if (st.op == Op.PICK_SKIP && (i + 2 >= n || s[i + 1].op != Op.PLACE || s[i + 2].op != Op.JUMP)) p.add(new int[] {i, 3});   // skip: place + jump expected
        }
        return p;
    }

    // ---- one line text form (keyboard entry, labels)
    public static String opName(Op op) { return op.name().toLowerCase(Locale.ROOT); }

    /** "PICK P1 iron_ingot x3", "PLACE P2", "WAIT_INPUT 1", "WAIT_TICKS 40", "JUMP 1", "END", "HOME". */
    public static String text(Step st) {
        StringBuilder b = new StringBuilder(st.op.name());
        switch (st.op) {
            case PICK, PICK_SKIP -> {
                b.append(" P").append(st.arg);
                if (!st.filter.isEmpty()) b.append(' ').append(st.filter);
                if (st.count > 0) b.append(" x").append(st.count);
            }
            case PLACE -> b.append(" P").append(st.arg);
            case WAIT_INPUT, WAIT_TICKS, JUMP -> b.append(' ').append(st.arg);
            default -> { }
        }
        return b.toString();
    }

    /** Parses what {@link #text} writes, loosely (case, "p1" or "1", "x3" or "3", "wait"/"in"/"skip" short names). Null when it is not a step. */
    public static Step parse(String line) {
        String[] w = line.trim().split("\\s+");
        if (w.length == 0 || w[0].isEmpty()) return null;
        String o = w[0].toUpperCase(Locale.ROOT);
        Op op = switch (o) {
            case "PICK" -> Op.PICK;
            case "PLACE", "PUT" -> Op.PLACE;
            case "PICK_SKIP", "SKIP" -> Op.PICK_SKIP;
            case "WAIT_INPUT", "IN", "INPUT" -> Op.WAIT_INPUT;
            case "WAIT_TICKS", "WAIT" -> Op.WAIT_TICKS;
            case "JUMP", "GOTO" -> Op.JUMP;
            case "END", "STOP" -> Op.END;
            case "HOME" -> Op.HOME;
            case "NONE", "EMPTY" -> Op.NONE;
            default -> null;
        };
        if (op == null) return null;
        Step st = fresh(op);
        int i = 1;
        if (op != Op.END && op != Op.HOME && op != Op.NONE) {
            if (i >= w.length) return st;
            Integer a = num(w[i]);
            if (a == null) return null;
            st.arg = a;
            i++;
        }
        if (op == Op.PICK || op == Op.PICK_SKIP) {
            int end = w.length;
            if (i < end) {
                String last = w[end - 1].toLowerCase(Locale.ROOT);
                String digits = last.startsWith("x") ? last.substring(1) : last;
                if (!digits.isEmpty() && digits.chars().allMatch(Character::isDigit)) {
                    st.count = Integer.parseInt(digits);
                    end--;
                }
            }
            st.filter = String.join(" ", java.util.Arrays.copyOfRange(w, i, Math.max(i, end)));
        } else if (i < w.length) {
            return null;
        }
        st.clamp();
        return st;
    }

    private static Integer num(String t) {
        String x = t.toLowerCase(Locale.ROOT);
        if (x.startsWith("p") || x.startsWith("x")) x = x.substring(1);
        try {
            return Integer.parseInt(x);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
