package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;

/** The consistency check run before a download, like the engineering tool's compile: errors block the download. */
public final class Compiler {
    private Compiler() {}

    public static final class Result {
        public int errors, warnings;
        /** First error (or warning): network number (1-based), message key, detail. */
        public int network = -1;
        public String key = "", detail = "";

        private void error(int r, String k, String d) {
            if (errors++ == 0) set(r, k, d);
        }

        private void warning(int r, String k, String d) {
            if (errors == 0 && warnings++ == 0) set(r, k, d);
        }

        private void set(int r, String k, String d) {
            network = r + 1;
            key = k;
            detail = d;
        }
    }

    public static Result check(Plc p) {
        Result res = new Result();
        int keep = p.active;
        for (int i = 0; i < p.blocks.size(); i++) {
            p.select(i);
            Plc.Block b = p.blocks.get(i);
            if (b.st != null) {
                var c = com.jambonbeurre78.automation.iec.StProgram.compile(b.st, p.stBridge(b));
                for (var e : c.errors()) res.error(e.line - 1, "info.mcautomation.compile.st", b.name + ": " + e.getMessage());
                continue;
            }
            checkBlock(p, res);
        }
        p.select(keep);
        return res;
    }

    private static void checkBlock(Plc p, Result res) {
        for (int r = 0; r < p.rungs; r++) {
            boolean used = p.rowUsed(r, 0) || p.rowUsed(r, 1);
            int t = p.outType[r], op = p.outOp[r], a = Operand.area(op);
            if (p.hasCond(r)) {
                var cs = com.jambonbeurre78.automation.iec.StProgram.compile(Plc.condSource(p.conds[r]), p.stBridge(p.blocks.get(p.active)));
                if (p.conds[r].indexOf(';') >= 0) res.error(r, "info.mcautomation.compile.st", "; ?");
                else for (var e : cs.errors()) res.error(r, "info.mcautomation.compile.st", p.blocks.get(p.active).name + ": " + e.getMessage());
            }
            if (t == Plc.NONE) {
                if (used) res.warning(r, "info.mcautomation.compile.no_output", "");
                continue;
            }
            if (t == Plc.CALL) continue;
            if (t == Plc.BOX) {
                if (p.boxes[r].isBlank()) res.error(r, "info.mcautomation.compile.box_empty", "");
                else for (var e : com.jambonbeurre78.automation.iec.StProgram.compile(Plc.boxSource(p.boxes[r]), p.stBridge(p.blocks.get(p.active))).errors())
                    res.error(r, "info.mcautomation.compile.st", p.blocks.get(p.active).name + ": " + e.getMessage());
                continue;
            }
            if (!used) res.warning(r, "info.mcautomation.compile.no_input", Plc.OUT_NAME[t]);
            switch (t) {
                case Plc.TON, Plc.TOF, Plc.TP -> {
                    if (a != Operand.T) res.error(r, "info.mcautomation.compile.area", Plc.OUT_NAME[t] + " -> %T");
                    else if (p.preset[r] == 0) res.warning(r, "info.mcautomation.compile.preset", Plc.OUT_NAME[t]);
                }
                case Plc.CTU, Plc.CTD, Plc.CRES -> {
                    if (a != Operand.C) res.error(r, "info.mcautomation.compile.area", Plc.OUT_NAME[t] + " -> %C");
                }
                default -> {
                    if (a == Operand.I || a == Operand.T || a == Operand.C)
                        res.error(r, "info.mcautomation.compile.write", Operand.address(op));
                }
            }
        }
        // the same timer or counter driven by two networks
        for (int r = 0; r < p.rungs; r++)
            for (int s = r + 1; s < p.rungs; s++)
                if ((p.outType[r] >= Plc.TON && p.outType[r] <= Plc.CTU || p.outType[r] == Plc.TP || p.outType[r] == Plc.CTD) && p.outType[s] == p.outType[r] && p.outOp[s] == p.outOp[r])
                    res.warning(s, "info.mcautomation.compile.twice", Operand.address(p.outOp[s]));
    }
}
