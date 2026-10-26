package com.jambonbeurre78.automation.plc;

import static com.jambonbeurre78.automation.plc.Operand.*;
import static com.jambonbeurre78.automation.plc.Plc.*;

/** Ready-made beginner programs (simple mode), loaded from the cabinet screen. */
public final class Templates {
    private Templates() {}

    public static final String[] KEYS = {"self_hold", "blinker", "traffic_light", "counter", "conveyor"};

    public static void load(Plc p, int id) {
        p.clearProgram();
        switch (id) {
            case 0 -> {   // start / stop with self-holding: I0 start, I1 stop, Q0 motor
                row(p, 0, 0, NO, of(I, 0), NC, of(I, 1));
                row(p, 0, 1, NO, of(Q, 0), NC, of(I, 1));
                out(p, 0, COIL, of(Q, 0), 0);
            }
            case 1 -> {   // blinker while I0: Q0 on 0.5 s, off 0.5 s
                row(p, 0, 0, NO, of(I, 0), NC, of(T, 1));
                out(p, 0, TON, of(T, 0), 10);
                row(p, 1, 0, NO, of(T, 0));
                out(p, 1, TON, of(T, 1), 10);
                row(p, 2, 0, NO, of(T, 0));
                out(p, 2, COIL, of(Q, 0), 0);
            }
            case 2 -> {   // traffic light while I0: Q0 green 5 s, Q1 amber 2 s, Q2 red 5 s
                row(p, 0, 0, NO, of(I, 0), NC, of(T, 2));
                out(p, 0, TON, of(T, 0), 100);
                row(p, 1, 0, NO, of(T, 0));
                out(p, 1, TON, of(T, 1), 40);
                row(p, 2, 0, NO, of(T, 1));
                out(p, 2, TON, of(T, 2), 100);
                row(p, 3, 0, NO, of(I, 0), NC, of(T, 0));
                out(p, 3, COIL, of(Q, 0), 0);
                row(p, 4, 0, NO, of(T, 0), NC, of(T, 1));
                out(p, 4, COIL, of(Q, 1), 0);
                row(p, 5, 0, NO, of(T, 1));
                out(p, 5, COIL, of(Q, 2), 0);
            }
            case 3 -> {   // counter: 5 pulses on I0 light Q0, I1 resets
                row(p, 0, 0, NO, of(I, 0));
                out(p, 0, CTU, of(C, 0), 5);
                row(p, 1, 0, NO, of(C, 0));
                out(p, 1, COIL, of(Q, 0), 0);
                row(p, 2, 0, NO, of(I, 1));
                out(p, 2, CRES, of(C, 0), 0);
            }
            case 4 -> {   // conveyor on drive D0: I0 start, I1 stop (self-holding on M0), I2 fast, Q0 = running lamp
                row(p, 0, 0, NO, of(I, 0), NC, of(I, 1));
                row(p, 0, 1, NO, of(M, 0), NC, of(I, 1));
                out(p, 0, COIL, of(M, 0), 0);
                row(p, 1, 0, NO, of(M, 0));
                out(p, 1, COIL, of(D, 0), 0);
                row(p, 2, 0, NO, of(I, 2));
                out(p, 2, COIL, of(S, 0), 0);
                row(p, 3, 0, NO, of(D, 0));
                out(p, 3, COIL, of(Q, 0), 0);
            }
            default -> { }
        }
    }

    /** Contacts of one row: kind, operand, kind, operand... */
    private static void row(Plc p, int rung, int row, int... ko) {
        for (int i = 0; i + 1 < ko.length; i += 2) p.contacts[rung][row * p.cols + i / 2] = cell(ko[i], ko[i + 1]);
    }

    private static void out(Plc p, int rung, int type, int op, int preset) {
        p.outType[rung] = type;
        p.outOp[rung] = op;
        p.preset[rung] = preset;
    }
}
