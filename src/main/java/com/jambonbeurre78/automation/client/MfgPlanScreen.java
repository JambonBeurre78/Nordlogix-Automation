package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.mfg.MbLayout;
import com.jambonbeurre78.automation.mfg.MfgPlan;
import com.jambonbeurre78.automation.mfg.MfgPlan.Kind;
import com.jambonbeurre78.automation.mfg.MfgPlan.Status;
import com.jambonbeurre78.automation.mfg.MfgPlanBuildPayload;
import com.jambonbeurre78.automation.mfg.MfgPlanBuilder;
import com.jambonbeurre78.automation.mfg.MfgPlanCellPayload;
import com.jambonbeurre78.automation.mfg.MfgPlanItem;
import com.jambonbeurre78.automation.mfg.MfgPlanSelectPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Screen of the machine plan: pick one of the machining multiblocks, read it layer by layer (the layer slider, mouse wheel on the view),
 * turn the view, see the required blocks with counts and the port cells in their colours (FE yellow, item blue, fluid cyan, network white).
 * Opened on a controller it also compares the world with the plan: placed / missing / wrong cells, and per kind how many blocks are in place.
 * Everything is read from {@link MfgPlan}; nothing about a machine is written here.
 */
public class MfgPlanScreen extends Screen {
    private static final String K = "gui.mcautomation.plan.";
    private static final int W = 380, H = 276, LIST_W = 100, ROW = 17;
    private static final int PANEL = 0xFFC6CBD2, DARK = 0xFF373D45, LIGHT = 0xFFFFFFFF, INSET = 0xFF1E252E, TEXT = 0xFF303640, ACCENT = 0xFF2A5CAA;
    private static final int OK = 0xFF3DBE5A, MISSING = 0xFFD23C32, WRONG = 0xFFE8A020;

    private String machine;
    @Nullable private final BlockPos anchor;
    @Nullable private final Direction facing;
    @Nullable private final String anchorMachine;
    private int layer;
    private int rot;
    private boolean dragging;
    private int left, top;
    private Status[] status;
    private Button print, reset;

    private MfgPlanScreen(String machine, @Nullable BlockPos anchor, @Nullable Direction facing) {
        super(Component.translatable(K + "title"));
        this.machine = machine;
        this.anchor = anchor;
        this.facing = facing;
        this.anchorMachine = anchor == null ? null : machine;
    }

    public static void open(String machine, @Nullable BlockPos anchor, @Nullable Direction facing) {
        Minecraft.getInstance().setScreen(new MfgPlanScreen(machine, anchor, facing));
    }

    /** The plan shown: the hatch layout of the plan in hand when it is of this machine, else the default one. */
    private MfgPlan plan() {
        var p = Minecraft.getInstance().player;
        if (p != null) {
            var held = heldPlan(p);
            if (held != null && MfgPlanItem.machine(held).equals(machine)) return MfgPlanItem.plan(held);
        }
        return MfgPlan.of(machine);
    }

    @Nullable
    private static net.minecraft.world.item.ItemStack heldPlan(net.minecraft.world.entity.player.Player p) {
        var held = p.getMainHandItem().getItem() instanceof MfgPlanItem ? p.getMainHandItem() : p.getOffhandItem();
        return held.getItem() instanceof MfgPlanItem ? held : null;
    }

