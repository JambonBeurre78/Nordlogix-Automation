package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.iec.StError;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * A small code editor for Structured Text: line numbers, colours, caret and selection, clipboard, undo, the compile
 * errors underlined and, while monitoring, each variable's live value at the end of its line (like TIA Portal's
 * monitor of an SCL block). Drawn in the caller's coordinates, small text.
 */
public final class StEditor {
    private static final float SC = 0.75f;
    private static final int LH = 8;
    private static final Set<String> KW = Set.of("IF", "THEN", "ELSIF", "ELSE", "END_IF", "WHILE", "DO", "END_WHILE", "REPEAT", "UNTIL",
            "END_REPEAT", "FOR", "TO", "BY", "END_FOR", "CASE", "OF", "END_CASE", "EXIT", "CONTINUE", "RETURN", "VAR", "VAR_INPUT", "VAR_OUTPUT",
            "VAR_IN_OUT", "VAR_TEMP", "VAR_EXTERNAL", "VAR_GLOBAL", "VAR_RETAIN", "END_VAR", "PROGRAM", "END_PROGRAM", "FUNCTION", "END_FUNCTION",
            "FUNCTION_BLOCK", "END_FUNCTION_BLOCK", "TYPE", "END_TYPE", "STRUCT", "END_STRUCT", "ARRAY", "AT", "RETAIN", "NON_RETAIN", "PERSISTENT",
            "CONSTANT");
    private static final Set<String> OPS = Set.of("AND", "OR", "XOR", "NOT", "MOD", "TRUE", "FALSE");
    private static final Set<String> TYPES = Set.of("BOOL", "SINT", "INT", "DINT", "LINT", "USINT", "UINT", "UDINT", "ULINT", "REAL", "LREAL",
            "TIME", "LTIME", "DATE", "TOD", "DT", "STRING", "WSTRING", "CHAR", "WORD", "DWORD", "LWORD", "BYTE",
            "TON", "TOF", "TP", "CTU", "CTD", "CTUD", "CTU_DINT", "CTD_DINT", "CTUD_DINT", "R_TRIG", "F_TRIG", "SR", "RS", "PID", "BLINK", "DRIVE_CTRL", "ROBOT_CTRL", "ROBOT_START", "ROBOT_HOME", "ROBOT_FAULT_RESET", "ROBOT_DONE", "HSC_CTRL", "MC_POWER", "MC_RESET", "MC_MOVEABSOLUTE", "MC_MOVERELATIVE", "MC_MOVEVELOCITY", "MC_HOME", "MC_STOP", "MC_STATUS");
    private static final java.util.regex.Pattern INDENT_MORE = java.util.regex.Pattern.compile(
            "(VAR(_[A-Z_]+)?( (RETAIN|CONSTANT|PERSISTENT|NON_RETAIN))*|TYPE|STRUCT|ELSE|REPEAT|(FUNCTION|FUNCTION_BLOCK|PROGRAM)( .*)?)");

    private final List<StringBuilder> lines = new ArrayList<>();
    private int row, col, aRow = -1, aCol, top;
    /** The view follows the caret only after the caret moved (the wheel scrolls freely). */
    private boolean follow = true;
    public boolean focused;
    /** Set on every change; the screen sends the text and clears it. */
    public boolean dirty;
    private final List<String> undo = new ArrayList<>();
    private int x0, y0, gutter;
    private long blink;

    public StEditor() { setText(""); }

    public void setText(String t) {
        lines.clear();
        for (String l : t.split("\n", -1)) lines.add(new StringBuilder(l));
        row = Math.min(row, lines.size() - 1);
        col = Math.min(col, lines.get(row).length());
        aRow = -1;
    }

