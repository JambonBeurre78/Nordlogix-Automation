package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** The face configuration screen of a cabinet (no slots): the screen reads the cabinet and sends {@link FacePayload}s. */
public class FaceMenu extends AbstractContainerMenu {
    public final BlockPos pos;

    public FaceMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos());
    }

    public FaceMenu(int id, Inventory inv, BlockPos pos) {
        super(Electrotech.FACE_MENU.get(), id);
        this.pos = pos;
    }

    @Override
    public ItemStack quickMoveStack(Player p, int i) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) < 64 && p.level().getBlockEntity(pos) instanceof CabinetBlockEntity;
    }
}
