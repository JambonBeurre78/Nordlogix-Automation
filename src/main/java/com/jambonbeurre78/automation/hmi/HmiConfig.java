package com.jambonbeurre78.automation.hmi;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * The screens of a HMI panel, as made in the HMI editor of NX Studio (like the screens of a WinCC panel in TIA Portal).
 * NBT: {Screens: [{N: name, E: [element...]}]}. An element: T type, X Y W H in screen pixels, S text, G tag (PLC.Tag,
 * a bare tag name, PLC.%MW2 or UNIT.KEY of a network coupler), C colour, A / B range, P step, K target screen, M button mode.
 * A screen without elements shows the automatic plant overview.
 */
public final class HmiConfig {
    private HmiConfig() {}

    public static final int LABEL = 0, VALUE = 1, BAR = 2, LAMP = 3, BUTTON = 4, NAV = 5, SETPOINT = 6, TREND = 7, ALARMS = 8, UNIT = 9, RECT = 10;
    public static final int TYPES = 11;
    public static final String[] TYPE_NAMES = {"Text", "I/O field", "Bar", "Lamp", "Button", "Screen button", "Set point", "Trend",
            "Alarm view", "Machine", "Rectangle"};
    /** Button modes. */
    public static final int MOMENTARY = 0, TOGGLE = 1, SET = 2, RESET = 3;
    public static final String[] MODE_NAMES = {"Momentary", "Toggle", "Set", "Reset"};
    public static final int MAX_SCREENS = 8, MAX_ELEMENTS = 64, MAX_TEXT = 40;

    /** Default size and look of a new element of a type. */
    public static CompoundTag element(int type, int x, int y) {
        CompoundTag e = new CompoundTag();
        e.putInt("T", type);
        e.putInt("X", x);
        e.putInt("Y", y);
        int[] wh = switch (type) {
            case LABEL -> new int[]{48, 10};
            case VALUE, SETPOINT -> new int[]{56, 14};
            case BAR -> new int[]{16, 48};
            case LAMP -> new int[]{56, 12};
            case BUTTON, NAV -> new int[]{48, 16};
            case TREND -> new int[]{96, 48};
            case ALARMS -> new int[]{120, 40};
            case UNIT -> new int[]{96, 24};
            default -> new int[]{32, 4};
        };
        e.putInt("W", wh[0]);
        e.putInt("H", wh[1]);
        e.putString("S", switch (type) {
            case LABEL -> "Text";
            case VALUE -> "%";
            case LAMP -> "Lamp";
            case BUTTON -> "Start";
            case NAV -> "Screen 2";
            default -> "";
        });
        e.putString("G", "");
        e.putInt("C", switch (type) {
            case LAMP, BUTTON -> 0xFF3DBE5A;
            case BAR, TREND -> 0xFF4AA3E0;
            case RECT -> 0xFF7D8892;
            default -> 0xFF1E2A35;
        });
        e.putFloat("A", 0);
        e.putFloat("B", 100);
        e.putFloat("P", 1);
        e.putInt("K", 1);
        e.putInt("M", MOMENTARY);
        return e;
    }

    public static CompoundTag empty() {
        CompoundTag t = new CompoundTag();
        ListTag screens = new ListTag();
        CompoundTag s = new CompoundTag();
        s.putString("N", "Overview");
        s.put("E", new ListTag());
        screens.add(s);
        t.put("Screens", screens);
        return t;
    }

    public static ListTag screens(CompoundTag cfg) {
        return cfg.getList("Screens", Tag.TAG_COMPOUND);
    }

    public static ListTag elements(CompoundTag cfg, int screen) {
        ListTag s = screens(cfg);
        return screen >= 0 && screen < s.size() ? s.getCompound(screen).getList("E", Tag.TAG_COMPOUND) : new ListTag();
    }

    public static String text(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= 32 && c != 127 && b.length() < MAX_TEXT) b.append(c);
        return b.toString();
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float finite(float v) {
        return Float.isFinite(v) ? Math.max(-1e9f, Math.min(1e9f, v)) : 0;
    }

    /** A clean copy of a configuration sent by a client: known fields only, bounded. */
    public static CompoundTag sanitize(CompoundTag in) {
        CompoundTag out = new CompoundTag();
        ListTag screens = new ListTag();
        ListTag src = screens(in);
        for (int i = 0; i < src.size() && i < MAX_SCREENS; i++) {
            CompoundTag s = src.getCompound(i), o = new CompoundTag();
            o.putString("N", text(s.getString("N")));
            ListTag es = new ListTag(), se = s.getList("E", Tag.TAG_COMPOUND);
            for (int j = 0; j < se.size() && j < MAX_ELEMENTS; j++) {
                CompoundTag e = se.getCompound(j), c = new CompoundTag();
                c.putInt("T", clamp(e.getInt("T"), 0, TYPES - 1));
                c.putInt("X", clamp(e.getInt("X"), 0, HmiLayout.MAX_COLS * HmiLayout.CELL));
                c.putInt("Y", clamp(e.getInt("Y"), 0, HmiLayout.MAX_ROWS * HmiLayout.CELL));
                c.putInt("W", clamp(e.getInt("W"), 2, HmiLayout.MAX_COLS * HmiLayout.CELL));
                c.putInt("H", clamp(e.getInt("H"), 2, HmiLayout.MAX_ROWS * HmiLayout.CELL));
                c.putString("S", text(e.getString("S")));
                c.putString("G", text(e.getString("G")));
                c.putInt("C", e.getInt("C") | 0xFF000000);
                c.putFloat("A", finite(e.getFloat("A")));
                c.putFloat("B", finite(e.getFloat("B")));
                c.putFloat("P", finite(e.getFloat("P")));
                c.putInt("K", clamp(e.getInt("K"), 0, MAX_SCREENS - 1));
                c.putInt("M", clamp(e.getInt("M"), 0, 3));
                es.add(c);
            }
            o.put("E", es);
            screens.add(o);
        }
        if (screens.isEmpty()) return empty();
        out.put("Screens", screens);
        return out;
    }

    /** Does a type read a tag? */
    public static boolean bound(int type) {
        return type == VALUE || type == BAR || type == LAMP || type == BUTTON || type == SETPOINT || type == TREND || type == UNIT;
    }
}
