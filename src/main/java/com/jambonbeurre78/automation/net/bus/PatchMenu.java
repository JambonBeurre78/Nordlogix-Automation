package com.jambonbeurre78.automation.net.bus;

import com.jambonbeurre78.automation.Automation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The patch cabinet screen: a snapshot of the network architecture taken when it opens. */
public class PatchMenu extends AbstractContainerMenu {
    public final CompoundTag data;

    public PatchMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, buf.readNbt());
    }

    public PatchMenu(int id, Inventory inv, CompoundTag data) {
        super(Automation.PATCH_MENU.get(), id);
        this.data = data == null ? new CompoundTag() : data;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return true;
    }
}
