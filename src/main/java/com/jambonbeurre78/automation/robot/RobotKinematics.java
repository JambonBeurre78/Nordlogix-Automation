package com.jambonbeurre78.automation.robot;

/**
 * The six axis arm, pure maths (the renderer, the block entity and the tests share it): base yaw, shoulder, elbow, forearm roll, wrist pitch
 * and tool roll. Lengths are in 1/16 block of the medium arm (the large one is the same arm scaled). The frame of the arm plane has x
 * radial, y up and z lateral, and turns with the yaw (JOML rotateY: local x is (cos yaw, 0, -sin yaw) in the world).
 * The renderer chain is rotY(yaw), translate(0, SH), rotZ(q1), translate(L1), rotZ(q2), translate(L2), rotX(q3), rotZ(q4), rotX(q5),
 * with the tool axis along the local x axis and the jaws opening along the local z axis.
 */
public final class RobotKinematics {
    private RobotKinematics() {}

    public static final int YAW = 0, SHOULDER = 1, ELBOW = 2, FOREARM_ROLL = 3, WRIST_PITCH = 4, TOOL_ROLL = 5, JOINTS = 6;
    /** Shoulder height, upper arm, forearm and wrist-to-fingertip lengths (1/16 block). */
    public static final float SH = 26f, L1 = 29f, L2 = 25f, GRIP = 19f;
    /** The wrist may bend this far (radians) before the tool is said to fold back onto the forearm (an underside approach needs most of it). */
    private static final double MAX_PITCH = Math.toRadians(176);
    private static final double MIN_DIST = 10, MAX_DIST = L1 + L2 - 0.3;
    private static final int TILTS = 6;

    /** The approach direction (tool axis, pointing into the block) for a point side: a Direction's data value, 6 = ground (from above). */
    public static void approach(int side, double[] out) {
        out[0] = 0;
        out[1] = 0;
        out[2] = 0;
        switch (side) {
            case 0 -> out[1] = 1;          // down face: the tool comes from below
            case 2 -> out[2] = 1;          // north face (normal -z): the tool points to +z
            case 3 -> out[2] = -1;
            case 4 -> out[0] = 1;          // west face (normal -x)
            case 5 -> out[0] = -1;
            default -> out[1] = -1;        // up face and ground: from above
        }
    }

    /** The rest pose of the arm: upright, the tool pitched to point forward (it used to point straight up with the jaws open to the sky). */
    public static void folded(float[] q) {
        java.util.Arrays.fill(q, 0f);
        q[SHOULDER] = (float) (Math.PI / 2);
        q[WRIST_PITCH] = (float) (-Math.PI / 2);
    }

