package com.jambonbeurre78.automation.robot;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The geometry table of the arms: in every pose of every model the boxes form one connected solid with the fixed base (no cube floating in the
 * air, no motor stuck on a face without overlapping its support, no cable hanging free), and every box has a colour of the swatch texture.
 * With the environment variable ROBOT_DUMP_DIR set, also writes the boxes of the four check poses of every model as JSON for the preview and
 * asset generator (tools/gen_robots.py, tools/preview/robot_range.py).
 */
class RobotPartsTest {
    /** A box in the world frame of the arm (units of 1/16 block of the medium arm): centre, half sizes, rotation columns. */
    record Box(String name, int swatch, double[] c, double[] h, double[][] r) {}

    /** Matrix stack sink: 4 x 4 row major matrices with JOML's rotateX / Y / Z conventions. */
    static final class MatSink implements RobotParts.Sink {
        final List<Box> boxes = new ArrayList<>();
        final ArrayList<double[]> st = new ArrayList<>();

        MatSink() { st.add(ident()); }

        static double[] ident() { return new double[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1}; }

        double[] top() { return st.get(st.size() - 1); }

        void mul(double[] b) {
            double[] a = top(), r = new double[16];
            for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) for (int k = 0; k < 4; k++) r[i * 4 + j] += a[i * 4 + k] * b[k * 4 + j];
            st.set(st.size() - 1, r);
        }

        @Override public void push() { st.add(top().clone()); }
        @Override public void pop() { st.remove(st.size() - 1); }
        @Override public void tr(float x, float y, float z) { double[] m = ident(); m[3] = x; m[7] = y; m[11] = z; mul(m); }
        @Override public void rx(float a) { double c = Math.cos(a), s = Math.sin(a); double[] m = ident(); m[5] = c; m[6] = -s; m[9] = s; m[10] = c; mul(m); }
        @Override public void ry(float a) { double c = Math.cos(a), s = Math.sin(a); double[] m = ident(); m[0] = c; m[2] = s; m[8] = -s; m[10] = c; mul(m); }
        @Override public void rz(float a) { double c = Math.cos(a), s = Math.sin(a); double[] m = ident(); m[0] = c; m[1] = -s; m[4] = s; m[5] = c; mul(m); }
        @Override public void held(float x) { }

