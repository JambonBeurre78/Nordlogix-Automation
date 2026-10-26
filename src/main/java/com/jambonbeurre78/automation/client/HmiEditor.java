package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import com.jambonbeurre78.automation.hmi.HmiLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The HMI screen editor (like the screens of a panel in TIA Portal / WinCC): screen tabs on top, the toolbox on the left,
 * the screen at the panel's real size in the middle (place with a tool, drag to move, the corner handle to resize,
 * Delete to remove), the properties of the selected element on the right with a tag picker, and "Download to panel".
 * Lives in NX Studio (laptop) and in the panel's own GUI; works on a copy until downloaded.
 */
public final class HmiEditor {
    private static final int BG = 0xFFD5DBE2, WHITE = 0xFFFFFFFF, EDGE = 0xFF97A3AF, TEXT = 0xFF1E2A35, GREY = 0xFF7D8892, SEL = 0xFFC3DDF5,
            HEAD = 0xFFDCE3EA, ORANGE = 0xFFE07B00, BLUE = 0xFF2F6FD6;
    private static final int[] SWATCH = {0xFF3DBE5A, 0xFFE04040, 0xFF4AA3E0, 0xFFE0A030, 0xFFF0D040, 0xFFC070E0, 0xFF7D8892, 0xFF1E2A35, 0xFFFFFFFF};
    private static final int TOOL_W = 66, PROP_W = 124, TAB_H = 13;

    private CompoundTag cfg = HmiConfig.empty();
    private int cols = 1, rows = 1;
    private int screen, sel = -1, tool = -1;
    private int drag;              // 0 none, 1 move, 2 resize
    private float dragDx, dragDy;
    private String focus = "";     // property being typed
    private final StringBuilder buf = new StringBuilder();
    private boolean dirty;
    private String status = "";
    private final Consumer<CompoundTag> upload;
    private CompoundTag data = new CompoundTag();
    // per frame
    private int x0, y0, x1, y1;
    private float cx, cy, sc;       // screen origin and scale on the GUI
    private record Hit(int x0, int y0, int x1, int y1, Runnable click) { }
    private final List<Hit> hits = new ArrayList<>();
    private final List<String> picks = new ArrayList<>();
    private int pickSel;

    public HmiEditor(Consumer<CompoundTag> upload) {
        this.upload = upload;
    }

    /** A panel to edit: its screens (copied), its size in blocks. Keeps the edits when it is the same panel and nothing came. */
    public void load(CompoundTag config, int cols, int rows) {
        cfg = config.copy();
        if (HmiConfig.screens(cfg).isEmpty()) cfg = HmiConfig.empty();
        this.cols = cols;
        this.rows = rows;
        screen = Math.min(screen, HmiConfig.screens(cfg).size() - 1);
        sel = -1;
        dirty = false;
        status = "";
        focus = "";
    }

    public void setData(CompoundTag data) {
        this.data = data;
    }

    public boolean dirty() { return dirty; }

    public int screen() { return screen; }

    private ListTag els() {
        return HmiConfig.screens(cfg).getCompound(screen).getList("E", Tag.TAG_COMPOUND);
    }

    private CompoundTag selected() {
        ListTag es = els();
        return sel >= 0 && sel < es.size() ? es.getCompound(sel) : null;
    }

    private void changed() {
        dirty = true;
        status = "";
    }

    // ---- drawing
    private static void frame(GuiGraphics g, int a, int b, int c, int d, int col) {
        g.fill(a, b, c, b + 1, col);
        g.fill(a, d - 1, c, d, col);
        g.fill(a, b, a + 1, d, col);
        g.fill(c - 1, b, c, d, col);
    }

    private void button(GuiGraphics g, Font f, int a, int b, int c, int d, String s, boolean on, Runnable click) {
        g.fill(a, b, c, d, on ? SEL : WHITE);
        frame(g, a, b, c, d, on ? BLUE : EDGE);
        String t = s;
        while (t.length() > 1 && f.width(t) > c - a - 4) t = t.substring(0, t.length() - 1);
        g.drawString(f, t, (a + c) / 2 - f.width(t) / 2, (b + d) / 2 - 4, TEXT, false);
        hits.add(new Hit(a, b, c, d, click));
    }

