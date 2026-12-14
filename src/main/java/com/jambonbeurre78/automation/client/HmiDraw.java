package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Locale;
import java.util.Map;

/**
 * Draws a HMI screen made in the editor, in the look of an operator panel (WinCC Comfort like): title bar with the screen
 * name and the PLCs, the elements, the alarm line at the bottom. The same drawing goes on the panel's face, in its GUI and in
 * the editor (values unknown there: the element shows its tag instead).
 */
public final class HmiDraw {
    private HmiDraw() {}

    public static final int BG = 0xFFC9D1D9, HEAD = 0xFF2B4A5E, HEAD_TXT = 0xFFFFFFFF, INK = 0xFF1E2A35, FIELD = 0xFFFFFFFF, EDGE = 0xFF7D8892,
            DARK = 0xFF4A5560, LIGHT = 0xFFF2F5F8, BTN = 0xFFDCE3EA, NAV = 0xFF2F6FD6, OFF = 0xFF5A646E, BAD = 0xFFE04040, OK = 0xFF3DBE5A;
    public static final int HEAD_H = 12, FOOT_H = 11;

    public static String num(float v) {
        if (Float.isNaN(v)) return "####";
        if (Math.abs(v) >= 100000) return String.format(Locale.ROOT, "%.0fk", v / 1000);
        return Math.abs(v - Math.round(v)) < 0.01 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    static String fit(Font f, String s, float w, float scale) {
        return fitText(f::width, s, w, scale);
    }

    /** s cut with ".." so that it is at most w pixels wide at the scale; "" when not even the dots fit. width = the font's metric. */
    public static String fitText(java.util.function.ToIntFunction<String> width, String s, float w, float scale) {
        if (width.applyAsInt(s) * scale <= w) return s;
        for (int n = s.length() - 1; n >= 1; n--) {
            String t = s.substring(0, n) + "..";
            if (width.applyAsInt(t) * scale <= w) return t;
        }
        return width.applyAsInt("..") * scale <= w ? ".." : "";
    }

    /** The element rectangle {x, y, w, h} cut to a screen of sw x sh pixels, or null when nothing of it is on the screen. */
    public static int[] clampRect(int x, int y, int w, int h, int sw, int sh) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(sw, x + w), y1 = Math.min(sh, y + h);
        return x1 - x0 < 2 || y1 - y0 < 2 ? null : new int[]{x0, y0, x1 - x0, y1 - y0};
    }

    /** An element made for a bigger screen (a wall of 8 blocks shown on a smaller one) cut to the screen, so nothing is drawn outside. */
    private static CompoundTag onScreen(CompoundTag e, int sw, int sh) {
        int x = e.getInt("X"), y = e.getInt("Y"), w = e.getInt("W"), h = e.getInt("H");
        int[] r = clampRect(x, y, w, h, sw, sh);
        if (r == null) return null;
        if (r[0] == x && r[1] == y && r[2] == w && r[3] == h) return e;
        CompoundTag c = e.copy();
        c.putInt("X", r[0]);
        c.putInt("Y", r[1]);
        c.putInt("W", r[2]);
        c.putInt("H", r[3]);
        return c;
    }

    private static void frame(Canvas c, float x0, float y0, float x1, float y1, int col) {
        c.fill(x0, y0, x1, y0 + 1, col);
        c.fill(x0, y1 - 1, x1, y1, col);
        c.fill(x0, y0, x0 + 1, y1, col);
        c.fill(x1 - 1, y0, x1, y1, col);
    }

    /** Text scale for an element h pixels high (fonts are 8 px). */
    private static float scaleFor(float h) {
        return Math.max(0.5f, Math.min(4f, (h - 2) / 8f));
    }

    private static void centred(Canvas c, Font f, String s, float x0, float y0, float x1, float y1, int col, float scale) {
        // a long label shrinks a little before it is cut
        if (f.width(s) * scale > x1 - x0 - 4) scale = Math.max(0.45f, Math.min(scale, (x1 - x0 - 4) / (float) Math.max(1, f.width(s))));
        s = fit(f, s, x1 - x0 - 2, scale);
        c.text(f, s, (x0 + x1) / 2f - f.width(s) * scale / 2f, (y0 + y1) / 2f - 4 * scale, col, scale);
    }

