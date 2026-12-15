package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** PRINT button / build key (client to server): prints the plan held in the main or off hand. The server reads everything from the stack. */
public record MfgPlanBuildPayload() implements CustomPacketPayload {
    public static final MfgPlanBuildPayload INSTANCE = new MfgPlanBuildPayload();
    public static final Type<MfgPlanBuildPayload> TYPE = new Type<>(Automation.id("mfg_plan_build"));
    public static final StreamCodec<ByteBuf, MfgPlanBuildPayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(MfgPlanBuildPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var p = ctx.player();
            InteractionHand hand = p.getMainHandItem().getItem() instanceof MfgPlanItem ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            if (p.getItemInHand(hand).getItem() instanceof MfgPlanItem) MfgPlanBuilder.startBuild(p, hand);
        });
    }
}
