package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.mfg.FabBlock;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import com.jambonbeurre78.automation.mfg.MfgPlan.Status;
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
@GameTestHolder(Automation.MODID)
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
}
