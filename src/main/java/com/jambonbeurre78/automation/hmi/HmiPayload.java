package com.jambonbeurre78.automation.hmi;

import com.jambonbeurre78.automation.Automation;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A push button on a HMI panel or the SCADA view: sets a named M bit of a PLC. pos = the panel or the laptop. */
public record HmiPayload(BlockPos pos, int plc, int op, boolean on) implements CustomPacketPayload {
    public static final Type<HmiPayload> TYPE = new Type<>(Automation.id("hmi_press"));
    public static final StreamCodec<ByteBuf, HmiPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, HmiPayload::pos, ByteBufCodecs.VAR_INT, HmiPayload::plc, ByteBufCodecs.VAR_INT, HmiPayload::op,
            ByteBufCodecs.BOOL, HmiPayload::on, HmiPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(HmiPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (player.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 64 || !level.hasChunkAt(m.pos)) return;
            var be = level.getBlockEntity(m.pos);
            if (be instanceof com.jambonbeurre78.automation.grid.GridBlockEntity g && g.grid() != null)
                com.jambonbeurre78.automation.scada.PlantData.press(g.grid(), m.plc, m.op, m.on);
        });
    }
}
