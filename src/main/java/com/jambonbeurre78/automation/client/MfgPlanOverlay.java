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

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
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
