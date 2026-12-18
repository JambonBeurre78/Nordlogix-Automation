package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.ControllerBlock;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.FabInv;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MbPartBlock;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Modern Industrialization style layouts: formation, hatches on any plated / frame / stainless cell, the controller look driven by the running state,
 * and the old solid-box layouts that must keep working (formed machines of worlds saved before).
 */
@GameTestHolder(Automation.MODID + "_mfg")
@PrefixGameTestTemplate(false)
public final class MbStyleTests {
    private MbStyleTests() {}

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(5, 2, 2)); }

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(Automation.id(id)); }

    private static void clear(ServerLevel level, BlockPos c, MbLayout l, Direction f) {
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++)
            level.setBlock(l.pos(c, f, x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** The new layout of a machine as the plan lists it (every structure block, the default hatches, hollow cells left empty). */
    private static FabBlockEntity buildNew(ServerLevel level, String id, BlockPos c, Direction f) {
        MfgPlan plan = MfgPlan.of(id);
        MbLayout l = plan.layout;
        clear(level, c, l, f);
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            if (x == l.cx && y == l.cy && z == l.cz) continue;
            level.setBlock(l.pos(c, f, x, y, z), MfgPlan.block(l, plan.kind(x, y, z)).defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(c, Mfg.CONTROLLERS.get(id).get().defaultBlockState().setValue(FabBlock.FACING, f), Block.UPDATE_ALL);
        return (FabBlockEntity) level.getBlockEntity(c);
    }

    /** The old layout (solid box of machine casing and hatches). */
    private static FabBlockEntity buildOld(ServerLevel level, String id, BlockPos c, Direction f) {
        MbLayout l = MbLayout.LEGACY.get(id);
        clear(level, c, MbLayout.BY_ID.get(id), f);
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            if (x == l.cx && y == l.cy && z == l.cz) continue;
            var p = l.portAt(x, y, z);
            Block b = p != null ? Mfg.PORTS.get(MbLayout.hatchType(p)).get() : Mfg.CASING.get();
            level.setBlock(l.pos(c, f, x, y, z), b.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(c, Mfg.CONTROLLERS.get(id).get().defaultBlockState().setValue(FabBlock.FACING, f), Block.UPDATE_ALL);
        return (FabBlockEntity) level.getBlockEntity(c);
    }

    private static BlockPos portPos(MbLayout l, BlockPos c, Direction f, String type, String io) {
        for (var p : l.ports) if (p.type().equals(type) && (io == null || p.io().equals(io) || p.io().equals("both"))) return l.pos(c, f, p.x(), p.y(), p.z());
        throw new IllegalStateException("no port " + type + " " + io);
    }

    // ------------------------------------------------------------------ new layouts

    @GameTest(batch = "mfg_mi1", template = "empty", timeoutTicks = 100)
    public static void everyNewLayoutFormsInEveryDirectionWithItsStructureBlocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (String id : MbLayout.ORDER) {
            MbLayout l = MbLayout.BY_ID.get(id);
            int k = 0;
            for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                BlockPos c = origin(h).offset(-4 + 8 * k++, 1, 4 + 8 * n);
                var be = buildNew(level, id, c, f);
                h.assertTrue(be.tryForm() == null && be.isFormed() && !be.isLegacyShape(), id + " " + f + ": forms in the new shape");
                h.assertTrue(!level.getBlockState(c).getValue(ControllerBlock.LEGACY), id + ": controller is not legacy");
                // hollow cells stay empty, every other cell is a formed part of the new shape
                for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
                    if (x == l.cx && y == l.cy && z == l.cz) continue;
                    BlockState st = level.getBlockState(l.pos(c, f, x, y, z));
                    if (MfgPlan.base(l, l.cellIndex(x, y, z)) == MfgPlan.Kind.AIR) h.assertTrue(st.isAir(), id + ": hollow cell stays empty");
                    else h.assertTrue(st.getBlock() instanceof MbPartBlock && st.getValue(MbPartBlock.MACHINE) == MbLayout.NEW_FORMED, id + " " + f + ": part formed at " + x + y + z);
                }
            }
            n++;
        }
        h.succeed();
    }

    @GameTest(batch = "mfg_mi2", template = "empty", timeoutTicks = 100)
    public static void hollowCellsMustBeEmptyAndWrongBlocksAreNamed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 1, 4);
        MbLayout l = MbLayout.BY_ID.get("vmc");
        var be = buildNew(level, "vmc", c, Direction.NORTH);
        BlockPos room = l.pos(c, Direction.NORTH, 2, 2, 2); // the middle of the working room
        h.assertTrue(level.getBlockState(room).isAir(), "the room is hollow");
        level.setBlock(room, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var err = be.tryForm();
        h.assertTrue(err != null && !be.isFormed(), "a block in the room refuses the machine: " + err);
        level.setBlock(room, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        // a pipe casing where the glass belongs
        BlockPos glass = l.pos(c, Direction.NORTH, 1, 0, 2);
        h.assertTrue(level.getBlockState(glass).getBlock() == Mfg.STRUCT.get("glass").get(), "glass in the front window");
        level.setBlock(glass, Mfg.STRUCT.get("pipe").get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() != null, "the wrong structure block is refused");
        // an old machine casing is not a plated casing
        level.setBlock(glass, Mfg.CASING.get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() != null, "the old casing does not fit the new layout");
        level.setBlock(glass, Mfg.STRUCT.get("glass").get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "fixed: it forms");
        h.succeed();
    }

    @GameTest(batch = "mfg_mi3", template = "empty", timeoutTicks = 100)
    public static void hatchesGoOnPlatedFrameAndStainlessCellsOnly(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 1, 4);
        MbLayout l = MbLayout.BY_ID.get("turning");
        var be = buildNew(level, "turning", c, Direction.SOUTH);
        h.assertTrue(be.tryForm() == null, "forms");
        be.unform();
        // an extra input bus on a plated cell, a stainless roof cell and a frame corner: all accepted (the limit of input buses is 4)
        BlockPos plated = l.pos(c, Direction.SOUTH, 0, 1, 1), stain = l.pos(c, Direction.SOUTH, 1, 2, l.h - 1), frame = l.pos(c, Direction.SOUTH, l.w - 1, l.d - 1, 0);
        h.assertTrue(level.getBlockState(plated).getBlock() == Mfg.STRUCT.get("plated").get(), "plated test cell");
        h.assertTrue(level.getBlockState(stain).getBlock() == Mfg.STRUCT.get("stain").get(), "stainless test cell");
        h.assertTrue(level.getBlockState(frame).getBlock() == Mfg.STRUCT.get("frame").get(), "frame test cell");
        for (BlockPos p : new BlockPos[]{plated, stain, frame}) level.setBlock(p, Mfg.PORTS.get("item_in").get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "hatches on plated, stainless and frame cells form: " + be.tryForm());
        for (BlockPos p : new BlockPos[]{plated, stain, frame}) {
            var st = level.getBlockState(p);
            h.assertTrue(st.getValue(MbPartBlock.MACHINE) == MbLayout.NEW_FORMED && st.getValue(MbPartBlock.CELL) != 0, "the hatch carries the faces that look out: " + st);
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, p, null) != null, "and works as an item bus");
        }
        // the corner of the frame has three outside faces
        h.assertTrue(Integer.bitCount(level.getBlockState(frame).getValue(MbPartBlock.CELL)) >= 2, "a corner hatch shows its plate on several faces");
        be.unform();
        // not on glass, a coil, a pipe casing or a bed
        for (String key : new String[]{"glass", "pipe", "bed", "gear"}) {
            BlockPos at = null;
            for (int z = 0; z < l.h && at == null; z++) for (int y = 0; y < l.d && at == null; y++) for (int x = 0; x < l.w; x++)
                if (level.getBlockState(l.pos(c, Direction.SOUTH, x, y, z)).getBlock() == Mfg.STRUCT.get(key).get()) { at = l.pos(c, Direction.SOUTH, x, y, z); break; }
            h.assertTrue(at != null, "a " + key + " cell exists");
            BlockState keep = level.getBlockState(at);
            level.setBlock(at, Mfg.PORTS.get("item_in").get().defaultBlockState(), Block.UPDATE_ALL);
            h.assertTrue(be.tryForm() != null, "a hatch where a " + key + " belongs is refused");
            level.setBlock(at, keep, Block.UPDATE_ALL);
        }
        h.assertTrue(be.tryForm() == null, "back to the plan: forms again");
        h.succeed();
    }

    @GameTest(batch = "mfg_mi4", template = "empty", timeoutTicks = 400)
    public static void controllerLightsUpWhileTheMachineRuns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 1, 4);
        Direction f = Direction.EAST;
        MbLayout l = MbLayout.BY_ID.get("turning");
        var be = buildNew(level, "turning", c, f);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "forms");
        h.assertTrue(!level.getBlockState(c).getValue(FabBlock.RUNNING), "idle: the controller shows its off overlay");
        BlockPos fe = portPos(l, c, f, "fe", null), in = portPos(l, c, f, "item", "in"), out = portPos(l, c, f, "item", "out");
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        h.runAtTickTime(2, () -> h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, in, null).insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).isEmpty(), "iron goes in"));
        for (int t = 1; t < 150; t += 5) h.runAtTickTime(t, () -> level.getCapability(Capabilities.EnergyStorage.BLOCK, fe, null).receiveEnergy(4000, false));
        h.runAtTickTime(40, () -> h.assertTrue(level.getBlockState(c).getValue(FabBlock.RUNNING) && be.status == FabBlockEntity.ST_RUN, "running: the controller is lit (on overlay)"));
        h.runAtTickTime(140, () -> {
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, out, null).extractItem(0, 64, false).is(item("steel_shaft")), "the shaft comes out");
            h.assertTrue(!level.getBlockState(c).getValue(FabBlock.RUNNING), "done: the controller is off again");
            h.succeed();
        });
    }

    // ------------------------------------------------------------------ old layouts keep working

    @GameTest(batch = "mfg_mi5", template = "empty", timeoutTicks = 100)
    public static void machinesBuiltWithTheOldLayoutsStillForm(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (String id : MbLayout.ORDER) {
            MbLayout o = MbLayout.LEGACY.get(id);
            for (Direction f : new Direction[]{Direction.NORTH, Direction.WEST}) {
                BlockPos c = origin(h).offset(-4 + (f == Direction.NORTH ? 0 : 8), 1, 4 + 7 * n);
                var be = buildOld(level, id, c, f);
                h.assertTrue(be.tryForm() == null && be.isFormed() && be.isLegacyShape(), id + " " + f + ": the old solid box forms");
                h.assertTrue(level.getBlockState(c).getValue(ControllerBlock.LEGACY), id + ": controller keeps its old model state");
                h.assertTrue(be.parts().size() == o.cells() - 1, id + ": " + be.parts().size() + " parts");
                for (BlockPos p : be.parts()) h.assertTrue(level.getBlockState(p).getValue(MbPartBlock.MACHINE) == o.machineIndex(), id + ": old cell state at " + p);
                // an old machine breaks and forms again like before
                level.destroyBlock(be.parts().get(0), false);
                h.assertTrue(!be.isFormed(), id + ": breaking a part breaks the machine");
            }
            n++;
        }
        h.succeed();
    }

    @GameTest(batch = "mfg_mi6", template = "empty", timeoutTicks = 400)
    public static void anOldMachineStillMakesParts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 1, 4);
        Direction f = Direction.EAST;
        MbLayout l = MbLayout.LEGACY.get("turning");
        var be = buildOld(level, "turning", c, f);
        h.assertTrue(be.tryForm() == null && be.isLegacyShape(), "the old turning centre forms");
        BlockPos fe = portPos(l, c, f, "fe", null), in = portPos(l, c, f, "item", "in"), out = portPos(l, c, f, "item", "out");
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        h.runAtTickTime(2, () -> h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, in, null).insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).isEmpty(), "iron goes in through the old port"));
        for (int t = 1; t < 150; t += 5) h.runAtTickTime(t, () -> level.getCapability(Capabilities.EnergyStorage.BLOCK, fe, null).receiveEnergy(4000, false));
        h.runAtTickTime(40, () -> h.assertTrue(be.status == FabBlockEntity.ST_RUN && level.getBlockState(c).getValue(FabBlock.RUNNING), "running"));
        h.runAtTickTime(140, () -> {
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, out, null).extractItem(0, 64, false).is(item("steel_shaft")), "the shaft comes out of the old port");
            h.succeed();
        });
    }

    @GameTest(batch = "mfg_mi7", template = "empty", timeoutTicks = 100)
    public static void aWorldSavedBeforeTheNewLayoutsKeepsItsOldMachines(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 1, 4);
        var be = buildOld(level, "vmc", c, Direction.NORTH);
        h.assertTrue(be.tryForm() == null, "forms");
        // a controller saved by the previous version: formed, a list of parts, no shape recorded
        var tag = be.saveWithoutMetadata(level.registryAccess());
        tag.remove("OldShape");
        // the block state of that version has no "legacy" property yet: it reads as false
        level.setBlock(c, level.getBlockState(c).setValue(ControllerBlock.LEGACY, false), Block.UPDATE_ALL);
        var again = (FabBlockEntity) level.getBlockEntity(c);
        again.loadWithComponents(tag, level.registryAccess());
        h.assertTrue(again.isFormed() && again.isLegacyShape() && again.shape().legacy, "a formed machine without a recorded shape is an old one");
        h.runAtTickTime(5, () -> {
            h.assertTrue(level.getBlockState(c).getValue(ControllerBlock.LEGACY), "the controller state is repaired and shows the old model again");
            h.assertTrue(((FabBlockEntity) level.getBlockEntity(c)).isFormed(), "still formed");
            h.succeed();
        });
    }

    @GameTest(batch = "mfg_mi8", template = "empty", timeoutTicks = 100)
    public static void oldBlockIdsAndRecipesStillExist(GameTestHelper h) {
        for (String id : new String[]{"machine_casing", "machine_port_fe", "machine_port_item", "machine_port_fluid", "machine_port_net", "machine_hatch_item_in", "machine_hatch_item_out",
                "machine_hatch_fluid_in", "machine_hatch_fluid_out", "vmc_controller", "turning_controller", "laser_controller", "fdm_controller", "sls_controller", "brake_controller", "wire_controller", "inject_controller"})
            h.assertTrue(BuiltInRegistries.BLOCK.containsKey(Automation.id(id)), id + " still registered");
        var recipes = h.getLevel().getRecipeManager();
        for (String id : new String[]{"machine_casing", "machine_port_fe", "machine_hatch_item_in", "vmc_controller"})
            h.assertTrue(recipes.byKey(Automation.id(id)).isPresent(), "recipe " + id + " still there");
        for (String key : Mfg.STRUCT_KEYS) h.assertTrue(recipes.byKey(Automation.id(Mfg.structBlockId(key))).isPresent(), "recipe of " + key);
        // the hatches are made from either casing (item tag mcautomation:machine_casings)
        var hatch = recipes.byKey(Automation.id("machine_port_fe")).orElseThrow().value();
        h.assertTrue(hatch.getIngredients().get(0).test(new ItemStack(Mfg.CASING_ITEM.get())) && hatch.getIngredients().get(0).test(new ItemStack(Mfg.STRUCT_ITEMS.get("plated").get())),
                "a hatch takes the old casing or the plated casing");
        h.succeed();
    }
}
