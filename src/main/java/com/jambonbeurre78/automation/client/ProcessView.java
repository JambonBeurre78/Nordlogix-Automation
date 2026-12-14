package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.Hardware;
import net.minecraft.client.gui.Font;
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

    private static void box(Canvas g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y1, c);
    }

    private static void frame(Canvas g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y0 + 1, c);
        g.fill(x0, y1 - 1, x1, y1, c);
        g.fill(x0, y0, x0 + 1, y1, c);
        g.fill(x1 - 1, y0, x1, y1, c);
    }

    static String fit(Font f, String s, int w) {
        return HmiDraw.fitText(f::width, s, w, 1);
    }

    /** s on several lines of at most w pixels (words kept whole when they fit), at most max lines, the last one cut with "..". */
    public static List<String> wrap(java.util.function.ToIntFunction<String> width, String s, int w, int max) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String t = line.isEmpty() ? word : line + " " + word;
            if (width.applyAsInt(t) <= w || line.isEmpty() && width.applyAsInt(word) <= w) line = t;
            else {
                if (!line.isEmpty()) out.add(line);
                line = word;
            }
        }
        if (!line.isEmpty()) out.add(line);
        if (out.size() > max) {
            out = new ArrayList<>(out.subList(0, max));
            out.set(max - 1, HmiDraw.fitText(width, out.get(max - 1) + " ...", w, 1));
        }
        out.replaceAll(l -> HmiDraw.fitText(width, l, w, 1));
        return out;
    }

    /** Text kept inside x..right. */
    private static void tx(Canvas g, Font f, String s, int x, int y, int right, int col) {
        g.text(f, fit(f, s, right - x), x, y, col);
    }

    /** A hint on as many lines as fit between y and bottom. */
    private static int hint(Canvas g, Font f, String s, int x, int y, int right, int bottom, int col) {
        for (String l : wrap(f::width, s, right - x, Math.max(1, (bottom - y) / 10))) {
            g.text(f, l, x, y, col);
            y += 10;
        }
        return y;
    }

    private static String num(float v) {
        if (Math.abs(v) >= 100000) return String.format(java.util.Locale.ROOT, "%.0fk", v / 1000);
        return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    public void draw(Canvas g, Font f, CompoundTag d, int x, int y, int w, int h, boolean scada) {
        buttons.clear();
        box(g, x, y, x + w, y + h, BG);
        ListTag plcs = d.getList("Plcs", Tag.TAG_COMPOUND);
        ListTag units = d.getList("Units", Tag.TAG_COMPOUND);
        ListTag alarms = d.getList("Alarms", Tag.TAG_STRING);
        // title bar: one chip per PLC
        box(g, x, y, x + w, y + 14, PANEL);
        g.text(f, scada ? "SCADA" : "HMI", x + 4, y + 3, ACC);
        int cx = x + 40;
        for (int i = 0; i < plcs.size(); i++) {
            CompoundTag p = plcs.getCompound(i);
            if (cx + 24 > x + w - 4) {
                // the chips of the other PLCs do not fit in the bar: just how many are left
                String more = "+" + (plcs.size() - i);
                if (cx + f.width(more) <= x + w - 4) g.text(f, more, cx, y + 3, DIM);
                break;
            }
            int fault = p.getInt("Fault");
            boolean run = p.getBoolean("Run");
            int col = fault != 0 ? BAD : run ? OK : WARN;
            String s = plcs.getCompound(i).getString("N") + " " + (fault != 0 ? "FAULT" : run ? "RUN" : "STOP");
            s = fit(f, s, x + w - 4 - cx - 8);
            int sw = f.width(s) + 8;
            box(g, cx, y + 2, cx + sw, y + 12, i == plcSel ? LINE : PANEL);
            box(g, cx, y + 11, cx + sw, y + 12, col);
            g.text(f, s, cx + 4, y + 3, TEXT);
            buttons.add(new Button(cx, y + 2, cx + sw, y + 12, i, -1, false));
            cx += sw + 4;
        }
        if (plcs.isEmpty()) tx(g, f, Tx.t("pv.no_plc"), cx, y + 3, x + w - 4, DIM);
        // alarm banner
        int by = y + h - 13;
        box(g, x, by, x + w, y + h, alarms.isEmpty() ? PANEL : 0xFF5A1E1E);
        tx(g, f, alarms.isEmpty() ? Tx.t("alarm.none") : Tx.t("pv.alarm", alarms.getString(0)) + (alarms.size() > 1 ? "  (+" + (alarms.size() - 1) + ")" : ""),
                x + 4, by + 3, x + w - 4, alarms.isEmpty() ? DIM : 0xFFFFC0C0);
        int top = y + 18, bottom = by - 4;
        int split = scada ? x + w * 45 / 100 : x + w * 55 / 100;
        // left: synoptic of the machines watched by couplers
        tx(g, f, Tx.t("pv.plant"), x + 4, top, split - 4, DIM);
        int uy = top + 11;
        int rows = Math.max(1, (bottom - uy) / 21);
        unitScroll = Math.max(0, Math.min(unitScroll, units.size() - rows));
        if (units.size() > rows) {
            String more = (unitScroll + 1) + "-" + Math.min(units.size(), unitScroll + rows) + " / " + units.size() + " " + Tx.t("pv.wheel");
            if (f.width(more) + f.width(Tx.t("pv.plant")) + 14 <= split - x) g.text(f, more, split - 6 - f.width(more), top, DIM);
        }
        for (int i = unitScroll; i < units.size() && uy + 18 <= bottom; i++) {
            CompoundTag u = units.getCompound(i);
            box(g, x + 4, uy, split - 4, uy + 18, PANEL);
            boolean sup = u.getBoolean("Sup");
            box(g, x + 4, uy, x + 6, uy + 18, u.getBoolean("Trip") ? BAD : u.getBoolean("Run") ? OK : sup ? 0xFF2F6F4F : LINE);
            float pct = u.getFloat("P");
            String val = u.contains("V") && !u.getString("V").isEmpty() ? u.getString("V") : u.getFloat("F") > 0 ? num(u.getFloat("F")) + " mB" : u.getFloat("E") > 0 ? num(u.getFloat("E")) + " % FE" : u.getFloat("I") > 0 ? num(u.getFloat("I")) + " items" : "-";
            int bw = Math.max(4, split - x - 70);
            box(g, x + 9, uy + 12, x + 9 + bw, uy + 15, LINE);
            box(g, x + 9, uy + 12, x + 9 + Math.round(bw * Math.min(1f, Math.max(pct, u.getFloat("E")) / 100f)), uy + 15, pct > 90 ? WARN : ACC);
            // top line: name, value on the right; bottom line: bar, bonus on the right
            String v = fit(f, val, Math.min(70, Math.max(0, (split - x) / 2 - 10)));
            g.text(f, v, split - 6 - f.width(v), uy + 2, DIM);
            g.text(f, fit(f, u.getString("N"), Math.max(0, split - x - 20 - f.width(v))), x + 9, uy + 2, TEXT);
            if (sup && split - x > 90) g.text(f, "+40%", split - 6 - f.width("+40%"), uy + 9, OK);
            uy += 21;
        }
        if (units.isEmpty()) hint(g, f, Tx.t("pv.clip"), x + 4, uy, split - 4, bottom, DIM);
        // right: the selected PLC's tags
        int rx = split + 4, rw = x + w - 4 - rx;
        int tagBottom = scada ? top + (bottom - top) / 2 - 4 : bottom;
        if (plcSel >= plcs.size()) plcSel = 0;
        if (!plcs.isEmpty()) {
            CompoundTag p = plcs.getCompound(plcSel);
            tx(g, f, plcs.getCompound(plcSel).getString("N") + " tags", rx, top, x + w - 4, DIM);
            ListTag tags = p.getList("Tags", Tag.TAG_COMPOUND);
            int col = 0, cols = Math.max(1, rw / 78), tw = Math.max(20, rw / cols), ty = top + 11;
            for (int i = 0; i < tags.size(); i++) {
                CompoundTag tg = tags.getCompound(i);
                int tx = rx + col * tw;
                if (ty + 14 > tagBottom) break;
                boolean numeric = tg.getBoolean("Num"), alarm = tg.getBoolean("Alarm");
                float v = tg.getFloat("V");
                box(g, tx, ty, tx + tw - 3, ty + 14, PANEL);
                if (numeric) {
                    String s = fit(f, tg.getString("S").isEmpty() ? num(v) : tg.getString("S"), Math.max(0, tw - 12));
                    g.text(f, fit(f, tg.getString("N"), Math.max(0, tw - 12 - f.width(s) - 4)), tx + 3, ty + 3, TEXT);
                    g.text(f, s, tx + tw - 6 - f.width(s), ty + 3, ACC);
                } else {
                    boolean on = v != 0;
                    int lc = on ? alarm ? BAD : OK : LINE;
                    box(g, tx + 3, ty + 4, tx + 9, ty + 10, lc);
                    g.text(f, fit(f, tg.getString("N"), Math.max(0, tw - 18)), tx + 12, ty + 3, alarm && on ? 0xFFFFC0C0 : TEXT);
                    if (tg.getBoolean("Btn")) {
                        frame(g, tx, ty, tx + tw - 3, ty + 14, on ? OK : ACC);
                        buttons.add(new Button(tx, ty, tx + tw - 3, ty + 14, plcSel, tg.getInt("Op"), on));
                    }
                }
                if (++col >= cols) { col = 0; ty += 16; }
            }
            if (tags.isEmpty()) hint(g, f, Tx.t("pv.name_tags"), rx, top + 11, x + w - 4, bottom, DIM);
        }
        if (!scada) return;
        // SCADA: trend of %MW0..3 of PLC 1 and the alarm log
        int gy = tagBottom + 6, gh = (bottom - gy) / 2 - 2;
        tx(g, f, Tx.t("pv.trend"), rx, gy, x + w - 4, DIM);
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
        if (f.width(num(max)) < rw) g.text(f, num(max), rx + rw - f.width(num(max)) - 2, g0 + 2, DIM);
        int ly = g1 + 4;
        tx(g, f, Tx.t("pv.alarm_log"), rx, ly, x + w - 4, DIM);
        ly += 10;
        ListTag log = d.getList("Log", Tag.TAG_COMPOUND);
        for (int i = 0; i < log.size() && ly + 9 <= bottom; i++, ly += 9) {
            CompoundTag l = log.getCompound(i);
            boolean on = l.getBoolean("On");
            g.text(f, fit(f, l.getString("T") + "  " + (on ? "ON   " : "OFF  ") + l.getString("A"), rw), rx, ly, on ? 0xFFFFA0A0 : DIM);
        }
        if (log.isEmpty()) tx(g, f, Tx.t("pv.no_alarm_yet"), rx, ly, x + w - 4, DIM);
    }

    /** Fault name for a chip tooltip. */
    public static String fault(int ordinal) {
        Hardware.Fault[] all = Hardware.Fault.values();
        return all[Math.max(0, Math.min(ordinal, all.length - 1))].name();
    }
}