    /** The whole screen: w x h pixels, values by element (null in the editor), trends by element, plant snapshot. */
    public static void screen(Canvas c, Font f, CompoundTag cfg, int screen, int w, int h, float[] vals, Map<Integer, float[]> trends, CompoundTag data,
                              String panelName) {
        screen(c, f, cfg, screen, w, h, vals, null, trends, data, panelName);
    }

    /** fmts: the value of each element as text by the data type of its tag (null or empty: plain numbers). */
    public static void screen(Canvas c, Font f, CompoundTag cfg, int screen, int w, int h, float[] vals, String[] fmts, Map<Integer, float[]> trends, CompoundTag data,
                              String panelName) {
        c.fill(0, 0, w, h, BG);
        ListTag screens = HmiConfig.screens(cfg);
        String title = screen < screens.size() ? screens.getCompound(screen).getString("N") : "";
        c.fill(0, 0, w, HEAD_H, HEAD);
        // PLC states on the right of the title bar (as many as fit beside the title)
        ListTag plcs = data.getList("Plcs", Tag.TAG_COMPOUND);
        float rx = w - 3, room = Math.max(w / 2f, f.width(title) + 8);
        for (int i = plcs.size() - 1; i >= 0; i--) {
            CompoundTag p = plcs.getCompound(i);
            boolean fault = p.getInt("Fault") != 0, run = p.getBoolean("Run");
            String s = p.getString("N");
            float sw = f.width(s) * 0.75f + 9;
            if (rx - sw < room) break;
            rx -= sw;
            c.fill(rx, 3, rx + 5, 8, fault ? BAD : run ? OK : 0xFFE0A030);
            c.text(f, s, rx + 7, 3, HEAD_TXT, 0.75f);
            rx -= 4;
        }
        c.text(f, fit(f, title, rx - 6, 1), 3, 2, HEAD_TXT);
        ListTag es = HmiConfig.elements(cfg, screen);
        for (int i = 0; i < es.size(); i++) {
            CompoundTag el = onScreen(es.getCompound(i), w, h - FOOT_H);
            if (el == null) continue;
            element(c, f, el, vals == null ? null : i < vals.length ? vals[i] : Float.NaN, trends.get(i), data,
                    fmts != null && i < fmts.length ? fmts[i] : "");
        }
        // alarm line
        ListTag alarms = data.getList("Alarms", Tag.TAG_STRING);
        int by = h - FOOT_H;
        c.fill(0, by, w, h, alarms.isEmpty() ? HEAD : 0xFF8A1E1E);
        String a = alarms.isEmpty() ? (panelName.isEmpty() ? Tx.t("alarm.none") : panelName + "   " + Tx.t("alarm.none"))
                : "! " + alarms.getString(0) + (alarms.size() > 1 ? "  (+" + (alarms.size() - 1) + ")" : "");
        c.text(f, fit(f, a, w - 6, 0.75f), 3, by + 3, alarms.isEmpty() ? 0xFFB8C4CF : 0xFFFFE0E0, 0.75f);
    }

    /** One element; v = its tag's value, null in the editor (draws the tag name instead). */
    public static void element(Canvas c, Font f, CompoundTag e, Float v, float[] trend, CompoundTag data) {
        element(c, f, e, v, trend, data, "");
    }