    /**
     * Joints for a fingertip at (tx, th, tz) blocks (x and z from the base centre, th above the base's bottom) with the tool along the unit
     * vector (dx, dy, dz) and the tool roll in degrees. A pose the arm cannot take exactly (wrist centre out of reach, wrist folded back)
     * is tilted towards a vertical approach until it can; the result is always a finite pose with the fingertip in place when it is in reach.
     * @return true when the requested approach was reached
     */
    public static boolean solve(float[] q, double tx, double th, double tz, double dx, double dy, double dz, double rollDeg, float scale) {
        double px = tx * 16 / scale, py = th * 16 / scale, pz = tz * 16 / scale;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) { dx = 0; dy = -1; dz = 0; len = 1; }
        dx /= len;
        dy /= len;
        dz /= len;
        for (int i = 0; i < TILTS; i++) {
            double k = i / (TILTS - 1.0);
            double ax = dx * (1 - k), ay = dy * (1 - k) - k, az = dz * (1 - k);
            double l = Math.sqrt(ax * ax + ay * ay + az * az);
            if (try_(q, px, py, pz, ax / l, ay / l, az / l, rollDeg, true)) return i == 0;
        }
        try_(q, px, py, pz, 0, -1, 0, rollDeg, false);
        return false;
    }

    private static boolean try_(float[] q, double px, double py, double pz, double ax, double ay, double az, double rollDeg, boolean strict) {
        double wx = px - GRIP * ax, wy = py - GRIP * ay, wz = pz - GRIP * az;
        double tipYaw = Math.hypot(px, pz) > 0.5 ? Math.atan2(-pz, px) : 0;
        double yaw = Math.hypot(wx, wz) > 1.5 ? Math.atan2(-wz, wx) : tipYaw;
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        double rw = wx * cy - wz * sy, lat = wx * sy + wz * cy, hw = wy - SH;
        double dist = Math.hypot(rw, hw);
        if (strict && (dist < MIN_DIST || dist > MAX_DIST || Math.abs(lat) > 0.6 || rw < 0)) return false;
        dist = Math.max(MIN_DIST, Math.min(dist, MAX_DIST));
        double a = Math.atan2(hw, Math.max(rw, 0.01));
        double c = Math.max(-1, Math.min(1, (L1 * L1 + dist * dist - L2 * L2) / (2 * L1 * dist)));
        double e1 = a + Math.acos(c);
        double ex = L1 * Math.cos(e1), ey = L1 * Math.sin(e1);
        double e2 = Math.atan2(dist * Math.sin(a) - ey, dist * Math.cos(a) - ex);

        // tool axis in the forearm frame: (cos q4, sin q4 cos q3, sin q4 sin q3)
        double dxp = ax * cy - az * sy, dzp = ax * sy + az * cy;
        double c2 = Math.cos(e2), s2 = Math.sin(e2);
        double tfx = dxp * c2 + ay * s2, tfy = -dxp * s2 + ay * c2, tfz = dzp;
        double q4 = Math.acos(Math.max(-1, Math.min(1, tfx)));
        double q3 = Math.sin(q4) < 1e-4 ? 0 : Math.atan2(tfz, tfy);
        if (Math.abs(q3) > Math.PI / 2) {    // the other solution of the spherical wrist, with the smaller forearm roll
            q3 -= Math.copySign(Math.PI, q3);
            q4 = -q4;
        }
        if (strict && Math.abs(q4) > MAX_PITCH) return false;

        // jaw axis: reference perpendicular to the tool (horizontal for a side approach, lateral for a vertical one), turned by the roll
        double tyaw = Math.hypot(px, pz) > 0.5 ? Math.atan2(-pz, px) : 0;
        double vx = -az + 0.15 * Math.sin(tyaw), vy = 0, vz = ax + 0.15 * Math.cos(tyaw);
        double dot = vx * ax + vy * ay + vz * az;
        vx -= dot * ax;
        vy -= dot * ay;
        vz -= dot * az;
        double vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        vx /= vl;
        vy /= vl;
        vz /= vl;
        double th = Math.toRadians(rollDeg), ct = Math.cos(th), st = Math.sin(th);
        double bx = ay * vz - az * vy, by = az * vx - ax * vz, bz = ax * vy - ay * vx;   // a x v
        double jx = vx * ct + bx * st, jy = vy * ct + by * st, jz = vz * ct + bz * st;
        double jxp = jx * cy - jz * sy, jzp = jx * sy + jz * cy;
        double jfx = jxp * c2 + jy * s2, jfy = -jxp * s2 + jy * c2, jfz = jzp;
        // columns y' and z' of Rx(q3) Rz(q4)
        double c3 = Math.cos(q3), s3 = Math.sin(q3), c4 = Math.cos(q4), s4 = Math.sin(q4);
        double yx = -s4, yy = c4 * c3, yz = c4 * s3;
        double zx = 0, zy = -s3, zz = c3;
        double q5 = Math.atan2(-(jfx * yx + jfy * yy + jfz * yz), jfx * zx + jfy * zy + jfz * zz);

        q[YAW] = (float) yaw;
        q[SHOULDER] = (float) e1;
        q[ELBOW] = (float) (e2 - e1);
        q[FOREARM_ROLL] = (float) q3;
        q[WRIST_PITCH] = (float) q4;
        q[TOOL_ROLL] = (float) q5;
        return true;
    }

    /**
     * Forward kinematics (tests, checks): out = fingertip x, h, z in blocks (from the base centre, h above the base's bottom), then the tool
     * axis (3) and the jaw axis (3) in the world.
     */
    public static void forward(float[] q, float scale, double[] out) {
        // rotation of the forearm frame in the arm plane: Rz(e2) with e2 = q1 + q2; then Rx(q3) Rz(q4) Rx(q5)
        double e1 = q[SHOULDER], e2 = q[SHOULDER] + q[ELBOW];
        double ex = L1 * Math.cos(e1) + L2 * Math.cos(e2), ey = SH + L1 * Math.sin(e1) + L2 * Math.sin(e2);
        double[][] r = mul(mul(rz(e2), rx(q[FOREARM_ROLL])), mul(rz(q[WRIST_PITCH]), rx(q[TOOL_ROLL])));
        double tx = r[0][0], ty = r[1][0], tz = r[2][0], jx = r[0][2], jy = r[1][2], jz = r[2][2];
        double px = ex + GRIP * tx, py = ey + GRIP * ty, pz = GRIP * tz;
        double cy = Math.cos(q[YAW]), sy = Math.sin(q[YAW]);
        // plane (x radial, z lateral) to the world: x_w = x cos + z sin, z_w = -x sin + z cos
        out[0] = (px * cy + pz * sy) * scale / 16;
        out[1] = py * scale / 16;
        out[2] = (-px * sy + pz * cy) * scale / 16;
        out[3] = tx * cy + tz * sy;
        out[4] = ty;
        out[5] = -tx * sy + tz * cy;
        out[6] = jx * cy + jz * sy;
        out[7] = jy;
        out[8] = -jx * sy + jz * cy;
    }

    private static double[][] rx(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new double[][]{{1, 0, 0}, {0, c, -s}, {0, s, c}};
    }

    private static double[][] rz(double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new double[][]{{c, -s, 0}, {s, c, 0}, {0, 0, 1}};
    }

    private static double[][] mul(double[][] a, double[][] b) {
        double[][] r = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) r[i][j] += a[i][k] * b[k][j];
        return r;
    }

    /** Shortest signed angular difference to - from, in (-pi, pi]. */
    public static float wrap(float d) {
        return d - (float) (Math.PI * 2) * Math.round(d / (float) (Math.PI * 2));
    }
}
