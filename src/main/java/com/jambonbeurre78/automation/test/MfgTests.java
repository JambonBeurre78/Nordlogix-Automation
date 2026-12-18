package com.jambonbeurre78.automation.test;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.FabInv;
import com.jambonbeurre78.automation.mfg.MachineKind;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import com.jambonbeurre78.automation.mfg.MbPartBlock;
import com.jambonbeurre78.automation.mfg.ControllerBlock;
import com.jambonbeurre78.automation.mfg.MachineToolItem;
import com.jambonbeurre78.automation.mfg.MachiningRecipe;
import com.jambonbeurre78.automation.mfg.Mfg;
import com.jambonbeurre78.automation.mfg.ProgramKeyItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Part-making machines: recipes with key, tool and power, tool wear, automation, the NET card words, the AE2 pattern provider, data consistency. */
@GameTestHolder(Automation.MODID + "_mfg")
@PrefixGameTestTemplate(false)
public final class MfgTests {
    private MfgTests() {}

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(5, 2, 2)); }

    private static Item item(String id) { return BuiltInRegistries.ITEM.get(Automation.id(id)); }

    private static FabBlockEntity machine(ServerLevel level, BlockPos p, MachineKind kind) {
        level.setBlock(p, Mfg.MACHINES.get(kind).get().defaultBlockState(), Block.UPDATE_ALL);
        return (FabBlockEntity) level.getBlockEntity(p);
    }

    private static void power(GameTestHelper h, FabBlockEntity be, int until) {
        for (int t = 1; t < until; t += 5) h.runAtTickTime(t, () -> be.energyIn.receiveEnergy(FabBlockEntity.MAX_RECEIVE, false));
    }

    private static void load(FabBlockEntity be, String key, String tool, ItemStack a, ItemStack b) {
        if (key != null) be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item(key)));
        if (tool != null) be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item(tool)));
        be.inv.setStackInSlot(FabInv.IN_A, a);
        if (b != null) be.inv.setStackInSlot(FabInv.IN_B, b);
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void latheTurnsAShaft(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.LATHE);
        power(h, be, 200);
        h.runAtTickTime(2, () -> load(be, "key_lathe_shaft", "turning_insert", new ItemStack(Items.IRON_INGOT, 2), null));
        h.runAtTickTime(40, () -> h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).isEmpty() && be.status == FabBlockEntity.ST_RUN, "still turning, status " + be.status));
        h.runAtTickTime(130, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).is(item("steel_shaft")), "shaft out: " + be.inv.getStackInSlot(FabInv.OUT));
            h.assertTrue(be.inv.getStackInSlot(FabInv.IN_A).getCount() == 1, "one ingot used: " + be.inv.getStackInSlot(FabInv.IN_A));
            h.assertTrue(be.inv.getStackInSlot(FabInv.TOOL).getDamageValue() == 1, "insert worn by one");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void machineNeedsTheRightKey(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.LATHE);
        power(h, be, 150);
        h.runAtTickTime(2, () -> load(be, null, "turning_insert", new ItemStack(Items.IRON_INGOT, 1), null));
        h.runAtTickTime(20, () -> h.assertTrue(be.status == FabBlockEntity.ST_NO_KEY, "no key: status " + be.status));
        h.runAtTickTime(21, () -> be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_gear"))));
        h.runAtTickTime(40, () -> h.assertTrue(be.status == FabBlockEntity.ST_NO_KEY && be.inv.getStackInSlot(FabInv.OUT).isEmpty(), "gear key does not turn shafts: " + be.status));
        h.runAtTickTime(41, () -> be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft"))));
        h.runAtTickTime(160, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).is(item("steel_shaft")), "runs with the right key");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void machineNeedsToolAndPower(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.MILL);
        h.runAtTickTime(2, () -> load(be, "key_mill_housing", null, new ItemStack(Items.IRON_INGOT, 2), null));
        h.runAtTickTime(15, () -> h.assertTrue(be.status == FabBlockEntity.ST_NO_TOOL, "no tool: " + be.status));
        h.runAtTickTime(16, () -> be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert"))));
        h.runAtTickTime(30, () -> h.assertTrue(be.status == FabBlockEntity.ST_NO_TOOL, "a turning insert is no end mill: " + be.status));
        h.runAtTickTime(31, () -> be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("end_mill"))));
        h.runAtTickTime(50, () -> {
            h.assertTrue(be.status == FabBlockEntity.ST_NO_POWER, "no FE: " + be.status);
            h.assertTrue(be.data.get(0) == 0, "no progress without power");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void toolBreaksWhenWorn(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.MILL);
        power(h, be, 300);
        h.runAtTickTime(2, () -> {
            load(be, "key_mill_housing", "end_mill", new ItemStack(Items.IRON_INGOT, 4), null);
            ItemStack t = be.inv.getStackInSlot(FabInv.TOOL);
            t.setDamageValue(t.getMaxDamage() - 1);
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).is(item("motor_housing")) && be.inv.getStackInSlot(FabInv.OUT).getCount() == 1, "one housing made");
            h.assertTrue(be.inv.getStackInSlot(FabInv.TOOL).isEmpty(), "the end mill broke");
            h.assertTrue(be.status == FabBlockEntity.ST_NO_TOOL, "stops: " + be.status);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void outputFullStops(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.LATHE);
        power(h, be, 100);
        h.runAtTickTime(2, () -> {
            load(be, "key_lathe_shaft", "turning_insert", new ItemStack(Items.IRON_INGOT, 2), null);
            be.inv.setStackInSlot(FabInv.OUT, new ItemStack(item("steel_shaft"), 64));
        });
        h.runAtTickTime(30, () -> {
            h.assertTrue(be.status == FabBlockEntity.ST_FULL, "full: " + be.status);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void robotsAndHoppersUseTheItemHandler(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos p = origin(h);
        var be = machine(level, p, MachineKind.LATHE);
        power(h, be, 200);
        h.runAtTickTime(2, () -> {
            var cap = level.getCapability(Capabilities.ItemHandler.BLOCK, p, Direction.UP);
            h.assertTrue(cap != null && cap.getSlots() == 3, "item handler on the machine");
            h.assertTrue(cap.insertItem(0, new ItemStack(Items.COBBLESTONE, 4), false).getCount() == 4, "cobblestone refused");
            h.assertTrue(cap.insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty(), "iron accepted");
            h.assertTrue(cap.insertItem(2, new ItemStack(Items.IRON_INGOT, 4), true).getCount() == 4, "the output takes nothing");
            h.assertTrue(cap.extractItem(0, 4, false).isEmpty(), "inputs cannot be pulled out");
            be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
            be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        });
        h.runAtTickTime(150, () -> {
            var cap = level.getCapability(Capabilities.ItemHandler.BLOCK, p, Direction.DOWN);
            ItemStack got = cap.extractItem(2, 64, false);
            h.assertTrue(got.is(item("steel_shaft")) && got.getCount() >= 1, "shaft pulled from the output: " + got);
            h.assertTrue(level.getBlockState(p).getBlock() instanceof FabBlock, "block still there");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void twoInputsDoNotJamTheSlots(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos p = origin(h);
        var be = machine(level, p, MachineKind.LATHE);
        h.runAtTickTime(2, () -> {
            var cap = level.getCapability(Capabilities.ItemHandler.BLOCK, p, Direction.NORTH);
            // the rotor needs a shaft and a copper ingot; a second shaft must not take the other slot
            cap.insertItem(0, new ItemStack(item("steel_shaft"), 1), false);
            h.assertTrue(!cap.insertItem(1, new ItemStack(item("steel_shaft"), 1), true).isEmpty(), "a second shaft cannot fill the second slot");
            h.assertTrue(cap.insertItem(1, new ItemStack(Items.COPPER_INGOT, 1), false).isEmpty(), "copper goes in the second slot");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void plcEnablesAndScalesTheFeed(GameTestHelper h) {
        var be = machine(h.getLevel(), origin(h), MachineKind.LATHE);
        power(h, be, 280);
        h.runAtTickTime(2, () -> load(be, "key_lathe_shaft", "turning_insert", new ItemStack(Items.IRON_INGOT, 4), null));
        for (int t = 1; t < 120; t++) {
            int tt = t;
            h.runAtTickTime(tt, () -> be.busWrite(tt < 60 ? 0 : 1, tt < 60 ? 0 : 150));
        }
        h.runAtTickTime(50, () -> {
            h.assertTrue(be.status == FabBlockEntity.ST_HOLD && be.data.get(0) <= 1, "no enable bit: held, progress " + be.data.get(0));
            h.assertTrue((be.busWord(0) & FabBlockEntity.B_READY) == 0, "status word while held");
        });
        h.runAtTickTime(100, () -> {
            // 40 ticks at 150 % = 60 ticks of progress
            int p = be.data.get(0);
            h.assertTrue(p >= 50 && p <= 70, "progress at 150 %: " + p);
            h.assertTrue((be.busWord(0) & FabBlockEntity.B_RUNNING) != 0 && be.busWord(1) == 2400, "running word and process value " + be.busWord(1));
        });
        h.runAtTickTime(125, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).getCount() == 1, "part done at 150 % before 80 ticks of running");
            h.assertTrue(be.inv.getStackInSlot(FabInv.TOOL).getDamageValue() == 2, "a faster feed wears the tool: " + be.inv.getStackInSlot(FabInv.TOOL).getDamageValue());
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void redstoneHoldsTheMachine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos p = origin(h);
        var be = machine(level, p, MachineKind.LATHE);
        power(h, be, 100);
        level.setBlock(p.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        h.runAtTickTime(2, () -> load(be, "key_lathe_shaft", "turning_insert", new ItemStack(Items.IRON_INGOT, 1), null));
        h.runAtTickTime(30, () -> {
            h.assertTrue(be.status == FabBlockEntity.ST_HOLD && be.data.get(0) == 0, "held by redstone: " + be.status);
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void comparatorSeesThePart(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos p = origin(h);
        var be = machine(level, p, MachineKind.LATHE);
        h.runAtTickTime(2, () -> {
            var st = level.getBlockState(p);
            h.assertTrue(st.getAnalogOutputSignal(level, p) == 0, "empty output: 0");
            be.inv.setStackInSlot(FabInv.OUT, new ItemStack(item("steel_shaft"), 64));
            h.assertTrue(st.getAnalogOutputSignal(level, p) == 15, "full output: 15");
            h.succeed();
        });
    }

    private static IPatternDetails pattern(Item in, int n) {
        return new IPatternDetails() {
            @Override public AEItemKey getDefinition() { return AEItemKey.of(Items.PAPER); }
            @Override public IInput[] getInputs() {
                return new IInput[]{new IInput() {
                    @Override public GenericStack[] getPossibleInputs() { return new GenericStack[]{new GenericStack(AEItemKey.of(in), n)}; }
                    @Override public long getMultiplier() { return 1; }
                    @Override public boolean isValid(appeng.api.stacks.AEKey input, net.minecraft.world.level.Level level) { return input.equals(AEItemKey.of(in)); }
                    @Override public appeng.api.stacks.AEKey getRemainingKey(appeng.api.stacks.AEKey template) { return null; }
                }};
            }
            @Override public List<GenericStack> getOutputs() { return List.of(new GenericStack(AEItemKey.of(Items.PAPER), 1)); }
        };
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void aePatternProviderPushesIntoTheMachine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos p = origin(h);
        var be = machine(level, p, MachineKind.LATHE);
        power(h, be, 250);
        h.runAtTickTime(2, () -> {
            var m = ICraftingMachine.of(level, p, Direction.NORTH);
            h.assertTrue(m != null && m.acceptsPlans(), "crafting machine capability");
            KeyCounter kc = new KeyCounter();
            kc.add(AEItemKey.of(Items.IRON_INGOT), 2);
            h.assertTrue(!m.pushPattern(pattern(Items.IRON_INGOT, 2), new KeyCounter[]{kc}, Direction.NORTH), "no key / tool: the machine says no");
            load(be, "key_lathe_shaft", "turning_insert", ItemStack.EMPTY, null);
            KeyCounter bad = new KeyCounter();
            bad.add(AEItemKey.of(Items.COBBLESTONE), 2);
            h.assertTrue(!m.pushPattern(pattern(Items.COBBLESTONE, 2), new KeyCounter[]{bad}, Direction.NORTH), "an input no recipe uses is refused");
            h.assertTrue(m.pushPattern(pattern(Items.IRON_INGOT, 2), new KeyCounter[]{kc}, Direction.NORTH), "a pattern of the machine's recipe is accepted");
            h.assertTrue(!m.pushPattern(pattern(Items.IRON_INGOT, 2), new KeyCounter[]{kc}, Direction.NORTH), "busy: refuses a second job");
        });
        h.runAtTickTime(200, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).is(item("steel_shaft")) || be.inv.getStackInSlot(FabInv.OUT).isEmpty() && be.grid() != null, "the pattern job is done");
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).getCount() == 2, "two shafts from two ingots: " + be.inv.getStackInSlot(FabInv.OUT));
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 50)
    public static void machiningRecipesAreConsistent(GameTestHelper h) {
        var all = h.getLevel().getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get());
        h.assertTrue(all.size() >= 9, "machining recipes loaded: " + all.size());
        for (var holder : all) {
            MachiningRecipe r = holder.value();
            String id = holder.id().toString();
            h.assertTrue(r.kind() != null, id + ": unknown machine " + r.machine());
            h.assertTrue(!r.result().isEmpty(), id + ": empty result");
            h.assertTrue(r.ticks() > 0 && r.fe() >= 0 && r.inputs().size() >= 1, id + ": numbers");
            if (!r.tool().isEmpty()) {
                Item tool = BuiltInRegistries.ITEM.get(ResourceLocation.parse(r.tool()));
                h.assertTrue(tool instanceof MachineToolItem, id + ": tool " + r.tool() + " is not a machine tool");
            }
            boolean onAKey = false;
            for (var e : Mfg.ITEMS.values()) if (e.get() instanceof ProgramKeyItem k && k.kind == r.kind() && k.has(r.program())) onAKey = true;
            h.assertTrue(onAKey, id + ": no USB key carries program " + r.program() + " of " + r.machine());
            if (r.inputs().size() == 2) h.assertTrue(!r.inputs().get(0).ingredient().test(new ItemStack(Items.DIRT)), id + ": ingredient");
        }
        h.succeed();
    }

    /** Every machining recipe really runs: its machine, its key, its tool and its inputs make the result. */
    @GameTest(template = "empty", timeoutTicks = 760)
    public static void everyMachiningRecipeRuns(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var all = level.getRecipeManager().getAllRecipesFor(Mfg.RECIPE_TYPE.get());
        java.util.List<FabBlockEntity> machines = new java.util.ArrayList<>();
        int maxTicks = 0;
        for (int i = 0; i < all.size(); i++) {
            MachiningRecipe r = all.get(i).value();
            BlockPos p = origin(h).offset(-4 + (i % 12), 0, 3 + (i / 12) * 2);
            var be = machine(level, p, r.kind());
            machines.add(be);
            Item key = null;
            for (var e : Mfg.ITEMS.values()) if (e.get() instanceof ProgramKeyItem k && k.kind == r.kind() && k.has(r.program())) key = k;
            ItemStack a = r.inputs().get(0).getItems()[0].copyWithCount(r.inputs().get(0).count());
            ItemStack b = r.inputs().size() > 1 ? r.inputs().get(1).getItems()[0].copyWithCount(r.inputs().get(1).count()) : null;
            String tool = r.tool().isEmpty() ? null : r.tool().substring(r.tool().indexOf(':') + 1);
            h.runAtTickTime(2, () -> load(be, BuiltInRegistries.ITEM.getKey(key2(be, r)).getPath(), tool, a, b));
            maxTicks = Math.max(maxTicks, r.ticks());
        }
        for (var be : machines) power(h, be, maxTicks + 40);
        h.runAtTickTime(maxTicks + 40, () -> {
            for (int i = 0; i < all.size(); i++) {
                MachiningRecipe r = all.get(i).value();
                ItemStack out = machines.get(i).inv.getStackInSlot(FabInv.OUT);
                h.assertTrue(ItemStack.isSameItemSameComponents(out, r.result()) && out.getCount() == r.result().getCount(),
                        all.get(i).id() + ": made " + out + " status " + machines.get(i).status);
            }
            h.succeed();
        });
    }

    private static Item key2(FabBlockEntity be, MachiningRecipe r) {
        for (var e : Mfg.ITEMS.values()) if (e.get() instanceof ProgramKeyItem k && k.kind == r.kind() && k.has(r.program())) return k;
        throw new IllegalStateException("no key for " + r.program());
    }

    /** A robot arm loads a lathe from a chest and takes the part out into another chest (machine tending, the robot assist hook). */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void robotTendsAMachine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = origin(h);
        level.setBlock(o, Automation.ROBOT_ARM.get().defaultBlockState(), Block.UPDATE_ALL);
        var r = (com.jambonbeurre78.automation.robot.RobotBlockEntity) level.getBlockEntity(o);
        var in = chest(level, o.offset(-2, 0, 2));
        var out = chest(level, o.offset(2, 0, 2));
        var m = machine(level, o.offset(0, 0, 2), MachineKind.LATHE);
        in.setItem(0, new ItemStack(Items.IRON_INGOT, 1));
        load(m, "key_lathe_shaft", "turning_insert", ItemStack.EMPTY, null);
        power(h, m, 450);
        for (int t = 1; t < 450; t += 40) h.runAtTickTime(t, () -> r.energyIn.receiveEnergy(com.jambonbeurre78.automation.robot.RobotBlockEntity.CAPACITY, false));
        h.runAtTickTime(2, () -> {
            var c = r.cfg.copy();
            int up = Direction.UP.get3DDataValue();
            c.points[0] = new com.jambonbeurre78.automation.robot.RobotConfig.Point(in.getBlockPos(), up);
            c.points[1] = new com.jambonbeurre78.automation.robot.RobotConfig.Point(m.getBlockPos(), up);
            c.points[2] = new com.jambonbeurre78.automation.robot.RobotConfig.Point(out.getBlockPos(), up);
            c.moveTicks = 8;
            c.program.steps[0][0] = new com.jambonbeurre78.automation.robot.RobotProgram.Step(com.jambonbeurre78.automation.robot.RobotProgram.Op.PICK, 1, "", 0);
            c.program.steps[0][1] = new com.jambonbeurre78.automation.robot.RobotProgram.Step(com.jambonbeurre78.automation.robot.RobotProgram.Op.PLACE, 2, "", 0);
            c.program.steps[0][2] = new com.jambonbeurre78.automation.robot.RobotProgram.Step(com.jambonbeurre78.automation.robot.RobotProgram.Op.PICK, 2, "", 0);
            c.program.steps[0][3] = new com.jambonbeurre78.automation.robot.RobotProgram.Step(com.jambonbeurre78.automation.robot.RobotProgram.Op.PLACE, 3, "", 0);
            c.program.steps[0][4] = new com.jambonbeurre78.automation.robot.RobotProgram.Step(com.jambonbeurre78.automation.robot.RobotProgram.Op.END, 0, "", 0);
            r.setConfig(c.save());
            r.keyRun = true;
        });
        h.runAtTickTime(430, () -> {
            int n = 0;
            for (int i = 0; i < out.getContainerSize(); i++) if (out.getItem(i).is(item("steel_shaft"))) n += out.getItem(i).getCount();
            h.assertTrue(n == 1, "the robot carried the shaft to the output chest: " + n + " (machine " + m.status + ", fault " + r.logic.faultCode() + ")");
            h.succeed();
        });
    }

    private static net.minecraft.world.level.block.entity.ChestBlockEntity chest(ServerLevel level, BlockPos p) {
        level.setBlock(p, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        return (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(p);
    }

    /** Every machine, key, tool and part can be obtained: some recipe (crafting or machining) makes it (catches recipes that fail to load). */
    @GameTest(batch = "mfg_mb11", template = "empty", timeoutTicks = 50)
    public static void everyManufacturingItemHasARecipe(GameTestHelper h) {
        java.util.Set<net.minecraft.world.item.Item> made = new java.util.HashSet<>();
        for (var holder : h.getLevel().getRecipeManager().getRecipes()) {
            ItemStack r = holder.value().getResultItem(h.getLevel().registryAccess());
            if (!r.isEmpty() && BuiltInRegistries.ITEM.getKey(r.getItem()).getNamespace().equals(Automation.MODID)) made.add(r.getItem());
        }
        for (var m : Mfg.MACHINE_ITEMS.values()) h.assertTrue(made.contains(m.get()), "no recipe for " + m.getId());
        for (var m : Mfg.CONTROLLER_ITEMS.values()) h.assertTrue(made.contains(m.get()), "no recipe for " + m.getId());
        h.assertTrue(made.contains(Mfg.CASING_ITEM.get()), "no recipe for the casing");
        for (var m : Mfg.PORT_ITEMS.values()) h.assertTrue(made.contains(m.get()), "no recipe for " + m.getId());
        for (var e : Mfg.ITEMS.values()) h.assertTrue(made.contains(e.get()), "no recipe for " + e.getId());
        h.succeed();
    }

    // ------------------------------------------------------------------ multiblocks
    /** Places every part of a layout (not the controller's own cell) and the controller; nothing is formed yet. */
    private static FabBlockEntity buildMb(ServerLevel level, String id, BlockPos ctrl, Direction f, int skipCell) {
        MbLayout l = MbLayout.BY_ID.get(id);
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            if (x == l.cx && y == l.cy && z == l.cz) continue;
            if (l.cellIndex(x, y, z) == skipCell) continue;
            level.setBlock(l.pos(ctrl, f, x, y, z), l.defaultBlock(x, y, z).defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(ctrl, Mfg.CONTROLLERS.get(id).get().defaultBlockState().setValue(com.jambonbeurre78.automation.mfg.FabBlock.FACING, f), Block.UPDATE_ALL);
        return (FabBlockEntity) level.getBlockEntity(ctrl);
    }

    private static BlockPos portPos(MbLayout l, BlockPos ctrl, Direction f, String type, String io) {
        for (var p : l.ports) if (p.type().equals(type) && (io == null || p.io().equals(io) || p.io().equals("both"))) return l.pos(ctrl, f, p.x(), p.y(), p.z());
        throw new IllegalStateException("no port " + type + " " + io);
    }

    @GameTest(batch = "mfg_mb1", template = "empty", timeoutTicks = 400)
    public static void multiblockTurningCentreWorksThroughItsPorts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        Direction f = Direction.EAST;
        MbLayout l = MbLayout.BY_ID.get("turning");
        var be = buildMb(level, "turning", c, f, -1);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "the complete machine forms");
        h.assertTrue(level.getCapability(Capabilities.EnergyStorage.BLOCK, c, null) == null && level.getCapability(Capabilities.ItemHandler.BLOCK, c, null) == null,
                "a controller takes FE and items only through its ports");
        BlockPos fe = portPos(l, c, f, "fe", null), in = portPos(l, c, f, "item", "in"), out = portPos(l, c, f, "item", "out");
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        h.runAtTickTime(2, () -> {
            var inCap = level.getCapability(Capabilities.ItemHandler.BLOCK, in, null);
            h.assertTrue(inCap != null && inCap.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).isEmpty(), "iron goes in through the item in port");
            h.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, out, null).insertItem(0, new ItemStack(Items.IRON_INGOT, 1), true).getCount() == 1, "the out port takes nothing");
        });
        for (int t = 1; t < 150; t += 5) h.runAtTickTime(t, () -> level.getCapability(Capabilities.EnergyStorage.BLOCK, fe, null).receiveEnergy(4000, false));
        h.runAtTickTime(40, () -> h.assertTrue(be.status == FabBlockEntity.ST_RUN, "running through the ports: " + be.status));
        h.runAtTickTime(140, () -> {
            var outCap = level.getCapability(Capabilities.ItemHandler.BLOCK, out, null);
            ItemStack got = outCap.extractItem(0, 64, false);
            h.assertTrue(got.is(item("steel_shaft")), "the shaft comes out of the out port: " + got);
            h.assertTrue(level.getBlockState(out).getAnalogOutputSignal(level, out) == 0, "comparator on a part reads the empty output");
            h.succeed();
        });
    }

    @GameTest(batch = "mfg_mb2", template = "empty", timeoutTicks = 100)
    public static void multiblockOutputSeenByComparatorOnAnyPart(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        var be = buildMb(level, "turning", c, Direction.NORTH, -1);
        h.assertTrue(be.tryForm() == null, "forms");
        be.inv.setStackInSlot(FabInv.OUT, new ItemStack(item("steel_shaft"), 64));
        BlockPos p = portPos(MbLayout.BY_ID.get("turning"), c, Direction.NORTH, "fe", null);
        h.assertTrue(level.getBlockState(p).getAnalogOutputSignal(level, p) == 15, "comparator reads the output through the FE port");
        h.succeed();
    }

    @GameTest(batch = "mfg_mb3", template = "empty", timeoutTicks = 100)
    public static void multiblockIncompleteSaysWhatIsMissing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        MbLayout l = MbLayout.BY_ID.get("laser");
        int skip = l.cellIndex(0, 2, 1);
        var be = buildMb(level, "laser", c, Direction.SOUTH, skip);
        var err = be.tryForm();
        h.assertTrue(err != null && err.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("message.mcautomation.mb.expected"), "an error names the missing part: " + err);
        BlockPos missing = l.pos(c, Direction.SOUTH, 0, 2, 1);
        var args = ((net.minecraft.network.chat.contents.TranslatableContents) err.getContents()).getArgs();
        h.assertTrue(args[1].equals(missing.getX()) && args[2].equals(missing.getY()) && args[3].equals(missing.getZ()), "it says where: " + java.util.Arrays.toString(args));
        h.assertTrue(!be.isFormed() && level.getBlockState(l.pos(c, Direction.SOUTH, 0, 0, 0)).getValue(MbPartBlock.MACHINE) == 0, "nothing was formed");
        // wrong block in a port cell
        level.setBlock(missing, l.expected(0, 2, 1).defaultBlockState(), Block.UPDATE_ALL);
        BlockPos fe = portPos(l, c, Direction.SOUTH, "fe", null);
        level.setBlock(fe, Mfg.CASING.get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() != null, "a casing where the FE port belongs is refused");
        level.setBlock(fe, Mfg.PORTS.get("fe").get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "fixed: it forms");
        h.succeed();
    }

    @GameTest(batch = "mfg_mb4", template = "empty", timeoutTicks = 100)
    public static void multiblockBreaksBackToCasings(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        MbLayout l = MbLayout.BY_ID.get("wire");
        var be = buildMb(level, "wire", c, Direction.WEST, -1);
        h.assertTrue(be.tryForm() == null, "forms");
        BlockPos casing = null;
        for (int z = 0; z < l.h && casing == null; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            BlockPos p = l.pos(c, Direction.WEST, x, y, z);
            if (!(x == l.cx && y == l.cy && z == l.cz) && level.getBlockState(p).getBlock() == Mfg.STRUCT.get("plated").get()) { casing = p; break; }
        }
        h.assertTrue(casing != null && level.getBlockState(casing).getValue(MbPartBlock.MACHINE) == l.machineIndex(), "parts carry the machine index");
        level.destroyBlock(casing, false);
        h.assertTrue(!be.isFormed(), "removing a part breaks the machine");
        for (BlockPos p : new BlockPos[]{l.pos(c, Direction.WEST, 0, 0, 0), l.pos(c, Direction.WEST, 2, 1, 1)})
            if (!level.getBlockState(p).isAir()) h.assertTrue(level.getBlockState(p).getValue(MbPartBlock.MACHINE) == 0, "every part is a plain casing again");
        level.setBlock(casing, Mfg.STRUCT.get("plated").get().defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(be.tryForm() == null && be.isFormed(), "rebuilt: forms again");
        level.destroyBlock(c, false);
        h.assertTrue(level.getBlockState(l.pos(c, Direction.WEST, 0, 0, 0)).getValue(MbPartBlock.MACHINE) == 0, "breaking the controller releases the parts");
        h.succeed();
    }

    @GameTest(batch = "mfg_mb12", template = "empty", timeoutTicks = 100)
    public static void everyLayoutFormsInEveryDirection(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (String id : MbLayout.ORDER) {
            MbLayout l = MbLayout.BY_ID.get(id);
            int k = 0;
            for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                BlockPos c = origin(h).offset(-5 + 6 * k++, 0, 8 + 6 * n);
                var be = buildMb(level, id, c, f, -1);
                int air = 0;
                for (int i = 0; i < l.cells(); i++) if (MfgPlan.base(l, i) == MfgPlan.Kind.AIR) air++;
                h.assertTrue(be.tryForm() == null && be.parts().size() == l.cells() - 1 - air, id + " " + f + ": forms with " + be.parts().size() + " parts");
                java.util.Set<BlockPos> distinct = new java.util.HashSet<>(be.parts());
                h.assertTrue(distinct.size() == be.parts().size() && !distinct.contains(c), id + " " + f + ": cells map to distinct blocks");
                for (BlockPos p : be.parts()) {
                    var st = level.getBlockState(p);
                    h.assertTrue(st.getValue(MbPartBlock.MACHINE) == l.machineIndex() && (!st.hasProperty(MbPartBlock.FACING) || st.getValue(MbPartBlock.FACING) == f), id + ": part state at " + p);
                }
            }
            n++;
        }
        h.succeed();
    }

    @GameTest(batch = "mfg_mb5", template = "empty", timeoutTicks = 300)
    public static void multiblockPatternProviderAndNetworkPort(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        Direction f = Direction.NORTH;
        MbLayout l = MbLayout.BY_ID.get("turning");
        var be = buildMb(level, "turning", c, f, -1);
        h.assertTrue(be.tryForm() == null, "forms");
        BlockPos in = portPos(l, c, f, "item", "in"), fe = portPos(l, c, f, "fe", null), net = portPos(l, c, f, "net", null);
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        for (int t = 1; t < 250; t += 5) h.runAtTickTime(t, () -> level.getCapability(Capabilities.EnergyStorage.BLOCK, fe, null).receiveEnergy(4000, false));
        h.runAtTickTime(2, () -> {
            var m = ICraftingMachine.of(level, in, Direction.NORTH);
            h.assertTrue(m != null, "the item port is a crafting machine for pattern providers");
            KeyCounter kc = new KeyCounter();
            kc.add(AEItemKey.of(Items.IRON_INGOT), 2);
            h.assertTrue(m.pushPattern(pattern(Items.IRON_INGOT, 2), new KeyCounter[]{kc}, Direction.NORTH), "a pattern is accepted through the port");
            h.assertTrue(ICraftingMachine.of(level, c, Direction.NORTH) == null, "not by the controller itself");
        });
        h.runAtTickTime(220, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).getCount() == 2, "two shafts from the pattern job: " + be.inv.getStackInSlot(FabInv.OUT));
            var np = (com.jambonbeurre78.automation.mfg.NetPortBlockEntity) level.getBlockEntity(net);
            h.assertTrue(np.linked() && be.grid() != null && be.grid() == np.grid(), "the network port links the controller to its grid");
            h.succeed();
        });
    }

    @GameTest(batch = "mfg_mb13", template = "empty", timeoutTicks = 200)
    public static void coolantHalvesToolWear(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = origin(h).offset(0, 0, 3);
        Direction f = Direction.NORTH;
        MbLayout l = MbLayout.BY_ID.get("turning");
        var be = buildMb(level, "turning", c, f, -1);
        h.assertTrue(be.tryForm() == null, "forms");
        BlockPos fe = portPos(l, c, f, "fe", null), fluid = portPos(l, c, f, "fluid", null);
        be.inv.setStackInSlot(FabInv.KEY, new ItemStack(item("key_lathe_shaft")));
        be.inv.setStackInSlot(FabInv.TOOL, new ItemStack(item("turning_insert")));
        be.inv.setStackInSlot(FabInv.IN_A, new ItemStack(Items.IRON_INGOT, 2));
        for (int t = 1; t < 200; t += 5) h.runAtTickTime(t, () -> level.getCapability(Capabilities.EnergyStorage.BLOCK, fe, null).receiveEnergy(4000, false));
        h.runAtTickTime(2, () -> {
            var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, fluid, null);
            h.assertTrue(tank != null && tank.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000),
                    net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 1000, "coolant goes in through the fluid port");
        });
        h.runAtTickTime(110, () -> {
            h.assertTrue(be.inv.getStackInSlot(FabInv.OUT).getCount() == 1, "one part done");
            h.assertTrue(be.inv.getStackInSlot(FabInv.TOOL).getDamageValue() == 0, "a cooled cut wore half a point: " + be.inv.getStackInSlot(FabInv.TOOL).getDamageValue());
            h.assertTrue(be.coolant.getFluidAmount() < 1000 && be.coolant.getFluidAmount() > 800, "coolant used: " + be.coolant.getFluidAmount());
            h.succeed();
        });
    }
}
