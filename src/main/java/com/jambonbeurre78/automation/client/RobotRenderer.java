package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.robot.RobotKinematics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the robot arm: turret, shoulder, upper arm, forearm, a three axis wrist (forearm roll, wrist pitch, tool roll) and a two finger
 * gripper, all boxes (units of 1/16 block, colours from a 4 x 4 swatch texture) following the medium robot of tools/preview/robots.py.
 * The block entity syncs the six joint angles at the start and at the end of the move (RobotKinematics solves them for the face of the
 * taught point); each frame the joints are interpolated with an ease in / ease out, the wrist a little after the arm, so the hand turns
 * during the move. The jaws ease open or closed with the item held. No allocation beyond the pose stack.
 */
public class RobotRenderer implements BlockEntityRenderer<RobotBlockEntity> {
    private static final ResourceLocation TEX = Automation.id("textures/entity/robot.png");
    private static final int IND = 0, INDD = 1, INDL = 2, STEEL = 3, DARK = 4, MOTOR = 5, CABLE = 6, CHROME = 7, WHITE = 8, BLACK = 9;
    // link lengths and sizes in 1/16 block
    private static final float SH = RobotKinematics.SH, L1 = RobotKinematics.L1, L2 = RobotKinematics.L2, L3 = 5f, TOOL = 12f, FINGER = 7f, GRIP = TOOL + FINGER;
    private static final float JAW_OPEN = 4.2f, JAW_CLOSED = 1.7f;
    private static final float R2 = 7f, T1 = 5f, T2 = 4f;

    public RobotRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(RobotBlockEntity be) {
        var q = be.getBlockPos();
        float sc = be.model().scale;
        int r = (int) Math.ceil((RobotKinematics.L1 + RobotKinematics.L2 + RobotKinematics.GRIP) * sc / 16f) + 1;
        int top = (int) Math.ceil((SH + L1 + L2 + RobotKinematics.GRIP) * sc / 16f) + 1;
        return new net.minecraft.world.phys.AABB(q.getX() - r, q.getY() - be.model().below - 1, q.getZ() - r, q.getX() + r + 1, q.getY() + top, q.getZ() + r + 1);
    }

    @Override
    public boolean shouldRenderOffScreen(RobotBlockEntity be) { return true; }

