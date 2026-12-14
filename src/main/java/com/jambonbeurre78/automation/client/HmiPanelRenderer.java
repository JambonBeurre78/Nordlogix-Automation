package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import com.jambonbeurre78.automation.hmi.HmiLayout;
import com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

/**
 * The live picture on a HMI panel's face: the master of a wall of panels draws the whole screen, inside the bezel. An empty
 * screen shows the automatic plant overview (scaled down so that it stays legible on a big wall, small on one panel).
 */
public class HmiPanelRenderer implements BlockEntityRenderer<HmiPanelBlockEntity> {
    private final ProcessView overview = new ProcessView();

    public HmiPanelRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(HmiPanelBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        HmiLayout lay = HmiLayout.of(be.getLevel(), be.getBlockPos());
        if (!lay.isMaster(be.getBlockPos())) return;
        Direction f = lay.facing();
        int w = lay.width(), h = lay.height();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot() + 180));
        pose.translate(-0.5, -0.5, -0.5);
        // model front at z = 13/16 facing -z; screen pixels: x to the viewer's right (-x), y down (-y), z towards the viewer (-z)
        pose.translate(1 - HmiLayout.BEZEL, 1 - HmiLayout.BEZEL, 13 / 16f - 0.002f);
        pose.scale(-lay.kx(), -lay.ky(), -1);
        var font = Minecraft.getInstance().font;
        // far away: a lit, blank screen only (no text, no elements: they would not be readable anyway)
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double far = 24 + 4 * Math.max(lay.cols(), lay.rows());
        if (cam.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos())) > far * far) {
            Canvas c = new Canvas.World(pose, buf, 0.0015f);
            c.clip(0, 0, w, h);
            c.fill(0, 0, w, h, HmiDraw.BG);
            c.fill(0, 0, w, HmiDraw.HEAD_H, HmiDraw.HEAD);
            c.fill(0, h - HmiDraw.FOOT_H, w, h, be.data.getList("Alarms", 8).isEmpty() ? HmiDraw.HEAD : 0xFF8A1E1E);
            pose.popPose();
            return;
        }
        if (HmiConfig.elements(be.config(), be.screen()).isEmpty()) {
            float k = Math.max(1, 300f / w);
            pose.scale(1 / k, 1 / k, 1);
            Canvas c = new Canvas.World(pose, buf, 0.0015f);
            c.clip(0, 0, Math.round(w * k), Math.round(h * k));
            overview.draw(c, font, be.data, 0, 0, Math.round(w * k), Math.round(h * k), false);
        } else {
            Canvas c = new Canvas.World(pose, buf, 0.0015f);
            c.clip(0, 0, w, h);
            HmiDraw.screen(c, font, be.config(), be.screen(), w, h, be.vals, be.fmts, be.clientTrends, be.data, be.name());
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(HmiPanelBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public AABB getRenderBoundingBox(HmiPanelBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(HmiLayout.MAX_COLS);
    }
}