    /** Sends a cell change to the server and applies it to the plan in hand here too, so that the screen answers at once. */
    private void changeCell(MfgPlanCellPayload m) {
        var p = Minecraft.getInstance().player;
        var held = p == null ? null : heldPlan(p);
        if (held == null || !MfgPlanItem.machine(held).equals(machine)) return;
        if (MfgPlanCellPayload.apply(held, m)) PacketDistributor.sendToServer(m);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        addRenderableWidget(Button.builder(Component.translatable(K + "rotate"), b -> rot = (rot + 1) & 3)
                .bounds(left + 8, top + 176, LIST_W, 20).build());
        reset = addRenderableWidget(Button.builder(Component.translatable(K + "reset"), b -> changeCell(new MfgPlanCellPayload(machine, 0, 0)))
                .bounds(left + 8, top + 200, LIST_W, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(K + "reset.tip"))).build());
        print = addRenderableWidget(Button.builder(Component.translatable(K + "print"), b -> {
            PacketDistributor.sendToServer(MfgPlanBuildPayload.INSTANCE);
            onClose();
        }).bounds(left + 262, top + H - 26, W - 262 - 8, 18).build());
    }

    /** The projection of the plan in hand, when it is of the machine shown. */
    @Nullable
    private MfgPlanItem.Anchor projection() {
        var p = Minecraft.getInstance().player;
        if (p == null) return null;
        var held = p.getMainHandItem().getItem() instanceof MfgPlanItem ? p.getMainHandItem() : p.getOffhandItem();
        return held.getItem() instanceof MfgPlanItem && MfgPlanItem.machine(held).equals(machine) ? MfgPlanItem.anchor(held) : null;
    }

    private static boolean creative() {
        var p = Minecraft.getInstance().player;
        return p != null && p.getAbilities().instabuild;
    }

    // ---- geometry of the layer view
    private int gx() { return left + 114; }
    private int gy() { return top + 22; }
    private static final int GW = 140, GH = 112;

    /** Display size (columns, rows) of the view for the current rotation. */
    private int[] dims(MbLayout l) { return (rot & 1) == 0 ? new int[]{l.w, l.d} : new int[]{l.d, l.w}; }

    /** Display column and row of cell (x, y): the front of the machine at the bottom, turned clockwise by rot * 90 degrees. */
    private int[] toView(MbLayout l, int x, int y) {
        int c = x, r = l.d - 1 - y, cols = l.w, rows = l.d;
        for (int i = 0; i < rot; i++) {
            int nc = rows - 1 - r, nr = c;
            c = nc; r = nr;
            int t = cols; cols = rows; rows = t;
        }
        return new int[]{c, r};
    }

    private int cellSize(MbLayout l) {
        int[] d = dims(l);
        return Math.max(8, Math.min(26, Math.min((GW - 8) / d[0], (GH - 8) / d[1])));
    }

    @Nullable
    private int[] cellAt(double mx, double my) {
        MbLayout l = plan().layout;
        int cs = cellSize(l);
        int[] d = dims(l);
        int ox = gx() + (GW - cs * d[0]) / 2, oy = gy() + (GH - cs * d[1]) / 2;
        int c = (int) Math.floor((mx - ox) / cs), r = (int) Math.floor((my - oy) / cs);
        if (mx < ox || my < oy || c < 0 || r < 0 || c >= d[0] || r >= d[1]) return null;
        for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            int[] v = toView(l, x, y);
            if (v[0] == c && v[1] == r) return new int[]{x, y};
        }
        return null;
    }

    // ---- drawing
    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DARK);
        g.fill(x, y, x + w - 1, y + h - 1, LIGHT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
    }

    private static void inset(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, LIGHT);
        g.fill(x, y, x + w - 1, y + h - 1, DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        panel(g, left, top, W, H);
    }

    private static String clip(net.minecraft.client.gui.Font f, Component c, int w) {
        String s = c.getString();
        return f.width(s) <= w ? s : f.plainSubstrByWidth(s, w - f.width("..")) + "..";
    }

    private static Component machineName(String id) { return Component.translatable(K + "machine." + id); }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        MfgPlan plan = plan();
        MbLayout l = plan.layout;
        layer = Math.max(0, Math.min(l.h - 1, layer));
        MfgPlanItem.Anchor proj = projection();
        status = minecraft == null || minecraft.level == null ? null
                : proj != null ? plan.scan(minecraft.level, proj.ctrl(), proj.facing())
                : anchor != null && machine.equals(anchorMachine) ? plan.scan(minecraft.level, anchor, facing) : null;
        boolean valid = plan.valid();
        print.active = proj != null && valid;
        print.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(K + (proj == null ? "print.none" : !valid ? "print.invalid" : "print.tip"))));
        reset.active = plan.isCustom();
        g.drawString(font, title, left + 8, top + 7, TEXT, false);

        // machine list
        inset(g, left + 8, top + 20, LIST_W, MbLayout.ORDER.size() * ROW + 2, INSET);
        for (int i = 0; i < MbLayout.ORDER.size(); i++) {
            String id = MbLayout.ORDER.get(i);
            int y = top + 21 + i * ROW;
            boolean sel = id.equals(machine), hov = mx >= left + 9 && mx < left + 8 + LIST_W - 1 && my >= y && my < y + ROW;
            if (sel) g.fill(left + 9, y, left + 7 + LIST_W, y + ROW, ACCENT);
            else if (hov) g.fill(left + 9, y, left + 7 + LIST_W, y + ROW, 0xFF39424E);
            g.drawString(font, clip(font, machineName(id), LIST_W - 8), left + 13, y + 5, sel ? 0xFFFFFFFF : 0xFFB8C0CC, false);
        }

        // layer view
        inset(g, gx() - 1, gy() - 1, GW + 2, GH + 2, INSET);
        int cs = cellSize(l);
        int[] d = dims(l);
        int ox = gx() + (GW - cs * d[0]) / 2, oy = gy() + (GH - cs * d[1]) / 2;
        for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            int[] v = toView(l, x, y);
            int px = ox + v[0] * cs, py = oy + v[1] * cs;
            Kind k = plan.kind(x, y, layer);
            Status st = status == null ? null : status[l.cellIndex(x, y, layer)];
            g.fill(px, py, px + cs, py + cs, 0xFF0C1015);
            int fill = k.colour;
            if (st == Status.MISSING) fill = dim(fill);
            g.fill(px + 1, py + 1, px + cs - 1, py + cs - 1, fill);
            if (st != null) {
                int c = st == Status.OK ? OK : st == Status.MISSING ? MISSING : WRONG;
                g.renderOutline(px, py, cs, cs, c);
                if (st != Status.OK) g.renderOutline(px + 1, py + 1, cs - 2, cs - 2, c);
            }
            String lab = label(k);
            if (!lab.isEmpty() && cs >= 12) g.drawString(font, lab, px + (cs - font.width(lab)) / 2 + 1, py + (cs - 8) / 2 + 1,
                    k == Kind.CONTROLLER ? 0xFFFFFFFF : 0xFF14181E, false);
        }
        // front edge marker (the front of the machine is the bottom edge of the unrotated view)
        int mw = cs * d[0], mh = cs * d[1];
        switch (rot & 3) {
            case 0 -> g.fill(ox, oy + mh + 2, ox + mw, oy + mh + 4, ACCENT);
            case 1 -> g.fill(ox - 4, oy, ox - 2, oy + mh, ACCENT);
            case 2 -> g.fill(ox, oy - 4, ox + mw, oy - 2, ACCENT);
            default -> g.fill(ox + mw + 2, oy, ox + mw + 4, oy + mh, ACCENT);
        }

        // layer slider
        int sy = top + 142, sx = gx(), sw = GW;
        g.drawString(font, Component.translatable(K + "layer", layer + 1, l.h), sx, sy - 1, TEXT, false);
        inset(g, sx, sy + 10, sw, 8, INSET);
        int seg = sw / l.h;
        for (int i = 0; i < l.h; i++) {
            int x0 = sx + i * seg + 1;
            g.fill(x0, sy + 12, x0 + seg - 2, sy + 16, i == layer ? ACCENT : 0xFF4A5461);
            if (i == layer) g.fill(x0, sy + 12, x0 + seg - 2, sy + 13, 0xFF6C94D4);
        }
        // status and totals line
        Component line;
        if (status != null) {
            int ok = 0, miss = 0, wrong = 0;
            for (Status s : status) { if (s == Status.OK) ok++; else if (s == Status.MISSING) miss++; else wrong++; }
            line = Component.translatable(K + "scan", ok, plan.total(), miss, wrong);
        } else {
            line = Component.translatable(K + "noscan");
        }
        g.drawString(font, font.plainSubstrByWidth(line.getString(), W - 16 - 0), left + 8, top + 162, status == null ? 0xFF59606B : TEXT, false);

        // right column: orientation, required blocks, ports
        int rx = left + 262, ry = top + 20, rw = W - 262 - 8;
        inset(g, rx, ry, rw, H - 20 - 8 - 26, INSET);
        int y = ry + 5;
        g.drawString(font, Component.translatable(K + "size", l.w, l.d, l.h, plan.total()), rx + 5, y, 0xFFE6EAF0, false);
        y += 11;
        g.drawString(font, Component.translatable(K + (proj != null ? "cost" : "required")), rx + 5, y, 0xFF8FA3BF, false);
        y += 10;
        for (Kind k : Kind.values()) {
            int need = plan.count(k);
            if (need == 0 || k == Kind.AIR) continue;
            g.fill(rx + 5, y + 1, rx + 11, y + 7, k.colour);
            int have = status == null ? -1 : have(plan, k);
            String num = have < 0 ? need + "x" : have + "/" + need;
            int col = have >= 0 && have < need ? 0xFFFF8A80 : 0xFFE6EAF0;
            if (proj != null) { // cost of printing: items in the inventory / blocks still to place
                int todo = need - Math.max(have, 0), inv = creative() ? Integer.MAX_VALUE : MfgPlanBuilder.count(minecraft.player, MfgPlan.block(l, k));
                num = (inv == Integer.MAX_VALUE ? "inf" : String.valueOf(inv)) + "/" + todo;
                col = inv < todo ? 0xFFFF8A80 : 0xFFE6EAF0;
            }
            g.drawString(font, num, rx + 15, y, col, false);
            g.drawString(font, clip(font, Component.translatable(K + "kind." + k.id), rw - 46), rx + 15 + 30, y, 0xFFB8C0CC, false);
            y += 9;
        }
        y += 3;
        g.drawString(font, Component.translatable(K + "hatches"), rx + 5, y, 0xFF8FA3BF, false);
        y += 10;
        for (String grp : MbLayout.GROUPS) {
            int n = plan.groupCount(grp);
            int[] lim = l.limit(grp);
            boolean bad = n < lim[0] || n > lim[1];
            String range = lim[0] == lim[1] ? "" + lim[0] : lim[0] + "-" + lim[1];
            g.drawString(font, n + " (" + range + ")", rx + 5, y, bad ? 0xFFFF8A80 : 0xFFE6EAF0, false);
            g.drawString(font, clip(font, Component.translatable(K + "group." + grp), rw - 56), rx + 15 + 30, y, bad ? 0xFFFF8A80 : 0xFFB8C0CC, false);
            y += 9;
        }
        // orientation hint under the right column
        g.drawString(font, clip(font, Component.translatable(K + "front", rot * 90), 140), gx(), top + 182, TEXT, false);

        // tooltip of the hovered cell
        int[] c = cellAt(mx, my);
        if (c != null) {
            Kind k = plan.kind(c[0], c[1], layer);
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatable(K + "kind." + k.id));
            MbLayout.Port p = plan.port(c[0], c[1], layer);
            if (p != null) tip.add(Component.translatable(K + "tip.port", Component.translatable(K + "io." + p.io()), Component.translatable(K + "face." + p.face())));
            tip.add(Component.translatable(K + "tip.cell", c[0], c[1], layer));
            if (k != Kind.CONTROLLER && Kind.cellChoices(plan.baseKind(c[0], c[1], layer)).size() > 1) tip.add(Component.translatable(K + "tip.click").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            if (status != null) tip.add(Component.translatable(K + "status." + status[l.cellIndex(c[0], c[1], layer)].name().toLowerCase(java.util.Locale.ROOT)));
            g.renderComponentTooltip(font, tip, mx, my);
        }
    }

    private int have(MfgPlan plan, Kind k) {
        MbLayout l = plan.layout;
        int n = 0;
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++)
            if (plan.kind(x, y, z) == k && status[l.cellIndex(x, y, z)] == Status.OK) n++;
        return n;
    }

    private static String label(Kind k) {
        return switch (k) {
            case CONTROLLER -> "C"; case PORT_FE -> "FE"; case PORT_ITEM_IN -> "In"; case PORT_ITEM_OUT -> "Ou"; case PORT_ITEM -> "IO";
            case PORT_FLUID_IN -> "Fi"; case PORT_FLUID_OUT -> "Fo"; case PORT_FLUID -> "Cl"; case PORT_NET -> "N"; default -> "";
        };
    }

    private static int dim(int argb) {
        int r = (argb >> 16 & 255) / 3, gr = (argb >> 8 & 255) / 3, b = (argb & 255) / 3;
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }

    // ---- input
    private void sliderTo(double mx) {
        int h = plan().layout.h;
        layer = Math.max(0, Math.min(h - 1, (int) ((mx - gx()) / (GW / (double) h))));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0 && mx >= left + 9 && mx < left + 7 + LIST_W && my >= top + 21) {
            int i = (int) ((my - top - 21) / ROW);
            if (i >= 0 && i < MbLayout.ORDER.size()) {
                String id = MbLayout.ORDER.get(i);
                if (!id.equals(machine)) {
                    machine = id;
                    layer = 0;
                    PacketDistributor.sendToServer(new MfgPlanSelectPayload(id));
                }
                return true;
            }
        }
        if ((button == 0 || button == 1) && cellAt(mx, my) instanceof int[] c) {
            MfgPlan plan = plan();
            Kind now = plan.kind(c[0], c[1], layer);
            if (now == Kind.CONTROLLER) return true;
            List<Kind> choices = Kind.cellChoices(plan.baseKind(c[0], c[1], layer));
            if (choices.size() < 2) return true; // a structure block no hatch can replace
            Kind next = choices.get(Math.floorMod(choices.indexOf(now) + (button == 0 ? 1 : -1), choices.size()));
            changeCell(new MfgPlanCellPayload(machine, plan.layout.cellIndex(c[0], c[1], layer), next.code));
            return true;
        }
        if (button == 0 && mx >= gx() && mx < gx() + GW && my >= top + 150 && my < top + 162) {
            dragging = true;
            sliderTo(mx);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) { sliderTo(mx); return true; }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0) {
            layer = Math.max(0, Math.min(plan().layout.h - 1, layer + (sy > 0 ? 1 : -1)));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == 82) { rot = (rot + 1) & 3; return true; } // R
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
