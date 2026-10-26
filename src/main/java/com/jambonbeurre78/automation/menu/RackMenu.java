package com.jambonbeurre78.automation.menu;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * The open cabinet: the rack slots of every section (a column of 2 x 4 per section, left to right) and the player
 * inventory. Keeps the doors open.
 */
public class RackMenu extends AbstractContainerMenu {
    public static final int COL_W = 38, SLOT_X0 = 10, SLOT_Y0 = 22, INV_Y = 138;
    public final BlockPos head;
    public final int sections;
    private final int rackSlots;

    public RackMenu(int id, Inventory inv, FriendlyByteBuf buf) {
        this(id, inv, buf.readBlockPos(), dummies(buf.readVarInt()), null);
    }

    public RackMenu(int id, Inventory inv, SectionBlockEntity head) {
        this(id, inv, head.getBlockPos(), handlers(head), head);
    }

    private static List<IItemHandler> dummies(int n) {
        List<IItemHandler> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(new ItemStackHandler(SectionBlockEntity.SLOTS) {
            @Override
            public int getSlotLimit(int slot) { return 1; }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return stack.getItem() instanceof RackModuleItem; }
        });
        return l;
    }

    private static List<IItemHandler> handlers(SectionBlockEntity head) {
        List<IItemHandler> l = new ArrayList<>();
        for (SectionBlockEntity s : head.sectionEntities()) l.add(s.slots);
        return l;
    }

    private RackMenu(int id, Inventory inv, BlockPos head, List<IItemHandler> secs, SectionBlockEntity be) {
        super(Automation.RACK_MENU.get(), id);
        this.head = head;
        this.sections = secs.size();
        int x0 = (320 - sections * COL_W) / 2;
        for (int s = 0; s < secs.size(); s++)
            for (int j = 0; j < SectionBlockEntity.SLOTS; j++)
                addSlot(new SlotItemHandler(secs.get(s), j, x0 + s * COL_W + 2 + (j % 2) * 18, SLOT_Y0 + (j / 2) * 18 + (j >= 4 ? 6 : 0)) {
                    // a locked PLC keeps its hardware for its owner
                    @Override
                    public boolean mayPlace(ItemStack stack) { return open() && super.mayPlace(stack); }

                    @Override
                    public boolean mayPickup(Player p) { return open() && super.mayPickup(p); }

                    private boolean open() { return be == null || com.jambonbeurre78.automation.security.PlcAccess.mayControl(be, inv.player); }
                });
        rackSlots = slots.size();
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c + r * 9 + 9, 80 + c * 18, INV_Y + r * 18));
        for (int c = 0; c < 9; c++) addSlot(new Slot(inv, c, 80 + c * 18, INV_Y + 58));
        if (be != null) be.viewerAdded();
    }

    @Override
    public void removed(Player p) {
        super.removed(p);
        if (!p.level().isClientSide && p.level().getBlockEntity(head) instanceof SectionBlockEntity be) be.viewerRemoved();
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), copy = stack.copy();
        if (index < rackSlots) {
            if (!moveItemStackTo(stack, rackSlots, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, rackSlots, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player p) {
        return p.level().getBlockEntity(head) instanceof SectionBlockEntity
                && p.distanceToSqr(head.getX() + 0.5, head.getY() + 0.5, head.getZ() + 0.5) < 144;
    }
}
