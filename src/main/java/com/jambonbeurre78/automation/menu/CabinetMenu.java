package com.jambonbeurre78.automation.menu;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The program screen of a cabinet (pos = its head section): no slots, the program and live state come with the sync. */
public class CabinetMenu extends AbstractContainerMenu {
    public final BlockPos pos;

    public CabinetMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos());
    }

    public CabinetMenu(int id, Inventory inv, BlockPos pos) {
        super(Automation.CABINET_MENU.get(), id);
        this.pos = pos;
        if (!inv.player.level().isClientSide && inv.player.level().getBlockEntity(pos) instanceof SectionBlockEntity be) be.viewerAdded();
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (!p.level().isClientSide && p.level().getBlockEntity(pos) instanceof SectionBlockEntity be) be.viewerRemoved();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(pos) instanceof SectionBlockEntity && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 144;
    }
}
