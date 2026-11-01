package com.jambonbeurre78.automation.drive;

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
 * From a drive's config page in NX Studio: its parameters (kind 0), or a keypad command from the page (run / stop, reverse,
 * fault reset, preset, speed). Allowed next to the drive, or from a laptop on the same ME network.
 */
public record DrivePayload(BlockPos pos, int kind, int a, CompoundTag cfg) implements CustomPacketPayload {
    public static final Type<DrivePayload> TYPE = new Type<>(Automation.id("drive_config"));
    public static final StreamCodec<ByteBuf, DrivePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DrivePayload::pos, ByteBufCodecs.VAR_INT, DrivePayload::kind, ByteBufCodecs.VAR_INT, DrivePayload::a,
            ByteBufCodecs.COMPOUND_TAG, DrivePayload::cfg, DrivePayload::new);

    public static final int CONFIG = 0, KEY_RUN = 1, KEY_REVERSE = 2, KEY_RESET = 3, KEY_PRESET = 4, KEY_RPM = 5,
            KEY_MOVE = 6, KEY_MOVE_REL = 7, KEY_HOME = 8, KEY_STOP = 9, KEY_VELOCITY = 10;

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static boolean allowed(ServerPlayer player, DriveBlockEntity d) {
        BlockPos p = d.getBlockPos();
        if (player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 12 * 12) return true;
        return player.containerMenu instanceof LaptopMenu lm && player.level().getBlockEntity(lm.pos) instanceof LaptopBlockEntity lap
                && lap.grid() != null && lap.grid() == d.grid();
    }

    public static void apply(DriveBlockEntity d, int kind, int a, CompoundTag cfg) {
        switch (kind) {
            case CONFIG -> d.setConfig(cfg);
            case KEY_RUN -> d.keyRun = a != 0;
            case KEY_REVERSE -> d.keyReverse = a != 0;
            case KEY_RESET -> d.keyReset();
            case KEY_PRESET -> d.keyPreset(a);
            case KEY_RPM -> d.keyRpm(a);
            case KEY_MOVE -> d.keyMove(ServoLogic.CMD_ABSOLUTE, a);
            case KEY_MOVE_REL -> d.keyMove(ServoLogic.CMD_RELATIVE, a);
            case KEY_HOME -> d.keyMove(ServoLogic.CMD_HOME, 0);
            case KEY_STOP -> d.keyMove(ServoLogic.CMD_STOP, 0);
            case KEY_VELOCITY -> d.keyMove(ServoLogic.CMD_VELOCITY, a);
            default -> { }
        }
    }

    public static void handle(DrivePayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof DriveBlockEntity be)) return;
            if (!com.jambonbeurre78.automation.security.PlcAccess.rate(player, "drive_config", com.jambonbeurre78.automation.Config.maxActionsPerSecond(), 20)) return;
            if (!allowed(player, be)) return;
            apply(be, m.kind, m.a, m.cfg);
        });
    }
}
