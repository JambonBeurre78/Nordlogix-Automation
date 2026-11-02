package com.jambonbeurre78.automation.hmi;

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

/**
 * From the HMI editor: the screens of a panel (kind 0), a touch on a pixel of its screen from the GUI (kind 1, a = x, b = y)
 * a screen change (kind 2, a = screen) or a value typed into a set point (kind 3, a = element, cfg.V = the text). Allowed next to the panel, or from a laptop on the same ME network.
 */
public record HmiConfigPayload(BlockPos pos, int kind, int a, int b, CompoundTag cfg) implements CustomPacketPayload {
    public static final Type<HmiConfigPayload> TYPE = new Type<>(Automation.id("hmi_config"));
    public static final StreamCodec<ByteBuf, HmiConfigPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, HmiConfigPayload::pos, ByteBufCodecs.VAR_INT, HmiConfigPayload::kind, ByteBufCodecs.VAR_INT, HmiConfigPayload::a,
            ByteBufCodecs.VAR_INT, HmiConfigPayload::b, ByteBufCodecs.COMPOUND_TAG, HmiConfigPayload::cfg, HmiConfigPayload::new);

    public static final int CONFIG = 0, TOUCH = 1, SCREEN = 2, VALUE = 3;

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static boolean allowed(ServerPlayer player, HmiPanelBlockEntity panel) {
        BlockPos p = panel.getBlockPos();
        if (player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 12 * 12) return true;
        return player.containerMenu instanceof LaptopMenu lm && player.level().getBlockEntity(lm.pos) instanceof LaptopBlockEntity lap
                && lap.grid() != null && lap.grid() == panel.grid();
    }

    public static void handle(HmiConfigPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof HmiPanelBlockEntity be)) return;
            HmiPanelBlockEntity master = be.master();
            if (!allowed(player, master)) return;
            switch (m.kind) {
                case CONFIG -> master.setConfig(m.cfg);
                case TOUCH -> master.touch(player, m.a, m.b);
                case SCREEN -> master.showScreen(m.a);
                case VALUE -> master.setValue(player, m.a, m.cfg.getString("V"));
                default -> { }
            }
        });
    }
}