    public void draw(GuiGraphics g, Font f, int x0, int y0, int x1, int y1, int mx, int my) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        hits.clear();
        g.fill(x0, y0, x1, y1, BG);
        // screen tabs
        ListTag screens = HmiConfig.screens(cfg);
        int tx = x0 + 2;
        for (int i = 0; i < screens.size(); i++) {
            String n = screens.getCompound(i).getString("N");
            int w = Math.min(70, f.width(n.isEmpty() ? "?" : n) + 8);
            final int idx = i;
            button(g, f, tx, y0 + 1, tx + w, y0 + TAB_H, n.isEmpty() ? "?" : n, i == screen, () -> { commit(); screen = idx; sel = -1; });
            tx += w + 2;
        }
        if (screens.size() < HmiConfig.MAX_SCREENS)
            button(g, f, tx, y0 + 1, tx + 14, y0 + TAB_H, "+", false, () -> {
                commit();
                CompoundTag s = new CompoundTag();
                s.putString("N", "Screen " + (HmiConfig.screens(cfg).size() + 1));
                s.put("E", new ListTag());
                HmiConfig.screens(cfg).add(s);
                screen = HmiConfig.screens(cfg).size() - 1;
                sel = -1;
                changed();
            });
        // download button and state, top right
        int dw = f.width(Tx.t("hmi.download")) + 10;
        g.fill(x1 - dw - 2, y0 + 1, x1 - 2, y0 + TAB_H, dirty ? ORANGE : 0xFF12B03A);
        g.drawString(f, Tx.t("hmi.download"), x1 - dw + 3, y0 + 3, WHITE, false);
        hits.add(new Hit(x1 - dw - 2, y0 + 1, x1 - 2, y0 + TAB_H, () -> {
            commit();
            upload.accept(cfg.copy());
            dirty = false;
            status = Tx.t("hmi.downloaded");
        }));
        if (!status.isEmpty() || dirty) {
            String s = dirty ? Tx.t("hmi.not_on_panel") : status;
            g.drawString(f, s, x1 - dw - 6 - f.width(s), y0 + 3, dirty ? ORANGE : 0xFF12B03A, false);
        }
        int top = y0 + TAB_H + 3;
        // toolbox
        g.fill(x0 + 1, top, x0 + TOOL_W, y1 - 1, WHITE);
        frame(g, x0 + 1, top, x0 + TOOL_W, y1 - 1, EDGE);
        g.fill(x0 + 2, top + 1, x0 + TOOL_W - 1, top + 11, HEAD);
        g.drawString(f, Tx.t("hmi.toolbox"), x0 + 4, top + 2, TEXT, false);
        int ty = top + 13;
        for (int t = 0; t < HmiConfig.TYPES; t++) {
            final int tt = t;
            boolean on = tool == t;
            if (on) g.fill(x0 + 2, ty - 1, x0 + TOOL_W - 1, ty + 9, SEL);
            String n = Tx.t("hmi.type." + t);
            while (n.length() > 1 && f.width(n) > TOOL_W - 6) n = n.substring(0, n.length() - 1);
            g.drawString(f, n, x0 + 4, ty, TEXT, false);
            hits.add(new Hit(x0 + 2, ty - 1, x0 + TOOL_W - 1, ty + 9, () -> { commit(); tool = tool == tt ? -1 : tt; }));
            ty += 11;
        }
        if (ty + 20 < y1) {
            g.pose().pushPose();
            g.pose().translate(x0 + 4, ty + 4, 0);
            g.pose().scale(0.65f, 0.65f, 1);
            int ly = 0;
            for (String line : new String[]{Tx.t("hmi.hint1"), Tx.t("hmi.hint2"), Tx.t("hmi.hint3"), Tx.t("hmi.hint4"), Tx.t("hmi.hint5")}) {
                g.drawString(f, line, 0, ly, GREY, false);
                ly += 10;
            }
            g.pose().popPose();
        }
        // the screen at the panel's size, scaled to fit
        int px0 = x0 + TOOL_W + 4, px1 = x1 - PROP_W - 4, py0 = top, py1 = y1 - 2;
        int W = cols * HmiLayout.CELL, H = rows * HmiLayout.CELL;
        sc = Math.min((px1 - px0) / (float) W, (py1 - py0 - 10) / (float) H);
        sc = Math.max(0.2f, Math.min(3f, sc));
        cx = px0 + ((px1 - px0) - W * sc) / 2f;
        cy = py0 + 10;
        g.drawString(f, Tx.t("hmi.size", cols, rows, W, H), px0, py0, GREY, false);
        g.fill(Math.round(cx) - 2, Math.round(cy) - 2, Math.round(cx + W * sc) + 2, Math.round(cy + H * sc) + 2, 0xFF101317);
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(sc, sc, 1);
        Canvas c = new Canvas.Gui(g);
        if (els().isEmpty()) {
            // the automatic overview, drawn like on the panel (at least 300 px wide, scaled down), clipped to the screen
            float k = Math.max(1, 300f / W);
            org.joml.Vector3f a = g.pose().last().pose().transformPosition(0, 0, 0, new org.joml.Vector3f());
            org.joml.Vector3f b = g.pose().last().pose().transformPosition(W, H, 0, new org.joml.Vector3f());
            g.enableScissor((int) Math.floor(a.x), (int) Math.floor(a.y), (int) Math.ceil(b.x), (int) Math.ceil(b.y));
            g.pose().pushPose();
            g.pose().scale(1 / k, 1 / k, 1);
            new ProcessView().draw(c, f, data, 0, 0, Math.round(W * k), Math.round(H * k), false);
            g.pose().popPose();
            g.disableScissor();
        } else {
            HmiDraw.screen(c, f, cfg, screen, W, H, null, new HashMap<>(), data, "");
        }
        CompoundTag e = selected();
        if (e != null) {
            int ex = e.getInt("X"), ey = e.getInt("Y"), ew = e.getInt("W"), eh = e.getInt("H");
            frame(g, ex - 1, ey - 1, ex + ew + 1, ey + eh + 1, ORANGE);
            g.fill(ex + ew - 2, ey + eh - 2, ex + ew + 2, ey + eh + 2, ORANGE);
        }
        g.pose().popPose();
        if (els().isEmpty()) {
            int my0 = Math.round(cy + H * sc / 2);
            g.fill(px0, my0 - 12, px1, my0 + 12, 0xD0000000);
            String s1 = Tx.t("hmi.empty1");
            g.drawString(f, s1, (px0 + px1) / 2 - f.width(s1) / 2, my0 - 9, WHITE, false);
            String s2 = Tx.t("hmi.empty2");
            g.drawString(f, s2, (px0 + px1) / 2 - f.width(s2) / 2, my0 + 1, 0xFFB8C4CF, false);
        }
        // the tool's outline under the mouse
        if (tool >= 0 && inScreen(mx, my)) {
            CompoundTag n = HmiConfig.element(tool, 0, 0);
            int gx = Math.round(mx), gy = Math.round(my);
            frame(g, gx, gy, Math.round(gx + n.getInt("W") * sc), Math.round(gy + n.getInt("H") * sc), BLUE);
        }
        props(g, f, x1 - PROP_W, top, x1 - 1, y1 - 1);
    }

    private boolean inScreen(double mx, double my) {
        return mx >= cx && my >= cy && mx < cx + cols * HmiLayout.CELL * sc && my < cy + rows * HmiLayout.CELL * sc;
    }

    // ---- properties
    private int field(GuiGraphics g, Font f, int x, int y, int w, String label, String key, String value) {
        g.drawString(f, label, x, y + 2, GREY, false);
        int fx = x + 34;
        boolean on = focus.equals(key);
        g.fill(fx, y, x + w, y + 11, on ? 0xFFFFFDE7 : WHITE);
        frame(g, fx, y, x + w, y + 11, on ? BLUE : EDGE);
        String v = on ? buf + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "") : value;
        while (v.length() > 1 && f.width(v) > x + w - fx - 4) v = on ? v.substring(1) : v.substring(0, v.length() - 1);
        g.drawString(f, v, fx + 2, y + 2, TEXT, false);
        hits.add(new Hit(fx, y, x + w, y + 11, () -> { commit(); focus = key; buf.setLength(0); buf.append(value); }));
        return y + 13;
    }

    private void props(GuiGraphics g, Font f, int a, int b, int c, int d) {
        g.fill(a, b, c, d, WHITE);
        frame(g, a, b, c, d, EDGE);
        g.fill(a + 1, b + 1, c - 1, b + 11, HEAD);
        CompoundTag e = selected();
        int x = a + 3, w = c - a - 6, y = b + 13;
        if (e == null) {
            g.drawString(f, Tx.t("hmi.screen"), a + 3, b + 2, TEXT, false);
            y = field(g, f, x, y, w, Tx.t("hmi.f_name"), "screen.N", HmiConfig.screens(cfg).getCompound(screen).getString("N"));
            if (HmiConfig.screens(cfg).size() > 1)
                button(g, f, x, y, x + w, y + 12, Tx.t("hmi.delete_screen"), false, () -> {
                    HmiConfig.screens(cfg).remove(screen);
                    screen = Math.max(0, screen - 1);
                    sel = -1;
                    changed();
                });
            y += 16;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.65f, 0.65f, 1);
            int ly = 0;
            for (String line : new String[]{Tx.t("hmi.tags1"), Tx.t("hmi.tags2"), Tx.t("hmi.tags3"), Tx.t("hmi.tags4"), Tx.t("hmi.tags5")}) {
                g.drawString(f, line, 0, ly, GREY, false);
                ly += 10;
            }
            g.pose().popPose();
            return;
        }
        int t = e.getInt("T");
        g.drawString(f, Tx.t("hmi.type." + t), a + 3, b + 2, TEXT, false);
        boolean text = t != HmiConfig.RECT;
        boolean tag = HmiConfig.bound(t);
        boolean range = t == HmiConfig.BAR || t == HmiConfig.SETPOINT || t == HmiConfig.TREND;
        if (text) y = field(g, f, x, y, w, t == HmiConfig.VALUE || t == HmiConfig.SETPOINT ? Tx.t("hmi.f_unit") : Tx.t("hmi.f_text"), "S", e.getString("S"));
        int tagY = y;
        if (tag) y = field(g, f, x, y, w, t == HmiConfig.UNIT ? Tx.t("hmi.f_unit") : Tx.t("hmi.f_tag"), "G", e.getString("G"));
        if (range) {
            y = field(g, f, x, y, w, Tx.t("hmi.f_min"), "A", HmiDraw.num(e.getFloat("A")));
            y = field(g, f, x, y, w, Tx.t("hmi.f_max"), "B", HmiDraw.num(e.getFloat("B")));
        }
        if (t == HmiConfig.SETPOINT) y = field(g, f, x, y, w, Tx.t("hmi.f_step"), "P", HmiDraw.num(e.getFloat("P")));
        if (t == HmiConfig.BUTTON)
            button(g, f, x, y, x + w, y + 12, Tx.t("hmi.mode", Tx.t("hmi.mode." + e.getInt("M"))), false, () -> { e.putInt("M", (e.getInt("M") + 1) % 4); changed(); });
        if (t == HmiConfig.NAV) {
            ListTag scr = HmiConfig.screens(cfg);
            int k = Math.min(e.getInt("K"), scr.size() - 1);
            button(g, f, x, y, x + w, y + 12, Tx.t("hmi.goto", scr.getCompound(Math.max(0, k)).getString("N")), false,
                    () -> { e.putInt("K", (e.getInt("K") + 1) % HmiConfig.screens(cfg).size()); changed(); });
        }
        if (t == HmiConfig.BUTTON || t == HmiConfig.NAV) y += 14;
        // position and size
        int hw = (w - 2) / 2;
        int yy = y;
        field(g, f, x, yy, hw + 4, "X", "X", String.valueOf(e.getInt("X")));
        field(g, f, x + hw + 6, yy, hw - 4, "Y", "Y", String.valueOf(e.getInt("Y")));
        yy += 13;
        field(g, f, x, yy, hw + 4, "W", "W", String.valueOf(e.getInt("W")));
        field(g, f, x + hw + 6, yy, hw - 4, "H", "H", String.valueOf(e.getInt("H")));
        y = yy + 14;
        // colour
        int sw = Math.max(6, (w - 2) / SWATCH.length);
        for (int i = 0; i < SWATCH.length; i++) {
            int col = SWATCH[i];
            int sx = x + i * sw;
            g.fill(sx, y, sx + sw - 1, y + 9, col);
            if ((e.getInt("C") | 0xFF000000) == col) frame(g, sx - 1, y - 1, sx + sw, y + 10, ORANGE);
            hits.add(new Hit(sx, y, sx + sw - 1, y + 9, () -> { e.putInt("C", col); changed(); }));
        }
        y += 13;
        button(g, f, x, y, x + w / 2 - 1, y + 12, Tx.t("hmi.copy"), false, () -> {
            CompoundTag n = e.copy();
            n.putInt("X", e.getInt("X") + 4);
            n.putInt("Y", e.getInt("Y") + 4);
            if (els().size() < HmiConfig.MAX_ELEMENTS) { els().add(n); sel = els().size() - 1; changed(); }
        });
        button(g, f, x + w / 2 + 1, y, x + w, y + 12, Tx.t("hmi.delete"), false, this::delete);
        // tag picker under the tag field while it is typed
        if (focus.equals("G")) {
            picks.clear();
            String q = buf.toString().toLowerCase(Locale.ROOT);
            for (String s : candidates(t)) if (s.toLowerCase(Locale.ROOT).contains(q) && picks.size() < 10) picks.add(s);
            int py = tagY + 12;
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            pickSel = Math.max(0, Math.min(pickSel, picks.size() - 1));
            for (int pi = 0; pi < picks.size(); pi++) {
                String s = picks.get(pi);
                g.fill(x + 34, py, x + w, py + 10, pi == pickSel ? SEL : 0xFFFFFDE7);
                frame(g, x + 34, py, x + w, py + 10, EDGE);
                String v = s;
                while (v.length() > 1 && f.width(v) > w - 38) v = v.substring(0, v.length() - 1);
                g.drawString(f, v, x + 36, py + 1, TEXT, false);
                final String pick = s;
                hits.add(0, new Hit(x + 34, py, x + w, py + 10, () -> { buf.setLength(0); buf.append(pick); commit(); }));
                py += 10;
            }
            g.pose().popPose();
        }
    }

    /** Tags offered by the picker: PLC.Tag of every PLC of the network, machine names for a faceplate. */
    private List<String> candidates(int type) {
        List<String> out = new ArrayList<>();
        if (type == HmiConfig.UNIT) {
            for (Tag u : data.getList("Units", Tag.TAG_COMPOUND)) out.add(((CompoundTag) u).getString("N"));
            return out;
        }
        for (Tag p : data.getList("Plcs", Tag.TAG_COMPOUND)) {
            CompoundTag pc = (CompoundTag) p;
            for (Tag tg : pc.getList("Tags", Tag.TAG_COMPOUND)) out.add(pc.getString("N") + "." + ((CompoundTag) tg).getString("N"));
        }
        for (Tag u : data.getList("Units", Tag.TAG_COMPOUND)) {
            String n = ((CompoundTag) u).getString("N");
            for (String k : new String[]{"RUNNING", "TRIPPED", "RATE", "RPM", "KW", "LOAD", "FUEL_LVL", "TEMP"}) out.add(n + "." + k);
        }
        return out;
    }

    private void commit() {
        if (focus.isEmpty()) return;
        String v = buf.toString();
        if (focus.equals("screen.N")) {
            HmiConfig.screens(cfg).getCompound(screen).putString("N", HmiConfig.text(v));
        } else {
            CompoundTag e = selected();
            if (e != null) switch (focus) {
                case "S", "G" -> e.putString(focus, HmiConfig.text(v));
                case "A", "B", "P" -> { try { e.putFloat(focus, Float.parseFloat(v.replace(',', '.'))); } catch (NumberFormatException ignored) { } }
                default -> { try { e.putInt(focus, Math.max(focus.equals("W") || focus.equals("H") ? 2 : 0, Integer.parseInt(v.trim()))); } catch (NumberFormatException ignored) { } }
            }
        }
        focus = "";
        changed();
    }

    private void delete() {
        if (sel >= 0 && sel < els().size()) {
            els().remove(sel);
            sel = -1;
            changed();
        }
    }

    // ---- input
    private float[] screenPx(double mx, double my) {
        return new float[]{(float) ((mx - cx) / sc), (float) ((my - cy) / sc)};
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (mx < x0 || my < y0 || mx >= x1 || my >= y1) return false;
        for (Hit h : hits)
            if (mx >= h.x0 && mx < h.x1 && my >= h.y0 && my < h.y1) {
                h.click.run();
                return true;
            }
        commit();
        if (!inScreen(mx, my)) return true;
        float[] p = screenPx(mx, my);
        if (tool >= 0 && button == 0) {
            if (els().size() >= HmiConfig.MAX_ELEMENTS) { status = Tx.t("hmi.max_elements", HmiConfig.MAX_ELEMENTS); return true; }
            els().add(HmiConfig.element(tool, Math.round(p[0] / 2) * 2, Math.round(p[1] / 2) * 2));
            sel = els().size() - 1;
            if (!Screen.hasShiftDown()) tool = -1;
            changed();
            return true;
        }
        // the selected element's corner handle first, then the topmost element under the mouse
        CompoundTag s = selected();
        if (s != null && Math.abs(p[0] - (s.getInt("X") + s.getInt("W"))) <= 3 / sc + 1 && Math.abs(p[1] - (s.getInt("Y") + s.getInt("H"))) <= 3 / sc + 1) {
            drag = 2;
            return true;
        }
        ListTag es = els();
        sel = -1;
        for (int i = es.size() - 1; i >= 0; i--) {
            CompoundTag e = es.getCompound(i);
            if (p[0] >= e.getInt("X") && p[1] >= e.getInt("Y") && p[0] < e.getInt("X") + e.getInt("W") && p[1] < e.getInt("Y") + e.getInt("H")) {
                sel = i;
                drag = 1;
                dragDx = p[0] - e.getInt("X");
                dragDy = p[1] - e.getInt("Y");
                break;
            }
        }
        return true;
    }

    public boolean mouseDragged(double mx, double my) {
        CompoundTag e = selected();
        if (drag == 0 || e == null) return false;
        float[] p = screenPx(mx, my);
        int W = cols * HmiLayout.CELL, H = rows * HmiLayout.CELL;
        if (drag == 1) {
            e.putInt("X", Math.max(0, Math.min(W - e.getInt("W"), Math.round((p[0] - dragDx) / 2) * 2)));
            e.putInt("Y", Math.max(0, Math.min(H - e.getInt("H"), Math.round((p[1] - dragDy) / 2) * 2)));
        } else {
            e.putInt("W", Math.max(2, Math.min(W - e.getInt("X"), Math.round((p[0] - e.getInt("X")) / 2) * 2)));
            e.putInt("H", Math.max(2, Math.min(H - e.getInt("Y"), Math.round((p[1] - e.getInt("Y")) / 2) * 2)));
        }
        changed();
        return true;
    }

    public boolean mouseReleased() {
        boolean was = drag != 0;
        drag = 0;
        return was;
    }

    public boolean keyPressed(int key) {
        if (!focus.isEmpty()) {
            switch (key) {
                case GLFW.GLFW_KEY_BACKSPACE -> { if (!buf.isEmpty()) buf.setLength(buf.length() - 1); }
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> {
                    // the tag field: Enter takes the highlighted suggestion
                    if (focus.equals("G") && !picks.isEmpty() && !picks.contains(buf.toString())) {
                        buf.setLength(0);
                        buf.append(picks.get(Math.max(0, Math.min(pickSel, picks.size() - 1))));
                    }
                    commit();
                }
                case GLFW.GLFW_KEY_DOWN -> pickSel++;
                case GLFW.GLFW_KEY_UP -> pickSel = Math.max(0, pickSel - 1);
                case GLFW.GLFW_KEY_ESCAPE -> focus = "";
                case GLFW.GLFW_KEY_V -> {
                    if (Screen.hasControlDown()) buf.append(net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard());
                }
                default -> { }
            }
            return true;
        }
        CompoundTag e = selected();
        if (key == GLFW.GLFW_KEY_ESCAPE && (tool >= 0 || e != null)) {
            tool = -1;
            sel = -1;
            return true;
        }
        if (e == null) return false;
        int step = Screen.hasShiftDown() ? 8 : 1;
        switch (key) {
            case GLFW.GLFW_KEY_DELETE -> delete();
            case GLFW.GLFW_KEY_LEFT -> { e.putInt("X", Math.max(0, e.getInt("X") - step)); changed(); }
            case GLFW.GLFW_KEY_RIGHT -> { e.putInt("X", e.getInt("X") + step); changed(); }
            case GLFW.GLFW_KEY_UP -> { e.putInt("Y", Math.max(0, e.getInt("Y") - step)); changed(); }
            case GLFW.GLFW_KEY_DOWN -> { e.putInt("Y", e.getInt("Y") + step); changed(); }
            default -> { return false; }
        }
        return true;
    }

    public boolean charTyped(char ch) {
        if (focus.isEmpty()) return false;
        if (ch >= 32 && ch != 127 && buf.length() < HmiConfig.MAX_TEXT) buf.append(ch);
        pickSel = 0;
        return true;
    }

    /** True while a text field has the keyboard (the host must not treat keys as shortcuts). */
    public boolean typing() {
        return !focus.isEmpty();
    }
}
