package com.jambonbeurre78.automation.robot;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

/** The six axis arm: the fingertip lands on the face, the tool arrives perpendicular to it, the roll turns the jaws about the tool axis. */
class RobotKinematicsTest {
    private static final double EPS = 2e-3;

    /** Solves and checks with the forward kinematics; returns the world tool axis and jaw axis (and the exact flag in [9]). */
    private static double[] solve(double x, double h, double z, int side, double roll, float scale, boolean expectExact) {
        float[] q = new float[RobotKinematics.JOINTS];
        double[] a = new double[3];
        RobotKinematics.approach(side, a);
        boolean exact = RobotKinematics.solve(q, x, h, z, a[0], a[1], a[2], roll, scale);
        assertEquals(expectExact, exact, "exact approach at " + x + "," + h + "," + z + " side " + side);
        for (float v : q) assertTrue(Float.isFinite(v));
        double[] out = new double[10];
        RobotKinematics.forward(q, scale, out);
        assertEquals(x, out[0], EPS, "tip x");
        assertEquals(h, out[1], EPS, "tip h");
        assertEquals(z, out[2], EPS, "tip z");
        if (exact) {
            assertEquals(a[0], out[3], EPS);
            assertEquals(a[1], out[4], EPS);
            assertEquals(a[2], out[5], EPS);
        }
        assertEquals(0, out[3] * out[6] + out[4] * out[7] + out[5] * out[8], EPS, "jaws perpendicular to the tool");
        out[9] = exact ? 1 : 0;
        return out;
    }

    @Test
    void topFaceIsApproachedFromAbove() {
        for (float scale : new float[]{1f, 2f}) {
            double[] o = solve(2.0 * scale, 1.5 * scale, 0.7 * scale, 1, 0, scale, true);
            assertEquals(-1, o[4], EPS);
            // roll 0 on a top face: the jaws open sideways (tangential), not along the arm
            assertEquals(0, Math.hypot(o[6], o[8]) - 1, EPS);
        }
    }

    @Test
    void sideFacesAreApproachedHorizontally() {
        // the face of a chest at 2 blocks turned towards the base (the tool points away from it), and tangential faces
        double[] o = solve(1.5, 0.5, 0, 5, 0, 1f, true);          // east face of a chest at x=2: tool points to -x... face east means normal +x
        assertEquals(-1, o[3], EPS);
        o = solve(2.5, 0.5, 0, 4, 0, 1f, true);                    // west face of a chest at x=3: tool points to +x
        assertEquals(1, o[3], EPS);
        o = solve(2, 0.6, 0.5 + 1.0, 2, 0, 1f, true);              // north face (normal -z): tool points to +z
        assertEquals(1, o[5], EPS);
        o = solve(2, 0.6, -1.5, 3, 0, 1f, true);                   // south face: tool points to -z
        assertEquals(-1, o[5], EPS);
        // jaws horizontal for a side approach with roll 0
        assertEquals(0, o[7], EPS);
        // the large arm does the same at twice the distance
        o = solve(5.0, 1.0, 0, 4, 0, 2f, true);
        assertEquals(1, o[3], EPS);
    }

    @Test
    void bottomFaceIsApproachedFromBelow() {
        double[] o = solve(1.5, 2.5, 0.3, 0, 0, 1f, true);        // underside of a block 3 above the base
        assertEquals(1, o[4], EPS);
    }

    @Test
    void anOrientationOutOfReachFallsBackToTheTipInPlace() {
        // underside of a block 1 below the base: the wrist would be 3 blocks under the shoulder; the tool tilts but the tip stays
        double[] o = solve(1.5, -0.5, 0, 0, 0, 1f, false);
        assertTrue(o[4] < 0.95, "tilted away from straight up");
        // a far face seen from behind: the wrist centre would be out of reach
        o = solve(2.9, 0.5, 0, 5 + 0 * 1, 0, 1f, false);
    }

    @Test
    void rollTurnsTheJawsAboutTheToolAxis() {
        for (int side : new int[]{1, 4, 5, 2, 0}) {
            double h = side == 0 ? 2.5 : 1.0;
            double x = side == 5 ? 1.4 : 2.0, z = side == 2 ? 1.5 : 0.4;
            double[] r0 = solve(x, h, z, side, 0, 1f, true);
            double[] r90 = solve(x, h, z, side, 90, 1f, true);
            double[] r180 = solve(x, h, z, side, 180, 1f, true);
            double[] r360 = solve(x, h, z, side, 360, 1f, true);
            double d = r0[6] * r90[6] + r0[7] * r90[7] + r0[8] * r90[8];
            assertEquals(0, d, EPS, "90 degrees apart, side " + side);
            assertEquals(-1, r0[6] * r180[6] + r0[7] * r180[7] + r0[8] * r180[8], EPS, "180 degrees = jaws swapped, side " + side);
            assertEquals(1, r0[6] * r360[6] + r0[7] * r360[7] + r0[8] * r360[8], EPS);
            // the tool axis does not move with the roll
            for (int i = 3; i < 6; i++) assertEquals(r0[i], r90[i], EPS);
        }
        // a side approach at roll 90 opens the jaws vertically
        assertEquals(1, Math.abs(solve(2.5, 0.5, 0, 4, 90, 1f, true)[7]), EPS);
    }

