package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import com.jambonbeurre78.automation.electrotech.core.Solver;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** What a click on a cabinet does: the door, the devices, the wiring tool. Runs on the server. */
public final class Interact {
    private Interact() {}

    /** How close (px) a click must be to a terminal to take it. */
    public static final double REACH = 1.6;
    private static final int[] OVERLOAD_STEPS = {250, 500, 1000, 1500, 2000, 3000, 4000};
    private static final int[] TIMER_STEPS = {1, 2, 3, 5, 10, 20, 30, 60};

    /** Items this module reacts to when they are used on a cabinet. */
    public static boolean handles(ItemStack s) {
        return s.getItem() instanceof ComponentItem || s.getItem() instanceof WiringToolItem || PlcBridge.typeOf(s) != null;
    }

    private static void say(Player p, String key, Object... args) {
        p.displayClientMessage(Component.translatable(key, args), true);
    }

    public static void setOpen(CabinetBlockEntity be, boolean open) {
        var level = be.getLevel();
        CabinetKind k = be.kind();
        for (int x = 0; x < k.bw; x++)
            for (int y = 0; y < k.bh; y++) {
                var p = CabinetBlock.partPos(be.getBlockPos(), be.facing(), x, y);
                var s = level.getBlockState(p);
                if (s.getBlock() instanceof CabinetBlock) level.setBlock(p, s.setValue(CabinetBlock.OPEN, open), Block.UPDATE_ALL);
            }
        level.playSound(null, be.getBlockPos(), open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 1.3f);
        be.sync();
    }

    /** The place on the plate a player is looking at: {u, v} in px at the depth of the devices (door open) or of the door. */
    @Nullable
    public static double[] look(CabinetBlockEntity be, Player p, boolean open) {
        CabinetKind k = be.kind();
        Vec3 eye = p.getEyePosition();
        return Geometry.pick(be.getBlockPos(), be.facing(), k, eye, p.getViewVector(1f), open ? k.terminalDepth() : 0);
    }

    /** An empty hand (or an item this module does not use). */
    public static void useEmpty(CabinetBlockEntity be, Player p) {
        boolean open = be.isOpen();
        double[] uv = look(be, p, open);
        int[] cell = uv == null ? null : Geometry.cellAt(be.kind(), uv[0], uv[1]);
        Comp c = cell == null ? null : Geometry.compAt(be.comps, cell[0], cell[1]);
        if (c != null && (open || c.type.panel) && !(open && p.isShiftKeyDown() && false)) {
            operate(be, c, p);
            return;
        }
        setOpen(be, !open);
    }

    /** A device was clicked: press it, turn it, reset it. */
    public static void operate(CabinetBlockEntity be, Comp c, Player p) {
        boolean back = p.isShiftKeyDown();
        String name = "electrotech.component." + c.type.id;
        switch (c.type.kind) {
            case PB_NO, PB_NC -> c.pressed = Solver.PRESS_TICKS;
            case ESTOP -> {
                c.latched = !c.latched;
                say(p, c.latched ? "electrotech.msg.estop_pressed" : "electrotech.msg.estop_released");
            }
            case SEL2, KEY -> {
                c.pos ^= 1;
                say(p, "electrotech.msg.position", Component.translatable(name), c.pos);
            }
            case SEL3 -> {
                c.pos = Math.floorMod(c.pos + (back ? -1 : 1), 3);
                say(p, "electrotech.msg.position", Component.translatable(name), c.pos);
            }
            case MCB -> {
                if (c.tripped) {
                    c.tripped = false;
                    say(p, "electrotech.msg.reset");
                } else {
                    c.pos ^= 1;
                    say(p, c.pos > 0 ? "electrotech.msg.breaker_on" : "electrotech.msg.breaker_off");
                }
            }
            case OVERLOAD -> {
                if (c.tripped) {
                    if (c.heat <= 0.5f) {
                        c.tripped = false;
                        say(p, "electrotech.msg.reset");
                    } else say(p, "electrotech.msg.hot");
                } else {
                    c.setting = step(OVERLOAD_STEPS, c.setting, back);
                    say(p, "electrotech.msg.setting_fe", c.setting);
                }
            }
            case FUSE -> {
                if (c.tripped) {
                    c.tripped = false;
                    say(p, "electrotech.msg.fuse_replaced");
                } else {
                    c.setting = step(OVERLOAD_STEPS, c.setting, back);
                    say(p, "electrotech.msg.setting_fe", c.setting);
                }
            }
            case TIMER -> {
                if (back) {
                    c.mode ^= 1;
                    say(p, c.mode == 0 ? "electrotech.msg.on_delay" : "electrotech.msg.off_delay");
                } else {
                    c.setting = step(TIMER_STEPS, c.setting, false);
                    say(p, "electrotech.msg.setting_s", c.setting);
                }
            }
            case POT -> {
                c.setting = Math.floorMod(c.setting + (back ? -1 : 1), 16);
                say(p, "electrotech.msg.level", c.setting);
            }
            case PSU -> {
                if (c.tripped) {
                    c.tripped = false;
                    say(p, "electrotech.msg.reset");
                }
            }
            case CPU -> {
                c.pos ^= 1;
                say(p, c.pos == 1 ? "electrotech.msg.run" : "electrotech.msg.stop");
            }
            default -> {
                return;
            }
        }
        click(be);
        be.changed(false);
    }

    private static int step(int[] steps, int now, boolean back) {
        int i = 0;
        for (int k = 0; k < steps.length; k++) if (steps[k] <= now) i = k;
        return steps[Math.floorMod(i + (back ? -1 : 1), steps.length)];
    }

