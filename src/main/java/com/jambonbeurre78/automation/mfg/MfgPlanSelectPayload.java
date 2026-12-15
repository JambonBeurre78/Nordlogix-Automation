package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The machine chosen in the plan screen: stored on the plan the player holds (main hand first). The server checks the id. */
public record MfgPlanSelectPayload(String machine) implements CustomPacketPayload {
    public static final Type<MfgPlanSelectPayload> TYPE = new Type<>(Automation.id("mfg_plan_select"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MfgPlanSelectPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, MfgPlanSelectPayload::machine, MfgPlanSelectPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(MfgPlanSelectPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer p) MfgPlanItem.select(p, m.machine);
        });
    }
}
