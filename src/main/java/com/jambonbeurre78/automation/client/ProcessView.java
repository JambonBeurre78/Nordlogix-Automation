package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.Hardware;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a plant snapshot (scada/PlantData): the HMI panel (synoptic of the watched machines, the PLC's tags as lamps,
 * values and push buttons, the alarm banner) and, in SCADA mode, the PLC overview, a trend and the alarm log.
 */
public final class ProcessView {
    public static final int BG = 0xFF1E2329, PANEL = 0xFF2A3038, LINE = 0xFF3A424C, TEXT = 0xFFDCE3EA, DIM = 0xFF8A96A3,
            OK = 0xFF3DBE5A, WARN = 0xFFE0A030, BAD = 0xFFE04040, ACC = 0xFF4AA3E0;
    private static final int[] TREND_C = {0xFF4AA3E0, 0xFFE0A030, 0xFF3DBE5A, 0xFFC070E0};

    /** A clickable push button drawn last frame: PLC index, operand, current state. */
    public record Button(int x0, int y0, int x1, int y1, int plc, int op, boolean on) {
        public boolean hit(double x, double y) { return x >= x0 && x < x1 && y >= y0 && y < y1; }
    }

    public final List<Button> buttons = new ArrayList<>();
    public int plcSel;
    /** First machine shown in the plant list (mouse wheel). */
    public int unitScroll;

