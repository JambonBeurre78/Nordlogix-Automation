package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public class FabMenu extends AbstractContainerMenu {
    public static final int DATA = 8;
    public final BlockPos pos;
    public final MachineKind kind;
    public final ContainerData data;
    private final IItemHandler inv;

    public FabMenu(int id, Inventory pinv, FriendlyByteBuf buf) {
        this(id, pinv, buf.readBlockPos());
    }

    private FabMenu(int id, Inventory pinv, BlockPos pos) {
        this(id, pinv, pos, clientKind(pinv, pos), new FabInv(clientKind(pinv, pos), pinv.player::level, () -> {}), new SimpleContainerData(DATA));
    }

    private static MachineKind clientKind(Inventory pinv, BlockPos pos) {
        return pinv.player.level().getBlockEntity(pos) instanceof FabBlockEntity be ? be.kind : MachineKind.LATHE;
    }

    public FabMenu(int id, Inventory pinv, BlockPos pos, MachineKind kind, IItemHandler inv, ContainerData data) {
        super(Mfg.MENU.get(), id);
        this.pos = pos;
        this.kind = kind;
        this.inv = inv;
        this.data = data;
        addSlot(new SlotItemHandler(inv, FabInv.IN_A, 26, 22));
        addSlot(new SlotItemHandler(inv, FabInv.IN_B, 44, 22));
        addSlot(new SlotItemHandler(inv, FabInv.TOOL, 26, 52));
        addSlot(new SlotItemHandler(inv, FabInv.KEY, 44, 52));
        addSlot(new SlotItemHandler(inv, FabInv.OUT, 138, 36) {
            @Override
            public boolean mayPlace(ItemStack s) { return false; }
        });
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) addSlot(new net.minecraft.world.inventory.Slot(pinv, c + r * 9 + 9, 8 + c * 18, 108 + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new net.minecraft.world.inventory.Slot(pinv, c, 8 + c * 18, 166));
        addDataSlots(data);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        net.minecraft.world.inventory.Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        boolean ok;
        if (index < 5) ok = moveItemStackTo(stack, 5, slots.size(), true);
        else ok = moveItemStackTo(stack, 0, 4, false);
        if (!ok) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return copy;
    }


    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(pos) instanceof FabBlockEntity && p.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) < 64;
    }
}
