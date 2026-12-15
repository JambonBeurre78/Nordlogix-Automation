package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws the modules mounted in a section on its two rails, seen through the open door: slots 0..3 on the top rail,
 * 4..7 on the bottom one, left to right seen from the front. Module models are drawn at block scale.
 */
public class SectionRenderer implements BlockEntityRenderer<SectionBlockEntity> {
    public SectionRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(SectionBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        BlockState s = be.getBlockState();
        if (!(s.getBlock() instanceof CabinetSectionBlock cb)) return;
        boolean rx = cb.family() == com.jambonbeurre78.automation.cabinet.Family.REDWELL;
        // Redwell: the cards stand behind the window of the door, so they are drawn closed or open
        if (!rx && !s.getValue(CabinetSectionBlock.OPEN)) return;
        Direction f = s.getValue(CabinetSectionBlock.FACING);
        var ir = Minecraft.getInstance().getItemRenderer();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot() + 180));
        pose.translate(-0.5, 0, -0.5);
        for (int j = 0; j < SectionBlockEntity.SLOTS; j++) {
            ItemStack st = be.slots.getStackInSlot(j);
            if (st.isEmpty()) continue;
            if (rx) {
                // one row of 8 cards at 2 px; card model x 7..9 (centre 8), y 4..13; the chassis of a cabinet is in its upper half (y 18)
                float cx = 15f - 2f * j;
                float bottom = s.getBlock() instanceof com.jambonbeurre78.automation.cabinet.RedwellChassisBlock ? 2f : 18f;
                pose.pushPose();
                pose.translate((cx - 8f) / 16f, (bottom - 4f) / 16f, 0);
                pose.translate(0.5, 0.5, 0.5);
                ir.renderStatic(st, ItemDisplayContext.NONE, light, overlay, pose, buf, be.getLevel(), 0);
                pose.popPose();
                continue;
            }
            int col = j % 4, rail = j / 4;
            // model module: x 7..10 (centre 8.5), y 4..12, front at z 5; seen from the front, slot 0 is on the left (+x)
            float cx = 15f - 14f * (col + 0.5f) / 4f;
            float bottom = rail == 0 ? 19f : 7f;
            pose.pushPose();
            pose.translate((cx - 8.5f) / 16f, (bottom - 4f) / 16f, 2f / 16f);
            pose.translate(0.5, 0.5, 0.5);
            ir.renderStatic(st, ItemDisplayContext.NONE, light, overlay, pose, buf, be.getLevel(), 0);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SectionBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).expandTowards(0, 1, 0);
    }
}
