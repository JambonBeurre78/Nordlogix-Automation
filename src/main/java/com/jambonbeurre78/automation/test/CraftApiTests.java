package com.jambonbeurre78.automation.test;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.StorageCells;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.api.CraftState;
import com.jambonbeurre78.automation.api.MachiningJson;
import com.jambonbeurre78.automation.api.MachiningMachine;
import com.jambonbeurre78.automation.api.NordlogixApi;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.FabInv;
import com.jambonbeurre78.automation.mfg.MachineKind;
import com.jambonbeurre78.automation.mfg.Mfg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** The public API (api/), the NET craft words, the autocraft request through an ME network, and recipes added by JSON (datapack / KubeJS / CraftTweaker). */
@GameTestHolder(Automation.MODID + "_craft")
@PrefixGameTestTemplate(false)
public final class CraftApiTests {
    private CraftApiTests() {}

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(Automation.id(id)); }

    private static FabBlockEntity lathe(GameTestHelper h, BlockPos p) {
        h.getLevel().setBlock(p, Mfg.MACHINES.get(MachineKind.LATHE).get().defaultBlockState(), Block.UPDATE_ALL);
        return (FabBlockEntity) h.getLevel().getBlockEntity(p);
    }

    private static void ready(FabBlockEntity be) {
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
    }

    private static void power(GameTestHelper h, FabBlockEntity be, int until) {
        for (int t = 1; t < until; t += 5) h.runAtTickTime(t, () -> be.energyIn.receiveEnergy(FabBlockEntity.MAX_RECEIVE, false));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void apiMachineView(GameTestHelper h) {
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 2));
        var be = lathe(h, p);
        ready(be);
        power(h, be, 160);
        h.runAtTickTime(2, () -> {
            MachiningMachine m = NordlogixApi.machineAt(h.getLevel(), p);
            h.assertTrue(m != null && m.kind().equals("lathe") && m.isFormed(), "machine at the position");
            h.assertTrue(m.programs().contains("shaft") && m.programs().contains("rotor"), "programs of the key: " + m.programs());
            h.assertTrue(!m.recipes().isEmpty() && m.runnableRecipes().size() >= 2 && m.recipes().size() >= m.runnableRecipes().size(), "recipes listed");
            var r = m.recipes().stream().filter(x -> x.id().getPath().endsWith("steel_shaft")).findFirst().orElse(null);
            h.assertTrue(r != null && r.program().equals("shaft") && r.inputs().get(0).tag() && r.ticks() > 0 && r.output().equals(Automation.id("steel_shaft")), "recipe info " + r);
            h.assertTrue(NordlogixApi.VERSION == 1 && NordlogixApi.kinds().contains("lathe"), "version / kinds");
            m.stop();
            be.inv.setStackInSlot(FabInv.IN_A, new ItemStack(Items.IRON_INGOT, 1));
        });
        h.runAtTickTime(30, () -> {
            MachiningMachine m = NordlogixApi.of(be);
            h.assertTrue(m.status() == MachiningMachine.Status.HOLD && !m.isEnabled() && m.progress() == 0, "held: " + m.status());
            m.start();
        });
        h.runAtTickTime(45, () -> {
            MachiningMachine m = NordlogixApi.of(be);
            h.assertTrue(m.status() == MachiningMachine.Status.RUNNING && m.currentRecipe() != null && m.progress() > 0, "running " + m.status() + " " + m.progress());
        });
        h.runAtTickTime(150, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).is(item("steel_shaft")), "job done after start()");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void netWordsRequestWithoutNetwork(GameTestHelper h) {
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 2));
        var be = lathe(h, p);
        int raw = BuiltInRegistries.ITEM.getId(item("steel_shaft"));
        h.runAtTickTime(3, () -> {
            be.busWrite(1 | 4 | 5 << 8, 100 | raw << 8);
            h.assertTrue(be.craft.state() == CraftState.ERROR, "an item without a pattern: " + be.craft.state() + " " + be.craft.detail());
            h.assertTrue((be.busWord(0) >> 16 & 7) == CraftState.ERROR.code, "state in the status word");
            be.busWrite(1 | 8, 100);
            h.assertTrue(be.craft.state() == CraftState.IDLE && (be.busWord(0) >> 16 & 7) == 0, "cancel / reset bit clears it");
            h.succeed();
        });
    }

    /** A real ME network: energy, a drive with iron in a cell, a crafting CPU, a pattern provider next to a lathe; the machine asks for two shafts. */
    @GameTest(batch = "craftapi_grid", template = "empty", timeoutTicks = 500)
    public static void autocraftThroughTheGrid(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(o, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.east(1), AEBlocks.DRIVE.block().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.east(2), AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.east(3), AEBlocks.PATTERN_PROVIDER.block().defaultBlockState(), Block.UPDATE_ALL);
        BlockPos lp = o.east(4);
        var be = lathe(h, lp);
        ready(be);
        power(h, be, 450);
        h.runAtTickTime(2, () -> {
            var drive = (DriveBlockEntity) level.getBlockEntity(o.east(1));
            ItemStack cell = AEItems.ITEM_CELL_1K.stack();
            var inv = StorageCells.getCellInventory(cell, null);
            inv.insert(AEItemKey.of(Items.IRON_INGOT), 16, Actionable.MODULATE, IActionSource.empty());
            drive.getInternalInventory().setItemDirect(0, cell);
            var prov = (PatternProviderBlockEntity) level.getBlockEntity(o.east(3));
            ItemStack pat = PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 2)),
                    List.of(new GenericStack(AEItemKey.of(item("steel_shaft")), 2)));
            prov.getLogic().getPatternInv().setItemDirect(0, pat);
        });
        List<String> log = new ArrayList<>();
        h.runAtTickTime(40, () -> {
            h.assertTrue(be.grid() != null, "the machine is on the grid");
            var r = NordlogixApi.of(be).requestCraft(Automation.id("steel_shaft"), 2);
            log.add(r.toString());
            h.assertTrue(r.accepted() && r.state() == CraftState.CALCULATING, "request accepted: " + r);
            h.assertTrue(!NordlogixApi.of(be).requestCraft(Automation.id("steel_shaft"), 2).accepted(), "a second request while one runs is refused");
        });
        h.runAtTickTime(420, () -> {
            var c = NordlogixApi.of(be).craft();
            long stored = be.grid().getStorageService().getInventory().getAvailableStacks().get(AEItemKey.of(item("steel_shaft")));
            h.assertTrue(c.state() == CraftState.DONE && c.progress() == 100 && stored >= 2, "craft " + c + " stored " + stored + " " + log);
            h.succeed();
        });
    }

    /** Nothing in the network: the plan is missing items, the request says so (no crash, no job). */
    @GameTest(batch = "craftapi_grid", template = "empty", timeoutTicks = 300)
    public static void autocraftReportsMissingItems(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlock(o, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.east(1), AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(o.east(2), AEBlocks.PATTERN_PROVIDER.block().defaultBlockState(), Block.UPDATE_ALL);
        var be = lathe(h, o.east(3));
        h.runAtTickTime(2, () -> {
            var prov = (PatternProviderBlockEntity) level.getBlockEntity(o.east(2));
            prov.getLogic().getPatternInv().setItemDirect(0, PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 2)),
                    List.of(new GenericStack(AEItemKey.of(item("steel_shaft")), 2))));
        });
        h.runAtTickTime(40, () -> NordlogixApi.of(be).requestCraft(Automation.id("steel_shaft"), 2));
        h.runAtTickTime(120, () -> {
            var c = NordlogixApi.of(be).craft();
            h.assertTrue(c.state() == CraftState.MISSING && c.detail().startsWith("missing"), "missing items reported: " + c);
            NordlogixApi.of(be).cancelCraft();
            h.assertTrue(NordlogixApi.of(be).craft().state() == CraftState.IDLE, "reset");
            h.succeed();
        });
    }

    /** With ComputerCraft: the nx_machine peripheral. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void ccMachinePeripheral(GameTestHelper h) throws Exception {
        if (net.neoforged.fml.ModList.get().isLoaded("computercraft")) CraftApiCcBody.run(h);
        h.succeed();
    }

    private static final String SAMPLE = """
            {"type":"mcautomation:machining","machine":"lathe","program":"shaft",
             "inputs":[{"ingredient":{"item":"minecraft:stick"},"count":2}],
             "result":{"id":"mcautomation:steel_shaft","count":1},
             "ticks":20,"fe":10,"tool":"mcautomation:turning_insert","wear":1,"value":1200}""";

    /** The JSON of docs/API.md (what KubeJS event.custom, a datapack or CraftTweaker addJsonRecipe send) loads through the recipe manager and a machine runs it. */
    @GameTest(template = "empty", timeoutTicks = 150)
    public static void jsonRecipeAddedThroughTheRecipeManager(GameTestHelper h) {
        var level = h.getLevel();
        var reg = level.registryAccess();
        var mgr = level.getRecipeManager();
        ResourceLocation id = ResourceLocation.parse("kubejs:sticks_to_shaft");
        JsonObject json = JsonParser.parseString(SAMPLE).getAsJsonObject();
        var holder = MachiningJson.holder(id, json, reg);
        h.assertTrue(holder.value().inputs().size() == 1 && holder.value().ticks() == 20 && holder.value().kind() == MachineKind.LATHE, "parsed");
        h.assertTrue(MachiningJson.toJson(holder.value(), reg).get("program").getAsString().equals("shaft"), "round trip");
        String[] err = {""};
        JsonObject bad = json.deepCopy();
        bad.remove("program");
        h.assertTrue(MachiningJson.parse(bad, reg, err).isEmpty() && !err[0].isEmpty(), "a recipe without program is refused: " + err[0]);
        List<RecipeHolder<?>> before = new ArrayList<>(mgr.getRecipes());
        List<RecipeHolder<?>> with = new ArrayList<>(before);
        with.add(holder);
        mgr.replaceRecipes(with);
        h.assertTrue(mgr.byKey(id).isPresent() && NordlogixApi.recipes(level, "lathe").stream().anyMatch(r -> r.id().equals(id)), "in the recipe manager and the API");
        BlockPos p = h.absolutePos(new BlockPos(5, 2, 2));
        var be = lathe(h, p);
        ready(be);
        power(h, be, 100);
        h.runAtTickTime(2, () -> be.inv.setStackInSlot(FabInv.IN_A, new ItemStack(Items.STICK, 2)));
        h.runAtTickTime(90, () -> {
            boolean ok = be.inv.getStackInSlot(FabInv.OUT).is(item("steel_shaft"));
            mgr.replaceRecipes(before);
            h.assertTrue(ok, "the machine ran the added recipe: " + be.inv.getStackInSlot(FabInv.OUT) + " status " + be.status);
            h.succeed();
        });
    }
}
