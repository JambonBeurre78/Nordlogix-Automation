package com.jambonbeurre78.automation.electrotech;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** The cabinet configurator: right click a cabinet to map its faces (FE in / out, control cable, redstone) to devices inside. */
public class ConfiguratorItem extends Item {
    public ConfiguratorItem(Properties p) {
        super(p.stacksTo(1));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        var level = ctx.getLevel();
        var state = level.getBlockState(ctx.getClickedPos());
        if (!(state.getBlock() instanceof CabinetBlock)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        CabinetBlockEntity be = CabinetBlock.originEntity(level, ctx.getClickedPos(), state);
        if (be != null && ctx.getPlayer() instanceof ServerPlayer sp)
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new FaceMenu(id, inv, be.getBlockPos()), Component.translatable("electrotech.screen.faces")),
                    buf -> buf.writeBlockPos(be.getBlockPos()));
        return InteractionResult.CONSUME;
    }
}
