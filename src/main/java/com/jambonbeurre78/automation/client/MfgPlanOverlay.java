package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.ControllerBlock;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import com.jambonbeurre78.automation.mfg.MfgPlanItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * World hint of the machine plan: while a plan is held and a machining controller is looked at, the cells of its structure that are not
 * in place are outlined where they belong (port colours for the ports, steel for casing, red for a wrong block in the way). No ghost
 * models: boxes only, so nothing to keep in step with the block models.
 */
@EventBusSubscriber(modid = Automation.MODID, value = Dist.CLIENT)
public final class MfgPlanOverlay {
    private MfgPlanOverlay() {}

    /** What the aimed cell needs ("Ici : ...", "Mauvais bloc ! ..."), shown above the hotbar by MfgPlanKeys. */
    @javax.annotation.Nullable public static volatile net.minecraft.network.chat.Component hovered;

    private static final float GHOST_ALPHA = 0.45f;

    /** The projection: translucent ghost blocks where cells are missing, a red glass box on a wrong block, the aimed cell framed in yellow. */
    private static void hologram(RenderLevelStageEvent e, Minecraft mc, MfgPlan plan, MfgPlanItem.Anchor a) {
        MbLayout l = plan.layout;
        if (a.ctrl().distSqr(mc.player.blockPosition()) > 96 * 96) return;
        var f = a.facing();
        MfgPlan.Status[] st = plan.scan(mc.level, a.ctrl(), f);
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        var sheet = net.minecraft.client.renderer.Sheets.translucentCullBlockSheet();
        var ghost = new AlphaConsumer(buf.getBuffer(sheet), GHOST_ALPHA);
        var red = new AlphaConsumer(buf.getBuffer(sheet), 0.85f);
        var disp = mc.getBlockRenderer();
        var glass = net.minecraft.world.level.block.Blocks.RED_STAINED_GLASS.defaultBlockState();
        java.util.Map<BlockPos, net.minecraft.world.level.block.Block> ghosts = new java.util.HashMap<>(), wrong = new java.util.HashMap<>();
        AABB box = null;
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            MfgPlan.Status s = st[l.cellIndex(x, y, z)];
            BlockPos at = l.pos(a.ctrl(), f, x, y, z);
            box = box == null ? new AABB(at) : box.minmax(new AABB(at));
            if (s == MfgPlan.Status.OK) continue;
            var want = com.jambonbeurre78.automation.mfg.MfgPlanBuilder.stateOf(plan, plan.kind(x, y, z), f);
            ps.pushPose();
            if (s == MfgPlan.Status.WRONG) {
                wrong.put(at, want.getBlock());
                ps.translate(at.getX() - cam.x + 0.5, at.getY() - cam.y + 0.5, at.getZ() - cam.z + 0.5);
                ps.scale(1.01f, 1.01f, 1.01f);
                ps.translate(-0.5, -0.5, -0.5);
                disp.getModelRenderer().renderModel(ps.last(), red, glass, disp.getBlockModel(glass), 1f, 1f, 1f,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, sheet);
            } else {
                ghosts.put(at, want.getBlock());
                ps.translate(at.getX() - cam.x + 0.5, at.getY() - cam.y + 0.5, at.getZ() - cam.z + 0.5);
                ps.scale(0.998f, 0.998f, 0.998f);
                ps.translate(-0.5, -0.5, -0.5);
                disp.getModelRenderer().renderModel(ps.last(), ghost, want, disp.getBlockModel(want), 1f, 1f, 1f,
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, sheet);
            }
            ps.popPose();
        }
        buf.endBatch(sheet);
        BlockPos aimed = aimedCell(mc, ghosts.keySet(), wrong.keySet(), e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (aimed != null) {
            hovered = ghosts.containsKey(aimed)
                    ? net.minecraft.network.chat.Component.translatable("message.mcautomation.plan.here", ghosts.get(aimed).getName())
                    : net.minecraft.network.chat.Component.translatable("message.mcautomation.plan.wrong", wrong.get(aimed).getName()).withStyle(net.minecraft.ChatFormatting.RED);
        }
        var lines = buf.getBuffer(RenderType.lines());
        for (BlockPos p : wrong.keySet())
            LevelRenderer.renderLineBox(ps, lines, new AABB(p).move(-cam.x, -cam.y, -cam.z).inflate(0.004), 1f, 0.2f, 0.2f, 1f);
        if (aimed != null) LevelRenderer.renderLineBox(ps, lines, new AABB(aimed).move(-cam.x, -cam.y, -cam.z).inflate(0.01), 1f, 0.85f, 0.1f, 1f);
        if (box != null) LevelRenderer.renderLineBox(ps, lines, box.move(-cam.x, -cam.y, -cam.z).inflate(0.02), 0.85f, 0.92f, 1f, 0.8f);
        buf.endBatch(RenderType.lines());
    }