    @Override
    public void render(RobotBlockEntity be, float pt, PoseStack ps, MultiBufferSource buf, int light, int overlay) {
        float[] f = be.fromQ, to = be.toQ;
        float e = 1f, ew = 1f;
        float now = be.getLevel() == null ? 0f : be.getLevel().getGameTime() + pt;
        if (be.animStart >= 0 && be.animDur > 0 && be.getLevel() != null) {
            float t = (now - be.animStart) / be.animDur;
            if (t < 1f) {
                t = Math.max(0f, t);
                e = t * t * (3f - 2f * t);
                float tw = Math.max(0f, Math.min(1f, (t - 0.12f) / 0.88f));
                ew = tw * tw * (3f - 2f * tw);
            }
        }
        float yaw = f[0] + RobotKinematics.wrap(to[0] - f[0]) * e;
        float e1 = f[1] + (to[1] - f[1]) * e, q2 = f[2] + (to[2] - f[2]) * e;
        float q3 = f[3] + RobotKinematics.wrap(to[3] - f[3]) * ew, q4 = f[4] + (to[4] - f[4]) * ew, q5 = f[5] + RobotKinematics.wrap(to[5] - f[5]) * ew;
        float scale = be.model().scale;   // the large robot is the medium arm drawn 2 times bigger: the same maths in its own units
        ItemStack held = be.held();
        // jaws: ease towards open (empty) or closed on the item (held), about 4 ticks for the whole stroke
        float jawTo = held.isEmpty() ? JAW_OPEN : JAW_CLOSED;
        if (be.jaw < 0f) be.jaw = jawTo;
        float dt = Math.max(0f, Math.min(5f, now - be.jawTime));
        be.jawTime = now;
        float step = dt * (JAW_OPEN - JAW_CLOSED) / 4f;
        be.jaw = be.jaw < jawTo ? Math.min(jawTo, be.jaw + step) : Math.max(jawTo, be.jaw - step);
        float gap = be.jaw;

        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX));
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        rotY(ps, yaw);
        ps.scale(scale / 16f, scale / 16f, scale / 16f);
        PoseStack.Pose p = ps.last();
        // turret: dark ring, orange column up to the shoulder yoke
        box(vc, p, -6, 8, -6, 6, 9, 6, DARK, light, overlay);
        box(vc, p, -5, 9, -5, 5, SH - R2 + 1, 5, IND, light, overlay);
        box(vc, p, -5, 9, -5, -4, SH - R2 + 1, 5, INDD, light, overlay);
        // yoke with caps and the shoulder motor
        float w = T1 + 2;
        box(vc, p, -5, SH - R2, -w, R2 - 1, SH + R2, w, IND, light, overlay);
        box(vc, p, -5, SH - R2, -w, -4, SH + R2, w, INDD, light, overlay);
        box(vc, p, -3, SH - 3, w, 3, SH + 3, w + 1, DARK, light, overlay);
        box(vc, p, -3, SH - 3, -w - 1, 3, SH + 3, -w, DARK, light, overlay);
        box(vc, p, -12, SH - 4, w + 1, -4, SH + 4, w + 5, MOTOR, light, overlay);
        // the NX mark on the -z side of the yoke (white pixels)
        box(vc, p, -4, SH - 2.5f, -w - 0.4f, -3, SH + 2.5f, -w, WHITE, light, overlay);
        box(vc, p, -3, SH, -w - 0.4f, -2, SH + 1, -w, WHITE, light, overlay);
        box(vc, p, -2, SH - 2.5f, -w - 0.4f, -1, SH + 2.5f, -w, WHITE, light, overlay);
        box(vc, p, -0.5f, SH - 2.5f, -w - 0.4f, 0.5f, SH + 2.5f, -w, WHITE, light, overlay);
        box(vc, p, 1.5f, SH - 2.5f, -w - 0.4f, 2.5f, SH + 2.5f, -w, WHITE, light, overlay);
        box(vc, p, 0.5f, SH - 0.5f, -w - 0.4f, 1.5f, SH + 0.5f, -w, WHITE, light, overlay);
        box(vc, p, 2.5f, SH - 2.5f, -w - 0.4f, 3.5f, SH + 2.5f, -w, WHITE, light, overlay);
        // upper arm
        ps.pushPose();
        ps.translate(0, SH, 0);
        rotZ(ps, e1);
        p = ps.last();
        box(vc, p, -6, -6, -T1 - 1, 6, 6, T1 + 1, IND, light, overlay);
        box(vc, p, 0, -T1, -T1, L1, T1, T1, IND, light, overlay);
        box(vc, p, 0, -T1, -T1, L1, -T1 + 1, T1, INDD, light, overlay);
        box(vc, p, 2, T1, -T1 + 1, L1 - 2, T1 + 1, T1 - 1, INDL, light, overlay);
        box(vc, p, 2, T1 + 1, -1, L1 - 1, T1 + 3, 1, CABLE, light, overlay);
        // forearm
        ps.translate(L1, 0, 0);
        rotZ(ps, q2);
        p = ps.last();
        box(vc, p, -6, -6, -T2 - 1.5f, 6, 6, T2 + 1.5f, IND, light, overlay);
        box(vc, p, -3, -6.5f, T2 + 1.5f, 3, -0.5f, T2 + 1.5f + 3, DARK, light, overlay);
        box(vc, p, -13, -3, -T2, -6, 3, T2, MOTOR, light, overlay);
        box(vc, p, 2, -T2, -T2, L2, T2, T2, IND, light, overlay);
        box(vc, p, 2, -T2, -T2, L2, -T2 + 1, T2, INDD, light, overlay);
        box(vc, p, 2, -T2 - 1, -T2 - 1, 2 + L2 / 3f, T2 + 1, T2 + 1, INDL, light, overlay);
        box(vc, p, 2 + L2 / 3f, -T2 - 1, -T2 - 1, 3 + L2 / 3f, T2 + 1, T2 + 1, DARK, light, overlay);
        box(vc, p, 2, -T2 - 3, -1, L2 - 3, -T2 - 1, 1, CABLE, light, overlay);
        // wrist: forearm roll (the housing turns about the forearm axis), wrist pitch (knuckle), tool roll (flange and gripper)
        ps.translate(L2, 0, 0);
        rotX(ps, q3);
        p = ps.last();
        box(vc, p, -4, -3.5f, -3.5f, 1, 3.5f, 3.5f, IND, light, overlay);
        box(vc, p, -4, -3.6f, -3.6f, -2.5f, 3.6f, 3.6f, DARK, light, overlay);
        box(vc, p, -1, -2.5f, 3.5f, 3, 2.5f, 5, DARK, light, overlay);
        box(vc, p, -1, -2.5f, -5, 3, 2.5f, -3.5f, DARK, light, overlay);
        rotZ(ps, q4);
        p = ps.last();
        box(vc, p, 0, -3, -3, L3, 3, 3, IND, light, overlay);
        box(vc, p, -0.5f, -1.5f, 3, 1.5f, 1.5f, 5.2f, STEEL, light, overlay);
        box(vc, p, -0.5f, -1.5f, -5.2f, 1.5f, 1.5f, -3, STEEL, light, overlay);
        rotX(ps, q5);
        p = ps.last();
        box(vc, p, L3, -4.5f, -4.5f, L3 + 1.5f, 4.5f, 4.5f, STEEL, light, overlay);
        box(vc, p, L3 + 1.5f, -4, -4, TOOL, 4, 4, IND, light, overlay);
        box(vc, p, L3 + 1.5f, -4, -4, L3 + 2.5f, 4, 4, INDD, light, overlay);
        box(vc, p, TOOL, -3, -4, TOOL + 1.5f, 3, 4, DARK, light, overlay);
        box(vc, p, TOOL + 1.5f, -3, gap, GRIP, 3, gap + 2f, STEEL, light, overlay);
        box(vc, p, TOOL + 1.5f, -3, -gap - 2f, GRIP, 3, -gap, STEEL, light, overlay);
        box(vc, p, GRIP - 3, -3, gap - 0.5f, GRIP, 3, gap, BLACK, light, overlay);
        box(vc, p, GRIP - 3, -3, -gap, GRIP, 3, -gap + 0.5f, BLACK, light, overlay);
        box(vc, p, 3, -1, 3.5f, 5, 1, 4.5f, CHROME, light, overlay);
        if (!held.isEmpty()) {
            // the item turns with the tool: its flat side between the fingers
            ps.translate(GRIP - 3.5f, 0, 0);
            ps.scale(7f, 7f, 7f);
            Minecraft.getInstance().getItemRenderer().renderStatic(held, ItemDisplayContext.FIXED, light, overlay, ps, buf, be.getLevel(), 0);
        }
        ps.popPose();
        ps.popPose();
    }

    private static void rotY(PoseStack ps, float rad) {
        PoseStack.Pose p = ps.last();
        p.pose().rotateY(rad);
        p.normal().rotateY(rad);
    }

    private static void rotX(PoseStack ps, float rad) {
        PoseStack.Pose p = ps.last();
        p.pose().rotateX(rad);
        p.normal().rotateX(rad);
    }

    private static void rotZ(PoseStack ps, float rad) {
        PoseStack.Pose p = ps.last();
        p.pose().rotateZ(rad);
        p.normal().rotateZ(rad);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float nx, float ny, float nz, float u, float v, int light, int overlay) {
        vc.addVertex(p, x0, y0, z0).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x1, y1, z1).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x2, y2, z2).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, x3, y3, z3).setColor(-1).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }

    /** A box in the current frame, one flat colour (swatch index into the 4 x 4 texture). */
    private static void box(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int sw, int light, int overlay) {
        float u = ((sw & 3) * 4 + 2) / 16f, v = ((sw >> 2) * 4 + 2) / 16f;
        quad(vc, p, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, u, v, light, overlay);   // up
        quad(vc, p, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0, u, v, light, overlay);   // down
        quad(vc, p, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, u, v, light, overlay);   // north
        quad(vc, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, u, v, light, overlay);    // south
        quad(vc, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, u, v, light, overlay);   // west
        quad(vc, p, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, u, v, light, overlay);    // east
    }
}
