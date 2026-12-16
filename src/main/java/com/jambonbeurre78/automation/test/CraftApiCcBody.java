package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.mfg.MachineKind;
import com.jambonbeurre78.automation.mfg.Mfg;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;

/** The ComputerCraft part of the craft API tests: loaded only when CC is installed. */
final class CraftApiCcBody {
    private CraftApiCcBody() {}

    static void run(GameTestHelper h) throws Exception {
        BlockPos p = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlock(p, Mfg.MACHINES.get(MachineKind.LATHE).get().defaultBlockState(), Block.UPDATE_ALL);
        var cap = h.getLevel().getCapability(dan200.computercraft.api.peripheral.PeripheralCapability.get(), p, null);
        h.assertTrue(cap instanceof com.jambonbeurre78.automation.compat.cc.FabPeripheral && cap.getType().equals("nx_machine"), "nx_machine peripheral on the machine");
        var per = (com.jambonbeurre78.automation.compat.cc.FabPeripheral) cap;
        h.assertTrue(per.getApiVersion() == 1 && per.getKind().equals("lathe") && per.getStatus().equals("idle") && per.isFormed(), "basic reads");
        h.assertTrue(!per.getRecipes(false).isEmpty() && per.getPrograms().isEmpty(), "recipes listed, no key yet");
        per.stop();
        h.assertTrue(!per.isEnabled(), "stop");
        var r = per.requestCraft("mcautomation:steel_shaft", 4);
        h.assertTrue(Boolean.FALSE.equals(r.get("ok")) && r.get("state").equals("error"), "no pattern: refused cleanly " + r);
        per.cancelCraft();
        h.assertTrue(per.getCraft().get("state").equals("idle"), "reset");
        boolean threw = false;
        try { per.requestCraft("Not An Id", 1); } catch (dan200.computercraft.api.lua.LuaException e) { threw = true; }
        h.assertTrue(threw, "a bad item id is a Lua error");
    }
}
