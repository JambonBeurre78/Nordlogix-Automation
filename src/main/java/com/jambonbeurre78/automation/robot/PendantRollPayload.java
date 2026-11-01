package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.Automation;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sneak + scroll wheel with the teach pendant in hand: turn the tool roll of the points taught next (dir = +1 or -1). */
public record PendantRollPayload(int dir) implements CustomPacketPayload {
    public static final Type<PendantRollPayload> TYPE = new Type<>(Automation.id("pendant_roll"));
    public static final StreamCodec<ByteBuf, PendantRollPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PendantRollPayload::dir, PendantRollPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(PendantRollPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player) || !player.isShiftKeyDown() || m.dir == 0) return;
            ItemStack s = player.getMainHandItem().getItem() instanceof TeachPendantItem ? player.getMainHandItem()
                    : player.getOffhandItem().getItem() instanceof TeachPendantItem ? player.getOffhandItem() : ItemStack.EMPTY;
            if (s.isEmpty()) return;
            int r = TeachPendantItem.turnRoll(s, m.dir);
            player.displayClientMessage(Component.translatable("message.mcautomation.pendant.roll", r), true);
        });
    }
}