        @Override
        public void box(float x0, float y0, float z0, float x1, float y1, float z1, int swatch, String name) {
            double[] m = top();
            double[] lc = {(x0 + x1) / 2.0, (y0 + y1) / 2.0, (z0 + z1) / 2.0};
            double[] c = new double[3];
            double[][] r = new double[3][3];
            for (int i = 0; i < 3; i++) {
                c[i] = m[i * 4] * lc[0] + m[i * 4 + 1] * lc[1] + m[i * 4 + 2] * lc[2] + m[i * 4 + 3];
                for (int j = 0; j < 3; j++) r[i][j] = m[i * 4 + j];
            }
            boxes.add(new Box(name, swatch, c, new double[]{Math.abs(x1 - x0) / 2.0, Math.abs(y1 - y0) / 2.0, Math.abs(z1 - z0) / 2.0}, r));
        }
    }

    /** The fixed base column of the block model, as a box (units of the arm: 1/16 block px / scale). */
    static Box base(RobotModel m) {
        double top = m.baseTop / (double) m.scale, half = (m == RobotModel.RA_12 ? 7 : 5) / (double) m.scale;
        return new Box("base", RobotParts.BODY, new double[]{0, top / 2, 0}, new double[]{half, top / 2, half}, new double[][]{{1, 0, 0}, {0, 1, 0}, {0, 0, 1}});
    }

    static List<Box> pose(RobotModel m, float[] q, float jaw) {
        MatSink s = new MatSink();
        RobotParts.build(s, m, q, jaw);
        List<Box> out = new ArrayList<>();
        out.add(base(m));
        out.addAll(s.boxes);
        return out;
    }

    /** The poses of the checks: home, a chest on the ground, a block above (tool from below), a furnace side (horizontal). */
    static List<float[]> poses(RobotModel m) {
        double s = m.scale;
        List<float[]> out = new ArrayList<>();
        float[] q = new float[RobotKinematics.JOINTS];
        RobotKinematics.folded(q);
        out.add(q);
        double up = Math.min(3 * s, m.above);
        double[][] t = {{2 * s, 1.0, 0, 0, -1, 0}, {2 * s, up, 0, 0, 1, 0}, {2 * s - 0.5, 0.6, s, 1, 0, 0}};
        for (double[] p : t) {
            q = new float[RobotKinematics.JOINTS];
            RobotKinematics.solve(q, p[0], p[1], p[2], p[3], p[4], p[5], 0, m.scale);
            out.add(q);
        }
        return out;
    }

    // ---- oriented box overlap with a tolerance (separating axis test)
    static boolean touches(Box a, Box b, double tol) {
        double[][] axes = new double[15][];
        int n = 0;
        for (int i = 0; i < 3; i++) { axes[n++] = col(a.r, i); axes[n++] = col(b.r, i); }
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            double[] x = cross(col(a.r, i), col(b.r, j));
            double l = Math.sqrt(x[0] * x[0] + x[1] * x[1] + x[2] * x[2]);
            if (l > 1e-6) axes[n++] = new double[]{x[0] / l, x[1] / l, x[2] / l};
        }
        double[] d = {b.c[0] - a.c[0], b.c[1] - a.c[1], b.c[2] - a.c[2]};
        for (int k = 0; k < n; k++) {
            double[] ax = axes[k];
            double ra = 0, rb = 0;
            for (int i = 0; i < 3; i++) {
                ra += (a.h[i] + tol / 2) * Math.abs(dot(col(a.r, i), ax));
                rb += (b.h[i] + tol / 2) * Math.abs(dot(col(b.r, i), ax));
            }
            if (Math.abs(dot(d, ax)) > ra + rb + 1e-9) return false;
        }
        return true;
    }

    static double[] col(double[][] r, int i) { return new double[]{r[0][i], r[1][i], r[2][i]}; }
    static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    static double[] cross(double[] a, double[] b) { return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }

    /** Problems of one pose (empty = fine). */
    static List<String> check(List<Box> boxes) {
        List<String> out = new ArrayList<>();
        int n = boxes.size();
        int[] par = new int[n];
        for (int i = 0; i < n; i++) par[i] = i;
        List<List<Integer>> adj = new ArrayList<>();
        for (int i = 0; i < n; i++) adj.add(new ArrayList<>());
        for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) {
            if (touches(boxes.get(i), boxes.get(j), 0.3)) {
                adj.get(i).add(j);
                adj.get(j).add(i);
                par[find(par, i)] = find(par, j);
            }
        }
        for (int i = 0; i < n; i++) if (find(par, i) != find(par, 0)) out.add("floating box #" + i + " " + boxes.get(i).name);
        for (int i = 0; i < n; i++) {
            String nm = boxes.get(i).name;
            if (nm.equals("motor") || nm.equals("gland") || nm.equals("clamp")) {      // a visible mount: overlaps one neighbour by at least ~1 px
                boolean ok = false;
                for (int j : adj.get(i)) if (touches(boxes.get(i), boxes.get(j), -1.2)) { ok = true; break; }
                if (!ok) out.add("weak mount #" + i + " " + nm);
            }
        }
        for (int i = 0; i < n; i++) if (boxes.get(i).name.startsWith("cable")) {   // a cable rests on clamps and glands: no free span over 10 units, no free end over 4
            Box b = boxes.get(i);
            int ax = 0;
            for (int k = 1; k < 3; k++) if (b.h[k] > b.h[ax]) ax = k;
            int slices = (int) Math.round(b.h[ax] * 2);
            boolean[] sup = new boolean[slices];
            double[] u = col(b.r, ax);
            for (int s = 0; s < slices; s++) {
                double off = -b.h[ax] + (s + 0.5) * (2 * b.h[ax] / slices);
                double[] h = b.h.clone();
                h[ax] = b.h[ax] / slices;
                Box sl = new Box("slice", 0, new double[]{b.c[0] + u[0] * off, b.c[1] + u[1] * off, b.c[2] + u[2] * off}, h, b.r);
                for (int j = 0; j < n && !sup[s]; j++) if (j != i && touches(sl, boxes.get(j), 0.3)) sup[s] = true;
            }
            int run = 0, best = 0, lead = 0, tail = 0;
            while (lead < slices && !sup[lead]) lead++;
            while (tail < slices && !sup[slices - 1 - tail]) tail++;
            for (boolean v : sup) { run = v ? 0 : run + 1; best = Math.max(best, run); }
            double per = 2 * b.h[ax] / slices;
            if (best * per > 10 || lead * per > 4 || tail * per > 4) out.add("cable " + boxes.get(i).name + " hangs: free run " + best * per + ", ends " + lead * per + " / " + tail * per);
        }
        return out;
    }

    static int find(int[] p, int i) {
        while (p[i] != i) { p[i] = p[p[i]]; i = p[i]; }
        return i;
    }

    @Test
    void pushAndPopAreBalancedInEveryPoseOfEveryModel() {
        for (RobotModel m : RobotModel.values()) {
            int k = 0;
            List<float[]> ps = new ArrayList<>(poses(m));
            ps.add(RobotParts.itemPose());
            for (float[] q : ps) {
                MatSink s = new MatSink();
                RobotParts.build(s, m, q, RobotParts.JAW_OPEN);
                assertEquals(1, s.st.size(), m.label + " pose " + k + ": pose stack not empty after build");
                k++;
            }
            assertEquals(5, k, m.label + " poses");
        }
    }

    @Test
    void noBoxFloatsInAnyPoseOfAnyModel() {
        for (RobotModel m : RobotModel.values()) {
            int k = 0;
            for (float[] q : poses(m)) {
                for (float jaw : new float[]{RobotParts.JAW_OPEN, RobotParts.JAW_CLOSED}) {
                    List<String> p = check(pose(m, q, jaw));
                    assertTrue(p.isEmpty(), m.label + " pose " + k + " jaw " + jaw + ": " + p);
                }
                k++;
            }
        }
    }

    @Test
    void everyBoxUsesASwatchAndTheArmGrowsWithTheScale() {
        for (RobotModel m : RobotModel.values()) {
            for (Box b : pose(m, poses(m).get(0), RobotParts.JAW_OPEN)) assertTrue(b.swatch >= 0 && b.swatch < 16, m.label + " " + b.name);
        }
        assertEquals(RobotModel.RA_6.scale, 1f);
        assertTrue(RobotModel.RA_3.scale < RobotModel.RA_6.scale && RobotModel.RA_6.scale < RobotModel.GA_8.scale && RobotModel.GA_8.scale < RobotModel.RA_12.scale);
    }

    /** The old RA-12 hung half a block above its base (the turret started at 16 px, the base ended at 8 px): every model touches its base column. */
    @Test
    void theArmStandsOnItsBase() {
        for (RobotModel m : RobotModel.values()) {
            List<Box> boxes = pose(m, poses(m).get(0), RobotParts.JAW_OPEN);
            assertTrue(touches(boxes.get(0), boxes.get(1), 0.3), m.label + " ring touches the base column");
        }
    }

    @Test
    void dumpForTheGenerators() throws IOException {
        String dir = System.getenv("ROBOT_DUMP_DIR");
        if (dir == null || dir.isEmpty()) return;
        Files.createDirectories(Path.of(dir));
        for (RobotModel m : RobotModel.values()) {
            StringBuilder sb = new StringBuilder("{\"model\":\"" + m.id + "\",\"scale\":" + m.scale + ",\"family\":\"" + m.family + "\",\"baseTop\":" + m.baseTop + ",\"poses\":{");
            List<float[]> ps = new ArrayList<>(poses(m));
            ps.add(RobotParts.itemPose());
            String[] names = {"home", "chest", "up", "furnace", "item"};
            for (int k = 0; k < ps.size(); k++) {
                sb.append(k == 0 ? "" : ",").append("\"").append(names[k]).append("\":[");
                List<Box> bx = pose(m, ps.get(k), RobotParts.JAW_OPEN);
                for (int i = 1; i < bx.size(); i++) {
                    Box b = bx.get(i);
                    sb.append(i == 1 ? "" : ",").append("{\"n\":\"").append(b.name).append("\",\"s\":").append(b.swatch).append(",\"c\":[").append(b.c[0]).append(",").append(b.c[1]).append(",").append(b.c[2])
                            .append("],\"h\":[").append(b.h[0]).append(",").append(b.h[1]).append(",").append(b.h[2]).append("],\"r\":[");
                    for (int r = 0; r < 3; r++) sb.append(r == 0 ? "" : ",").append("[").append(b.r[r][0]).append(",").append(b.r[r][1]).append(",").append(b.r[r][2]).append("]");
                    sb.append("]}");
                }
                sb.append("]");
            }
            sb.append("}}");
            Files.writeString(Path.of(dir, m.id + ".json"), sb.toString());
        }
    }
}
