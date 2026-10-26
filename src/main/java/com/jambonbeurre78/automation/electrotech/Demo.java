package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.jambonbeurre78.automation.electrotech.core.ComponentType.*;

/** `/electrotech demo sealin|dol|plc`: ready wired cabinets in front of you, to look at and to try. */
public final class Demo {
    private Demo() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        var demo = Commands.literal("demo");
        for (String k : new String[]{"sealin", "dol", "plc"})
            demo.then(Commands.literal(k).executes(c -> {
                var src = c.getSource();
                var p = src.getPlayerOrException();
                Direction f = p.getDirection().getOpposite();
                BlockPos at = BlockPos.containing(p.position()).relative(p.getDirection(), 3);
                build(src.getLevel(), at, f, k);
                src.sendSuccess(() -> Component.translatable("electrotech.demo." + k), false);
                return 1;
            }));
        d.register(Commands.literal("electrotech").requires(s -> s.hasPermission(2)).then(demo));
    }

    /** A cabinet under construction: devices placed and wired by name. */
    private static final class Rig {
        final CabinetBlockEntity be;

        Rig(ServerLevel level, BlockPos o, CabinetKind kind, Direction facing) {
            CabinetBlock b = Electrotech.CABINETS.get(kind).get();
            Direction r = Geometry.right(facing);
            for (int x = 0; x < kind.bw; x++)
                for (int y = 0; y < kind.bh; y++) level.setBlock(o.relative(r, x).above(y), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            BlockState s = b.defaultBlockState().setValue(CabinetBlock.FACING, facing).setValue(CabinetBlock.OPEN, true);
            level.setBlock(o, s, Block.UPDATE_ALL);
            for (int x = 0; x < kind.bw; x++)
                for (int y = 0; y < kind.bh; y++)
                    if (x != 0 || y != 0) level.setBlock(o.relative(r, x).above(y), s.setValue(CabinetBlock.DX, x).setValue(CabinetBlock.DY, y), Block.UPDATE_ALL);
            be = (CabinetBlockEntity) level.getBlockEntity(o);
            be.energyIn.receiveEnergy(CabinetBlockEntity.CAPACITY, false);
        }

        Comp add(ComponentType t, int cx, int level) {
            return be.place(t, cx, level, ItemStack.EMPTY);
        }

        Comp add(ItemStack rack, int cx, int level) {
            return be.place(PlcBridge.typeOf(rack), cx, level, rack);
        }

        void wire(Comp a, String ta, Comp b, String tb, int color) {
            be.addWire(Wire.of(be.id(), a.id, a.type.index(ta), be.id(), b.id, b.type.index(tb), color));
        }

        void ctl(Comp a, String ta, Comp b, String tb) {
            wire(a, ta, b, tb, Wire.BLUE);
        }
    }

    public static void build(ServerLevel level, BlockPos at, Direction facing, String what) {
        switch (what) {
            case "sealin" -> {
                Rig r = new Rig(level, at, CabinetKind.FLOOR_CABINET, facing);
                Comp psu = r.add(PSU24, 0, 3), start = r.add(PB_START, 4, 3), stop = r.add(PB_STOP, 0, 2), es = r.add(ESTOP, 3, 2);
                Comp k1 = r.add(CONTACTOR, 0, 0), lamp = r.add(LAMP_GREEN, 4, 1), off = r.add(LAMP_RED, 4, 0);
                r.ctl(psu, "L+", es, "11");
                r.ctl(es, "12", stop, "11");
                r.ctl(stop, "12", start, "13");
                r.ctl(start, "14", k1, "A1");
                r.ctl(k1, "13", stop, "12");
                r.ctl(k1, "14", k1, "A1");
                r.ctl(k1, "A2", psu, "M");
                r.ctl(k1, "14", lamp, "X1");
                r.ctl(lamp, "X2", psu, "M");
                r.ctl(k1, "21", psu, "L+");
                r.ctl(k1, "22", off, "X1");
                r.ctl(off, "X2", psu, "M");
            }
            case "dol" -> {
                Rig r = new Rig(level, at, CabinetKind.DOUBLE_CABINET, facing);
                Comp psu = r.add(PSU24, 0, 3), start = r.add(PB_START, 4, 3), stop = r.add(PB_STOP, 7, 3), run = r.add(LAMP_GREEN, 10, 3), fault = r.add(LAMP_RED, 12, 3);
                Comp mains = r.add(MAINS, 0, 2), motor = r.add(MOTOR, 5, 2), k1 = r.add(CONTACTOR, 0, 0), ol = r.add(OVERLOAD, 4, 0);
                r.ctl(psu, "L+", stop, "11");
                r.ctl(stop, "12", start, "13");
                r.ctl(start, "14", k1, "A1");
                r.ctl(k1, "13", stop, "12");
                r.ctl(k1, "14", k1, "A1");
                r.ctl(k1, "A2", ol, "95");
                r.ctl(ol, "96", psu, "M");
                r.ctl(k1, "14", run, "X1");
                r.ctl(run, "X2", psu, "M");
                r.ctl(psu, "L+", ol, "97");
                r.ctl(ol, "98", fault, "X1");
                r.ctl(fault, "X2", psu, "M");
                for (int k = 1; k <= 3; k++) {
                    r.wire(mains, "L" + k, k1, "L" + k, Wire.RED);
                    r.wire(k1, "T" + k, ol, "L" + k, Wire.RED);
                    r.wire(ol, "T" + k, motor, k == 1 ? "U" : k == 2 ? "V" : "W", Wire.BLACK);
                }
            }
            default -> {
                Rig r = new Rig(level, at, CabinetKind.DOUBLE_CABINET, facing);
                Comp psu = r.add(new ItemStack(com.jambonbeurre78.automation.Automation.module(com.jambonbeurre78.automation.cabinet.ModuleKind.PSU)), 0, 1);
                Comp cpu = r.add(new ItemStack(com.jambonbeurre78.automation.Automation.module(com.jambonbeurre78.automation.cabinet.ModuleKind.CPU)), 4, 1);
                Comp di = r.add(new ItemStack(com.jambonbeurre78.automation.Automation.module(com.jambonbeurre78.automation.cabinet.ModuleKind.DI8)), 0, 2);
                Comp dq = r.add(new ItemStack(com.jambonbeurre78.automation.Automation.module(com.jambonbeurre78.automation.cabinet.ModuleKind.DO8)), 6, 2);
                Comp start = r.add(PB_START, 8, 1), stop = r.add(PB_STOP, 11, 1), k1 = r.add(CONTACTOR, 11, 2), lamp = r.add(LAMP_GREEN, 12, 0);
                // the program: Q0.0 follows I0.0, Q0.1 follows I0.1 (a memory card on the CPU module)
                Plc prog = new Plc();
                Plc.cellRow(prog, 0, 0, Plc.NO, Operand.of(Operand.I, 0));
                Plc.cellOut(prog, 0, Plc.COIL, Operand.of(Operand.Q, 0), 0);
                Plc.cellRow(prog, 1, 0, Plc.NC, Operand.of(Operand.I, 1));
                Plc.cellOut(prog, 1, Plc.COIL, Operand.of(Operand.Q, 1), 0);
                Hardware.writeProgram(cpu.stack, prog);
                r.ctl(psu, "L+", cpu, "L+");
                r.ctl(psu, "M", cpu, "M");
                r.ctl(psu, "L+", start, "13");
                r.ctl(start, "14", di, "I0");
                r.ctl(psu, "L+", stop, "11");
                r.ctl(stop, "12", di, "I1");
                r.ctl(di, "1M", psu, "M");
                r.ctl(psu, "L+", dq, "2L+");
                r.ctl(psu, "M", dq, "2M");
                r.ctl(dq, "Q0", k1, "A1");
                r.ctl(k1, "A2", psu, "M");
                r.ctl(dq, "Q1", lamp, "X1");
                r.ctl(lamp, "X2", psu, "M");
            }
        }
    }
}
