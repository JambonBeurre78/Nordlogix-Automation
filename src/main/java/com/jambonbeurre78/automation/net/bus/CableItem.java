package com.jambonbeurre78.automation.net.bus;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** A field cable item: its colour rides in the block_state component ("Red Field Cable"). */
public class CableItem extends BlockItem {
    public CableItem(Block block, Properties p) {
        super(block, p);
    }

    public static CableColor color(ItemStack stack) {
        BlockItemStateProperties p = stack.get(DataComponents.BLOCK_STATE);
        if (p == null) return CableColor.NONE;
        CableColor c = p.get(FieldCableBlock.COLOR);
        return c == null ? CableColor.NONE : c;
    }

    public static ItemStack of(net.minecraft.world.item.Item item, CableColor c) {
        ItemStack s = new ItemStack(item);
        if (c != CableColor.NONE) s.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(FieldCableBlock.COLOR, c));
        return s;
    }

    @Override
    public Component getName(ItemStack stack) {
        CableColor c = color(stack);
        Component base = super.getName(stack);
        return c == CableColor.NONE ? base : Component.translatable("item.mcautomation.cable_colored",
                Component.translatable("color.minecraft." + c.getSerializedName()), base);
    }
}
