package com.jambonbeurre78.automation.sensor;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.station.LaptopBlockEntity;
import com.jambonbeurre78.automation.station.LaptopMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** From a sensor's page in NX Studio: its parameters (kind 0) or a command (reset the count). Allowed next to it or from a laptop on its network. */
public record SensorPayload(BlockPos pos, int kind, int a, CompoundTag cfg) implements CustomPacketPayload {
    public static final Type<SensorPayload> TYPE = new Type<>(Automation.id("sensor_config"));
    public static final StreamCodec<ByteBuf, SensorPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SensorPayload::pos, ByteBufCodecs.VAR_INT, SensorPayload::kind, ByteBufCodecs.VAR_INT, SensorPayload::a,
            ByteBufCodecs.COMPOUND_TAG, SensorPayload::cfg, SensorPayload::new);

    public static final int CONFIG = 0, RESET_COUNT = 1;

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static boolean allowed(ServerPlayer player, SensorNode s) {
        BlockPos p = s.getBlockPos();
        if (player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 12 * 12) return true;
        return player.containerMenu instanceof LaptopMenu lm && player.level().getBlockEntity(lm.pos) instanceof LaptopBlockEntity lap
                && lap.grid() != null && lap.grid() == s.grid();
    }

    public static void apply(SensorNode s, int kind, int a, CompoundTag cfg) {
        switch (kind) {
            case CONFIG -> s.setConfig(cfg);
            case RESET_COUNT -> s.resetCount();
            default -> { }
        }
    }

    public static void handle(SensorPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof SensorNode be)) return;
            if (!com.jambonbeurre78.automation.security.PlcAccess.rate(player, "sensor_config", com.jambonbeurre78.automation.Config.maxActionsPerSecond(), 20)) return;
            if (!allowed(player, be)) return;
            apply(be, m.kind, m.a, m.cfg);
        });
    }
}
