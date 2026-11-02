package com.jambonbeurre78.automation.plc;

import com.jambonbeurre78.automation.iec.IecTime;
import com.jambonbeurre78.automation.iec.Type;

import java.util.Locale;

/**
 * The data type of a tag in the tag table (like the "Data type" column of TIA Portal). A tag is a cell of the controller:
 * a bit (Bool) of the I, Q, M... areas, a byte (8 bits of I, Q or M: %IB0), or a word cell (MW, IW, QW) shown as a 16 bit
 * (%MW3: Word, Int, UInt, Char) or a 32 bit (%MD3: DWord, DInt, UDInt, Real, Time) value. The cells are floats: a DInt keeps
 * 24 bits exactly (+-16 777 216), a Time is milliseconds (4.6 hours).
 */
public enum TagType {
    BOOL("Bool", 0, Type.BOOL), BYTE("Byte", 1, Type.BYTE), WORD("Word", 2, Type.WORD), DWORD("DWord", 3, Type.DWORD),
    INT("Int", 2, Type.INT), DINT("DInt", 3, Type.DINT), UINT("UInt", 2, Type.UINT), UDINT("UDInt", 3, Type.UDINT),
    REAL("Real", 3, Type.REAL), TIME("Time", 3, Type.TIME), CHAR("Char", 2, Type.CHAR);

    public final String label;
    /** 0 bit, 1 byte (8 bits), 2 word cell shown as 16 bits (%xW), 3 word cell shown as 32 bits (%xD). */
    public final int size;
    public final Type iec;

    TagType(String label, int size, Type iec) {
        this.label = label;
        this.size = size;
        this.iec = iec;
    }

    public boolean isBit() { return size == 0; }

    public boolean isByte() { return size == 1; }

    public boolean isWord() { return size >= 2; }

    public static TagType byOrdinal(int i) { return i >= 0 && i < values().length ? values()[i] : null; }

    public static TagType parse(String s) {
        for (TagType t : values()) if (t.label.equalsIgnoreCase(s.trim())) return t;
        return null;
    }

    /** The type a tag gets when none was chosen (old projects): from its address. */
    public static TagType inferred(int op) {
        return Operand.numeric(op) ? REAL : BOOL;
    }

    /** The word area of an I, Q or M family. */
    public static int wordArea(int area) { return area == Operand.I ? Operand.IW : area == Operand.Q ? Operand.QW : Operand.MW; }

    /** The I, Q or M family of an operand (I for IW...), -1 for the other areas. */
    public static int family(int op) {
        return switch (Operand.area(op)) {
            case Operand.I, Operand.IW -> Operand.I;
            case Operand.Q, Operand.QW -> Operand.Q;
            case Operand.M, Operand.MW -> Operand.M;
            default -> -1;
        };
    }

    /** Whether a cell can hold a tag of this type. */
    public boolean fits(int op) {
        int a = Operand.area(op);
        if (isBit()) return !Operand.numeric(op);
        if (isByte()) return (a == Operand.I || a == Operand.Q || a == Operand.M) && Operand.index(op) % 8 == 0 && Operand.index(op) < 32;
        return Operand.numeric(op);
    }

    /** The address as shown in the tag table: %M0.3, %MB1, %MW3, %MD3. */
    public String address(int op) {
        if (!Operand.valid(op)) return "?";
        int a = Operand.area(op), i = Operand.index(op);
        char f = a == Operand.IW || a == Operand.I ? 'I' : a == Operand.QW || a == Operand.Q ? 'Q' : 'M';
        if (isByte() && fits(op)) return "%" + f + "B" + i / 8;
        if (isWord() && Operand.numeric(op)) return "%" + f + (size == 3 ? "D" : "W") + i;
        return Operand.address(op);
    }

