package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.NetTopology;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlock;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The patch cabinet as a router between sub-networks, on a realistic ME network (controller, drive, interface, energy source):
 * run alone with {@code ./gradlew runGameTestServer -Pgt_ns=mcanet}. Own namespace, so the whole suite is not needed.
 */
@GameTestHolder(NetRoutingTests.NS)
@PrefixGameTestTemplate(false)
public final class NetRoutingTests {
    public static final String NS = "mcanet";

    private NetRoutingTests() {}

    static SectionBlockEntity plc(ServerLevel level, BlockPos p, Direction facing) {
        BlockState s = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, facing);
        level.setBlock(p, s, Block.UPDATE_ALL);
        level.setBlock(p.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity be = (SectionBlockEntity) level.getBlockEntity(p);
        be.slots.setStackInSlot(0, new ItemStack(Automation.module(ModuleKind.PSU)));
        be.slots.setStackInSlot(1, new ItemStack(Automation.module(ModuleKind.CPU)));
        return be;
    }

    static void patch(ServerLevel level, BlockPos lower, Direction front) {
        var pc = Automation.PATCH_CABINET.get();
        level.setBlock(lower, pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front), Block.UPDATE_ALL);
        level.setBlock(lower.above(), pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front).setValue(PatchCabinetBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    static void ae2(ServerLevel level, BlockPos p, String id) {
        level.setBlock(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState(), Block.UPDATE_ALL);
    }

    static void st(com.jambonbeurre78.automation.plc.Plc p, String source) {
        p.select(0);
        int idx = p.addBlock();
        p.blocks.get(idx).st = source;
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.CALL;
        p.outOp[0] = idx;
    }

    static double var(SectionBlockEntity cab, String name) {
        return cab.plc.blocks.get(1).compiled.get(name);
    }

    static final int MW0 = Operand.of(Operand.MW, 0), MW1 = Operand.of(Operand.MW, 1), M0 = Operand.of(Operand.M, 0);

    /**
     * A real ME network between two PLCs behind a patch cabinet each: cable at the uplink (upper, back) side, an ME controller, a
     * drive, an interface and a creative energy cell on it. Remote tags go both ways, the sub-networks stay isolated.
     *   x=0 PLC B | x=1 patch B (front west) | cable x=2..13 (upper level) | x=14 patch A (front east) | x=15 PLC A
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void routingOnAControllerNetwork(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 3));
        SectionBlockEntity b = plc(level, o, Direction.SOUTH);
        patch(level, o.east(1), Direction.WEST);
        for (int x = 2; x <= 13; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(6).above().north(), "ae2:controller");
        ae2(level, o.east(8).above().north(), "ae2:interface");
        ae2(level, o.east(10).above().north(), "ae2:drive");
        ae2(level, o.east(7).above().south(), "ae2:creative_energy_cell");
        patch(level, o.east(14), Direction.EAST);
        SectionBlockEntity a = plc(level, o.east(15), Direction.SOUTH);
        h.runAtTickTime(3, () -> {
            a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            a.plc.tags.put(MW0, new String[]{"Level", "#shared"});
            a.plc.tags.put(MW1, new String[]{"Setpoint", "#shared:rw"});
            a.setPlcName("ALPHA");
            a.programChanged();
            b.plc.tags.put(MW0, new String[]{"Demand", "#shared"});
            b.plc.tags.put(M0, new String[]{"Go", "#shared:rw"});
            b.setPlcName("BETA");
            st(b.plc, "VAR lvl : REAL; q : BOOL; END_VAR lvl := ALPHA.Level_R; q := ALPHA.Level_Q; ALPHA.Setpoint_R := 7.5;");
            b.programChanged();
            b.plc.running = true;
            st(a.plc, "VAR dem : REAL; q : BOOL; END_VAR dem := BETA.Demand_R; q := BETA.Demand_Q; BETA.Go := TRUE;");
            a.programChanged();
            a.plc.running = true;
            a.plc.mw[0] = 42f;
            b.plc.mw[0] = 17f;
            a.plc.start(false);
            b.plc.start(false);
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(a.fault() == Hardware.Fault.NONE && b.fault() == Hardware.Fault.NONE, "faults " + a.fault() + " / " + b.fault());
            var pa = (PatchCabinetBlockEntity) level.getBlockEntity(o.east(14));
            var pb = (PatchCabinetBlockEntity) level.getBlockEntity(o.east(1));
            h.assertTrue(pa.uplink() != null && pa.uplink() == pb.uplink(), "both uplinks are on the same ME grid");
            h.assertTrue(pa.uplinkHasController(), "the ME grid has its controller");
            h.assertTrue(a.grid() != null && b.grid() != null && a.grid() != b.grid() && a.grid() != pa.uplink() && b.grid() != pa.uplink(), "three grids");
            h.assertTrue(a.grid() == pa.grid() && b.grid() == pb.grid(), "each PLC is on the sub-network of its cabinet");
            var v = NetTopology.explore(a.grid(), 0);
            h.assertTrue(v.segs.size() == 2 && v.segs.get(1).up, "topology: A sees B, tunnel up: " + v.segs.size());
            h.assertTrue(var(b, "lvl") == 42.0 && var(b, "q") == 1, "B reads A: " + var(b, "lvl") + " q " + var(b, "q"));
            h.assertTrue(var(a, "dem") == 17.0 && var(a, "q") == 1, "A reads B: " + var(a, "dem") + " q " + var(a, "q"));
            h.assertTrue(a.plc.mw[1] == 7.5f, "B writes A: " + a.plc.mw[1]);
            h.assertTrue(b.plc.mem[0], "A writes B");
            h.succeed();
        });
    }

    /** Same plant, built in the worst order: the ME network last (cables then controller, energy), the patch cabinets before the PLCs. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void routingWhateverTheBuildOrder(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 3));
        patch(level, o.east(1), Direction.WEST);
        patch(level, o.east(14), Direction.EAST);
        SectionBlockEntity b = plc(level, o, Direction.SOUTH);
        SectionBlockEntity a = plc(level, o.east(15), Direction.SOUTH);
        h.runAtTickTime(20, () -> {
            for (int x = 13; x >= 2; x--) AutomationTests.meCable(level, o.east(x).above());
            ae2(level, o.east(7).above().south(), "ae2:creative_energy_cell");
            ae2(level, o.east(6).above().north(), "ae2:controller");
        });
        h.runAtTickTime(25, () -> {
            a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            a.plc.tags.put(MW0, new String[]{"Level", "#shared"});
            a.setPlcName("ALPHA");
            a.programChanged();
            b.plc.tags.put(M0, new String[]{"Go", "#shared:rw"});
            b.setPlcName("BETA");
            st(b.plc, "VAR lvl : REAL; END_VAR lvl := ALPHA.Level_R;");
            b.programChanged();
            st(a.plc, "BETA.Go := TRUE;");
            a.programChanged();
            a.plc.mw[0] = 42f;
            a.plc.start(false);
            b.plc.start(false);
        });
        h.runAtTickTime(300, () -> {
            h.assertTrue(a.fault() == Hardware.Fault.NONE && b.fault() == Hardware.Fault.NONE, "faults " + a.fault() + " / " + b.fault());
            h.assertTrue(var(b, "lvl") == 42.0, "B reads A: " + var(b, "lvl"));
            h.assertTrue(b.plc.mem[0], "A writes B");
            h.succeed();
        });
    }

    /**
     * A chain: PLC A | patch | ME 1 | patch | sub-network S (a PLC C) | patch | ME 2 | patch | PLC B. A reaches B across two tunnels (two
     * hops), by name, by PLC number and by address.
     */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void routingAcrossTwoTunnels(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 3));
        // x0 A, x1 patch (front W), cable x2..5 (ME 1), x6 patch (front E: S side), x7 S cabinet C, x8 patch (front W), cable x9..12 (ME 2), x13 patch (front E), x14 B
        SectionBlockEntity a = plc(level, o, Direction.SOUTH);
        patch(level, o.east(1), Direction.WEST);
        for (int x = 2; x <= 5; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(3).above().south(), "ae2:creative_energy_cell");
        patch(level, o.east(6), Direction.EAST);
        SectionBlockEntity c = plc(level, o.east(7), Direction.SOUTH);
        patch(level, o.east(8), Direction.WEST);
        for (int x = 9; x <= 12; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(10).above().south(), "ae2:creative_energy_cell");
        patch(level, o.east(13), Direction.EAST);
        SectionBlockEntity b = plc(level, o.east(14), Direction.SOUTH);
        h.runAtTickTime(3, () -> {
            for (var s : new SectionBlockEntity[]{a, b, c}) s.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.plc.tags.put(MW0, new String[]{"Level", "#shared"});
            b.setPlcName("FAR");
            b.programChanged();
            st(a.plc, "VAR n, k : REAL; q : BOOL; END_VAR n := FAR.Level_R; q := FAR.Level_Q; k := PLC_3.Level_R;");
            a.programChanged();
            b.plc.mw[0] = 9f;
            for (var s : new SectionBlockEntity[]{a, b, c}) s.plc.start(false);
        });
        h.runAtTickTime(300, () -> {
            var v = NetTopology.explore(a.grid(), 0);
            h.assertTrue(v.segs.size() == 3 && v.segs.get(2).hops == 2 && v.segs.get(2).up, "three segments, B two hops away: " + v.segs.size());
            h.assertTrue(var(a, "q") == 1 && var(a, "n") == 9.0, "A reads B over two tunnels: " + var(a, "n") + " q " + var(a, "q"));
            h.assertTrue(var(a, "k") == 9.0, "PLC_3: " + var(a, "k"));
            h.succeed();
        });
    }

    /** A BlockEntity replaced by a copy loaded from its own save (what a chunk reload does). */
    static void reload(ServerLevel level, BlockPos p) {
        var old = level.getBlockEntity(p);
        var tag = old.saveWithFullMetadata(level.registryAccess());
        var fresh = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(p, level.getBlockState(p), tag, level.registryAccess());
        level.setBlockEntity(fresh);
    }

    /** Remote tags whose names look like machine signals (Start, Running, Speed): typed and routed as tags of a PLC, not of a coupler. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void remoteTagsNamedLikeMachineSignals(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 3));
        SectionBlockEntity b = plc(level, o, Direction.SOUTH);
        patch(level, o.east(1), Direction.WEST);
        for (int x = 2; x <= 5; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(3).above().south(), "ae2:creative_energy_cell");
        patch(level, o.east(6), Direction.EAST);
        SectionBlockEntity a = plc(level, o.east(7), Direction.SOUTH);
        h.runAtTickTime(3, () -> {
            a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            a.plc.tags.put(M0, new String[]{"Start", "#shared:rw"});
            a.plc.tags.put(Operand.of(Operand.M, 1), new String[]{"Running", "#shared:rw"});
            a.plc.tags.put(MW0, new String[]{"Speed", "#shared:rw"});
            a.plc.tags.put(MW1, new String[]{"State", "#shared"});
            a.setPlcName("PUMP");
            a.programChanged();
            st(b.plc, "VAR r : BOOL; sp, stt : REAL; END_VAR PUMP.Start := TRUE; PUMP.Running := TRUE; PUMP.Speed_R := 5.0; r := PUMP.Running; sp := PUMP.Speed_R; stt := PUMP.State_R;");
            b.programChanged();
            a.plc.mw[1] = 3f;
            a.plc.start(false);
            b.plc.start(false);
        });
        h.runAtTickTime(250, () -> {
            h.assertTrue(b.plc.stErrors().isEmpty(), "ST errors: " + b.plc.stErrors());
            h.assertTrue(a.plc.mem[0] && a.plc.mem[1], "writes of Start / Running arrive: " + a.plc.mem[0] + " " + a.plc.mem[1]);
            h.assertTrue(a.plc.mw[0] == 5f, "Speed written: " + a.plc.mw[0]);
            h.assertTrue(var(b, "r") == 1 && var(b, "sp") == 5.0 && var(b, "stt") == 3.0, "reads: " + var(b, "r") + " " + var(b, "sp") + " " + var(b, "stt"));
            h.succeed();
        });
    }

    /** The whole plant reloaded from its saves (chunk unload / load): the routing comes back by itself. */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void routingSurvivesAReload(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 3));
        SectionBlockEntity b = plc(level, o, Direction.SOUTH);
        patch(level, o.east(1), Direction.WEST);
        for (int x = 2; x <= 5; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(3).above().south(), "ae2:creative_energy_cell");
        patch(level, o.east(6), Direction.EAST);
        SectionBlockEntity a = plc(level, o.east(7), Direction.SOUTH);
        h.runAtTickTime(3, () -> {
            a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            a.plc.tags.put(MW0, new String[]{"Level", "#shared"});
            a.setPlcName("ALPHA");
            a.programChanged();
            st(b.plc, "VAR lvl : REAL; END_VAR lvl := ALPHA.Level_R;");
            b.programChanged();
            a.plc.mw[0] = 42f;
            a.plc.start(false);
            b.plc.start(false);
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(var(b, "lvl") == 42.0, "before the reload: " + var(b, "lvl"));
            for (int x : new int[]{1, 6}) for (int y = 0; y <= 1; y++) reload(level, o.east(x).above(y));
        });
        h.runAtTickTime(110, () -> {
            var bb = (SectionBlockEntity) level.getBlockEntity(o);
            var aa = (SectionBlockEntity) level.getBlockEntity(o.east(7));
            reload(level, o);
            reload(level, o.east(7));
        });
        h.runAtTickTime(300, () -> {
            var bb = (SectionBlockEntity) level.getBlockEntity(o);
            var aa = (SectionBlockEntity) level.getBlockEntity(o.east(7));
            aa.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            bb.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            aa.plc.mw[0] = 77f;
        });
        h.runAtTickTime(450, () -> {
            var bb = (SectionBlockEntity) level.getBlockEntity(o);
            var aa = (SectionBlockEntity) level.getBlockEntity(o.east(7));
            h.assertTrue(bb.fault() == Hardware.Fault.NONE && aa.fault() == Hardware.Fault.NONE, "faults " + aa.fault() + " / " + bb.fault());
            h.assertTrue(bb.plc.running, "B runs again");
            h.assertTrue(var(bb, "lvl") == 77.0, "after the reload: " + var(bb, "lvl") + " links " + bb.netLinks());
            h.succeed();
        });
    }

    private static boolean lit(ServerLevel level, BlockPos lamp) {
        BlockState st = level.getBlockState(lamp);
        return st.getBlock() instanceof net.minecraft.world.level.block.RedstoneLampBlock && st.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT);
    }

    private static void lever(ServerLevel level, BlockPos p, boolean on) {
        level.setBlock(p, level.getBlockState(p).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, on), Block.UPDATE_ALL);
    }

    /**
     * /mca demo net_demo: four sub-networks on two ME networks, all running; lever 1 writes IP_10_30_1_10.Enable and the turning centre on C
     * runs; lever 2 writes CELL.Go two tunnels away and the robot of D moves the ingots; TANK (B) copies MACH.Running on its lamp; the
     * static addresses are in the directory, TANK has an automatic one.
     */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void netDemoWritesAcrossTheTunnels(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(com.jambonbeurre78.automation.demo.NetDemo.WIDTH / 2, 2, 3 + com.jambonbeurre78.automation.demo.NetDemo.DEPTH));
        BlockPos o = com.jambonbeurre78.automation.demo.NetDemo.origin(at);
        java.util.List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        for (int cx = (o.getX() - 3) >> 4; cx <= (o.getX() + com.jambonbeurre78.automation.demo.NetDemo.WIDTH + 3) >> 4; cx++)
            for (int cz = (o.getZ() - 3) >> 4; cz <= (o.getZ() + com.jambonbeurre78.automation.demo.NetDemo.DEPTH + 3) >> 4; cz++) {
                level.setChunkForced(cx, cz, true);
                forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        var lines = com.jambonbeurre78.automation.demo.Demos.build(level, at, "net_demo");
        h.assertTrue(lines != null && lines.size() >= 8 && lines.stream().noneMatch(c -> c.getString().contains("failed")), "demo said: " + lines);
        var D = com.jambonbeurre78.automation.demo.NetDemo.class;
        h.runAtTickTime(150, () -> {
            var cmd = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.cmd);
            var tank = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.tank);
            var mach = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.mach);
            var cell = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.cell);
            for (var pc : new SectionBlockEntity[]{cmd, tank, mach, cell}) {
                h.assertTrue(pc.plc.running && pc.fault() == Hardware.Fault.NONE && pc.plc.stErrors().isEmpty(),
                        pc.customName() + ": running " + pc.plc.running + " fault " + pc.fault() + " errors " + pc.plc.stErrors());
                h.assertTrue(pc.grid() != null, pc.customName() + ": on a grid");
            }
            h.assertTrue(cmd.grid() != tank.grid() && cmd.grid() != mach.grid() && mach.grid() != cell.grid() && tank.grid() != cell.grid(), "four separate sub-networks");
            var v = NetTopology.explore(cmd.grid(), 0);
            h.assertTrue(v.segs.size() == 4, "CMD sees four sub-networks: " + v.segs.size());
            for (var sg : v.segs) h.assertTrue(sg.up, "tunnel up to hops " + sg.hops);
            var dir = com.jambonbeurre78.automation.net.NetService.dir(level.getServer());
            h.assertTrue(dir.byIp(com.jambonbeurre78.automation.net.lan.Ip4.parse(com.jambonbeurre78.automation.demo.NetDemo.IP_MACH)).id.equals(mach.netIdentity().id), "MACH has its static address");
            h.assertTrue(dir.byIp(com.jambonbeurre78.automation.net.lan.Ip4.parse("10.10.1.1")) != null && dir.byIp(com.jambonbeurre78.automation.net.lan.Ip4.parse("10.30.1.2")) != null, "patch cabinets have addresses");
            var fab = (com.jambonbeurre78.automation.mfg.FabBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.machine);
            h.assertTrue(fab.isFormed(), "the turning centre is formed");
            h.assertTrue(fab.status != com.jambonbeurre78.automation.mfg.FabBlockEntity.ST_RUN, "idle until the lever is thrown: " + fab.status);
            checkOverview(h, level);
            lever(level, com.jambonbeurre78.automation.demo.NetDemo.leverMachine, true);
        });
        h.runAtTickTime(350, () -> {
            var mach = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.mach);
            var fab = (com.jambonbeurre78.automation.mfg.FabBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.machine);
            h.assertTrue(mach.plc.mem[0], "the remote write by address arrived (Enable)");
            h.assertTrue(fab.status == com.jambonbeurre78.automation.mfg.FabBlockEntity.ST_RUN || !fab.inv.getStackInSlot(com.jambonbeurre78.automation.mfg.FabInv.OUT).isEmpty(),
                    "the machine runs: status " + fab.status + " out " + fab.inv.getStackInSlot(com.jambonbeurre78.automation.mfg.FabInv.OUT));
            h.assertTrue(mach.plc.mem[1], "MACH reports Running");
            h.assertTrue(lit(level, com.jambonbeurre78.automation.demo.NetDemo.lampMachine), "CMD lamp: the machine is running (read back by address)");
            h.assertTrue(lit(level, com.jambonbeurre78.automation.demo.NetDemo.lampTank), "TANK lamp: the same, read by name from sub-network B");
            lever(level, com.jambonbeurre78.automation.demo.NetDemo.leverCell, true);
        });
        h.runAtTickTime(800, () -> {
            var cell = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.cell);
            h.assertTrue(cell.plc.mem[0], "CELL.Go written two tunnels away");
            var out = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.chestOut);
            boolean got = false;
            for (int i = 0; i < out.getContainerSize(); i++) got |= !out.getItem(i).isEmpty();
            h.assertTrue(got, "the robot moved something to the other chest");
            for (var c : forced) level.setChunkForced(c.x, c.z, false);
            h.succeed();
        });
    }


    /**
     * The network overview snapshot of the net_demo plant (called by {@link #netDemoWritesAcrossTheTunnels}, which owns the demo: two demos in
     * one world would share the address book): every PLC in its own sub-network (four, one per patch cabinet), the five patch cabinets, the
     * turning centre (sub-network of MACH) and the robot (sub-network of CELL), the static addresses, grouping, filter and encoding.
     */
    private static void checkOverview(GameTestHelper h, ServerLevel level) {
        var cmd = (SectionBlockEntity) level.getBlockEntity(com.jambonbeurre78.automation.demo.NetDemo.cmd);
        var rows = com.jambonbeurre78.automation.net.NetOverviewBuilder.build(cmd.grid(), level, null, cmd.getBlockPos(), 0);
        java.util.Map<String, com.jambonbeurre78.automation.net.NetOverview.Row> plc = new java.util.HashMap<>();
        int patches = 0;
        for (var r : rows) {
            if (r.isPlc()) plc.put(r.name(), r);
            if (r.kind().equals("patch")) patches++;
        }
        for (String n : new String[]{"CMD", "TANK", "MACH", "CELL"}) h.assertTrue(plc.containsKey(n), "the snapshot lists " + n + ": " + plc.keySet());
        h.assertTrue(patches == 5, "five patch cabinets: " + patches);
        java.util.Set<Integer> subs = new java.util.HashSet<>();
        for (var r : plc.values()) {
            subs.add(r.sub());
            h.assertTrue(r.state().equals("run") && r.inReach() && r.up(), r.name() + " runs and is reachable: " + r);
            h.assertTrue(r.tagLimit() > 0 && !r.mac().isEmpty() && !r.ip().isEmpty(), r.name() + " has a tag limit, a MAC and an address");
        }
        h.assertTrue(subs.size() == 4, "four PLCs in four sub-networks: " + subs);
        h.assertTrue(plc.get("CMD").sub() == 0 && plc.get("CMD").hops() == 0, "CMD is the sub-network of the laptop");
        h.assertTrue(plc.get("CMD").ip().equals(com.jambonbeurre78.automation.demo.NetDemo.IP_CMD) && plc.get("CMD").fixed(), "CMD keeps its fixed address");
        h.assertTrue(plc.get("MACH").ip().equals(com.jambonbeurre78.automation.demo.NetDemo.IP_MACH), "MACH address");
        h.assertTrue(plc.get("CELL").hops() == 2, "CELL is two tunnels away: " + plc.get("CELL").hops());
        h.assertTrue(plc.get("CMD").me() == plc.get("TANK").me() && plc.get("CMD").me() != plc.get("CELL").me(), "A and B share ME-1, D is on ME-2");
        var mach = com.jambonbeurre78.automation.net.NetOverviewBuilder.find(rows, com.jambonbeurre78.automation.net.NetOverviewBuilder.posId(com.jambonbeurre78.automation.demo.NetDemo.machine));
        var robot = com.jambonbeurre78.automation.net.NetOverviewBuilder.find(rows, com.jambonbeurre78.automation.net.NetOverviewBuilder.posId(com.jambonbeurre78.automation.demo.NetDemo.robot));
        h.assertTrue(mach != null && mach.kind().equals("machine") && mach.sub() == plc.get("MACH").sub(), "the turning centre is listed in the sub-network of MACH: " + mach);
        h.assertTrue(robot != null && robot.kind().equals("robot") && robot.sub() == plc.get("CELL").sub(), "the robot is listed in the sub-network of CELL: " + robot);
        // the grouping and the filter work on the real snapshot, and the NBT round trip keeps it
        var back = com.jambonbeurre78.automation.net.NetOverview.decode(com.jambonbeurre78.automation.net.NetOverview.encode(rows));
        h.assertTrue(back.equals(rows), "the snapshot survives its encoding");
        var onlyD = com.jambonbeurre78.automation.net.NetOverview.filter(rows, new com.jambonbeurre78.automation.net.NetOverview.Filter(-1, plc.get("CELL").sub(), "", ""));
        h.assertTrue(onlyD.stream().allMatch(r -> r.sub() == plc.get("CELL").sub()) && onlyD.stream().anyMatch(r -> r.name().equals("CELL")) && onlyD.stream().noneMatch(r -> r.name().equals("CMD")),
                "selecting a sub-network lists its devices only");
    }
}