    private static void box(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y1, c);
    }

    private static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y0 + 1, c);
        g.fill(x0, y1 - 1, x1, y1, c);
        g.fill(x0, y0, x0 + 1, y1, c);
        g.fill(x1 - 1, y0, x1, y1, c);
    }

    private static String fit(Font f, String s, int w) {
        if (f.width(s) <= w) return s;
        while (s.length() > 1 && f.width(s + "..") > w) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private static String num(float v) {
        if (Math.abs(v) >= 100000) return String.format(java.util.Locale.ROOT, "%.0fk", v / 1000);
        return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    public void draw(GuiGraphics g, Font f, CompoundTag d, int x, int y, int w, int h, boolean scada) {
        buttons.clear();
        box(g, x, y, x + w, y + h, BG);
        ListTag plcs = d.getList("Plcs", Tag.TAG_COMPOUND);
        ListTag units = d.getList("Units", Tag.TAG_COMPOUND);
        ListTag alarms = d.getList("Alarms", Tag.TAG_STRING);
        // title bar: one chip per PLC
        box(g, x, y, x + w, y + 14, PANEL);
        g.drawString(f, scada ? "SCADA" : "HMI", x + 4, y + 3, ACC, false);
        int cx = x + 40;
        for (int i = 0; i < plcs.size(); i++) {
            CompoundTag p = plcs.getCompound(i);
            int fault = p.getInt("Fault");
            boolean run = p.getBoolean("Run");
            int col = fault != 0 ? BAD : run ? OK : WARN;
            String s = plcs.getCompound(i).getString("N") + " " + (fault != 0 ? "FAULT" : run ? "RUN" : "STOP");
            int sw = f.width(s) + 8;
            box(g, cx, y + 2, cx + sw, y + 12, i == plcSel ? LINE : PANEL);
            box(g, cx, y + 11, cx + sw, y + 12, col);
            g.drawString(f, s, cx + 4, y + 3, TEXT, false);
            buttons.add(new Button(cx, y + 2, cx + sw, y + 12, i, -1, false));
            cx += sw + 4;
        }
        if (plcs.isEmpty()) g.drawString(f, "No PLC on this network", cx, y + 3, DIM, false);
        // alarm banner
        int by = y + h - 13;
        box(g, x, by, x + w, y + h, alarms.isEmpty() ? PANEL : 0xFF5A1E1E);
        g.drawString(f, alarms.isEmpty() ? "No active alarm" : fit(f, "ALARM  " + alarms.getString(0) + (alarms.size() > 1 ? "  (+" + (alarms.size() - 1) + ")" : ""), w - 8),
                x + 4, by + 3, alarms.isEmpty() ? DIM : 0xFFFFC0C0, false);
        int top = y + 18, bottom = by - 4;
        int split = scada ? x + w * 45 / 100 : x + w * 55 / 100;
        // left: synoptic of the machines watched by couplers
        g.drawString(f, "Plant", x + 4, top, DIM, false);
        int uy = top + 11;
        int rows = Math.max(1, (bottom - uy) / 21);
        unitScroll = Math.max(0, Math.min(unitScroll, units.size() - rows));
        if (units.size() > rows) {
            String more = (unitScroll + 1) + "-" + Math.min(units.size(), unitScroll + rows) + " / " + units.size() + " (wheel)";
            g.drawString(f, more, split - 6 - f.width(more), top, DIM, false);
        }
        for (int i = unitScroll; i < units.size() && uy + 18 <= bottom; i++) {
            CompoundTag u = units.getCompound(i);
            box(g, x + 4, uy, split - 4, uy + 18, PANEL);
            boolean sup = u.getBoolean("Sup");
            box(g, x + 4, uy, x + 6, uy + 18, u.getBoolean("Trip") ? BAD : u.getBoolean("Run") ? OK : sup ? 0xFF2F6F4F : LINE);
            float pct = u.getFloat("P");
            String val = u.contains("V") && !u.getString("V").isEmpty() ? u.getString("V") : u.getFloat("F") > 0 ? num(u.getFloat("F")) + " mB" : u.getFloat("E") > 0 ? num(u.getFloat("E")) + " % FE" : u.getFloat("I") > 0 ? num(u.getFloat("I")) + " items" : "-";
            int bw = split - x - 70;
            box(g, x + 9, uy + 12, x + 9 + bw, uy + 15, LINE);
            box(g, x + 9, uy + 12, x + 9 + Math.round(bw * Math.min(1f, Math.max(pct, u.getFloat("E")) / 100f)), uy + 15, pct > 90 ? WARN : ACC);
            // top line: name, value on the right; bottom line: bar, bonus on the right
            String v = fit(f, val, 70);
            g.drawString(f, v, split - 6 - f.width(v), uy + 2, DIM, false);
            g.drawString(f, fit(f, u.getString("N"), split - x - 20 - f.width(v)), x + 9, uy + 2, TEXT, false);
            if (sup) g.drawString(f, "+40%", split - 6 - f.width("+40%"), uy + 9, OK, false);
            uy += 21;
        }
        if (units.isEmpty()) g.drawString(f, "Clip a network coupler on an ME cable", x + 4, uy, DIM, false);
        // right: the selected PLC's tags
        int rx = split + 4, rw = x + w - 4 - rx;
        int tagBottom = scada ? top + (bottom - top) / 2 - 4 : bottom;
        if (plcSel >= plcs.size()) plcSel = 0;
        if (!plcs.isEmpty()) {
            CompoundTag p = plcs.getCompound(plcSel);
            g.drawString(f, plcs.getCompound(plcSel).getString("N") + " tags", rx, top, DIM, false);
            ListTag tags = p.getList("Tags", Tag.TAG_COMPOUND);
            int col = 0, cols = Math.max(1, rw / 78), tw = rw / cols, ty = top + 11;
            for (int i = 0; i < tags.size(); i++) {
                CompoundTag tg = tags.getCompound(i);
                int tx = rx + col * tw;
                if (ty + 14 > tagBottom) break;
                boolean numeric = tg.getBoolean("Num"), alarm = tg.getBoolean("Alarm");
                float v = tg.getFloat("V");
                box(g, tx, ty, tx + tw - 3, ty + 14, PANEL);
                if (numeric) {
                    g.drawString(f, fit(f, tg.getString("N"), tw - 40), tx + 3, ty + 3, TEXT, false);
                    String s = num(v);
                    g.drawString(f, s, tx + tw - 6 - f.width(s), ty + 3, ACC, false);
                } else {
                    boolean on = v != 0;
                    int lc = on ? alarm ? BAD : OK : LINE;
                    box(g, tx + 3, ty + 4, tx + 9, ty + 10, lc);
                    g.drawString(f, fit(f, tg.getString("N"), tw - 18), tx + 12, ty + 3, alarm && on ? 0xFFFFC0C0 : TEXT, false);
                    if (tg.getBoolean("Btn")) {
                        frame(g, tx, ty, tx + tw - 3, ty + 14, on ? OK : ACC);
                        buttons.add(new Button(tx, ty, tx + tw - 3, ty + 14, plcSel, tg.getInt("Op"), on));
                    }
                }
                if (++col >= cols) { col = 0; ty += 16; }
            }
            if (tags.isEmpty()) g.drawString(f, "Name tags in NX Studio to see them here", rx, top + 11, DIM, false);
        }
        if (!scada) return;
        // SCADA: trend of %MW0..3 of PLC 1 and the alarm log
        int gy = tagBottom + 6, gh = (bottom - gy) / 2 - 2;
        g.drawString(f, "Trend: fill %, last 60 s", rx, gy, DIM, false);
        int g0 = gy + 10, g1 = g0 + gh - 10;
        box(g, rx, g0, rx + rw, g1, PANEL);
        ListTag tr = d.getList("Trend", Tag.TAG_COMPOUND);
        float max = 100;
        float[][] vals = new float[tr.size()][];
        for (int i = 0; i < tr.size(); i++) {
            int[] b = tr.getCompound(i).getIntArray("V");
            vals[i] = new float[b.length];
            for (int j = 0; j < b.length; j++) { vals[i][j] = Float.intBitsToFloat(b[j]); max = Math.max(max, Math.abs(vals[i][j])); }
        }
        int n = d.getInt("TrendN");
        for (int i = 0; i < vals.length; i++)
            for (int j = Math.max(0, vals[i].length - n); j < vals[i].length; j++) {
                int px = rx + 1 + (rw - 2) * j / Math.max(1, vals[i].length - 1);
                int py = g1 - 2 - Math.round((g1 - g0 - 4) * Math.max(0, vals[i][j]) / max);
                box(g, px, py, px + 2, py + 1, TREND_C[i % 4]);
            }
        g.drawString(f, num(max), rx + rw - f.width(num(max)) - 2, g0 + 2, DIM, false);
        int ly = g1 + 4;
        g.drawString(f, "Alarm log", rx, ly, DIM, false);
        ly += 10;
        ListTag log = d.getList("Log", Tag.TAG_COMPOUND);
        for (int i = 0; i < log.size() && ly + 9 <= bottom; i++, ly += 9) {
            CompoundTag l = log.getCompound(i);
            boolean on = l.getBoolean("On");
            g.drawString(f, fit(f, l.getString("T") + "  " + (on ? "ON   " : "OFF  ") + l.getString("A"), rw), rx, ly, on ? 0xFFFFA0A0 : DIM, false);
        }
        if (log.isEmpty()) g.drawString(f, "(no alarm yet: tag comment #alarm)", rx, ly, DIM, false);
    }

    /** Fault name for a chip tooltip. */
    public static String fault(int ordinal) {
        Hardware.Fault[] all = Hardware.Fault.values();
        return all[Math.max(0, Math.min(ordinal, all.length - 1))].name();
    }
}
