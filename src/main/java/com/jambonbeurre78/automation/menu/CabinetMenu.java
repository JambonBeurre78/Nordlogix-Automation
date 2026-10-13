package com.jambonbeurre78.automation.menu;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The cabinet screen: no slots, the program and live state come with the block entity sync. Keeps the doors open. */
public class CabinetMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    private final Player player;

    public CabinetMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos());
    }

    public CabinetMenu(int id, Inventory inv, BlockPos pos) {
        super(Automation.CABINET_MENU.get(), id);
        this.pos = pos;
        this.player = inv.player;
        if (!player.level().isClientSide && player.level().getBlockEntity(pos) instanceof CabinetBlockEntity be) be.viewerAdded();
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (!p.level().isClientSide && p.level().getBlockEntity(pos) instanceof CabinetBlockEntity be) be.viewerRemoved();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(pos) instanceof CabinetBlockEntity && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 100;
    }
}
