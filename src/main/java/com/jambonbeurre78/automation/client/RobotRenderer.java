package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.robot.RobotKinematics;
import com.jambonbeurre78.automation.robot.RobotModel;
import com.jambonbeurre78.automation.robot.RobotParts;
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
 * Draws the robot arms: the boxes of {@link RobotParts} (turret, shoulder, upper arm, forearm, a three axis wrist and a two finger gripper;
 * units of 1/16 block, one flat colour per box from the 4 x 4 swatch texture of the model's family). The block entity syncs the six joint
 * angles at the start and at the end of the move (RobotKinematics solves them for the face of the taught point); each frame the joints are
 * interpolated with an ease in / ease out, the wrist a little after the arm, so the hand turns during the move. The jaws ease open or closed
 * with the item held. A small joint array per frame and robot, nothing else is allocated.
 */
public class RobotRenderer implements BlockEntityRenderer<RobotBlockEntity> {
    private static final ResourceLocation[] TEX = new ResourceLocation[RobotModel.Family.values().length];

    static {
        for (var f : RobotModel.Family.values()) TEX[f.ordinal()] = Automation.id("textures/entity/" + f.texture + ".png");
    }

    public RobotRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(RobotBlockEntity be) {
        var q = be.getBlockPos();
        float sc = be.model().scale;
        int r = (int) Math.ceil((RobotKinematics.L1 + RobotKinematics.L2 + RobotKinematics.GRIP) * sc / 16f) + 1;
        int top = (int) Math.ceil((RobotKinematics.SH + RobotKinematics.L1 + RobotKinematics.L2 + RobotKinematics.GRIP) * sc / 16f) + 1;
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
        float[] q = new float[RobotKinematics.JOINTS];   // (one small array per frame and robot: the joints of this frame)
        q[0] = f[0] + RobotKinematics.wrap(to[0] - f[0]) * e;
        q[1] = f[1] + (to[1] - f[1]) * e;
        q[2] = f[2] + (to[2] - f[2]) * e;
        q[3] = f[3] + RobotKinematics.wrap(to[3] - f[3]) * ew;
        q[4] = f[4] + (to[4] - f[4]) * ew;
        q[5] = f[5] + RobotKinematics.wrap(to[5] - f[5]) * ew;
        RobotModel model = be.model();
        ItemStack held = be.held();
        // jaws: ease towards open (empty) or closed on the item (held), about 4 ticks for the whole stroke
        float jawTo = held.isEmpty() ? RobotParts.JAW_OPEN : RobotParts.JAW_CLOSED;
        if (be.jaw < 0f) be.jaw = jawTo;
        float dt = Math.max(0f, Math.min(5f, now - be.jawTime));
        be.jawTime = now;
        float step = dt * (RobotParts.JAW_OPEN - RobotParts.JAW_CLOSED) / 4f;
        be.jaw = be.jaw < jawTo ? Math.min(jawTo, be.jaw + step) : Math.max(jawTo, be.jaw - step);

        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEX[model.family.ordinal()]));
        ps.pushPose();
        ps.translate(0.5, 0, 0.5);
        float scale = model.scale;
        ps.scale(scale / 16f, scale / 16f, scale / 16f);
        RobotParts.build(new Draw(ps, vc, buf, light, overlay, held, be), model, q, be.jaw);
        ps.popPose();
    }

    /** The parts table drawn with the pose stack. */
    private record Draw(PoseStack ps, VertexConsumer vc, MultiBufferSource buf, int light, int overlay, ItemStack held, RobotBlockEntity be) implements RobotParts.Sink {
        @Override public void push() { ps.pushPose(); }
        @Override public void pop() { ps.popPose(); }
        @Override public void tr(float x, float y, float z) { ps.translate(x, y, z); }
        @Override public void rx(float a) { rotX(ps, a); }
        @Override public void ry(float a) { rotY(ps, a); }
        @Override public void rz(float a) { rotZ(ps, a); }

        @Override
        public void box(float x0, float y0, float z0, float x1, float y1, float z1, int swatch, String name) {
            RobotRenderer.box(vc, ps.last(), x0, y0, z0, x1, y1, z1, swatch, light, overlay);
        }

        @Override
        public void held(float x) {
            if (held.isEmpty()) return;
            // the item turns with the tool: its flat side between the fingers
            ps.pushPose();
            ps.translate(x, 0, 0);
            ps.scale(7f, 7f, 7f);
            Minecraft.getInstance().getItemRenderer().renderStatic(held, ItemDisplayContext.FIXED, light, overlay, ps, buf, be.getLevel(), 0);
            ps.popPose();
        }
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
