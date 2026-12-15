package com.jambonbeurre78.automation.robot;

/**
 * The geometry of every robot arm: which boxes, in which joint frame, in which colour. Pure data and maths, so the renderer, the unit tests
 * (no box floats in the air in any pose) and the preview / asset generator all read the same table. Units are 1/16 block of the medium arm
 * (the renderer scales by {@link RobotModel#scale}); the chain is the one of {@link RobotKinematics}: rotY(yaw), translate(SH), rotZ(q1),
 * translate(L1), rotZ(q2), translate(L2), rotX(q3), rotZ(q4), rotX(q5). The fixed base is a block model (see tools/gen_robots.py), the arm
 * starts at {@link RobotModel#baseTop}. White body, blue-grey joints and motors, one accent colour per family; every motor, gland and cable
 * clamp sinks into what carries it, nothing hangs in the air (RobotPartsTest).
 */
public final class RobotParts {
    private RobotParts() {}

    /** Colours: indexes into the 4 x 4 swatch texture of a family (textures/entity/robot*.png). */
    public static final int BODY = 0, BODY_DARK = 1, JOINT = 2, JOINT_DARK = 3, ACCENT = 4, STEEL = 5, PAD = 6, CABLE = 7;

    public static final float SH = RobotKinematics.SH, L1 = RobotKinematics.L1, L2 = RobotKinematics.L2, L3 = 5f, TOOL = 12f, GRIP = RobotKinematics.GRIP;
    public static final float JAW_OPEN = 4.2f, JAW_CLOSED = 1.7f;

    /** What draws the boxes: the pose stack of the renderer, or plain matrices in the tests and the asset generator. */
    public interface Sink {
        void push();
        void pop();
        void tr(float x, float y, float z);
        void rx(float a);
        void ry(float a);
        void rz(float a);
        /** A box in the current frame; name is only for tests ("cable", "motor"...). */
        void box(float x0, float y0, float z0, float x1, float y1, float z1, int swatch, String name);
        /** The tool frame, x along the tool: where a held item is drawn. */
        void held(float x);
    }

