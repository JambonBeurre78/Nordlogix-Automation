package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.CabinetBlockEntity;
import com.jambonbeurre78.automation.menu.CabinetMenu;
import com.jambonbeurre78.automation.net.PlcActionPayload;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.Templates;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;

/**
 * The cabinet screen, simple mode: a ladder editor of 12 rungs (4 shown) with power flow drawn live in RUN, the I/O and
 * memory lamps, timers, RUN / STOP and the beginner templates. The full TIA-like editor is for the engineering station.
 * <p>
 * Contact: left click = none / NO / NC, right click or wheel = operand (sneak = back). Output: left click = instruction,
 * right click or wheel = operand, wheel over the preset = preset (sneak = fine).
 */
public class CabinetScreen extends AbstractContainerScreen<CabinetMenu> {
    private static final int W = 330, H = 222;
    private static final int LAD_X = 6, LAD_Y = 22, LAD_W = 250, RUNG_H = 46, SHOWN = 4;
    private static final int RAIL_L = 30, COL0 = 36, COL_W = 28, OUT_X = 206, RAIL_R = 250;
    private static final int ON = 0xFF20C04A, OFF = 0xFF505458, INK = 0xFF202020, PAPER = 0xFFF2F2EE;
    private int scroll;

    public CabinetScreen(CabinetMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Nullable
    private Plc plc() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(menu.pos) instanceof CabinetBlockEntity be ? be.plc : null;
    }

