package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.Automation;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** An edit or command from the engineering tool (client to server), checked and applied by the laptop. */
public record LaptopPayload(BlockPos pos, int action, int a, int b, int c, String text) implements CustomPacketPayload {
    public static final Type<LaptopPayload> TYPE = new Type<>(Automation.id("laptop_action"));
    public static final StreamCodec<ByteBuf, LaptopPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LaptopPayload::pos, ByteBufCodecs.VAR_INT, LaptopPayload::action,
            ByteBufCodecs.VAR_INT, LaptopPayload::a, ByteBufCodecs.VAR_INT, LaptopPayload::b,
            ByteBufCodecs.VAR_INT, LaptopPayload::c, ByteBufCodecs.stringUtf8(com.jambonbeurre78.automation.plc.Plc.MAX_ST + 64), LaptopPayload::text, LaptopPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(LaptopPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (player.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64) return;
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof LaptopBlockEntity be)) return;
            if (!com.jambonbeurre78.automation.security.PlcAccess.rate(player, "laptop_action", com.jambonbeurre78.automation.Config.maxActionsPerSecond(), 20)) {
                if (m.action == LaptopBlockEntity.DOWNLOAD) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mcautomation.too_fast"), false);
                return;
            }
            if (m.text.length() > com.jambonbeurre78.automation.plc.Plc.MAX_ST + 64) return;
            be.apply(player, m.action, m.a, m.b, m.c, m.text);
        });
    }
}
