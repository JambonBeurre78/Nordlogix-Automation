package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** The ComputerCraft part of the tests: loaded only when CC is installed. */
final class CcTestBody {
    private CcTestBody() {}

    static void run(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos o = h.absolutePos(new BlockPos(2, 2, 2));
        BlockState st = Automation.SECTION.get().defaultBlockState().setValue(CabinetSectionBlock.FACING, Direction.SOUTH);
        level.setBlock(o, st, Block.UPDATE_ALL);
        level.setBlock(o.above(), st.setValue(CabinetSectionBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        SectionBlockEntity head = (SectionBlockEntity) level.getBlockEntity(o);
        int mw3 = com.jambonbeurre78.automation.plc.Operand.of(com.jambonbeurre78.automation.plc.Operand.MW, 3);
        head.plc.tags.put(mw3, new String[]{"Level", ""});
        head.plc.binds.add(new String[]{"mekanism:tank_0", "getFilledPercentage", "in", "%MW3"});
        var cap = level.getCapability(dan200.computercraft.api.peripheral.PeripheralCapability.get(), o, null);
        h.assertTrue(cap != null && cap.getType().equals("nx_plc"), "no peripheral on the section");
        var per = (com.jambonbeurre78.automation.compat.cc.PlcPeripheral) cap;
        try {
            per.writeTag("Level", 42.5);
            h.assertTrue(Math.abs(head.plc.mw[3] - 42.5f) < 1e-4 && ((Number) per.readTag("%MW3")).doubleValue() == 42.5, "write / read");
        } catch (Exception e) {
            h.fail(e.toString());
        }
        boolean refused = false;
        try {
            per.writeTag("%I0.0", true);
        } catch (Exception e) {
            refused = true;
        }
        h.assertTrue(refused, "an input was written");
        h.assertTrue(per.getBindings().size() == 1 && per.getBindings().get(0).get("tag").equals("%MW3"), "bindings");
        var methods = new java.util.HashMap<Object, Object>();
        methods.put(1.0, "getEnergy");
        methods.put(2.0, "getTemperature");
        var one = new java.util.HashMap<Object, Object>();
        one.put("name", "mekanism:digital_miner_0");
        one.put("type", "digitalMiner");
        one.put("methods", methods);
        var list = new java.util.HashMap<Object, Object>();
        list.put(1.0, one);
        per.publishPeripherals(list);
        h.assertTrue(head.ccPeripherals().size() == 1 && head.ccMethods().get(0).size() == 2, "publish");
    }
}
