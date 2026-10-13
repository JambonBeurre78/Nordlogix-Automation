package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The engineering tool of a laptop: no slots, everything comes with the laptop's sync. */
public class LaptopMenu extends AbstractContainerMenu {
    public final BlockPos pos;

    public LaptopMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos());
    }

    public LaptopMenu(int id, Inventory inv, BlockPos pos) {
        super(Automation.LAPTOP_MENU.get(), id);
        this.pos = pos;
        if (!inv.player.level().isClientSide && inv.player.level().getBlockEntity(pos) instanceof LaptopBlockEntity be) be.viewerAdded();
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (!p.level().isClientSide && p.level().getBlockEntity(pos) instanceof LaptopBlockEntity be) be.viewerRemoved();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(pos) instanceof LaptopBlockEntity && p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 64;
    }
}
