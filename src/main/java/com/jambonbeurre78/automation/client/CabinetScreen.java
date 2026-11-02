package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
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

    /** Width of a contact slot: 28, narrower when the ladder has more than 6 columns. */
    private static int colW(Plc p) { return Math.min(COL_W, (OUT_X - COL0 - 2) / Math.max(1, p.cols)); }

    public CabinetScreen(CabinetMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Nullable
    private Plc plc() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(menu.pos) instanceof SectionBlockEntity be ? be.plc : null;
    }

    @Nullable
    private SectionBlockEntity head() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(menu.pos) instanceof SectionBlockEntity be ? be : null;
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
        SectionBlockEntity be = head();
        Hardware.Fault fault = be == null ? Hardware.Fault.NONE : be.fault();
        if (fault == Hardware.Fault.NONE) g.drawString(font, Component.translatable("screen.mcautomation.title"), x + 8, y + 7, 0xFF404040, false);
        else g.drawString(font, Component.translatable("screen.mcautomation.fault." + fault.name().toLowerCase()), x + 8, y + 7, 0xFFC02020, false);
        // back to the rack
        g.fill(x + 214, y + 4, x + 256, y + 18, 0xFF3A6E8C);
        g.drawCenteredString(font, Component.translatable("screen.mcautomation.to_rack"), x + 235, y + 7, 0xFFFFFFFF);
        // RUN / STOP switch
        boolean run = p.running;
        g.fill(x + 262, y + 4, x + 324, y + 18, 0xFF2A2C30);
        g.fill(x + (run ? 263 : 293), y + 5, x + (run ? 293 : 323), y + 17, run ? 0xFF20B048 : 0xFFB03028);
        g.drawCenteredString(font, run ? "RUN" : "STOP", x + (run ? 278 : 308), y + 7, 0xFFFFFFFF);
        g.drawString(font, run ? "STOP" : "RUN", x + (run ? 296 : 268), y + 7, 0xFF8A8E94, false);
        if (mx >= x + 262 && mx < x + 324 && my >= y + 4 && my < y + 18)
            g.renderTooltip(font, java.util.List.of(Component.translatable("screen.mcautomation.run_tip"), Component.translatable("screen.mcautomation.run_cold_tip").withStyle(net.minecraft.ChatFormatting.GRAY)).stream()
                    .map(Component::getVisualOrderText).toList(), mx, my);
        if (!run && p.faultBlock != null) g.drawString(font, Component.translatable("screen.mcautomation.program_fault", p.faultBlock), x + 8, y + H - 12, 0xFFC02020, false);

        for (int i = 0; i < SHOWN; i++) {
            int r = scroll + i;
            if (r >= p.rungs) break;
            drawRung(g, p, r, x + LAD_X, y + LAD_Y + 1 + i * RUNG_H);
        }
        // scroll marks
        g.drawString(font, "▲", x + 8, y + LAD_Y + SHOWN * RUNG_H + 4, scroll > 0 ? INK : 0xFF9A9A9A, false);
        g.drawString(font, "▼", x + 20, y + LAD_Y + SHOWN * RUNG_H + 4, scroll < p.rungs - SHOWN ? INK : 0xFF9A9A9A, false);
        g.drawString(font, Component.translatable("screen.mcautomation.help"), x + 34, y + LAD_Y + SHOWN * RUNG_H + 4, 0xFF5A5A5A, false);

        drawStatus(g, p, x + 260, y + 24);

    }

    private void wire(GuiGraphics g, int x0, int x1, int y, boolean on) {
        g.fill(Math.min(x0, x1), y, Math.max(x0, x1), y + 1, on ? ON : OFF);
        if (on) g.fill(Math.min(x0, x1), y - 1, Math.max(x0, x1), y, 0x6620C04A);
    }

    private void drawRung(GuiGraphics g, Plc p, int r, int x, int y) {
        if (p.isFbd(r) && !p.ladCompatible(r)) {
            // a network made of gates: shown by the engineering laptop only
            g.drawString(font, String.valueOf(r + 1), x + 4, y + 4, 0xFF808080, false);
            small(g, Component.translatable("screen.mcautomation.fbd_network").getString(), x + 130, y + 20, 0xFF5A6A7A);
            return;
        }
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
                for (int c = 0; c < p.cols; c++) g.fill(x + COL0 + c * colW(p) + 8, ry, x + COL0 + c * colW(p) + 20, ry + 1, 0xFFD6D6D2);
                continue;
            }
            boolean pw = run;
            int cx = x + RAIL_L + 2;
            for (int c = 0; c < p.cols; c++) {
                int cell = p.contacts[r][row * p.cols + c];
                int sx = x + COL0 + c * colW(p);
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
                boolean bp = run && p.powerAfter(r, 1, p.cols - 1);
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
            small(g, t == Plc.BOX ? "BOX" : Plc.OUT_NAME[t] + " " + (t == Plc.CALL ? p.blockName(op) : Operand.name(op)), x + OUT_X + 21, oy - 3, INK);
            int i = Operand.index(op);
            if (t == Plc.BOX) {
                String code = p.boxes[r];
                small(g, code.length() > 12 ? code.substring(0, 12) : code, x + OUT_X + 21, oy + 5, INK);
            }
            if (t == Plc.TON || t == Plc.TOF || t == Plc.TP) {
                if (presetEdit == r) small(g, pe + "_", x + OUT_X + 21, oy + 5, 0xFF3A7BC8);
                else small(g, "PT " + secs(p.presetNow(r)), x + OUT_X + 21, oy + 5, INK);
                small(g, "ET " + secs(p.timerEt[Math.min(i, 15)]), x + OUT_X + 21, oy + 12, 0xFF108838);
            } else if (t == Plc.CTU || t == Plc.CTD) {
                if (presetEdit == r) small(g, pe + "_", x + OUT_X + 21, oy + 5, 0xFF3A7BC8);
                else small(g, "PV " + p.presetNow(r), x + OUT_X + 21, oy + 5, INK);
                small(g, "CV " + p.counter[Math.min(i, 7)], x + OUT_X + 21, oy + 12, 0xFF108838);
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

    private static final int DRIVES_Y = 74, TEMPL_Y = 126;

    private void drawStatus(GuiGraphics g, Plc p, int x, int y) {
        // I0..15, Q0..15, M0..7 lamps
        g.fill(x, y, x + 64, y + 48, 0xFF2A2C30);
        String[] names = {"I", "Q", "M"};
        boolean[][] bits = {p.in, p.out, p.mem};
        int ly = y + 3;
        for (int a = 0; a < 3; a++) {
            for (int row = 0; row < (a == 2 ? 1 : 2); row++) {
                small(g, row == 0 ? names[a] : "", x + 5, ly, 0xFFC0C4CA);
                for (int i = 0; i < 8; i++) {
                    int lx = x + 10 + i * 6;
                    boolean on = bits[a][row * 8 + i];
                    g.fill(lx, ly, lx + 4, ly + 4, on ? (a == 1 ? 0xFFFFB020 : 0xFF40E060) : 0xFF4A4E54);
                }
                ly += 7;
            }
            ly += 2;
        }
        small(g, Component.translatable("screen.mcautomation.scans", p.scans).getString(), x + 32, y + 41, 0xFF80848A);
        // drives: running lamp, actual speed, speed 1 / speed 2 and ramp (wheel / sneak + wheel / ctrl + wheel)
        int dy = y - 24 + DRIVES_Y;
        g.fill(x, dy, x + 64, dy + 50, 0xFF2A2C30);
        SectionBlockEntity be = head();
        int n = be == null ? 0 : be.hardware().drives.size();
        small(g, Component.translatable("screen.mcautomation.drives").getString(), x + 32, dy + 2, 0xFFC0C4CA);
        if (n == 0) small(g, Component.translatable("screen.mcautomation.no_drive").getString(), x + 32, dy + 20, 0xFF80848A);
        var rack = be == null ? java.util.List.<net.minecraft.world.item.ItemStack>of() : be.rack();
        for (int k = 0; k < Math.min(n, 3); k++) {
            int ry = dy + 10 + k * 13;
            var vfd = rack.get(be.hardware().drives.get(k));
            g.fill(x + 3, ry + 1, x + 7, ry + 5, p.driveRunning[k] ? 0xFF40E060 : 0xFF4A4E54);
            small(g, "D" + k + "  " + p.driveSpeed[k] + " rpm", x + 34, ry, 0xFFFFFFFF);
            small(g, Hardware.driveParam(vfd, Hardware.SPEED1) + " / " + Hardware.driveParam(vfd, Hardware.SPEED2) + "  "
                    + secs(Hardware.driveParam(vfd, Hardware.RAMP)), x + 34, ry + 6, 0xFF80C8E0);
        }
        // templates
        int ty = y - 24 + TEMPL_Y;
        small(g, Component.translatable("screen.mcautomation.templates").getString(), x + 32, ty, 0xFF404040);
        for (int i = 0; i <= Templates.KEYS.length; i++) {
            int by = ty + 8 + i * 12;
            boolean clear = i == Templates.KEYS.length;
            g.fill(x, by, x + 64, by + 10, clear ? 0xFF8A3A34 : 0xFF3A6E8C);
            small(g, Component.translatable(clear ? "screen.mcautomation.clear" : "screen.mcautomation.template." + Templates.KEYS[i]).getString(),
                    x + 32, by + 2, 0xFFFFFFFF);
        }
    }

    /** The preset being typed (rung, -1 none) and its text: click the PT / PV, type T#5s / 2s / 1500ms or a count, Enter. */
    private int presetEdit = -1;
    private final StringBuilder pe = new StringBuilder();

    private void commitPreset() {
        Plc p = plc();
        int r = presetEdit;
        presetEdit = -1;
        if (p == null || r < 0 || r >= p.rungs) return;
        boolean timer = p.outType[r] == Plc.TON || p.outType[r] == Plc.TOF || p.outType[r] == Plc.TP;
        int v;
        try {
            v = timer ? com.jambonbeurre78.automation.iec.IecTime.parse(pe.toString()) : Integer.parseInt(pe.toString().trim());
        } catch (NumberFormatException e) {
            return;
        }
        if (v >= 0) send(PlcActionPayload.PRESET, r, 0, v);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (presetEdit >= 0) {
            if (c >= 32 && c != 127 && pe.length() < 16) pe.append(c);
            return true;
        }
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (presetEdit >= 0) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) commitPreset();
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) presetEdit = -1;
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && pe.length() > 0) pe.setLength(pe.length() - 1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    /** {rung, slot}: slot 0..11 = contact, -1 = output, -2 = preset; null if nothing. */
    @Nullable
    private int[] hit(double mx, double my) {
        Plc pl = plc();
        if (pl == null) return null;
        int x = leftPos + LAD_X, y = topPos + LAD_Y + 1;
        if (mx < x || mx >= x + LAD_W || my < y || my >= y + SHOWN * RUNG_H) return null;
        int i = (int) ((my - y) / RUNG_H);
        int r = scroll + i;
        if (r >= pl.rungs) return null;
        double ly = my - y - i * RUNG_H, lx = mx - x;
        if (lx >= OUT_X && lx < OUT_X + 42) return new int[]{r, ly > 22 ? -2 : -1};
        if (lx < COL0 || lx >= COL0 + pl.cols * colW(pl)) return null;
        int c = (int) ((lx - COL0) / colW(pl));
        int row = ly < 24 ? 0 : 1;
        return new int[]{r, row * pl.cols + c};
    }

    /** Drive row under the mouse in the drives box, or -1. */
    private int driveHit(double mx, double my) {
        int x = leftPos + 260, dy = topPos + DRIVES_Y;
        if (mx < x || mx >= x + 64) return -1;
        for (int k = 0; k < 3; k++) {
            int ry = dy + 10 + k * 13;
            if (my >= ry && my < ry + 13) return k;
        }
        return -1;
    }

    private static final int[] CONTACT_AREAS = {Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C, Operand.D, Operand.S};

    private static int defaultOp(int type, int op) {
        int a = Operand.area(op);
        for (int x : areasFor(type)) if (x == a) return op;
        return Operand.of(areasFor(type)[0], 0);
    }

    private static int[] areasFor(int type) {
        if (type == Plc.TON || type == Plc.TOF) return new int[]{Operand.T};
        if (type == Plc.CTU || type == Plc.CTD || type == Plc.CRES) return new int[]{Operand.C};
        return new int[]{Operand.Q, Operand.M, Operand.D, Operand.S};
    }

    /** Wheel: next / previous address in the same area; right click: next area (sneak: previous). */
    private void stepOperand(Plc p, int[] h, int dir, boolean area) {
        int r = h[0];
        if (h[1] >= 0) {
            int cell = p.contacts[r][h[1]];
            if (Plc.kind(cell) == Plc.EMPTY) return;
            int op = area ? Operand.stepArea(Plc.op(cell), dir, CONTACT_AREAS) : Operand.stepIndex(Plc.op(cell), dir);
            send(PlcActionPayload.CONTACT, r, h[1], Plc.cell(Plc.kind(cell), op));
        } else if (h[1] == -1 && p.outType[r] != Plc.NONE) {
            int op = area ? Operand.stepArea(p.outOp[r], dir, areasFor(p.outType[r])) : Operand.stepIndex(p.outOp[r], dir);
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
                // click: RUN (warm restart) or STOP; shift + click: RUN with a cold restart
                send(PlcActionPayload.RUN, 0, 0, p.running ? 0 : net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 2 : 1);
                return true;
            }
            if (mx >= x + 214 && mx < x + 256 && my >= y + 4 && my < y + 18) {
                send(PlcActionPayload.OPEN_RACK, 0, 0, 0);
                return true;
            }
            int ty = y + TEMPL_Y;
            for (int i = 0; i <= Templates.KEYS.length; i++) {
                int by = ty + 8 + i * 12;
                if (mx >= x + 260 && mx < x + 324 && my >= by && my < by + 10) {
                    if (i == Templates.KEYS.length) send(PlcActionPayload.CLEAR, 0, 0, 0);
                    else send(PlcActionPayload.TEMPLATE, 0, 0, i);
                    return true;
                }
            }
            int sy = y + LAD_Y + SHOWN * RUNG_H + 4;
            if (my >= sy && my < sy + 9 && mx >= x + 6 && mx < x + 30) {
                scroll = Math.max(0, Math.min(p.rungs - SHOWN, scroll + (mx < x + 18 ? -1 : 1)));
                return true;
            }
            int[] h = hit(mx, my);
            if (presetEdit >= 0) commitPreset();
            if (h != null) {
                int r = h[0];
                if (button == 0) {
                    if (h[1] == -2 && p.preset[r] >= 0 && p.outType[r] != Plc.NONE && p.outType[r] != Plc.CALL && p.outType[r] != Plc.BOX) {
                        presetEdit = r;
                        pe.setLength(0);
                    } else if (h[1] >= 0) {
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
                    stepOperand(p, h, Screen.hasShiftDown() ? -1 : 1, true);
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        Plc p = plc();
        int dir = sy > 0 ? 1 : -1;
        int k = driveHit(mx, my);
        SectionBlockEntity be = head();
        if (p != null && k >= 0 && be != null && k < be.hardware().drives.size()) {
            var vfd = be.rack().get(be.hardware().drives.get(k));
            int param = Screen.hasControlDown() ? Hardware.RAMP : Screen.hasShiftDown() ? Hardware.SPEED2 : Hardware.SPEED1;
            int step = param == Hardware.RAMP ? 10 : 16;
            send(PlcActionPayload.DRIVE, k, param, Hardware.driveParam(vfd, param) + dir * step);
            return true;
        }
        int[] h = hit(mx, my);
        if (p != null && h != null && (h[1] < 0 || Plc.kind(p.contacts[h[0]][h[1]]) != Plc.EMPTY)) {
            stepOperand(p, h, dir, false);
            return true;
        }
        if (mx >= leftPos + LAD_X && mx < leftPos + LAD_X + LAD_W) {
            scroll = Math.max(0, Math.min((plc() == null ? Plc.RUNGS : plc().rungs) - SHOWN, scroll - dir));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }
}
