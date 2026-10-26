package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.Automation;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A whole project (project.json text) sent from the player's own programs folder (client) to the laptop. */
public record LaptopProjectPayload(BlockPos pos, String json) implements CustomPacketPayload {
    public static final Type<LaptopProjectPayload> TYPE = new Type<>(Automation.id("laptop_project"));
    public static final int MAX = 400_000;
    public static final StreamCodec<ByteBuf, LaptopProjectPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, LaptopProjectPayload::pos, ByteBufCodecs.stringUtf8(MAX), LaptopProjectPayload::json, LaptopProjectPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(LaptopProjectPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (player.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64) return;
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof LaptopBlockEntity be)) return;
            if (m.json.length() > com.jambonbeurre78.automation.Config.maxProjectChars()) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mcautomation.too_big"), true);
                return;
            }
            if (!com.jambonbeurre78.automation.security.PlcAccess.rate(player, "laptop_project", 1, Math.max(1, com.jambonbeurre78.automation.Config.cooldown()))) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mcautomation.too_fast"), true);
                return;
            }
            be.loadProjectText(m.json);
        });
    }
}
