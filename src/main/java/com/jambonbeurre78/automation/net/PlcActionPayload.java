package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.Templates;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** An edit or command from the cabinet screen (client to server), checked and applied on the server. */
public record PlcActionPayload(BlockPos pos, int action, int rung, int index, int value) implements CustomPacketPayload {
    public static final int CONTACT = 0, OUTPUT = 1, PRESET = 2, RUN = 3, TEMPLATE = 4, CLEAR = 5, OPEN_RACK = 6, OPEN_PROGRAM = 7, DRIVE = 8;
    public static final Type<PlcActionPayload> TYPE = new Type<>(Automation.id("plc_action"));
    public static final StreamCodec<ByteBuf, PlcActionPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlcActionPayload::pos, ByteBufCodecs.VAR_INT, PlcActionPayload::action,
            ByteBufCodecs.VAR_INT, PlcActionPayload::rung, ByteBufCodecs.VAR_INT, PlcActionPayload::index,
            ByteBufCodecs.VAR_INT, PlcActionPayload::value, PlcActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PlcActionPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var player = ctx.player();
            var level = player.level();
            if (player.distanceToSqr(m.pos.getX() + 0.5, m.pos.getY() + 0.5, m.pos.getZ() + 0.5) > 100) return;
            if (!level.hasChunkAt(m.pos) || !(level.getBlockEntity(m.pos) instanceof SectionBlockEntity be) || !be.isHead()) return;
            if (player instanceof net.minecraft.server.level.ServerPlayer sp
                    && !com.jambonbeurre78.automation.security.PlcAccess.rate(sp, "plc_action", com.jambonbeurre78.automation.Config.maxActionsPerSecond(), 20)) return;
            // looking (opening the screens) is for everybody; every other action commands the PLC
            if (m.action != OPEN_RACK && m.action != OPEN_PROGRAM && !com.jambonbeurre78.automation.security.PlcAccess.check(be, player)) return;
            Plc p = be.plc;
            boolean rungOk = m.rung >= 0 && m.rung < p.rungs;
            switch (m.action) {
                case CONTACT -> {
                    int k = Plc.kind(m.value), op = Plc.op(m.value);
                    if (!rungOk || m.index < 0 || m.index >= 2 * p.cols || k > Plc.NEG || (k != Plc.EMPTY && !Operand.valid(op))) return;
                    p.contacts[m.rung][m.index] = k == Plc.EMPTY ? 0 : m.value;
                }
                case OUTPUT -> {
                    int t = Plc.kind(m.value), op = Plc.op(m.value);
                    if (!rungOk || t > Plc.CRES && t != Plc.TP && t != Plc.CTD || !Operand.valid(op)) return;
                    p.outType[m.rung] = t;
                    p.outOp[m.rung] = op;
                }
                case PRESET -> {
                    if (!rungOk) return;
                    p.preset[m.rung] = Math.max(0, Math.min(m.value, Plc.MAX_PT));
                }
                case RUN -> {
                    // value: 0 STOP, 1 RUN (warm restart), 2 RUN cold
                    if (m.value != 0 && be.hardware().ok()) p.start(m.value == 2);
                    else p.stop();
                    level.playSound(null, m.pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.6f, m.value != 0 ? 1.2f : 0.9f);
                }
                case TEMPLATE -> {
                    if (m.value < 0 || m.value >= Templates.KEYS.length) return;
                    Templates.load(p, m.value);
                }
                case CLEAR -> p.clearProgram();
                case OPEN_RACK -> { be.openRack(player); return; }
                case OPEN_PROGRAM -> { be.openProgram(player); return; }
                case DRIVE -> {
                    var hw = be.hardware();
                    if (m.rung < 0 || m.rung >= hw.drives.size() || m.index < 0 || m.index > Hardware.RAMP) return;
                    var rack = be.rack();
                    Hardware.setDriveParam(rack.get(hw.drives.get(m.rung)), m.index, m.value);
                    for (var s : be.sectionEntities()) s.setChanged();
                    be.sync();
                    return;
                }
                default -> { return; }
            }
            be.programChanged();
        });
    }
}