    @javax.annotation.Nullable
    private static BlockPos aimedCell(Minecraft mc, java.util.Set<BlockPos> ghosts, java.util.Set<BlockPos> wrong, float partial) {
        if (ghosts.isEmpty() && wrong.isEmpty()) return null;
        Vec3 eye = mc.player.getEyePosition(partial), look = mc.player.getViewVector(partial);
        BlockPos last = null;
        for (double t = 0; t <= 12; t += 0.05) {
            BlockPos p = BlockPos.containing(eye.add(look.scale(t)));
            if (p.equals(last)) continue;
            last = p;
            if (ghosts.contains(p) || wrong.contains(p)) return p;
            var s = mc.level.getBlockState(p);
            if (!s.isAir() && !s.canBeReplaced()) return null;
        }
        return null;
    }

    private record AlphaConsumer(com.mojang.blaze3d.vertex.VertexConsumer inner, float alpha) implements com.mojang.blaze3d.vertex.VertexConsumer {
        @Override public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) { inner.addVertex(x, y, z); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) { inner.setColor(r, g, b, (int) (a * alpha)); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) { inner.setUv(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) { inner.setUv1(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) { inner.setUv2(u, v); return this; }
        @Override public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) { inner.setNormal(x, y, z); return this; }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        hovered = null;
        if (p != null && mc.level != null) {
            var held = p.getMainHandItem().getItem() instanceof MfgPlanItem ? p.getMainHandItem() : p.getOffhandItem();
            var anc = held.getItem() instanceof MfgPlanItem ? MfgPlanItem.anchor(held) : null;
            if (anc != null) { hologram(e, mc, MfgPlan.of(MfgPlanItem.machine(held)), anc); return; }
        }
        if (p == null || mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        if (!(p.getMainHandItem().getItem() instanceof MfgPlanItem) && !(p.getOffhandItem().getItem() instanceof MfgPlanItem)) return;
        BlockPos ctrl = hit.getBlockPos();
        var state = mc.level.getBlockState(ctrl);
        if (!(state.getBlock() instanceof ControllerBlock cb)) return;
        MfgPlan plan = MfgPlan.of(cb.layout.id);
        if (plan == null) return;
        var f = state.getValue(FabBlock.FACING);
        MfgPlan.Status[] st = plan.scan(mc.level, ctrl, f);
        MbLayout l = plan.layout;
        PoseStack ps = e.getPoseStack();
        Vec3 cam = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        var vc = buf.getBuffer(RenderType.lines());
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            MfgPlan.Status s = st[l.cellIndex(x, y, z)];
            if (s == MfgPlan.Status.OK) continue;
            BlockPos at = l.pos(ctrl, f, x, y, z);
            int c = s == MfgPlan.Status.WRONG ? 0xFFD23C32 : plan.kind(x, y, z).colour;
            AABB box = new AABB(at).inflate(-0.02).move(-cam.x, -cam.y, -cam.z);
            LevelRenderer.renderLineBox(ps, vc, box, (c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, 1f);
        }
        buf.endBatch(RenderType.lines());
    }
}