    /** Emits the whole arm (not the block base) for the joints q (yaw, shoulder, elbow, forearm roll, wrist pitch, tool roll) and the jaw half gap. */
    public static void build(Sink s, RobotModel m, float[] q, float jaw) {
        final float t = m.thick, yb = m.baseTop / m.scale;
        final boolean cobot = m.family == RobotModel.Family.COBOT;
        final float shy = SH, r2 = 7 * t;
        s.push();
        s.ry(q[RobotKinematics.YAW]);
        // ---- J1 turret: dark ring, accent band, body column, shoulder yoke
        s.box(-5.5f * t, yb, -5.5f * t, 5.5f * t, yb + 1, 5.5f * t, JOINT_DARK, "ring");
        s.box(-5.3f * t, yb + 1, -5.3f * t, 5.3f * t, yb + 2.5f, 5.3f * t, ACCENT, "j1band");
        float topCol = shy - r2 + 1;
        s.box(-5 * t, yb + 2.5f, -5 * t, 5 * t, topCol, 5 * t, BODY, "column");
        s.box(-5 * t, yb + 2.5f, -5 * t, -4 * t, topCol, 5 * t, BODY_DARK, "column");
        s.box(-5 * t, shy - r2, -7 * t, 6 * t, shy + r2, 7 * t, BODY, "yoke");
        s.box(-5 * t, shy - r2, -7 * t, -4 * t, shy + r2, 7 * t, BODY_DARK, "yoke");
        float cap = cobot ? 5.5f : 5f;
        for (int sg = 1; sg >= -1; sg -= 2) {          // J2 caps with an axis hub
            float z0 = sg > 0 ? 7 : -8.2f, z1 = sg > 0 ? 8.2f : -7;
            s.box(-cap * t, shy - cap * t, z0 * t, cap * t, shy + cap * t, z1 * t, cobot ? JOINT : JOINT_DARK, "j2cap");
            s.box(-1.5f * t, shy - 1.5f * t, (sg > 0 ? z1 : z0 - 0.4f) * t, 1.5f * t, shy + 1.5f * t, (sg > 0 ? z1 + 0.4f : z0) * t, cobot ? ACCENT : STEEL, "j2hub");
        }
        if (!cobot) {          // the J2 motor: a cover across the back of the yoke, between the cheeks, no one sided cube
            s.box(-9 * t, shy - 4.5f * t, -5 * t, -4 * t, shy + 4.5f * t, 5 * t, JOINT, "motor");
            s.box(-9.8f * t, shy - 2.5f * t, -2.5f * t, -9 * t, shy + 2.5f * t, 2.5f * t, JOINT_DARK, "motorcap");
        }
        // badge on the -z side of the yoke (the N and X of the Nordlogix mark, blue-grey on white)
        float[][] bar = {{-4, -3}, {-1.5f, -0.5f}, {1, 2}};
        for (float[] b : bar) s.box(b[0] * t, shy - 2.5f * t, -7.4f * t, b[1] * t, shy + 2.5f * t, -7f * t, JOINT_DARK, "badge");
        s.box(-3 * t, shy - 0.5f * t, -7.4f * t, -1 * t, shy + 0.5f * t, -7f * t, JOINT_DARK, "badge");

        // ---- upper arm
        s.push();
        s.tr(0, shy, 0);
        s.rz(q[RobotKinematics.SHOULDER]);
        final float t1 = 5;
        a(s, t, -6, -6, -t1 - 1, 6, 6, t1 + 1, BODY, "hub");
        a(s, t, 0, -t1, -t1, L1, t1, t1, BODY, "upper");
        a(s, t, 0, -t1, -t1, L1, -t1 + 1, t1, BODY_DARK, "upper");
        a(s, t, 2, t1, -t1 + 1, L1 - 2, t1 + 1, t1 - 1, BODY, "upper");
        for (float x : new float[]{4, 13, 22}) a(s, t, x, t1 - 2f, -1, x + 1.5f, t1 + 2, 1, JOINT, "clamp");
        a(s, t, 3, t1 + 2, -1, L1 - 3, t1 + 4, 1, CABLE, "cable_upper");
        a(s, t, 1.5f, t1 - 2, -1.6f, 5, t1 + 4.5f, 1.6f, JOINT, "gland");
        a(s, t, L1 - 3, t1 - 2, -1.6f, L1 + 1.5f, t1 + 4.5f, 1.6f, JOINT, "gland");

        // ---- elbow and forearm
        s.tr(L1, 0, 0);
        s.rz(q[RobotKinematics.ELBOW]);
        final float t2 = 4;
        a(s, t, -6, -6, -t2 - 1.5f, 6, 6, t2 + 1.5f, BODY, "elbow");
        for (int sg = 1; sg >= -1; sg -= 2) {
            float z0 = sg > 0 ? t2 + 1.5f : -t2 - 2.7f, z1 = sg > 0 ? t2 + 2.7f : -t2 - 1.5f;
            float c3 = cobot ? 5f : 4.5f;
            a(s, t, -c3, -c3, z0, c3, c3, z1, cobot ? JOINT : JOINT_DARK, "j3cap");
            a(s, t, -1.5f, -1.5f, sg > 0 ? z1 : z0 - 0.4f, 1.5f, 1.5f, sg > 0 ? z1 + 0.4f : z0, cobot ? ACCENT : STEEL, "j3hub");
        }
        a(s, t, -13, -3, -t2, -4, 3, t2, JOINT, "motor");                  // J4 motor, also the forearm counterweight
        a(s, t, -6, -3.5f, -t2 - 0.5f, -3, 3.5f, t2 + 0.5f, JOINT_DARK, "collar");
        a(s, t, 2, -t2, -t2, L2 - 9, t2, t2, BODY, "forearm");
        a(s, t, 2, -t2, -t2, L2 - 9, -t2 + 1, t2, BODY_DARK, "forearm");
        a(s, t, L2 - 9, -t2 - 0.5f, -t2 - 0.5f, L2 - 8, t2 + 0.5f, t2 + 0.5f, ACCENT, "j4band");
        a(s, t, L2 - 8, -t2 - 0.5f, -t2 - 0.5f, L2 - 0.5f, t2 + 0.5f, t2 + 0.5f, JOINT, "sleeve");
        a(s, t, 0, t2 + 1, -1, L2 - 10, t2 + 3, 1, CABLE, "cable_forearm");
        for (float x : new float[]{4, 12}) a(s, t, x, t2 - 2f, -1, x + 1.5f, t2 + 1, 1, JOINT, "clamp");

        // ---- wrist: J4 roll, J5 fork, J6 tool roll
        s.tr(L2, 0, 0);
        s.rx(q[RobotKinematics.FOREARM_ROLL]);
        a(s, t, -4, -3.5f, -3.5f, 1, 3.5f, 3.5f, BODY, "roll");
        for (int sg = 1; sg >= -1; sg -= 2) {
            float z0 = sg > 0 ? 3.5f : -5, z1 = sg > 0 ? 5 : -3.5f;
            a(s, t, -3, -4.5f, z0, 3, 4.5f, z1, JOINT_DARK, "cheek");
            a(s, t, -1, -1, sg > 0 ? z1 : z0 - 0.4f, 1, 1, sg > 0 ? z1 + 0.4f : z0, STEEL, "j5hub");
        }
        s.rz(q[RobotKinematics.WRIST_PITCH]);
        a(s, t, 0, -3, -3, L3, 3, 3, BODY, "link");
        a(s, t, 0.5f, 1f, -2, 4, 5.5f, 2, JOINT, "motor");               // J6 motor
        s.rx(q[RobotKinematics.TOOL_ROLL]);
        a(s, t, L3, -4.5f, -4.5f, L3 + 1.5f, 4.5f, 4.5f, STEEL, "flange");
        a(s, t, L3 + 1.5f, -4.2f, -4.2f, L3 + 2.4f, 4.2f, 4.2f, ACCENT, "lockring");    // tool changer: locking ring
        a(s, t, L3 + 2.4f, -3.8f, -3.8f, L3 + 4.2f, 3.8f, 3.8f, JOINT_DARK, "toolplate");
        a(s, t, L3 + 4.2f, -3, -4, TOOL, 3, 4, BODY_DARK, "gripper");
        a(s, t, L3 + 4.2f, 3, -4, TOOL, 3.8f, 4, ACCENT, "gripper");
        for (int sg = 1; sg >= -1; sg -= 2) {
            float a0 = sg > 0 ? jaw : -jaw - 2, a1 = sg > 0 ? jaw + 2 : -jaw;
            a(s, t, TOOL, -3, a0, GRIP, 3, a1, STEEL, "finger");
            float p0 = sg > 0 ? jaw - 0.5f : -jaw, p1 = sg > 0 ? jaw : -jaw + 0.5f;
            a(s, t, GRIP - 3, -3, p0, GRIP, 3, p1, PAD, "pad");
        }
        s.held(GRIP - 3.5f);
        s.pop();          // upper arm frame
        s.pop();          // turret (yaw) frame: push and pop must balance, the renderer's pose stack must be empty again
    }

    /** A box in an arm frame: x along the arm as is, the two other sizes (y, z) times the thickness factor of the model. */
    private static void a(Sink s, float t, float x0, float y0, float z0, float x1, float y1, float z1, int sw, String name) {
        s.box(x0, y0 * t, z0 * t, x1, y1 * t, z1 * t, sw, name);
    }

    /** The joints of the compact pose drawn by the item models: upper arm up, forearm forward, tool down. */
    public static float[] itemPose() {
        return new float[]{0, (float) (Math.PI / 2), (float) (-Math.PI / 2), 0, (float) (-Math.PI / 2), 0};
    }
}
