package com.jambonbeurre78.automation.test;

import appeng.api.config.Actionable;
import appeng.api.networking.GridHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.compat.ae2.Ae2Compat;
import com.jambonbeurre78.automation.compat.ae2.MeCouplerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Loaded only when AE2 is present: an ME network (energy cell + drive with a cell) read through the coupler by a cabinet. */
final class Ae2TestBody {
    private Ae2TestBody() {}

    static void run(GameTestHelper h, java.util.function.Function<BlockPos, SectionBlockEntity> cabinet,
                    java.util.function.BiConsumer<BlockPos, ModuleKind[]> mount) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        SectionBlockEntity cab = cabinet.apply(o.east(3));
        mount.accept(o.east(3), new ModuleKind[]{ModuleKind.PSU, ModuleKind.CPU});
        level.setBlock(o, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:creative_energy_cell")).defaultBlockState(), Block.UPDATE_ALL);
        BlockPos drive = o.east();
        level.setBlock(drive, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:drive")).defaultBlockState(), Block.UPDATE_ALL);
        BlockPos cp = o.east(2);
        level.setBlock(cp, Ae2Compat.COUPLER.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        var coupler = (MeCouplerBlockEntity) level.getBlockEntity(cp);
        h.runAtTickTime(3, () -> {
            var inv = level.getCapability(Capabilities.ItemHandler.BLOCK, drive, null);
            h.assertTrue(inv != null, "drive has no inventory");
            ItemStack cell = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("ae2:item_storage_cell_1k")));
            h.assertFalse(cell.isEmpty(), "unknown cell item");
            h.assertTrue(inv.insertItem(0, cell, false).isEmpty(), "cell not inserted");
            coupler.watch(Items.COAL);
            cab.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            cab.programChanged();
            cab.plc.running = true;
        });
        h.runAtTickTime(100, () -> {
            var node = GridHelper.getNodeHost(level, cp).getGridNode(Direction.WEST);
            h.assertTrue(node != null && node.getGrid() != null, "coupler is not in a grid");
            h.assertTrue(coupler.words()[0] == 0, "stock should start at 0");
            long in = node.getGrid().getStorageService().getInventory().insert(AEItemKey.of(Items.COAL), 100, Actionable.MODULATE, IActionSource.empty());
            h.assertTrue(in == 100, "could not store coal in the ME network: " + in + " drive node online " + GridHelper.getNodeHost(level, drive).getGridNode(Direction.EAST).isOnline() + " grid nodes " + node.getGrid().size() + " slot0 " + level.getCapability(Capabilities.ItemHandler.BLOCK, drive, null).getStackInSlot(0) + " sim " + node.getGrid().getStorageService().getInventory().insert(AEItemKey.of(Items.COAL), 100, Actionable.SIMULATE, IActionSource.empty()) + " inv " + node.getGrid().getStorageService().getInventory().getDescription().getString());
        });
        h.runAtTickTime(140, () -> {
            h.assertTrue(coupler.words()[0] == 100, "coupler reads " + coupler.words()[0]);
            h.assertTrue(cab.plc.mw[8] == 100, "%MW8 = " + cab.plc.mw[8]);
            h.succeed();
        });
    }

    /** The ME bay of the refinery plant: coupler on a powered grid (energy acceptor on the V16 network), cabinet reads its words. */
    static void plantBay(GameTestHelper h, BlockPos head) {
        ServerLevel level = h.getLevel();
        BlockPos cp = head.north();
        var coupler = level.getBlockEntity(cp) instanceof MeCouplerBlockEntity c ? c : null;
        h.assertTrue(coupler != null, "no ME coupler behind the cabinet at " + cp);
        var node = GridHelper.getNodeHost(level, cp).getGridNode(Direction.NORTH);
        h.assertTrue(node != null && node.getGrid() != null && node.getGrid().size() >= 3, "coupler grid: " + (node == null ? "none" : node.getGrid()));
        h.assertTrue(node.isOnline(), "ME bay not powered by the V16 grid");
        h.assertTrue(coupler.describe().getString().contains("%MW8"), "coupler watches nothing");
    }
}
