package com.jambonbeurre78.automation.electrotech;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** From the face screen to the server: map a face (mode, target device, terminal) or reset all faces (face = -1). */
public record FacePayload(BlockPos pos, int face, int mode, int comp, int term) implements CustomPacketPayload {
    public static final Type<FacePayload> TYPE = new Type<>(Electrotech.id("electrotech_face"));
    public static final StreamCodec<ByteBuf, FacePayload> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, FacePayload::pos,
            ByteBufCodecs.VAR_INT, FacePayload::face, ByteBufCodecs.VAR_INT, FacePayload::mode, ByteBufCodecs.VAR_INT, FacePayload::comp,
            ByteBufCodecs.VAR_INT, FacePayload::term, FacePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FacePayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var player = ctx.player();
            if (player.distanceToSqr(p.pos.getX() + .5, p.pos.getY() + .5, p.pos.getZ() + .5) > 64
                    || !(player.level().getBlockEntity(p.pos) instanceof CabinetBlockEntity be)) return;
            if (p.face < 0) {
                be.resetFaces();
                be.changed(true);
                return;
            }
            if (p.face > 5 || p.mode < 0 || p.mode >= FaceMode.values().length) return;
            FaceMode m = FaceMode.values()[p.mode];
            var c = be.comp(p.comp);
            int term = c == null ? 0 : Math.max(0, Math.min(p.term, c.type.terms.length - 1));
            if (p.comp != 0 && c == null) return;
            be.setFace(Face.values()[p.face], m, p.comp, m.needsTerminal() ? term : 0);
        });
    }
}
