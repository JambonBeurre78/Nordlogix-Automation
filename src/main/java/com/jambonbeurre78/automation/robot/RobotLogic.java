package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.robot.RobotProgram.Op;
import com.jambonbeurre78.automation.robot.RobotProgram.Step;

/**
 * The program interpreter and motion timing of a robot, with no world access (the block entity gives it an {@link Env}).
 * One call to {@link #tick} per game tick. Non-motion steps (jump, waits, end) take one tick each, so a program can never
 * hang the server; a move takes `moveTicks * 100 / override` ticks, then the transfer is tried (an empty source or a full
 * target is not a fault: the robot waits and tries again).
 */
public final class RobotLogic {
    // control word
    public static final int C_RUN = 1, C_RESET = 2, C_STEP = 0x100, C_HOME = 0x200, INPUT_SHIFT = 12;
    // status word
    public static final int S_READY = 1, S_RUNNING = 2, S_DONE = 4, S_FAULT = 8, S_WAITING = 16, S_HOLDING = 32, S_NET = 64, S_HOMED = 128;
    // fault codes (bits 8-15 of the status word)
    public static final int F_NONE = 0, F_REACH = 1, F_NO_INVENTORY = 2, F_NO_ENERGY = 3, F_NOT_HOLDING = 4, F_HOLDING = 5, F_NOT_TAUGHT = 6, F_BAD_PROGRAM = 7;
    public static final int RETRY_TICKS = 10;

    /** What a transfer did. */
    public enum Result { OK, WAIT, NO_INVENTORY, NOT_HOLDING, HOLDING }

    /** The world, as the interpreter sees it. */
    public interface Env {
        /** 0 if point n (1-8) can be used, else F_NOT_TAUGHT or F_REACH. */
        int check(int point);

        /** Takes the energy of one move; false when there is not enough (nothing is taken then). */
        boolean takeEnergy();

        Result pick(int point, String filter, int count);

        Result place(int point);

        /** The gripper holds something. */
        boolean holding();

        /** A homing move has ended (a start from home, or the HOME command): the robot may drop what it holds (config option). */
        default void homeDone() {}
    }

    public int pc, fault = F_NONE;
    public boolean atEnd, waiting;
    /** A move is under way to `target` (1-8); `from` is where the previous one ended (0 = home). */
    public int target, from;
    public int moveLeft, moveTotal;
    private int timer = -1, retry, program = -1;
    private boolean prevRun, prevStep, prevHome, stepToken, energyFault;
    /**
     * At home with the program reset. False after a stop, a fault reset or a load: the next start (or the HOME command) first
     * moves the arm to HOME and sets the program back to step 1. `homing`: that move is under way. `homeReq`: asked by the PLC.
     */
    public boolean homed, homing, homeReq;
    /** Homing kept an item in the gripper: the PICK steps are skipped until it has been placed (the next PLACE). */
    public boolean carry;

    public int faultCode() { return fault != F_NONE ? fault : energyFault ? F_NO_ENERGY : F_NONE; }

    public boolean moving() { return moveLeft > 0; }

    private boolean arrived = true;

    /** Control word helpers. */
    public static int program(int ctrl) { return ctrl >> 4 & 15; }

    public static int inputs(int ctrl) { return ctrl >> INPUT_SHIFT & 15; }

    /** The status word: flags in bits 0-6, the fault code in bits 8-15. */
    public int status(boolean holding, boolean net, boolean running) {
        int code = faultCode();
        int s = 0;
        if (code == F_NONE && !homing) s |= S_READY;
        if (homed) s |= S_HOMED;
        if (running && code == F_NONE && !atEnd) s |= S_RUNNING;
        if (atEnd) s |= S_DONE;
        if (code != F_NONE) s |= S_FAULT;
        if (waiting) s |= S_WAITING;
        if (holding) s |= S_HOLDING;
        if (net) s |= S_NET;
        return s | code << 8;
    }

    /** The current step number shown to the PLC: 1-based, 0 when the program is at its end. */
    public int stepWord() { return atEnd ? 0 : pc + 1; }

    public static int moveDuration(int moveTicks, int overridePct) {
        return Math.max(2, Math.round(moveTicks * 100f / Math.max(10, Math.min(300, overridePct))));
    }

    private void back() {
        pc = 0;
        atEnd = false;
        waiting = false;
        timer = -1;
        retry = 0;
    }