    private static void click(CabinetBlockEntity be) {
        be.getLevel().playSound(null, be.getBlockPos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5f, 1.5f);
    }

    /** A device (or rack module) or the wiring tool in hand. */
    public static void useItem(CabinetBlockEntity be, Player p, InteractionHand hand, ItemStack stack) {
        if (!be.isOpen()) {
            setOpen(be, true);
            return;
        }
        double[] uv = look(be, p, true);
        if (uv == null) return;
        if (stack.getItem() instanceof WiringToolItem) {
            tool(be, p, stack, uv);
            return;
        }
        ComponentType type = stack.getItem() instanceof ComponentItem ci ? ci.type : PlcBridge.typeOf(stack);
        int[] cell = Geometry.cellAt(be.kind(), uv[0], uv[1]);
        if (type == null || cell == null) return;
        // the cursor is on the middle of the device: its anchor is a little left and below
        Comp c = be.place(type, cell[0] - (type.w - 1) / 2, cell[1] - (type.h - 1) / 2, stack);
        if (c == null) {
            say(p, "electrotech.msg.no_room");
            return;
        }
        if (!p.getAbilities().instabuild) stack.shrink(1);
        click(be);
        say(p, "electrotech.msg.placed", Component.translatable("electrotech.component." + type.id));
    }

    /** "K1:A1" style name of a terminal. */
    public static Component terminalName(Comp c, int term) {
        return Component.translatable("electrotech.msg.terminal", Component.translatable("electrotech.component." + c.type.id), c.terminalName(term));
    }

    private static void tool(CabinetBlockEntity be, Player p, ItemStack tool, double[] uv) {
        CabinetKind k = be.kind();
        int[] t = Geometry.terminalAt(k, be.comps, uv[0], uv[1], REACH);
        if (WiringToolItem.tester(tool)) {
            if (t == null) return;
            Comp c = be.comps.get(t[0]);
            var snap = be.network().snapshot;
            if (snap == null) {
                be.tickNetwork(be.getLevel().getGameTime());
                snap = be.network().snapshot;
            }
            int st = snap == null ? Solver.FLOAT : snap.status(be.id(), c.id, t[1]);
            float an = snap == null ? 0 : snap.analog(be.id(), c.id, t[1]);
            Component state = Component.translatable("electrotech.potential." + (st == Solver.LIVE ? "live" : st == Solver.ZERO ? "zero" : st == Solver.SHORT ? "short" : "float"));
            if (an > 0) p.displayClientMessage(Component.translatable("electrotech.msg.tester_analog", terminalName(c, t[1]), state, Math.round(an)), true);
            else p.displayClientMessage(Component.translatable("electrotech.msg.tester", terminalName(c, t[1]), state), true);
            be.highlightNet(c.id, t[1], be.getLevel().getGameTime() + 200);
            return;
        }
        if (p.isShiftKeyDown()) {
            if (t != null) {
                Comp c = be.comps.get(t[0]);
                Wire w = be.lastWire(c.id, t[1]);
                if (w == null) return;
                be.removeWire(w);
                give(p, new ItemStack(Electrotech.WIRE_ITEMS[w.color()].get()));
                say(p, "electrotech.msg.wire_cut", terminalName(c, t[1]));
            } else {
                int[] cell = Geometry.cellAt(k, uv[0], uv[1]);
                Comp c = cell == null ? null : Geometry.compAt(be.comps, cell[0], cell[1]);
                if (c == null) return;
                give(p, be.remove(c));
                say(p, "electrotech.msg.removed", Component.translatable("electrotech.component." + c.type.id));
            }
            click(be);
            return;
        }
        if (t == null) return;
        Comp c = be.comps.get(t[0]);
        long[] first = WiringToolItem.pending(tool);
        if (first == null || first.length != 3) {
            WiringToolItem.setPending(tool, new long[]{be.id(), c.id, t[1]});
            say(p, "electrotech.msg.wire_from", terminalName(c, t[1]));
            return;
        }
        WiringToolItem.setPending(tool, null);
        if (first[0] == be.id() && first[1] == c.id && first[2] == t[1]) {
            say(p, "electrotech.msg.wire_cancel");
            return;
        }
        int col = WiringToolItem.color(tool);
        if (!p.getAbilities().instabuild && !take(p, Electrotech.WIRE_ITEMS[col].get())) {
            say(p, "electrotech.msg.no_wire", Component.translatable("electrotech.color." + Wire.COLOR_NAME[col]));
            return;
        }
        double dist = Math.sqrt(net.minecraft.core.BlockPos.of(first[0]).distSqr(be.getBlockPos()));
        Wire w = Wire.of(first[0], (int) first[1], (int) first[2], be.id(), c.id, t[1], col);
        if (dist > CabinetBlockEntity.WIRE_RANGE || !be.addWire(w)) {
            if (!p.getAbilities().instabuild) give(p, new ItemStack(Electrotech.WIRE_ITEMS[col].get()));
            say(p, dist > CabinetBlockEntity.WIRE_RANGE ? "electrotech.msg.too_far" : "electrotech.msg.wire_refused");
            return;
        }
        click(be);
        say(p, "electrotech.msg.wired", terminalName(c, t[1]));
    }

    private static boolean take(Player p, net.minecraft.world.item.Item item) {
        for (ItemStack s : p.getInventory().items)
            if (s.is(item)) {
                s.shrink(1);
                return true;
            }
        return false;
    }

    private static void give(Player p, ItemStack s) {
        if (!s.isEmpty() && !p.getInventory().add(s)) p.drop(s, false);
    }
}
