package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.NetPage;
import com.jambonbeurre78.automation.net.NetService;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlock;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.net.lan.TagExchange.Quality;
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
 * Network level 1: two PLC cabinets, each behind a patch cabinet, joined by the ME network above (cable, an item node, an energy
 * source). Remote tags cross the tunnel; the tunnel going down gives bad quality and the fallback; addresses stay.
 */
@GameTestHolder(Automation.MODID)
@PrefixGameTestTemplate(false)
public final class NetworkTests {
    private NetworkTests() {}

    private static SectionBlockEntity cabinet(ServerLevel level, BlockPos p) {
        BlockState s = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH);
        level.setBlock(p, s, Block.UPDATE_ALL);
        level.setBlock(p.above(), s.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity be = (SectionBlockEntity) level.getBlockEntity(p);
        be.slots.setStackInSlot(0, new ItemStack(Automation.module(ModuleKind.PSU)));
        be.slots.setStackInSlot(1, new ItemStack(Automation.module(ModuleKind.CPU)));
        return be;
    }

    private static void patch(ServerLevel level, BlockPos lower, Direction front) {
        var pc = Automation.PATCH_CABINET.get();
        level.setBlock(lower, pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front), Block.UPDATE_ALL);
        level.setBlock(lower.above(), pc.defaultBlockState().setValue(PatchCabinetBlock.FACING, front).setValue(PatchCabinetBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    private static void ae2(ServerLevel level, BlockPos p, String id) {
        level.setBlock(p, BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id)).defaultBlockState(), Block.UPDATE_ALL);
    }

    private static void stProgram(com.jambonbeurre78.automation.plc.Plc p, String source) {
        p.select(0);
        int idx = p.addBlock();
        p.blocks.get(idx).st = source;
        p.outType[0] = com.jambonbeurre78.automation.plc.Plc.CALL;
        p.outOp[0] = idx;
    }

    private static double var(SectionBlockEntity cab, String name) {
        return cab.plc.blocks.get(1).compiled.get(name);
    }

    private static String diag(SectionBlockEntity b) {
        var g = b.grid();
        if (g == null) return "no grid";
        var v = com.jambonbeurre78.automation.net.NetTopology.explore(g, 0);
        StringBuilder sb = new StringBuilder("segs=" + v.segs.size());
        for (var s : v.segs) sb.append(" [hops " + s.hops + " up " + s.up + " heads " + s.heads.size() + " patches " + s.patches.size() + "]");
        for (var p : g.getMachines(PatchCabinetBlockEntity.class)) {
            var me = p.uplink();
            sb.append(" patch ").append(p.upper()).append(" me=").append(me == null ? "null" : me.size() + " powered " + me.getEnergyService().isNetworkPowered() + " boot " + me.getPathingService().isNetworkBooting()).append(" active " + p.nodeActive());
        }
        return sb.toString();
    }

    private static final int MW0 = Operand.of(Operand.MW, 0), MW1 = Operand.of(Operand.MW, 1), MW2 = Operand.of(Operand.MW, 2), M0 = Operand.of(Operand.M, 0);

