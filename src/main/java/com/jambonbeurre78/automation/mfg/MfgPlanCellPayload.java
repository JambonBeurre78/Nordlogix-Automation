package com.jambonbeurre78.automation.mfg;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * A cell of the plan turned into a casing or a hatch in the plan screen (client to server): stored on the plan the player holds. {@code kind} is the
 * code character of {@link MfgPlan.Kind} (0 = back to the default hatch layout). The server checks the cell and the kind.
 */
public record MfgPlanCellPayload(String machine, int cell, int kind) implements CustomPacketPayload {
    public static final Type<MfgPlanCellPayload> TYPE = new Type<>(Automation.id("mfg_plan_cell"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MfgPlanCellPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, MfgPlanCellPayload::machine, ByteBufCodecs.VAR_INT, MfgPlanCellPayload::cell,
            ByteBufCodecs.VAR_INT, MfgPlanCellPayload::kind, MfgPlanCellPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }

    /** Applies the change to a plan stack; false when refused. Used by the server and mirrored by the client screen. */
    public static boolean apply(ItemStack s, MfgPlanCellPayload m) {
        if (!(s.getItem() instanceof MfgPlanItem) || !MfgPlanItem.machine(s).equals(m.machine)) return false;
        if (m.kind == 0) {
            MfgPlanItem.resetCells(s);
            return true;
        }
        MfgPlan.Kind k = m.kind > 0 && m.kind < 128 ? MfgPlan.Kind.ofCode((char) m.kind) : null;
        return k != null && k != MfgPlan.Kind.CONTROLLER && MfgPlanItem.setCell(s, m.cell, k);
    }

    public static void handle(MfgPlanCellPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            ItemStack s = p.getMainHandItem().getItem() instanceof MfgPlanItem ? p.getMainHandItem() : p.getOffhandItem();
            apply(s, m);
        });
    }
}
