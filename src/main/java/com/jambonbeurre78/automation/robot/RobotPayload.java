package com.jambonbeurre78.automation.robot;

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
 * From a robot's config page in NX Studio: its parameters (kind 0), or a keypad command from the page (run / stop, reset, program,
 * step). Allowed next to the robot, or from a laptop on the same ME network.
 */
public record RobotPayload(BlockPos pos, int kind, int a, CompoundTag cfg) implements CustomPacketPayload {
    public static final Type<RobotPayload> TYPE = new Type<>(Automation.id("robot_config"));
    public static final StreamCodec<ByteBuf, RobotPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RobotPayload::pos, ByteBufCodecs.VAR_INT, RobotPayload::kind, ByteBufCodecs.VAR_INT, RobotPayload::a,
            ByteBufCodecs.COMPOUND_TAG, RobotPayload::cfg, RobotPayload::new);

    public static final int CONFIG = 0, KEY_RUN = 1, KEY_RESET = 2, KEY_PROGRAM = 3, KEY_STEP = 4, KEY_HOME = 5;

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static boolean allowed(ServerPlayer player, RobotBlockEntity r) {
        BlockPos p = r.getBlockPos();
        if (player.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 12 * 12) return true;
        return player.containerMenu instanceof LaptopMenu lm && player.level().getBlockEntity(lm.pos) instanceof LaptopBlockEntity lap
                && lap.grid() != null && lap.grid() == r.grid();
    }

    public static void apply(RobotBlockEntity r, int kind, int a, CompoundTag cfg) {
        switch (kind) {
            case CONFIG -> r.setConfig(cfg);
            case KEY_RUN -> r.keyRun = a != 0;
            case KEY_RESET -> r.keyReset();
            case KEY_PROGRAM -> r.keyProgram(a);
            case KEY_STEP -> r.keyStep();
            case KEY_HOME -> r.keyHome();
            default -> { }
        }
    }

    public static void handle(RobotPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            var level = player.level();
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof RobotBlockEntity be)) return;
            if (!com.jambonbeurre78.automation.security.PlcAccess.rate(player, "robot_config", com.jambonbeurre78.automation.Config.maxActionsPerSecond(), 20)) return;
            if (!allowed(player, be)) return;
            apply(be, m.kind, m.a, m.cfg);
        });
    }
}