    /**
     * x: B, patch cabinet 2 (front west), ME cable, item node, energy source, cable, patch cabinet 1 (front east), A. PLC B reads A's
     * exported tags, writes the read/write ones, cannot see the private one; the tunnel going down gives bad quality and holds the
     * last value; coming back restores it; a stopped PLC A gives bad quality too. The two sub-networks stay two AE2 grids.
     */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void tagsCrossThePatchCabinetTunnel(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 2));
        SectionBlockEntity b = cabinet(level, o);
        patch(level, o.east(1), Direction.WEST);
        for (int x = 2; x <= 7; x++) AutomationTests.meCable(level, o.east(x).above());
        ae2(level, o.east(4).above(), "ae2:interface");
        ae2(level, o.east(5).above(), "ae2:creative_energy_cell");
        patch(level, o.east(8), Direction.EAST);
        SectionBlockEntity a = cabinet(level, o.east(9));
        h.runAtTickTime(3, () -> {
            a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            b.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false);
            // A produces: Level (read only), Setpoint and Pump (read / write), Secret (private); the program lives on the CPU card
            a.plc.tags.put(MW0, new String[]{"Level", "#shared"});
            a.plc.tags.put(MW1, new String[]{"Setpoint", "#shared:rw"});
            a.plc.tags.put(MW2, new String[]{"Secret", "keep out"});
            a.plc.tags.put(M0, new String[]{"Pump", "#shared:rw"});
            a.setPlcName("FILL");
            a.programChanged();
            stProgram(b.plc, "VAR lvl, secret, viaNumber : REAL; q, sq, lq : BOOL; END_VAR "
                    + "lvl := FILL.Level_R; q := FILL.Level_Q; sq := FILL.Secret_Q; secret := FILL.Secret_R; lq := FILL.LINK_Q; viaNumber := PLC_2.Level_R; "
                    + "FILL.Setpoint_R := 7.5; FILL.Pump := TRUE; FILL.Level_R := 99.0;");
            h.assertTrue(b.plc.stErrors().isEmpty(), "ST errors: " + b.plc.stErrors());
            b.programChanged();
            b.plc.running = true;
            a.plc.mw[0] = 42f;
            a.plc.mw[2] = 13f;
            a.plc.start(false);
        });
        h.runAtTickTime(100, () -> {
            h.assertTrue(a.fault() == Hardware.Fault.NONE && b.fault() == Hardware.Fault.NONE, "faults " + a.fault() + " / " + b.fault());
            h.assertTrue(a.grid() != null && b.grid() != null && a.grid() != b.grid(), "the two sub-networks are two separate AE2 grids");
            h.assertTrue(var(b, "lvl") == 42.0, "remote read through the tunnel: " + var(b, "lvl") + " links " + b.netLinks() + " " + diag(b));
            h.assertTrue(var(b, "viaNumber") == 42.0, "PLC_2 is the other network's PLC: " + var(b, "viaNumber"));
            h.assertTrue(var(b, "q") == 1 && var(b, "lq") == 1, "good quality");
            h.assertTrue(var(b, "secret") == 0 && var(b, "sq") == 0, "a tag that is not exported does not exist for the others: " + var(b, "secret") + " / " + var(b, "sq"));
            h.assertTrue(a.plc.mw[1] == 7.5f && a.plc.mem[0], "remote write to the read / write tags: " + a.plc.mw[1] + " " + a.plc.mem[0]);
            h.assertTrue(a.plc.mw[0] == 42f, "a read only tag is not written by the other PLC: " + a.plc.mw[0]);
            // the PLC changes: the new value follows within the latency + refresh
            a.plc.mw[0] = 55f;
        });
        h.runAtTickTime(125, () -> {
            h.assertTrue(var(b, "lvl") == 55.0, "updated: " + var(b, "lvl"));
            // the ME grid loses its energy source: tunnel down
            level.setBlock(o.east(5).above(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        });
        h.runAtTickTime(130, () -> a.plc.mw[0] = 66f);
        h.runAtTickTime(220, () -> {
            h.assertTrue(var(b, "q") == 0 && var(b, "lq") == 0, "tunnel down: bad quality (grid unpowered)");
            h.assertTrue(var(b, "lvl") == 55.0, "bad quality: the last good value is held, not the new one: " + var(b, "lvl"));
            var links = b.netLinks();
            h.assertTrue(links.size() >= 3, "the page lists the remote tags in use: " + links.size());
            ae2(level, o.east(5).above(), "ae2:creative_energy_cell");
        });
        h.runAtTickTime(320, () -> {
            h.assertTrue(var(b, "q") == 1, "tunnel back: good quality again");
            h.assertTrue(var(b, "lvl") == 66.0, "and the value is current: " + var(b, "lvl"));
            // the remote PLC stops
            a.plc.stop();
        });
        h.runAtTickTime(400, () -> {
            h.assertTrue(var(b, "q") == 0, "remote PLC stopped: bad quality");
            h.assertTrue(b.plc.running, "the PLC that reads goes on running (never a crash)");
            h.succeed();
        });
    }

    /** Addresses are made on demand, are unique, stay through a save, and a duplicate fixed address is refused with a clear result. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void addressesAreStableAndUnique(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 2));
        SectionBlockEntity a = cabinet(level, o);
        SectionBlockEntity b = cabinet(level, o.offset(0, 0, 4));
        patch(level, o.offset(5, 0, 0), Direction.WEST);
        PatchCabinetBlockEntity pc = (PatchCabinetBlockEntity) level.getBlockEntity(o.offset(5, 0, 0));
        h.runAtTickTime(10, () -> {
            h.assertTrue(!a.netIdentity().has() && !b.netIdentity().has() && !pc.netIdentity().has(), "nothing is made for devices nobody asked about");
            var ea = a.ensureNet();
            var eb = b.ensureNet();
            var ep = NetService.ensure(pc);
            h.assertTrue(ea != null && eb != null && ep != null && ea.ip != null && eb.ip != null && ep.ip != null, "addresses");
            h.assertTrue(!ea.ip.equals(eb.ip) && !ea.ip.equals(ep.ip) && !eb.ip.equals(ep.ip), "unique: " + ea.ip + " " + eb.ip + " " + ep.ip);
            h.assertTrue(!ea.fixed && ea.mac() != eb.mac(), "automatic by default, one MAC each");
            // the test world is kept between runs: a fresh address each time
            String text = "192.168." + (System.nanoTime() % 200 + 20) + "." + (System.nanoTime() / 1000 % 200 + 20);
            Ip4 want = Ip4.parse(text);
            var setA = NetPage.setAddress(a, text);
            h.assertTrue(setA.outcome() == NetPage.Outcome.OK, "set: " + setA);
            var dup = NetPage.setAddress(b, text);
            h.assertTrue(dup.outcome() == NetPage.Outcome.DUPLICATE && !dup.holder().isEmpty(), "a second device cannot take the same address: " + dup);
            h.assertTrue(NetPage.setAddress(b, "999.1.1.1").outcome() == NetPage.Outcome.BAD_IP, "bad address");
            h.assertTrue(b.netIdentity().fixed == null, "nothing changed on the refused device");
            h.assertTrue(NetService.dir(level.getServer()).byIp(want).id.equals(a.netIdentity().id), "the directory answers");
            // the id and the fixed address survive a save and a load (also the other sections' copies)
            var tag = a.saveWithFullMetadata(level.registryAccess());
            level.removeBlock(o, false);
            level.removeBlock(o.above(), false);
            SectionBlockEntity fresh = cabinet(level, o);
            fresh.loadWithComponents(tag, level.registryAccess());
            h.assertTrue(fresh.netIdentity().id.equals(ea.id) && want.equals(fresh.netIdentity().fixed), "identity restored from the save");
            var again = fresh.ensureNet();
            h.assertTrue(again.mac() == ea.mac() && want.equals(again.ip) && again.fixed, "same MAC and address after the reload");
            // a clone (same save at another place) does not steal the address: it gets a new id
            SectionBlockEntity twin = cabinet(level, o.offset(8, 0, 0));
            twin.loadWithComponents(tag, level.registryAccess());
            var et = twin.ensureNet();
            h.assertTrue(!twin.netIdentity().id.equals(ea.id) && !want.equals(et.ip), "a copy gets its own identity: " + et.ip);
            h.succeed();
        });
    }

    /** A save of 1.0.1 (no network keys) loads, and an unused network does no work and writes nothing. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void oldSavesAndUnusedNetworkDoNothing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(1, 2, 2));
        SectionBlockEntity a = cabinet(level, o);
        h.runAtTickTime(3, () -> a.energyIn.receiveEnergy(SectionBlockEntity.CAPACITY, false));
        h.runAtTickTime(60, () -> {
            var tag = a.saveWithFullMetadata(level.registryAccess());
            h.assertTrue(!tag.contains("NxNet"), "no network key until something asks for an address");
            h.assertTrue(a.netLinks().isEmpty() && !a.netIdentity().has(), "no remote tag, no address");
            h.assertTrue(NetService.dir(level.getServer()).get(java.util.UUID.randomUUID()) == null, "empty directory lookups are harmless");
            h.succeed();
        });
    }
}