    /**
     * @param run      the run command (level)
     * @param home     the HOME command (edge): moves the arm home and resets the program, running or not
     * @param reset    clear the fault; the failed step is tried again (level: nothing runs while it is on)
     * @param stepCmd  single step command (edge detected here)
     * @param prog     the program number asked for
     * @param inputs   input bits 1-4 as bits 0-3
     * @param steps    the steps of that program (null = no such program)
     */
    public void tick(boolean run, boolean reset, boolean stepCmd, boolean home, int prog, int inputs, Step[] steps, int moveTicks, int overridePct, Env env) {
        boolean runEdge = run && !prevRun, stepEdge = stepCmd && !prevStep;
        boolean runFall = !run && prevRun, homeEdge = home && !prevHome;
        prevRun = run;
        prevStep = stepCmd;
        prevHome = home;
        if (runFall) homed = false;      // a stop: the next start goes through HOME
        if (homeEdge) {
            homed = false;
            homeReq = true;
        }
        if (reset) {
            // clears the fault and stops the move in progress; the step that failed is tried again (a program change restarts)
            fault = F_NONE;
            energyFault = false;
            moveLeft = moveTotal = 0;
            arrived = true;
            stepToken = false;
            waiting = false;
            timer = -1;
            retry = 0;
            homed = false;
            homing = false;
            return;
        }
        // a move in progress always ends, whatever the commands do
        if (moveLeft > 0) {
            if (--moveLeft == 0) {
                if (homing) homeArrived(env);
                else arrive(env, steps);
            }
            return;
        }
        if (!arrived) {   // waiting at the point for the transfer to work
            if (--retry <= 0) arrive(env, steps);
            return;
        }
        if (fault != F_NONE) return;
        if (prog != program) {
            program = prog;
            back();
        }
        if (steps == null) {
            fault = F_BAD_PROGRAM;
            return;
        }
        if (stepEdge) stepToken = true;
        if (!homed && (run || stepToken || homeReq)) {
            // (re)start: HOME first, then step 1. Already at home (never moved, or home was the last move): no move needed.
            if (target == 0 && !homing) {
                homeArrived(env);
            } else {
                if (!env.takeEnergy()) {
                    energyFault = true;
                    return;
                }
                energyFault = false;
                homing = true;
                waiting = false;
                from = target;
                target = 0;
                moveTotal = moveLeft = moveDuration(moveTicks, overridePct);
                return;
            }
        }
        homeReq = false;
        if (runEdge && atEnd) back();
        if (!run && !stepToken) return;
        if (atEnd) {
            stepToken = false;
            return;
        }
        if (pc >= steps.length) {
            atEnd = true;
            return;
        }
        Step s = steps[pc];
        switch (s.op) {
            case NONE, END -> {
                atEnd = true;
                waiting = false;
                stepToken = false;
            }
            case JUMP -> {
                waiting = false;
                pc = s.arg - 1;
                if (pc < 0 || pc >= steps.length) fault = F_BAD_PROGRAM;
            }
            case WAIT_TICKS -> {
                if (timer < 0) timer = s.arg;
                waiting = true;
                if (--timer <= 0) {
                    timer = -1;
                    waiting = false;
                    pc++;
                }
            }
            case WAIT_INPUT -> {
                boolean on = (inputs >> (s.arg - 1) & 1) != 0;
                waiting = !on;
                if (on) pc++;
            }
            case PICK, PLACE, PICK_SKIP, HOME -> {
                waiting = false;
                if (carry && (s.op == Op.PICK || s.op == Op.PICK_SKIP)) {   // an item was kept through HOME: place it first
                    if (env.holding()) {
                        pc++;
                        return;
                    }
                    carry = false;
                }
                int chk = s.op == Op.HOME ? 0 : env.check(s.arg);
                if (chk != 0) {
                    fault = chk;
                    return;
                }
                if (!env.takeEnergy()) {
                    energyFault = true;
                    return;
                }
                energyFault = false;
                stepToken = false;
                moveTotal = moveLeft = moveDuration(moveTicks, overridePct);
                from = target;
                target = s.arg;
                arrived = false;
            }
        }
    }

    /** The arm is at home: the program starts again at step 1, a held item is dropped when the config says so. */
    private void homeArrived(Env env) {
        homing = false;
        homed = true;
        homeReq = false;
        arrived = true;
        moveLeft = 0;
        target = 0;
        back();
        env.homeDone();
        carry = env.holding();
    }

    private void arrive(Env env, Step[] steps) {
        Step s = steps[pc];
        if (s.op == Op.HOME) {   // the HOME step: a plain move home, no transfer
            arrived = true;
            waiting = false;
            pc++;
            return;
        }
        Result r = s.op == Op.PLACE ? env.place(s.arg) : env.pick(s.arg, s.filter, s.count);
        if (r == Result.WAIT && s.op == Op.PICK_SKIP) {   // nothing to take: carry on three steps further (past the next two) instead of waiting
            arrived = true;
            waiting = false;
            pc += 3;
            return;
        }
        switch (r) {
            case OK -> {
                arrived = true;
                waiting = false;
                if (s.op == Op.PLACE) carry = false;
                pc++;
            }
            case WAIT -> {
                arrived = false;
                waiting = true;
                retry = RETRY_TICKS;
            }
            case NO_INVENTORY -> {
                arrived = true;
                fault = F_NO_INVENTORY;
            }
            case NOT_HOLDING -> {
                arrived = true;
                fault = F_NOT_HOLDING;
            }
            case HOLDING -> {
                arrived = true;
                fault = F_HOLDING;
            }
        }
    }

    /** Progress of the move in 0..1 (1 once arrived), for the animation. */
    public float progress() { return moveTotal <= 0 ? 1f : 1f - moveLeft / (float) moveTotal; }
}