    /**
     * The cell an address text names for this type, -1 when it does not fit: Bool %I0.1 / %Q0.1 / %M0.1 (or %IX0.1, %T3, %C1...),
     * Byte %IB0 / %QB0 / %MB0 (0..3), 16 bit types %IW3 / %QW3 / %MW3, 32 bit types %ID3 / %QD3 / %MD3.
     */
    public int parseAddress(String text) {
        String u = text.trim().toUpperCase(Locale.ROOT);
        if (u.startsWith("%")) u = u.substring(1);
        if (u.isEmpty()) return -1;
        char f = u.charAt(0);
        if (isBit()) {
            if (u.length() > 2 && (f == 'I' || f == 'Q' || f == 'M') && u.charAt(1) == 'X') u = f + u.substring(2);
            int op = Plc.parseAddress(u);
            return op >= 0 && fits(op) ? op : -1;
        }
        if (u.length() < 3 || f != 'I' && f != 'Q' && f != 'M' || !u.substring(2).matches("\\d{1,2}")) return -1;
        char s = u.charAt(1);
        int n = Integer.parseInt(u.substring(2)), area = f == 'I' ? Operand.I : f == 'Q' ? Operand.Q : Operand.M;
        if (isByte()) return s == 'B' && n < 4 ? Operand.of(area, n * 8) : -1;
        if (s != (size == 3 ? 'D' : 'W')) return -1;
        int wa = wordArea(area);
        return n < Operand.SIZE[wa] ? Operand.of(wa, n) : -1;
    }

    /** First and last+1 of the cells a tag covers inside its area (a byte covers 8 bits). */
    private static int span(TagType t, int op) { return t.isByte() ? 8 : 1; }

    /** Whether two tags (type, cell) share a cell of the controller. */
    public static boolean overlap(TagType a, int opA, TagType b, int opB) {
        if (Operand.area(opA) != Operand.area(opB)) return false;
        int a0 = Operand.index(opA), b0 = Operand.index(opB);
        return a0 < b0 + span(b, opB) && b0 < a0 + span(a, opA);
    }

    /** The value of the tag in its type, as shown online: 16#00FF, 12.50, T#1s500ms, 'A', -5. */
    public String format(float v) {
        if (Float.isNaN(v)) return "####";
        long l = Math.round((double) v);
        return switch (this) {
            case BOOL -> v != 0 ? "TRUE" : "FALSE";
            case BYTE -> String.format(Locale.ROOT, "16#%02X", l & 0xFF);
            case WORD -> String.format(Locale.ROOT, "16#%04X", l & 0xFFFF);
            case DWORD -> String.format(Locale.ROOT, "16#%08X", l & 0xFFFFFFFFL);
            case INT -> Long.toString(Math.max(-32768, Math.min(32767, l)));
            case DINT -> Long.toString(Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, l)));
            case UINT -> Long.toString(Math.max(0, Math.min(65535, l)));
            case UDINT -> Long.toString(Math.max(0, Math.min(4294967295L, l)));
            case REAL -> Math.abs(v - l) < 0.005 && Math.abs(v) < 1e7 ? l + ".0" : String.format(Locale.ROOT, "%.2f", v);
            case TIME -> IecTime.formatMs(l);
            case CHAR -> l >= 32 && l < 127 ? "'" + (char) l + "'" : "'$" + String.format(Locale.ROOT, "%02X", l & 0xFF) + "'";
        };
    }

    /** A value typed in the monitor column: 12, -3.5, 16#FF, 2#1010, T#1m30s, TRUE / FALSE, 'A'; null when it is none. */
    public static Float parseValue(String text) {
        String t = text.trim();
        if (t.isEmpty()) return null;
        try {
            String u = t.toUpperCase(Locale.ROOT);
            if (u.equals("TRUE")) return 1f;
            if (u.equals("FALSE")) return 0f;
            if (u.matches("16#[0-9A-F]+")) return (float) Long.parseLong(u.substring(3), 16);
            if (u.matches("2#[01]+")) return (float) Long.parseLong(u.substring(2), 2);
            // a duration: T#1m30s, TIME#2s, or just 2s / 1500ms (milliseconds kept as typed)
            if (u.startsWith("T#") || u.startsWith("TIME#") || u.matches("[0-9.]+(MS|S|M|H|D)([0-9.]+(MS|S|M|H|D))*")) {
                long ms = IecTime.parseMs(u);
                return ms == Long.MIN_VALUE ? null : (float) ms;
            }
            if (t.length() == 3 && t.charAt(0) == '\'' && t.charAt(2) == '\'') return (float) t.charAt(1);
            float v = Float.parseFloat(t);
            return Float.isNaN(v) || Float.isInfinite(v) ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** parseValue for a tag of a known type: a bare number in a Time tag is seconds (2.5 = T#2s500ms), like the PT field. */
    public static Float parseValue(String text, TagType type) {
        if (type == TIME && text.trim().matches("[0-9]+(\\.[0-9]+)?")) return (float) Math.round(Double.parseDouble(text.trim()) * 1000);
        return parseValue(text);
    }
}
