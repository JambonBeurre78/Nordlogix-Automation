package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import com.jambonbeurre78.automation.mfg.MfgPlan.Status;
import com.jambonbeurre78.automation.mfg.MfgPlanBuilder;
import com.jambonbeurre78.automation.mfg.MfgPlanItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Machine plans: a structure built exactly as the plan says scans complete and forms, in every direction; gaps and wrong blocks are reported. */
@GameTestHolder(Automation.MODID + "_mfg")
@PrefixGameTestTemplate(false)
public final class MfgPlanTests {
    private MfgPlanTests() {}

    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(5, 2, 2)); }

    /** Places every cell as the plan lists it (the controller facing f). */
    private static void build(ServerLevel level, MfgPlan plan, BlockPos ctrl, Direction f) {
        MbLayout l = plan.layout;
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            var state = MfgPlan.block(l, plan.kind(x, y, z)).defaultBlockState();
            if (x == l.cx && y == l.cy && z == l.cz) state = state.setValue(FabBlock.FACING, f);
            level.setBlock(l.pos(ctrl, f, x, y, z), state, Block.UPDATE_ALL);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planBuiltAsListedScansCompleteAndForms(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (MfgPlan plan : MfgPlan.all()) {
            int k = 0;
            for (Direction f : new Direction[]{Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                BlockPos c = origin(h).offset(-5 + 6 * k++, 0, 8 + 6 * n);
                build(level, plan, c, f);
                Status[] st = plan.scan(level, c, f);
                for (Status s : st) h.assertTrue(s == Status.OK, plan.layout.id + " " + f + ": all cells in place");
                h.assertTrue(level.getBlockEntity(c) instanceof FabBlockEntity be && be.tryForm() == null, plan.layout.id + " " + f + ": forms");
            }
            n++;
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planScanFindsMissingAndWrongCells(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (MfgPlan plan : MfgPlan.all()) {
            MbLayout l = plan.layout;
            BlockPos c = origin(h).offset(0, 0, 3 + 6 * n++);
            Direction f = Direction.NORTH;
            build(level, plan, c, f);
            int gap = l.cellIndex(l.cx == 0 ? 1 : 0, 0, 0), wrong = l.cellIndex(l.w - 1, l.d - 1, l.h - 1);
            h.assertTrue(gap != wrong && l.cellIndex(l.cx, l.cy, l.cz) != gap && l.cellIndex(l.cx, l.cy, l.cz) != wrong, l.id + ": test cells are free");
            level.setBlock(l.pos(c, f, gap % l.w, gap / l.w % l.d, gap / (l.w * l.d)), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(l.pos(c, f, wrong % l.w, wrong / l.w % l.d, wrong / (l.w * l.d)), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            Status[] st = plan.scan(level, c, f);
            int ok = 0;
            for (int i = 0; i < st.length; i++) {
                if (i == gap) h.assertTrue(st[i] == Status.MISSING, l.id + ": the gap reads missing");
                else if (i == wrong) h.assertTrue(st[i] == Status.WRONG, l.id + ": stone reads wrong");
                else if (st[i] == Status.OK) ok++;
            }
            h.assertTrue(ok == st.length - 2, l.id + ": the rest is in place");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void planItemKeepsItsMachine(GameTestHelper h) {
        ItemStack s = new ItemStack(MfgPlanItem.PLAN.get());
        h.assertTrue(MfgPlanItem.machine(s).equals(MbLayout.ORDER.get(0)), "default machine is the first layout");
        for (String id : MbLayout.ORDER) {
            MfgPlanItem.setMachine(s, id);
            h.assertTrue(MfgPlanItem.machine(s).equals(id), "machine " + id + " kept in the stack");
        }
        MfgPlanItem.setMachine(s, "nope");
        h.assertTrue(MbLayout.BY_ID.containsKey(MfgPlanItem.machine(s)), "an unknown id falls back to a machine");
        h.succeed();
    }

    // ---- printing (the item builds the missing blocks of its projection)

    private static net.minecraft.world.entity.player.Player player(GameTestHelper h, boolean creative, MfgPlanItem.Anchor a) {
        var p = h.makeMockPlayer(creative ? net.minecraft.world.level.GameType.CREATIVE : net.minecraft.world.level.GameType.SURVIVAL);
        p.getAbilities().instabuild = creative;
        p.moveTo(a.ctrl().getX() + 0.5, a.ctrl().getY(), a.ctrl().getZ() + 3.5);
        return p;
    }

    private static MfgPlanItem.Anchor anchorFor(GameTestHelper h, MbLayout l, int n) {
        var a = MfgPlanItem.place(l, origin(h).offset(-2, 0, 6 + 9 * n), Direction.SOUTH);
        // neighbouring tests leave blocks around: start from clean air
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++)
            h.getLevel().setBlock(l.pos(a.ctrl(), a.facing(), x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        return a;
    }

    private static void give(net.minecraft.world.entity.player.Player p, MfgPlan plan, int missingOfEach) {
        for (MfgPlan.Kind k : MfgPlan.Kind.values()) {
            if (k == MfgPlan.Kind.AIR) continue;
            int n = plan.count(k) - missingOfEach;
            if (n > 0) p.getInventory().add(new ItemStack(MfgPlan.block(plan.layout, k), n));
        }
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planPrintsEveryMachineInCreative(GameTestHelper h) {
        int n = 0;
        for (MfgPlan plan : MfgPlan.all()) {
            var a = anchorFor(h, plan.layout, n++);
            var p = player(h, true, a);
            var r = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
            h.assertTrue(r.formed() && r.placed() == plan.total() - plan.count(MfgPlan.Kind.AIR) && r.missing() == 0 && r.blocked() == 0, plan.layout.id + ": creative print " + r);
            h.assertTrue(h.getLevel().getBlockEntity(a.ctrl()) instanceof FabBlockEntity be && be.isFormed(), plan.layout.id + ": formed");
            for (Status s : plan.scan(h.getLevel(), a.ctrl(), a.facing())) h.assertTrue(s == Status.OK, plan.layout.id + ": all in place");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planPrintsEveryMachineFromInventory(GameTestHelper h) {
        int n = 0;
        for (MfgPlan plan : MfgPlan.all()) {
            var a = anchorFor(h, plan.layout, n++);
            var p = player(h, false, a);
            // one block of each kind short: nothing forms, the rest is placed and taken
            give(p, plan, 1);
            var r1 = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
            h.assertTrue(!r1.formed() && r1.blocked() == 0 && r1.missing() > 0 && r1.placed() + r1.missing() == plan.total() - plan.count(MfgPlan.Kind.AIR), plan.layout.id + ": short print " + r1);
            // the missing blocks arrive: only those are taken, the machine forms
            for (MfgPlan.Kind k : MfgPlan.Kind.values()) if (plan.count(k) > 0 && k != MfgPlan.Kind.AIR) p.getInventory().add(new ItemStack(MfgPlan.block(plan.layout, k), 2));
            var r2 = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
            h.assertTrue(r2.formed() && r2.placed() == r1.missing(), plan.layout.id + ": second print " + r2);
            int left = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) left += p.getInventory().getItem(i).getCount();
            h.assertTrue(left == r1.missing(), plan.layout.id + ": only the missing blocks were taken, left " + left);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planPrintBlockedAndWrongBlock(GameTestHelper h) {
        MfgPlan plan = MfgPlan.of("vmc");
        MbLayout l = plan.layout;
        var a = anchorFor(h, l, 0);
        var p = player(h, true, a);
        BlockPos cell = l.pos(a.ctrl(), a.facing(), l.w - 1, l.d - 1, l.h - 1);
        h.getLevel().setBlock(cell, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(plan.scan(h.getLevel(), a.ctrl(), a.facing())[l.cellIndex(l.w - 1, l.d - 1, l.h - 1)] == Status.WRONG, "stone reads wrong");
        var r1 = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
        h.assertTrue(!r1.formed() && r1.blocked() == 1 && r1.placed() == plan.total() - 1 - plan.count(MfgPlan.Kind.AIR), "wrong block blocks the print, the rest is placed: " + r1);
        h.assertTrue(h.getLevel().getBlockState(cell).is(Blocks.STONE), "the wrong block is left alone");
        h.getLevel().setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        var r2 = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
        h.assertTrue(r2.formed() && r2.placed() == 1, "cleared: the last block goes in and the machine forms " + r2);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void planPrintRefusedByProtection(GameTestHelper h) {
        MfgPlan plan = MfgPlan.of("laser");
        var a = anchorFor(h, plan.layout, 1);
        var p = player(h, false, a);
        give(p, plan, 0);
        Object guard = new Object() {
            @net.neoforged.bus.api.SubscribeEvent
            public void deny(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) { e.setCanceled(true); }
        };
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(guard);
        try {
            var r = MfgPlanBuilder.build(h.getLevel(), p, plan, a, null);
            h.assertTrue(!r.formed() && r.placed() == 0 && r.blocked() == plan.total() - plan.count(MfgPlan.Kind.AIR), "every placement refused: " + r);
        } finally {
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(guard);
        }
        int left = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) left += p.getInventory().getItem(i).getCount();
        h.assertTrue(left == plan.total() - plan.count(MfgPlan.Kind.AIR), "the blocks were given back: " + left);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void planPrintsBlockByBlockFromTheItem(GameTestHelper h) {
        MfgPlan plan = MfgPlan.of("brake");
        var a = anchorFor(h, plan.layout, 2);
        var p = h.makeMockServerPlayerInLevel();
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        p.moveTo(a.ctrl().getX() + 0.5, a.ctrl().getY(), a.ctrl().getZ() + 3.5);
        give(p, plan, 0);
        ItemStack stack = new ItemStack(MfgPlanItem.PLAN.get());
        MfgPlanItem.setMachine(stack, "brake");
        MfgPlanItem.setAnchor(stack, a);
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack);
        MfgPlanBuilder.startBuild(p, net.minecraft.world.InteractionHand.OFF_HAND);
        h.assertTrue(MfgPlanBuilder.busy(p), "the job is running");
        h.succeedWhen(() -> {
            h.assertTrue(!MfgPlanBuilder.busy(p), "job done");
            int ok = 0;
            for (Status st : plan.scan(h.getLevel(), a.ctrl(), a.facing())) if (st == Status.OK) ok++;
            h.assertTrue(h.getLevel().getBlockEntity(a.ctrl()) instanceof FabBlockEntity be && be.isFormed(), "formed (" + MfgPlanBuilder.LAST.get(p.getUUID()) + " cells ok " + ok + "/" + plan.total() + ", alive " + p.isAlive() + ", removed " + p.isRemoved() + ", dist " + p.distanceToSqr(a.ctrl().getCenter()) + ")");
            h.assertTrue(MfgPlanItem.anchor(stack) == null, "the projection is cleared once formed");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void planItemKeepsItsProjection(GameTestHelper h) {
        ItemStack s = new ItemStack(MfgPlanItem.PLAN.get());
        MfgPlanItem.setMachine(s, "vmc");
        var a = new MfgPlanItem.Anchor(origin(h), Direction.EAST);
        MfgPlanItem.setAnchor(s, a);
        h.assertTrue(a.equals(MfgPlanItem.anchor(s)), "anchor round trip");
        MfgPlanItem.setMachine(s, "laser");
        h.assertTrue(MfgPlanItem.anchor(s) == null, "another machine drops the projection");
        var l = MbLayout.BY_ID.get("vmc");
        var pl = MfgPlanItem.place(l, origin(h), Direction.NORTH);
        h.assertTrue(pl.facing() == Direction.SOUTH && l.pos(pl.ctrl(), pl.facing(), l.w / 2, 0, 0).equals(origin(h)), "front-bottom-centre cell on the clicked base");
        h.succeed();
    }

    // ---- hatches on any casing cell

    private static int idx(MbLayout l, int x, int y, int z) { return l.cellIndex(x, y, z); }

    private static int firstCasing(MfgPlan plan, int skip) {
        MbLayout l = plan.layout;
        for (int i = 0; i < l.cells(); i++) if (i != skip && plan.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)).hatchCapable()) return i;
        throw new IllegalStateException("no casing cell");
    }

    private static BlockPos cellPos(MbLayout l, BlockPos c, Direction f, int cell) { return l.pos(c, f, cell % l.w, cell / l.w % l.d, cell / (l.w * l.d)); }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hatchesOnNonDefaultCellsFormAndWork(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (String id : new String[]{"turning", "laser", "vmc"}) {
            MfgPlan def = MfgPlan.of(id);
            MbLayout l = def.layout;
            // every hatch of the machine moves to another cell: the designed cells become casing, the hatches go on former casing cells
            MfgPlan plan = def;
            java.util.List<MbLayout.Port> ports = l.ports;
            java.util.List<Integer> from = new java.util.ArrayList<>(), to = new java.util.ArrayList<>();
            for (MbLayout.Port p : ports) from.add(idx(l, p.x(), p.y(), p.z()));
            MfgPlan casingOnly = def;
            for (int f : from) casingOnly = casingOnly.with(f, MfgPlan.base(l, f));
            for (int k = 0; k < ports.size(); k++) {
                int cell = -1;
                for (int i = 0; i < l.cells() && cell < 0; i++)
                    if (!from.contains(i) && !to.contains(i) && casingOnly.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d)).hatchCapable()) cell = i;
                if (cell < 0) break;
                to.add(cell);
            }
            h.assertTrue(to.size() == ports.size(), id + ": room for every hatch on other cells");
            plan = casingOnly;
            for (int k = 0; k < to.size(); k++) plan = plan.with(to.get(k), MfgPlan.Kind.ofPort(ports.get(k)));
            h.assertTrue(plan.isCustom() && plan.valid(), id + ": moved layout is valid");
            Direction f = Direction.values()[2 + n % 4];
            BlockPos c = origin(h).offset(-4 + 8 * n, 0, 8 + 8 * n);
            build(level, plan, c, f);
            h.assertTrue(level.getBlockEntity(c) instanceof FabBlockEntity be && be.tryForm() == null && be.isFormed(), id + ": forms with the hatches elsewhere");
            for (int k = 0; k < to.size(); k++) {
                BlockPos hp = cellPos(l, c, f, to.get(k)), old = cellPos(l, c, f, from.get(k));
                MbLayout.Port p = ports.get(k);
                switch (p.type()) {
                    case "fe" -> {
                        h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, hp, null) != null, id + ": FE through the moved energy hatch");
                        h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, old, null) == null, id + ": the old cell is a casing now");
                    }
                    case "item" -> {
                        var cap = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, hp, null);
                        h.assertTrue(cap != null, id + ": items through the moved bus");
                        if (p.io().equals("out")) h.assertTrue(cap.insertItem(0, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT), true).getCount() == 1, id + ": a moved output bus takes nothing");
                        else h.assertTrue(cap.extractItem(0, 64, true).isEmpty(), id + ": a moved input bus gives nothing");
                    }
                    case "fluid" -> h.assertTrue(level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, hp, null) != null, id + ": coolant through the moved hatch");
                    default -> { }
                }
            }
            n++;
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hatchLimitsAreChecked(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MfgPlan def = MfgPlan.of("fdm");
        MbLayout l = def.layout;
        BlockPos c = origin(h).offset(-3, 0, 10);
        Direction f = Direction.NORTH;
        // no energy hatch
        MbLayout.Port fe = l.ports.stream().filter(p -> p.type().equals("fe")).findFirst().orElseThrow();
        MfgPlan none = def.with(idx(l, fe.x(), fe.y(), fe.z()), MfgPlan.base(l, idx(l, fe.x(), fe.y(), fe.z())));
        build(level, none, c, f);
        var err = ((FabBlockEntity) level.getBlockEntity(c)).tryForm();
        h.assertTrue(err != null && err.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc && tc.getKey().equals("message.mcautomation.mb.hatch_min"), "no energy hatch: " + err);
        // a third energy hatch
        MfgPlan three = def;
        for (int k = 0; k < 2; k++) three = three.with(firstCasing(three, -1), MfgPlan.Kind.PORT_FE);
        h.assertTrue(three.groupCount("fe") == 3, "three energy hatches planned");
        build(level, three, c, f);
        err = ((FabBlockEntity) level.getBlockEntity(c)).tryForm();
        h.assertTrue(err != null && err.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc2 && tc2.getKey().equals("message.mcautomation.mb.hatch_max"), "three energy hatches: " + err);
        // two energy hatches are fine, and a hand placed hatch replacing a casing next to a formed machine does not break it
        MfgPlan two = def.with(firstCasing(def, -1), MfgPlan.Kind.PORT_FE);
        build(level, two, c, f);
        h.assertTrue(((FabBlockEntity) level.getBlockEntity(c)).tryForm() == null, "two energy hatches form");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void customPlanPrintsWhereTheHatchesWere(GameTestHelper h) {
        MfgPlan def = MfgPlan.of("sls");
        MbLayout l = def.layout;
        int cell = firstCasing(def, -1);
        MfgPlan custom = def.with(cell, MfgPlan.Kind.PORT_FLUID_IN);
        // the plan item keeps the layout and the print builds it
        ItemStack stack = new ItemStack(MfgPlanItem.PLAN.get());
        MfgPlanItem.setMachine(stack, "sls");
        h.assertTrue(MfgPlanItem.plan(stack) == def, "a fresh plan is the default layout");
        h.assertTrue(MfgPlanItem.setCell(stack, cell, MfgPlan.Kind.PORT_FLUID_IN) && MfgPlanItem.plan(stack).code().equals(custom.code()), "the stack stores the hatch layout");
        h.assertTrue(!MfgPlanItem.setCell(stack, idx(l, l.cx, l.cy, l.cz), MfgPlan.Kind.PORT_FLUID_IN), "the controller cell is refused");
        MfgPlanItem.setMachine(stack, "fdm");
        h.assertTrue(!MfgPlanItem.plan(stack).isCustom(), "another machine keeps its own layout");
        MfgPlanItem.setMachine(stack, "sls");
        h.assertTrue(MfgPlanItem.plan(stack).isCustom(), "and the first one is still custom");
        var a = anchorFor(h, l, 5);
        var p = player(h, true, a);
        var r = MfgPlanBuilder.build(h.getLevel(), p, MfgPlanItem.plan(stack), a, null);
        h.assertTrue(r.formed() && r.placed() == def.total() - def.count(MfgPlan.Kind.AIR), "custom print forms: " + r);
        h.assertTrue(h.getLevel().getBlockState(cellPos(l, a.ctrl(), a.facing(), cell)).getBlock() == MfgPlan.block(l, MfgPlan.Kind.PORT_FLUID_IN), "the fluid input hatch stands on the chosen cell");
        MfgPlanItem.resetCells(stack);
        h.assertTrue(MfgPlanItem.plan(stack) == def, "reset gives the default layout back");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void fluidHatchesAreOneWay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MfgPlan def = MfgPlan.of("vmc");
        MbLayout l = def.layout;
        MfgPlan plan = def.with(firstCasing(def, -1), MfgPlan.Kind.PORT_FLUID_IN);
        plan = plan.with(firstCasing(plan, -1), MfgPlan.Kind.PORT_FLUID_OUT);
        BlockPos c = origin(h).offset(-3, 0, 10);
        build(level, plan, c, Direction.NORTH);
        var be = (FabBlockEntity) level.getBlockEntity(c);
        h.assertTrue(be.tryForm() == null, "forms with a fluid in and a fluid out hatch");
        BlockPos in = null, out = null;
        for (int i = 0; i < l.cells(); i++) {
            var k = plan.kind(i % l.w, i / l.w % l.d, i / (l.w * l.d));
            if (k == MfgPlan.Kind.PORT_FLUID_IN) in = cellPos(l, c, Direction.NORTH, i);
            if (k == MfgPlan.Kind.PORT_FLUID_OUT) out = cellPos(l, c, Direction.NORTH, i);
        }
        var fin = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, in, null);
        var fout = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, out, null);
        var water = new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500);
        h.assertTrue(fout.fill(water, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 0, "the output hatch takes nothing");
        h.assertTrue(fin.fill(water, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE) == 500, "the input hatch fills the tank");
        h.assertTrue(fin.drain(100, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty(), "the input hatch gives nothing back");
        h.assertTrue(fout.drain(200, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).getAmount() == 200 && be.coolant.getFluidAmount() == 300, "the output hatch drains the tank");
        h.succeed();
    }
}