    public static void element(Canvas c, Font f, CompoundTag e, Float v, float[] trend, CompoundTag data, String fmt) {
        int t = e.getInt("T"), x = e.getInt("X"), y = e.getInt("Y"), w = e.getInt("W"), h = e.getInt("H"), col = e.getInt("C") | 0xFF000000;
        String s = e.getString("S"), g = e.getString("G");
        float lo = e.getFloat("A"), hi = e.getFloat("B");
        boolean edit = v == null;
        float val = edit ? Float.NaN : v;
        switch (t) {
            case HmiConfig.LABEL -> {
                float sc = scaleFor(h + 2);
                if (f.width(s) * sc > w) sc = Math.max(0.45f, Math.min(sc, w / (float) Math.max(1, f.width(s))));
                c.text(f, fit(f, s, w, sc), x, y + h / 2f - 4 * sc, col, sc);
            }
            case HmiConfig.VALUE -> {
                c.fill(x, y, x + w, y + h, FIELD);
                frame(c, x, y, x + w, y + h, EDGE);
                float sc = scaleFor(h);
                String txt = edit ? (g.isEmpty() ? "0.0" : g) : (fmt.isEmpty() ? num(val) : fmt) + (s.isEmpty() ? "" : " " + s);
                if (f.width(txt) * sc > w - 4) sc = Math.max(0.45f, (w - 4) / (float) Math.max(1, f.width(txt)));
                txt = fit(f, txt, w - 4, sc);
                c.text(f, txt, x + w - 2 - f.width(txt) * sc, y + h / 2f - 4 * sc, !edit && Float.isNaN(val) ? BAD : INK, sc);
            }
            case HmiConfig.SETPOINT -> {
                c.fill(x, y, x + w, y + h, FIELD);
                frame(c, x, y, x + w, y + h, EDGE);
                float third = w / 3f, sc = scaleFor(h);
                c.fill(x + 1, y + 1, x + third, y + h - 1, BTN);
                c.fill(x + w - third, y + 1, x + w - 1, y + h - 1, BTN);
                centred(c, f, "-", x, y, x + third, y + h, INK, sc);
                centred(c, f, "+", x + w - third, y, x + w, y + h, INK, sc);
                centred(c, f, edit ? (g.isEmpty() ? "SP" : g) : (fmt.isEmpty() ? num(val) : fmt) + (s.isEmpty() ? "" : " " + s), x + third, y, x + w - third, y + h,
                        !edit && Float.isNaN(val) ? BAD : INK, Math.min(sc, 1));
            }
            case HmiConfig.BAR -> {
                c.fill(x, y, x + w, y + h, 0xFF2A3038);
                frame(c, x, y, x + w, y + h, EDGE);
                float p = edit ? 0.6f : Float.isNaN(val) || hi == lo ? 0 : Math.max(0, Math.min(1, (val - lo) / (hi - lo)));
                if (w > h) c.fill(x + 1, y + 1, x + 1 + (w - 2) * p, y + h - 1, col);
                else c.fill(x + 1, y + h - 1 - (h - 2) * p, x + w - 1, y + h - 1, col);
                // the value inside when it fits (a narrow bar shows its level only)
                String txt = edit ? (g.isEmpty() ? "bar" : g) : num(val);
                float sc = Math.min(1, scaleFor(Math.min(w, h) + 2));
                if (f.width(txt) * sc <= w - 2) centred(c, f, txt, x, y, x + w, y + h, 0xFFFFFFFF, sc);
                else if (!edit && f.width(txt) * 0.5f <= w - 2) c.text(f, txt, x + w / 2f - f.width(txt) * 0.25f, y + 2, 0xFFFFFFFF, 0.5f);
            }
            case HmiConfig.LAMP -> {
                boolean on = !edit && !Float.isNaN(val) && val != 0;
                int d = Math.min(h, w);
                c.fill(x, y, x + d, y + d, DARK);
                c.fill(x + 1, y + 1, x + d - 1, y + d - 1, on ? col : OFF);
                if (on) c.fill(x + 2, y + 2, x + d / 2f, y + d / 2f, 0x60FFFFFF);
                String lt = s.isEmpty() ? g : s;
                float sc = Math.min(1.5f, scaleFor(h + 2));
                if (f.width(lt) * sc > w - d - 4) sc = Math.max(0.45f, Math.min(sc, (w - d - 5) / (float) Math.max(1, f.width(lt))));
                c.text(f, fit(f, lt, w - d - 3, sc), x + d + 3, y + h / 2f - 4 * sc, INK, sc);
            }
            case HmiConfig.BUTTON, HmiConfig.NAV -> {
                boolean on = !edit && !Float.isNaN(val) && val != 0 && t == HmiConfig.BUTTON;
                int face = t == HmiConfig.NAV ? NAV : on ? col : BTN;
                c.fill(x, y, x + w, y + h, DARK);
                c.fill(x, y, x + w - 1, y + h - 1, LIGHT);
                c.fill(x + 1, y + 1, x + w - 1, y + h - 1, face);
                centred(c, f, s, x, y, x + w, y + h, t == HmiConfig.NAV || on ? 0xFFFFFFFF : INK, Math.min(1.5f, scaleFor(h)));
            }
            case HmiConfig.TREND -> {
                c.fill(x, y, x + w, y + h, 0xFF1E2329);
                frame(c, x, y, x + w, y + h, EDGE);
                for (int k = 1; k < 4; k++) c.fill(x + 1, y + h * k / 4f, x + w - 1, y + h * k / 4f + 0.5f, 0xFF3A424C);
                float range = hi == lo ? 1 : hi - lo;
                if (trend != null)
                    for (int k = 0; k < trend.length; k++) {
                        if (Float.isNaN(trend[k])) continue;
                        float px = x + 1 + (w - 4) * k / (float) Math.max(1, trend.length - 1);
                        float py = y + h - 2 - (h - 4) * Math.max(0, Math.min(1, (trend[k] - lo) / range));
                        c.fill(px, py - 0.5f, px + 1.5f, py + 1, col);
                    }
                if (w >= 40 && h >= 20) {
                    c.text(f, num(hi), x + 2, y + 2, 0xFF8A96A3, 0.6f);
                    c.text(f, num(lo), x + 2, y + h - 7, 0xFF8A96A3, 0.6f);
                }
                String txt = edit ? (g.isEmpty() ? "trend" : g) : (s.isEmpty() ? g : s) + "  " + (trend == null ? "" : num(trend[trend.length - 1]));
                String shown = fit(f, txt, Math.max(0, w - (w >= 40 ? 30 : 6)), 0.75f);
                c.text(f, shown, x + w - 3 - f.width(shown) * 0.75f, y + 2, col, 0.75f);
            }
            case HmiConfig.ALARMS -> {
                c.fill(x, y, x + w, y + h, FIELD);
                frame(c, x, y, x + w, y + h, EDGE);
                c.fill(x + 1, y + 1, x + w - 1, y + 8, BTN);
                c.text(f, fit(f, s.isEmpty() ? Tx.t("hmi.alarms") : s, w - 6, 0.65f), x + 3, y + 2, INK, 0.65f);
                ListTag log = data.getList("Log", Tag.TAG_COMPOUND);
                float ly = y + 10;
                for (int i = 0; i < log.size() && ly + 6 <= y + h; i++, ly += 7) {
                    CompoundTag l = log.getCompound(i);
                    boolean on = l.getBoolean("On");
                    String txt = l.getString("T") + " " + (on ? "ON  " : "OFF ") + l.getString("A");
                    c.text(f, fit(f, txt, w - 6, 0.65f), x + 3, ly, on ? BAD : 0xFF7D8892, 0.65f);
                }
                if (log.isEmpty()) c.text(f, fit(f, Tx.t("hmi.no_alarm"), w - 6, 0.65f), x + 3, ly, 0xFF7D8892, 0.65f);
            }
            case HmiConfig.UNIT -> {
                CompoundTag u = null;
                for (Tag ut : data.getList("Units", Tag.TAG_COMPOUND))
                    if (((CompoundTag) ut).getString("N").equalsIgnoreCase(g)) u = (CompoundTag) ut;
                c.fill(x, y, x + w, y + h, 0xFF2A3038);
                boolean run = u != null && u.getBoolean("Run"), trip = u != null && u.getBoolean("Trip");
                c.fill(x, y, x + 3, y + h, trip ? BAD : run ? OK : OFF);
                // name on top, its state under it, the level bar at the bottom: sized on the height
                float sc = Math.max(0.6f, Math.min(1.2f, (h - 12) / 8f)), vs = Math.min(0.75f, sc);
                String un = s.isEmpty() ? g : s;
                float nsc = f.width(un) * sc > w - 8 ? Math.max(0.45f, (w - 8) / (float) Math.max(1, f.width(un))) : sc;
                c.text(f, fit(f, un, w - 8, nsc), x + 5, y + 1.5f + (sc - nsc) * 4, 0xFFFFFFFF, nsc);
                String val2 = u == null ? (edit ? Tx.t("hmi.machine") : Tx.t("hmi.not_found")) : trip ? Tx.t("hmi.tripped") : u.getString("V");
                if (f.width(val2) * vs > w - 8) vs = Math.max(0.45f, (w - 8) / (float) Math.max(1, f.width(val2)));
                c.text(f, fit(f, val2, w - 8, vs), x + 5, y + 2.5f + 8 * sc, trip ? 0xFFFFA0A0 : 0xFFB8C4CF, vs);
                float p = u == null ? 0 : Math.max(0, Math.min(1, u.getFloat("P") / 100f));
                c.fill(x + 5, y + h - 3, x + w - 2, y + h - 1.5f, 0xFF3A424C);
                c.fill(x + 5, y + h - 3, x + 5 + (w - 7) * p, y + h - 1.5f, p > 0.9f ? 0xFFE0A030 : 0xFF4AA3E0);
            }
            default -> c.fill(x, y, x + w, y + h, col);
        }
    }
}