    private void send(int action, int rung, int index, int value) {
        PacketDistributor.sendToServer(new PlcActionPayload(menu.pos, action, rung, index, value));
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + W, y + H, 0xFFC6C6C6);
        g.fill(x, y, x + W, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + H, 0xFFFFFFFF);
        g.fill(x, y + H - 2, x + W, y + H, 0xFF555555);
        g.fill(x + W - 2, y, x + W, y + H, 0xFF555555);
        g.fill(x + LAD_X, y + LAD_Y, x + LAD_X + LAD_W, y + LAD_Y + SHOWN * RUNG_H + 2, 0xFF3A3D42);
        g.fill(x + LAD_X + 1, y + LAD_Y + 1, x + LAD_X + LAD_W - 1, y + LAD_Y + SHOWN * RUNG_H + 1, PAPER);
    }

    /** No darkening behind the panel: the open cabinet stays in view. */
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        renderBg(g, pt, mx, my);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        // drawn in render(): absolute coordinates are simpler for the editor
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        Plc p = plc();
        if (p == null) return;
        int x = leftPos, y = topPos;
        g.drawString(font, Component.translatable("screen.mcautomation.title"), x + 8, y + 7, 0xFF404040, false);
        // RUN / STOP switch
        boolean run = p.running;
        g.fill(x + 262, y + 4, x + 324, y + 18, 0xFF2A2C30);
        g.fill(x + (run ? 263 : 293), y + 5, x + (run ? 293 : 323), y + 17, run ? 0xFF20B048 : 0xFFB03028);
        g.drawCenteredString(font, run ? "RUN" : "STOP", x + (run ? 278 : 308), y + 7, 0xFFFFFFFF);
        g.drawString(font, run ? "STOP" : "RUN", x + (run ? 296 : 268), y + 7, 0xFF8A8E94, false);

        for (int i = 0; i < SHOWN; i++) {
            int r = scroll + i;
            if (r >= Plc.RUNGS) break;
            drawRung(g, p, r, x + LAD_X, y + LAD_Y + 1 + i * RUNG_H);
        }
        // scroll marks
        g.drawString(font, "▲", x + 8, y + LAD_Y + SHOWN * RUNG_H + 4, scroll > 0 ? INK : 0xFF9A9A9A, false);
        g.drawString(font, "▼", x + 20, y + LAD_Y + SHOWN * RUNG_H + 4, scroll < Plc.RUNGS - SHOWN ? INK : 0xFF9A9A9A, false);
        g.drawString(font, Component.translatable("screen.mcautomation.help"), x + 34, y + LAD_Y + SHOWN * RUNG_H + 4, 0xFF5A5A5A, false);

        drawStatus(g, p, x + 260, y + 24);

    }

    private void wire(GuiGraphics g, int x0, int x1, int y, boolean on) {
        g.fill(Math.min(x0, x1), y, Math.max(x0, x1), y + 1, on ? ON : OFF);
        if (on) g.fill(Math.min(x0, x1), y - 1, Math.max(x0, x1), y, 0x6620C04A);
    }

    private void drawRung(GuiGraphics g, Plc p, int r, int x, int y) {
        // an empty rung carries no power
        boolean run = p.running && (p.rowUsed(r, 0) || p.rowUsed(r, 1));
        g.drawString(font, String.valueOf(r + 1), x + 4, y + 4, 0xFF808080, false);
        g.fill(x + RAIL_L, y + 2, x + RAIL_L + 2, y + RUNG_H - 2, run ? ON : OFF);
        g.fill(x + RAIL_R - 2, y + 2, x + RAIL_R, y + RUNG_H - 2, OFF);
        boolean usedB = p.rowUsed(r, 1);
        boolean out = run && p.rungPower(r);
        for (int row = 0; row < 2; row++) {
            int ry = y + 15 + row * 18;
            if (row == 1 && !usedB) {
                // ghost slots of the parallel row
                for (int c = 0; c < Plc.COLS; c++) g.fill(x + COL0 + c * COL_W + 8, ry, x + COL0 + c * COL_W + 20, ry + 1, 0xFFD6D6D2);
                continue;
            }
            boolean pw = run;
            int cx = x + RAIL_L + 2;
            for (int c = 0; c < Plc.COLS; c++) {
                int cell = p.contacts[r][row * Plc.COLS + c];
                int sx = x + COL0 + c * COL_W;
                wire(g, cx, sx + 8, ry, pw);
                int k = Plc.kind(cell);
                boolean after = pw && p.closed(cell);
                if (k == Plc.EMPTY) {
                    wire(g, sx + 8, sx + 20, ry, pw);
                } else {
                    boolean closed = run && p.closed(cell);
                    if (closed) g.fill(sx + 9, ry - 5, sx + 19, ry + 6, 0xFFC8F0D2);
                    g.fill(sx + 8, ry - 5, sx + 9, ry + 6, INK);
                    g.fill(sx + 19, ry - 5, sx + 20, ry + 6, INK);
                    if (k == Plc.NC) for (int d = 0; d < 9; d++) g.fill(sx + 10 + d, ry + 4 - d, sx + 11 + d, ry + 5 - d, INK);
                    small(g, Operand.name(Plc.op(cell)), sx + 14, ry - 13, run && p.bit(Plc.op(cell)) ? 0xFF108838 : INK);
                }
                cx = sx + 20;
                pw = after;
            }
            wire(g, cx, x + OUT_X - 6, ry, pw);
            if (row == 1) {
                // join the parallel row to the main line at both ends
                g.fill(x + RAIL_L + 2, y + 15, x + RAIL_L + 3, ry + 1, run ? ON : OFF);
                boolean bp = run && p.powerAfter(r, 1, Plc.COLS - 1);
                g.fill(x + OUT_X - 6, y + 15, x + OUT_X - 5, ry + 1, bp ? ON : OFF);
            }
        }
        // output instruction
        int t = p.outType[r];
        int oy = y + 15;
        wire(g, x + OUT_X - 6, x + OUT_X, oy, out);
        if (t == Plc.NONE) {
            g.fill(x + OUT_X + 4, oy, x + OUT_X + 36, oy + 1, 0xFFD6D6D2);
            return;
        }
        int op = p.outOp[r];
        if (t <= Plc.RESET) {
            if (out) g.fill(x + OUT_X + 9, oy - 5, x + OUT_X + 27, oy + 6, 0xFFC8F0D2);
            g.drawString(font, "(", x + OUT_X + 6, oy - 4, INK, false);
            g.drawString(font, ")", x + OUT_X + 27, oy - 4, INK, false);
            if (t != Plc.COIL) g.drawCenteredString(font, t == Plc.SET ? "S" : "R", x + OUT_X + 18, oy - 4, INK);
            wire(g, x + OUT_X + 31, x + RAIL_R - 2, oy, out);
            small(g, Operand.name(op), x + OUT_X + 18, oy - 13, run && p.bit(op) ? 0xFF108838 : INK);
        } else {
            // function box: TON / TOF / CTU / RES
            g.fill(x + OUT_X + 2, oy - 6, x + OUT_X + 40, oy + 22, INK);
            g.fill(x + OUT_X + 3, oy - 5, x + OUT_X + 39, oy + 21, out ? 0xFFDDF5E2 : 0xFFFFFFFF);
            small(g, Plc.OUT_NAME[t] + " " + Operand.name(op), x + OUT_X + 21, oy - 3, INK);
            int i = Operand.index(op);
            if (t == Plc.TON || t == Plc.TOF) {
                small(g, "PT " + secs(p.preset[r]), x + OUT_X + 21, oy + 5, INK);
                small(g, "ET " + secs(p.timerEt[Math.min(i, 7)]), x + OUT_X + 21, oy + 12, 0xFF108838);
            } else if (t == Plc.CTU) {
                small(g, "PV " + p.preset[r], x + OUT_X + 21, oy + 5, INK);
                small(g, "CV " + p.counter[Math.min(i, 3)], x + OUT_X + 21, oy + 12, 0xFF108838);
            }
        }
    }

    private static String secs(int ticks) {
        return String.format(java.util.Locale.ROOT, "%.1fs", ticks / 20f);
    }

    private void small(GuiGraphics g, String s, int cx, int y, int col) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, s, -font.width(s) / 2, 0, col, false);
        g.pose().popPose();
    }

    private void drawStatus(GuiGraphics g, Plc p, int x, int y) {
        g.fill(x, y, x + 64, y + 100, 0xFF2A2C30);
        String[] rows = {"I", "Q", "M"};
        boolean[][] bits = {p.in, p.out, p.mem};
        for (int r = 0; r < 3; r++) {
            small(g, rows[r], x + 5, y + 4 + r * 14, 0xFFC0C4CA);
            for (int i = 0; i < 8; i++) {
                int lx = x + 10 + i * 6, ly = y + 4 + r * 14;
                g.fill(lx, ly, lx + 4, ly + 4, bits[r][i] ? (r == 1 ? 0xFFFFB020 : 0xFF40E060) : 0xFF4A4E54);
            }
            for (int i = 0; i < 8; i += 2) small(g, String.valueOf(i), x + 12 + i * 6, y + 9 + r * 14, 0xFF80848A);
        }
        small(g, "T", x + 5, y + 47, 0xFFC0C4CA);
        for (int i = 0; i < 4; i++) {
            int ly = y + 46 + i * 8;
            g.fill(x + 10, ly, x + 14, ly + 4, p.timerDone[i] ? 0xFF40E060 : 0xFF4A4E54);
            int w = p.timerPt[i] > 0 ? Math.min(44, 44 * p.timerEt[i] / Math.max(1, p.timerPt[i])) : 0;
            g.fill(x + 17, ly, x + 61, ly + 4, 0xFF3A3E44);
            if (w > 0) g.fill(x + 17, ly, x + 17 + w, ly + 4, 0xFF20A0C0);
        }
        small(g, "C0 " + p.counter[0] + "  C1 " + p.counter[1], x + 32, y + 82, 0xFFC0C4CA);
        small(g, Component.translatable("screen.mcautomation.scans", p.scans).getString(), x + 32, y + 91, 0xFF80848A);
        // templates
        int ty = y + 104;
        g.drawString(font, Component.translatable("screen.mcautomation.templates"), x, ty, 0xFF404040, false);
        for (int i = 0; i <= Templates.KEYS.length; i++) {
            int by = ty + 10 + i * 13;
            boolean clear = i == Templates.KEYS.length;
            g.fill(x, by, x + 64, by + 11, clear ? 0xFF8A3A34 : 0xFF3A6E8C);
            small(g, Component.translatable(clear ? "screen.mcautomation.clear" : "screen.mcautomation.template." + Templates.KEYS[i]).getString(),
                    x + 32, by + 3, 0xFFFFFFFF);
        }
    }

    private void drawTooltip(GuiGraphics g, Plc p, int mx, int my) {
        int[] hit = hit(mx, my);
        if (hit == null) return;
        String key = hit[1] < 0 ? "screen.mcautomation.tip.output" : "screen.mcautomation.tip.contact";
        g.renderTooltip(font, Component.translatable(key), mx, my);
    }

    /** {rung, slot}: slot 0..11 = contact, -1 = output, -2 = preset; null if nothing. */
    @Nullable
    private int[] hit(double mx, double my) {
        int x = leftPos + LAD_X, y = topPos + LAD_Y + 1;
        if (mx < x || mx >= x + LAD_W || my < y || my >= y + SHOWN * RUNG_H) return null;
        int i = (int) ((my - y) / RUNG_H);
        int r = scroll + i;
        if (r >= Plc.RUNGS) return null;
        double ly = my - y - i * RUNG_H, lx = mx - x;
        if (lx >= OUT_X && lx < OUT_X + 42) return new int[]{r, ly > 22 ? -2 : -1};
        if (lx < COL0 || lx >= COL0 + Plc.COLS * COL_W) return null;
        int c = (int) ((lx - COL0) / COL_W);
        int row = ly < 24 ? 0 : 1;
        return new int[]{r, row * Plc.COLS + c};
    }

    private static int defaultOp(int type, int op) {
        int a = Operand.area(op);
        if (type == Plc.TON || type == Plc.TOF) return a == Operand.T ? op : Operand.of(Operand.T, 0);
        if (type == Plc.CTU || type == Plc.CRES) return a == Operand.C ? op : Operand.of(Operand.C, 0);
        return a == Operand.Q || a == Operand.M ? op : Operand.of(Operand.Q, 0);
    }

    private static int[] areasFor(int type) {
        if (type == Plc.TON || type == Plc.TOF) return new int[]{Operand.T};
        if (type == Plc.CTU || type == Plc.CRES) return new int[]{Operand.C};
        return new int[]{Operand.Q, Operand.M};
    }

    private void stepOperand(Plc p, int[] h, int dir) {
        int r = h[0];
        if (h[1] >= 0) {
            int cell = p.contacts[r][h[1]];
            if (Plc.kind(cell) == Plc.EMPTY) return;
            int op = Operand.step(Plc.op(cell), dir, Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C);
            send(PlcActionPayload.CONTACT, r, h[1], Plc.cell(Plc.kind(cell), op));
        } else if (h[1] == -1 && p.outType[r] != Plc.NONE) {
            int op = Operand.step(p.outOp[r], dir, areasFor(p.outType[r]));
            send(PlcActionPayload.OUTPUT, r, 0, Plc.cell(p.outType[r], op));
        } else if (h[1] == -2) {
            int t = p.outType[r];
            int step = t == Plc.TON || t == Plc.TOF ? (Screen.hasShiftDown() ? 1 : 10) : 1;
            send(PlcActionPayload.PRESET, r, 0, Math.max(0, p.preset[r] + dir * step));
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        Plc p = plc();
        if (p != null) {
            int x = leftPos, y = topPos;
            if (mx >= x + 262 && mx < x + 324 && my >= y + 4 && my < y + 18) {
                send(PlcActionPayload.RUN, 0, 0, p.running ? 0 : 1);
                return true;
            }
            int ty = y + 24 + 104;
            for (int i = 0; i <= Templates.KEYS.length; i++) {
                int by = ty + 10 + i * 13;
                if (mx >= x + 260 && mx < x + 324 && my >= by && my < by + 11) {
                    if (i == Templates.KEYS.length) send(PlcActionPayload.CLEAR, 0, 0, 0);
                    else send(PlcActionPayload.TEMPLATE, 0, 0, i);
                    return true;
                }
            }
            int sy = y + LAD_Y + SHOWN * RUNG_H + 4;
            if (my >= sy && my < sy + 9 && mx >= x + 6 && mx < x + 30) {
                scroll = Math.max(0, Math.min(Plc.RUNGS - SHOWN, scroll + (mx < x + 18 ? -1 : 1)));
                return true;
            }
            int[] h = hit(mx, my);
            if (h != null) {
                int r = h[0];
                if (button == 0) {
                    if (h[1] >= 0) {
                        int cell = p.contacts[r][h[1]];
                        int k = (Plc.kind(cell) + 1) % 3;
                        int op = Plc.kind(cell) == Plc.EMPTY ? Operand.of(Operand.I, 0) : Plc.op(cell);
                        send(PlcActionPayload.CONTACT, r, h[1], Plc.cell(k, op));
                    } else if (h[1] == -1) {
                        int t = (p.outType[r] + 1) % (Plc.CRES + 1);
                        send(PlcActionPayload.OUTPUT, r, 0, Plc.cell(t, defaultOp(t, p.outOp[r])));
                        if ((t == Plc.TON || t == Plc.TOF) && p.preset[r] == 0) send(PlcActionPayload.PRESET, r, 0, 20);
                        if (t == Plc.CTU && p.preset[r] == 0) send(PlcActionPayload.PRESET, r, 0, 5);
                    }
                } else if (button == 1) {
                    stepOperand(p, h, Screen.hasShiftDown() ? -1 : 1);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        Plc p = plc();
        int[] h = hit(mx, my);
        if (p != null && h != null && (h[1] < 0 || Plc.kind(p.contacts[h[0]][h[1]]) != Plc.EMPTY)) {
            stepOperand(p, h, sy > 0 ? 1 : -1);
            return true;
        }
        if (mx >= leftPos + LAD_X && mx < leftPos + LAD_X + LAD_W) {
            scroll = Math.max(0, Math.min(Plc.RUNGS - SHOWN, scroll + (sy > 0 ? -1 : 1)));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