    @Test
    void everyReachablePointOfTheGridKeepsItsTipAndStaysFinite() {
        int exact = 0, total = 0;
        for (float scale : new float[]{1f, 2f}) {
            for (int side = 0; side <= 6; side++) {
                for (double r = 0.6; r <= 3.0 * scale; r += 0.4 * scale) {
                    for (double h = -0.5 * scale; h <= 3.5 * scale; h += 0.5 * scale) {
                        for (double yaw = 0; yaw < 6.3; yaw += 0.7) {
                            float[] q = new float[RobotKinematics.JOINTS];
                            double[] a = new double[3];
                            RobotKinematics.approach(side, a);
                            double x = r * Math.cos(yaw), z = -r * Math.sin(yaw);
                            if (RobotKinematics.solve(q, x, h, z, a[0], a[1], a[2], 90, scale)) exact++;
                            total++;
                            double[] out = new double[9];
                            RobotKinematics.forward(q, scale, out);
                            for (float v : q) assertTrue(Float.isFinite(v));
                            // the tip is in place unless it is under the clamp (a point right under the shoulder)
                            double dxy = Math.hypot(out[0] - x, out[2] - z);
                            double dh = Math.abs(out[1] - h);
                            if (dxy > 0.02 * scale || dh > 0.02 * scale) {
                                // only allowed when even the vertical approach is out of reach: tip farther than the arm can stretch
                                double w = Math.hypot(r * 16 / scale, h * 16 / scale - RobotKinematics.SH + RobotKinematics.GRIP);
                                assertTrue(w < 10 || w > RobotKinematics.L1 + RobotKinematics.L2 - 0.3 || h < 0.5 * scale, "tip lost at r=" + r + " h=" + h + " yaw " + yaw + " side " + side + " scale " + scale + " dxy " + dxy + " dh " + dh + " w " + w);
                            }
                        }
                    }
                }
            }
        }
        assertTrue(exact > total / 3, "most poses of the grid reach their own face: " + exact + "/" + total);
    }

    @Test
    void foldedPoseIsUpright() {
        float[] q = new float[RobotKinematics.JOINTS];
        RobotKinematics.folded(q);
        double[] out = new double[9];
        RobotKinematics.forward(q, 1f, out);
        assertEquals(RobotKinematics.GRIP / 16.0, out[0], EPS);   // the tool points forward, not up
        assertEquals(0, out[2], EPS);
        assertEquals((RobotKinematics.SH + RobotKinematics.L1 + RobotKinematics.L2) / 16.0, out[1], EPS);
        assertEquals(1, out[3], EPS);
    }

    @Test
    void wrapGivesTheShortWay() {
        assertEquals(0.2f, RobotKinematics.wrap(0.2f), 1e-5);
        assertEquals(-0.2f, RobotKinematics.wrap((float) (Math.PI * 2) - 0.2f), 1e-4);
    }

    @Test
    void pointsKeepTheirRollAndOldOnesDefaultToZero() {
        RobotConfig c = new RobotConfig();
        c.points[0] = new RobotConfig.Point(new BlockPos(1, 2, 3), 4, 270);
        c.points[1] = new RobotConfig.Point(new BlockPos(1, 2, 4), 1);
        c.home = new RobotConfig.Point(new BlockPos(0, 1, 2), 2, -90);
        RobotConfig back = c.copy();
        assertEquals(270, back.points[0].roll());
        assertEquals(0, back.points[1].roll());
        assertEquals(270, back.home.roll());
        assertEquals(4, back.points[0].side());
        // a saved point of an older version has no roll key
        CompoundTag t = c.save();
        var pts = t.getList("Points", 10);
        pts.getCompound(0).remove("R");
        RobotConfig old = new RobotConfig();
        old.load(t);
        assertEquals(0, old.points[0].roll());
        assertEquals(new BlockPos(1, 2, 3), old.points[0].pos());
        assertEquals(4, old.points[0].side());
        assertEquals(30, new RobotConfig.Point(BlockPos.ZERO, 1, 390).roll());
    }
}
