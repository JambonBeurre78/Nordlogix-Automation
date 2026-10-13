package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.compat.ae2.Ae2Compat;
import com.jambonbeurre78.automation.compat.ae2.MeCouplerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.neoforge.capabilities.Capabilities;

/** The ME bay of the refinery plant (only used when AE2 is loaded): energy acceptor on the V16 grid, a drive with a cell, the coupler. */
final class Ae2Bay {
    private Ae2Bay() {}

    /**
     * Behind the cabinet head: coupler (head against the cabinet), energy acceptor, drive. `cable` is the Mekanism cable block;
     * the V16 grid reaches the acceptor through the cells west of the bay.
     */
    static void build(Demos.Site s, Block cable, String... watched) {
        var level = s.level;
        for (int z = 0; z >= -2; z--) level.setBlock(s.at(-1, 0, z), cable.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos coupler = s.at(0, 0, -1), acceptor = s.at(0, 0, -2), drive = s.at(1, 0, -2);
        level.setBlock(coupler, Ae2Compat.COUPLER.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        level.setBlock(acceptor, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:energy_acceptor")).defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(drive, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:drive")).defaultBlockState(), Block.UPDATE_ALL);
        var inv = level.getCapability(Capabilities.ItemHandler.BLOCK, drive, null);
        if (inv != null) {
            ItemStack cell = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_4k")));
            if (!cell.isEmpty()) inv.insertItem(0, cell, false);
        }
        if (level.getBlockEntity(coupler) instanceof MeCouplerBlockEntity be)
            for (String id : watched) {
                Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
                if (it != net.minecraft.world.item.Items.AIR) be.watch(it);
            }
    }
}