    public String text() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) b.append(i == 0 ? "" : "\n").append(lines.get(i));
        return b.toString();
    }

    public int caretLine() { return row + 1; }

    // ------------------------------------------------------------------ drawing

    /**
     * errors: compile errors (and the fault) of this text; live: variable name (upper case) -> value text, null when
     * not monitoring.
     */
    public void draw(GuiGraphics g, Font f, int x0, int y0, int x1, int y1, List<StError> errors, Map<String, String> live, int mx, int my) {
        this.x0 = x0;
        this.y0 = y0;
        gutter = Math.round(f.width("000") * SC) + 6;
        int vis = Math.max(1, (y1 - y0 - 2) / LH);
        if (follow) {
            if (row < top) top = row;
            if (row >= top + vis) top = row - vis + 1;
            follow = false;
        }
        top = Math.max(0, Math.min(top, Math.max(0, lines.size() - vis)));
        g.fill(x0, y0, x1, y1, 0xFFFFFFFF);
        g.fill(x0, y0, x0 + gutter - 2, y1, 0xFFEEF1F4);
        if (focused) {
            g.fill(x0, y0, x1, y0 + 1, 0xFF3A7BC8);
            g.fill(x0, y1 - 1, x1, y1, 0xFF3A7BC8);
        }
        java.util.Set<Integer> bad = new java.util.HashSet<>();
        for (StError e : errors) bad.add(e.line);
        for (int i = top; i < lines.size() && i < top + vis; i++) {
            int y = y0 + 1 + (i - top) * LH;
            if (i == row && focused) g.fill(x0 + gutter - 2, y, x1, y + LH, 0xFFF3F8FD);
            if (bad.contains(i + 1)) g.fill(x0, y, x0 + gutter - 2, y + LH, 0xFFF4C7C7);
            small(g, f, Integer.toString(i + 1), x0 + gutter - 4 - Math.round(f.width(Integer.toString(i + 1)) * SC), y + 1, 0xFF8A949E);
            // selection
            int[] sel = selection();
            if (sel != null && i >= sel[0] && i <= sel[2]) {
                int c0 = i == sel[0] ? sel[1] : 0, c1 = i == sel[2] ? sel[3] : lines.get(i).length();
                g.fill(xAt(f, i, c0), y, Math.max(xAt(f, i, c1), xAt(f, i, c0) + 2), y + LH, 0xFFB8D4F0);
            }
            drawLine(g, f, lines.get(i).toString(), x0 + gutter, y + 1, x1 - 2);
            for (StError e : errors)
                if (e.line == i + 1) {
                    int ex = xAt(f, i, Math.max(0, Math.min(lines.get(i).length(), e.col - 1)));
                    for (int k = 0; k < 24 && ex + k < x1; k += 2) g.fill(ex + k, y + LH - 1 - (k / 2 % 2), ex + k + 2, y + LH - (k / 2 % 2), 0xFFD32F2F);
                }
            if (live != null) {
                String v = liveFor(lines.get(i).toString(), live);
                if (!v.isEmpty()) {
                    int w = Math.round(f.width(v) * SC) + 4;
                    int lx = Math.max(xAt(f, i, lines.get(i).length()) + 6, x1 - w - 2);
                    g.fill(lx, y, lx + w, y + LH - 1, 0xFFE3F6E7);
                    small(g, f, v, lx + 2, y + 1, 0xFF0E7A2E);
                }
            }
        }
        if (focused && (System.currentTimeMillis() - blink) / 450 % 2 == 0 && row >= top && row < top + vis) {
            int cx = xAt(f, row, col), cy = y0 + 1 + (row - top) * LH;
            g.fill(cx, cy, cx + 1, cy + LH, 0xFF1E2A35);
        }
        // scroll bar
        if (lines.size() > vis) {
            int h = y1 - y0, bh = Math.max(8, h * vis / lines.size()), by = y0 + (h - bh) * top / Math.max(1, lines.size() - vis);
            g.fill(x1 - 3, by, x1 - 1, by + bh, 0xFFB0BAC4);
        }
    }

    /** Live values of the variables on a line: "name = value" for the first few names that have one. */
    private static String liveFor(String line, Map<String, String> live) {
        String code = line;
        int cm = code.indexOf("//");
        if (cm >= 0) code = code.substring(0, cm);
        StringBuilder out = new StringBuilder();
        java.util.Set<String> seen = new java.util.HashSet<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?").matcher(code);
        int n = 0;
        while (m.find() && n < 3) {
            String k = m.group().toUpperCase(Locale.ROOT);
            String v = live.get(k);
            if (v != null && seen.add(k)) {
                out.append(out.length() == 0 ? "" : "  ").append(m.group()).append('=').append(v);
                n++;
            }
        }
        return out.toString();
    }

    private void drawLine(GuiGraphics g, Font f, String s, int x, int y, int xmax) {
        int i = 0;
        float cx = x;
        boolean comment = false;
        while (i < s.length()) {
            int j;
            int colr;
            char c = s.charAt(i);
            if (comment || s.startsWith("//", i) || s.startsWith("(*", i)) {
                int end = comment ? -1 : s.startsWith("(*", i) ? s.indexOf("*)", i + 2) : -1;
                j = end < 0 ? s.length() : end + 2;
                colr = 0xFF3C8A3C;
                comment = false;
            } else if (Character.isLetter(c) || c == '_') {
                j = i;
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_' || s.charAt(j) == '#' && j > i)) j++;
                String w = s.substring(i, j).toUpperCase(Locale.ROOT);
                colr = KW.contains(w) ? 0xFF1F4FB5 : OPS.contains(w) ? 0xFF8E24AA : TYPES.contains(w) ? 0xFF00838F
                        : w.startsWith("T#") || w.startsWith("TIME#") ? 0xFFB5651D : 0xFF1E2A35;
                if (w.startsWith("T#") || w.startsWith("TIME#")) while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.' || s.charAt(j) == '_')) j++;
            } else if (Character.isDigit(c)) {
                j = i;
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.' || s.charAt(j) == '#' || s.charAt(j) == '_')) j++;
                colr = 0xFFB5651D;
            } else if (c == '%') {
                j = i + 1;
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.')) j++;
                colr = 0xFFC2185B;
            } else if (c == '"') {
                int e = s.indexOf('"', i + 1);
                j = e < 0 ? s.length() : e + 1;
                colr = 0xFF6D4C41;
            } else {
                j = i + 1;
                colr = 0xFF55606B;
            }
            String part = s.substring(i, j);
            if (cx > xmax) break;
            small(g, f, part, cx, y, colr);
            cx += f.width(part) * SC;
            i = j;
        }
    }

    private static void small(GuiGraphics g, Font f, String t, float x, float y, int c) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(SC, SC, 1);
        g.drawString(f, t, 0, 0, c, false);
        g.pose().popPose();
    }

    private int xAt(Font f, int r, int c) {
        String s = lines.get(r).toString();
        return x0 + gutter + Math.round(f.width(s.substring(0, Math.min(c, s.length()))) * SC);
    }

    // ------------------------------------------------------------------ input

    public void click(Font f, int mx, int my, boolean shift) {
        focused = true;
        blink = System.currentTimeMillis();
        int r = Math.max(0, Math.min(lines.size() - 1, top + (my - y0 - 1) / LH));
        String s = lines.get(r).toString();
        int c = 0;
        while (c < s.length() && xAt(f, r, c + 1) - (xAt(f, r, c + 1) - xAt(f, r, c)) / 2 <= mx) c++;
        if (shift) {
            if (aRow < 0) {
                aRow = row;
                aCol = col;
            }
        } else aRow = -1;
        row = r;
        col = c;
        follow = true;
    }

    public void scroll(int d) { top = Math.max(0, top - d * 3); }

    /** {startRow, startCol, endRow, endCol} of the selection, or null. */
    private int[] selection() {
        if (aRow < 0 || aRow == row && aCol == col) return null;
        boolean before = aRow < row || aRow == row && aCol < col;
        return before ? new int[] {aRow, aCol, row, col} : new int[] {row, col, aRow, aCol};
    }

    private String selectedText() {
        int[] s = selection();
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = s[0]; i <= s[2]; i++) {
            String l = lines.get(i).toString();
            b.append(l, i == s[0] ? s[1] : 0, i == s[2] ? s[3] : l.length());
            if (i < s[2]) b.append('\n');
        }
        return b.toString();
    }

    private boolean deleteSelection() {
        int[] s = selection();
        if (s == null) return false;
        StringBuilder first = lines.get(s[0]);
        String tail = lines.get(s[2]).substring(s[3]);
        first.setLength(s[1]);
        first.append(tail);
        for (int i = s[2]; i > s[0]; i--) lines.remove(i);
        row = s[0];
        col = s[1];
        aRow = -1;
        return true;
    }

    private void remember() {
        undo.add(text() + "\u0000" + row + "," + col);
        if (undo.size() > 100) undo.remove(0);
    }

    /** Inserts text at the caret (typed characters, paste, palette snippets). */
    public void insert(String t) {
        remember();
        deleteSelection();
        t = t.replace("\r", "").replace("\t", "  ");
        String[] parts = t.split("\n", -1);
        StringBuilder cur = lines.get(row);
        String tail = cur.substring(col);
        cur.setLength(col);
        cur.append(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            lines.add(row + i, new StringBuilder(parts[i]));
        }
        row += parts.length - 1;
        col = lines.get(row).length();
        lines.get(row).append(tail);
        changed();
    }

    private void changed() {
        dirty = true;
        follow = true;
        blink = System.currentTimeMillis();
    }

    public boolean charTyped(char c) {
        if (!focused || c < 32 || c == 127) return false;
        insert(String.valueOf(c));
        return true;
    }

    public boolean keyPressed(int key) {
        if (!focused) return false;
        boolean shift = Screen.hasShiftDown(), ctrl = Screen.hasControlDown();
        blink = System.currentTimeMillis();
        int pr = row, pc = col;
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> {
                focused = false;
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                // keep the indentation, one more after THEN / DO / OF / VAR / ELSE
                String l = lines.get(row).toString();
                int ind = 0;
                while (ind < l.length() && l.charAt(ind) == ' ') ind++;
                String head = l.substring(0, Math.min(col, l.length())).trim().toUpperCase(Locale.ROOT);
                if (head.endsWith("THEN") || head.endsWith(" DO") || head.endsWith(" OF") || INDENT_MORE.matcher(head).matches()) ind += 2;
                insert("\n" + " ".repeat(ind));
                return true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                insert("  ");
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                remember();
                if (!deleteSelection()) {
                    if (col > 0) {
                        lines.get(row).deleteCharAt(--col);
                    } else if (row > 0) {
                        col = lines.get(row - 1).length();
                        lines.get(row - 1).append(lines.remove(row));
                        row--;
                    }
                }
                changed();
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                remember();
                if (!deleteSelection()) {
                    if (col < lines.get(row).length()) lines.get(row).deleteCharAt(col);
                    else if (row < lines.size() - 1) lines.get(row).append(lines.remove(row + 1));
                }
                changed();
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (col > 0) col--;
                else if (row > 0) col = lines.get(--row).length();
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (col < lines.get(row).length()) col++;
                else if (row < lines.size() - 1) {
                    row++;
                    col = 0;
                }
            }
            case GLFW.GLFW_KEY_UP -> {
                if (row > 0) col = Math.min(col, lines.get(--row).length());
            }
            case GLFW.GLFW_KEY_DOWN -> {
                if (row < lines.size() - 1) col = Math.min(col, lines.get(++row).length());
            }
            case GLFW.GLFW_KEY_HOME -> col = 0;
            case GLFW.GLFW_KEY_END -> col = lines.get(row).length();
            case GLFW.GLFW_KEY_PAGE_UP -> {
                row = Math.max(0, row - 20);
                col = Math.min(col, lines.get(row).length());
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                row = Math.min(lines.size() - 1, row + 20);
                col = Math.min(col, lines.get(row).length());
            }
            case GLFW.GLFW_KEY_A -> {
                if (!ctrl) return true;
                aRow = 0;
                aCol = 0;
                row = lines.size() - 1;
                col = lines.get(row).length();
                return true;
            }
            case GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_X -> {
                if (!ctrl) return true;
                String s = selectedText();
                if (!s.isEmpty()) Minecraft.getInstance().keyboardHandler.setClipboard(s);
                if (key == GLFW.GLFW_KEY_X && !s.isEmpty()) {
                    remember();
                    deleteSelection();
                    changed();
                }
                return true;
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl) insert(Minecraft.getInstance().keyboardHandler.getClipboard());
                return true;
            }
            case GLFW.GLFW_KEY_Z -> {
                if (ctrl && !undo.isEmpty()) {
                    String u = undo.remove(undo.size() - 1);
                    int z = u.lastIndexOf('\u0000');
                    setText(u.substring(0, z));
                    String[] rc = u.substring(z + 1).split(",");
                    row = Math.min(Integer.parseInt(rc[0]), lines.size() - 1);
                    col = Math.min(Integer.parseInt(rc[1]), lines.get(row).length());
                    changed();
                }
                return true;
            }
            default -> {
                return true;   // every other key stays in the editor (no inventory key closing the screen)
            }
        }
        follow = true;
        // a caret move: shift extends the selection
        if (shift) {
            if (aRow < 0) {
                aRow = pr;
                aCol = pc;
            }
        } else aRow = -1;
        return true;
    }
}
