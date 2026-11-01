package com.jambonbeurre78.automation.iec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The boxes of the ladder / FBD editors: every standard function block and function of the Structured Text library with its
 * named, typed pins, plus the function blocks and functions the program defines itself. A box is stored as Structured Text
 * (see {@link BoxCall}), so a network of LAD or FBD runs exactly the code an ST program would.
 */
public final class BlockCatalog {
    private BlockCatalog() {}

    /** FB: a function block with an instance (outputs read after the call); FUNC: a function with one result; COND: a BOOL function used as the condition of a network. */
    public enum Kind { FB, FUNC, COND }

    /** A pin: out pins of a function block are bound to a target (Q => target), the result of a function is the pin OUT. */
    public record Pin(String name, String type, boolean out, String def) {}

    public record Entry(String name, String category, Kind kind, List<Pin> pins, boolean variadic, String doc, boolean user) {
        public List<Pin> inputs() {
            List<Pin> l = new ArrayList<>();
            for (Pin p : pins) if (!p.out) l.add(p);
            return l;
        }

        public List<Pin> outputs() {
            List<Pin> l = new ArrayList<>();
            for (Pin p : pins) if (p.out) l.add(p);
            return l;
        }

        public Pin pin(String n) {
            for (Pin p : pins) if (p.name.equalsIgnoreCase(n)) return p;
            return null;
        }
    }

    public static final List<String> CATEGORIES = List.of("bits", "timers", "counters", "compare", "math", "move", "convert", "scale", "control",
            "motion", "strings", "time", "user");

    private static final List<Entry> ALL = new ArrayList<>();
    /** Functions whose arguments cannot be named in a call (the extra inputs of a MUX are numbered by their place). */
    private static final java.util.Set<String> POSITIONAL = new java.util.HashSet<>();
    private static final Map<String, Entry> BY_NAME = new LinkedHashMap<>();

    private static void add(Entry e) {
        ALL.add(e);
        BY_NAME.put(e.name.toUpperCase(Locale.ROOT), e);
    }

    /** Recommended start values of the inputs of the standard blocks (what a new box shows). */
    private static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry("TON.PT", "T#2s"), Map.entry("TOF.PT", "T#2s"), Map.entry("TP.PT", "T#1s"),
            Map.entry("BLINK.TIMEHIGH", "T#500ms"), Map.entry("BLINK.TIMELOW", "T#500ms"),
            Map.entry("PID.KP", "1.0"), Map.entry("PID.TI", "10.0"), Map.entry("PID.TD", "0.0"), Map.entry("PID.MIN", "0.0"), Map.entry("PID.MAX", "100.0"),
            Map.entry("DRIVE_CTRL.STATUS", "%IW8"), Map.entry("DRIVE_CTRL.CTRL", "%QW8"),
            Map.entry("ROBOT_CTRL.STATUS", "%IW8"), Map.entry("ROBOT_CTRL.STEPW", "%IW9"), Map.entry("ROBOT_CTRL.CTRL", "%QW8"),
            Map.entry("ROBOT_START.CTRL_IN", "0"), Map.entry("ROBOT_HOME.CTRL_IN", "0"), Map.entry("ROBOT_FAULT_RESET.CTRL_IN", "0"), Map.entry("ROBOT_START.PROGRAM", "0"),
            Map.entry("ROBOT_DONE.STATUS", "%IW8"),
            Map.entry("HSC_CTRL.STATUS", "%IW8"), Map.entry("HSC_CTRL.COUNT", "%ID10"), Map.entry("HSC_CTRL.CTRL", "%QW8"),
            Map.entry("MC_POWER.STATUS", "%IW8"), Map.entry("MC_POWER.CTRL_IN", "0"), Map.entry("MC_RESET.STATUS", "%IW8"), Map.entry("MC_RESET.CTRL_IN", "0"),
            Map.entry("MC_STATUS.STATUS", "%IW8"));

    private static final Map<String, String> CATEGORY = new java.util.HashMap<>();
    private static final Map<String, String> DOC = new java.util.HashMap<>();

    static {
        for (String s : new String[] {"TON", "TOF", "TP"}) CATEGORY.put(s, "timers");
        for (String s : new String[] {"R_TRIG", "F_TRIG", "SR", "RS"}) CATEGORY.put(s, "bits");
        for (String s : new String[] {"PID", "BLINK"}) CATEGORY.put(s, "control");
        for (String s : new String[] {"DRIVE_CTRL", "ROBOT_CTRL", "ROBOT_START", "ROBOT_HOME", "ROBOT_FAULT_RESET", "ROBOT_DONE", "HSC_CTRL", "MC_POWER", "MC_RESET",
                "MC_MOVEABSOLUTE", "MC_MOVERELATIVE", "MC_MOVEVELOCITY", "MC_HOME", "MC_STOP", "MC_STATUS"}) CATEGORY.put(s, "motion");
        DOC.put("TON", "On-delay timer: Q goes TRUE PT after IN rose, ET counts the time.");
        DOC.put("TOF", "Off-delay timer: Q stays TRUE for PT after IN fell.");
        DOC.put("TP", "Pulse timer: a rising IN gives a pulse of PT on Q.");
        DOC.put("CTU", "Up counter: counts the rising edges of CU, R clears, Q when CV >= PV.");
        DOC.put("CTD", "Down counter: counts the rising edges of CD down, LD loads PV, Q when CV <= 0.");
        DOC.put("CTUD", "Up / down counter: QU when CV >= PV, QD when CV <= 0.");
        DOC.put("R_TRIG", "Rising edge: Q is TRUE for one scan when CLK goes up.");
        DOC.put("F_TRIG", "Falling edge: Q is TRUE for one scan when CLK goes down.");
        DOC.put("SR", "Set-dominant bistable (latch): S1 sets, R resets, set wins.");
        DOC.put("RS", "Reset-dominant bistable (latch): S sets, R1 resets, reset wins.");
        DOC.put("PID", "PID controller: OUT from SP - PV, limited to MIN..MAX, MAN for manual, REVERSE for a falling action.");
        DOC.put("BLINK", "Blinker: OUT pulses TIMEHIGH on, TIMELOW off while ENABLE.");
        DOC.put("DRIVE_CTRL", "Control word and status word of a VF-2 drive on the network card (see DRIVES.md).");
        DOC.put("ROBOT_CTRL", "Control word and status words of an RA-6 robot on the network card (see ROBOTS.md).");
        DOC.put("ROBOT_START", "Robot: START runs program PROGRAM (0-3); adds its bits to the control word CTRL_IN. A start goes through HOME first.");
        DOC.put("ROBOT_HOME", "Robot: HOME (rising edge) sends the arm to its HOME position and sets the program back to step 1; adds its bit to CTRL_IN.");
        DOC.put("ROBOT_FAULT_RESET", "Robot: RESET clears a fault (the failed step is tried again after the next start); adds its bit to CTRL_IN.");
        DOC.put("HSC_CTRL", "High speed counter channel on the HSC card: ENABLE, RESET, PRESET (rising edge loads the value written to the set point word), INVERT; decodes STATUS and COUNT (see SENSORS.md).");
        DOC.put("MC_POWER", "Servo: ENABLE powers the position loop; STATUS_ON when powered and not faulted. Adds its bit to CTRL_IN (see SERVO.md).");
        DOC.put("MC_RESET", "Servo: EXECUTE clears a fault; adds its bit to CTRL_IN.");
        DOC.put("MC_MOVEABSOLUTE", "Servo: a rising EXECUTE moves to POSITION (units, e.g. degrees); OVERRIDE limits the speed in %; DONE at standstill in the window.");
        DOC.put("MC_MOVERELATIVE", "Servo: a rising EXECUTE moves DISTANCE units from where the shaft is.");
        DOC.put("MC_MOVEVELOCITY", "Servo: a rising EXECUTE runs at VELOCITY rpm (negative = backwards) until another command; DONE when the speed is reached.");
        DOC.put("MC_HOME", "Servo: a rising EXECUTE starts homing on the home input (or sets the position to the home offset when the servo has none).");
        DOC.put("MC_STOP", "Servo: a rising EXECUTE stops the shaft and holds the position.");
        DOC.put("MC_STATUS", "Servo: decodes the status word: READY, BUSY, DONE, ERROR with ERROR_ID, HOMED, STANDSTILL, HOMING, POWER.");
        DOC.put("ROBOT_DONE", "Robot: decodes the status word: DONE (program at its end), READY, FAULT with FAULT_CODE, HOMED (arm at HOME).");
        for (Std.Def d : Std.ALL) {
            String cat = CATEGORY.get(d.name());
            if (cat == null) cat = d.name().startsWith("CT") ? "counters" : "bits";
            List<Pin> pins = new ArrayList<>();
            for (int i = 0; i < d.in().length; i++) {
                String key = d.name() + "." + d.in()[i];
                String def = DEFAULTS.get(key);
                if (def == null) {
                    // counters count to 10 unless told otherwise; the rest start unconnected
                    def = d.in()[i].equals("PV") ? "10" : "";
                }
                pins.add(new Pin(d.in()[i], d.inT()[i].name, false, def));
            }
            for (int i = 0; i < d.out().length; i++) pins.add(new Pin(d.out()[i], d.outT()[i].name, true, DEFAULTS.getOrDefault(d.name() + "." + d.out()[i], "")));
            String base = d.name().replaceAll("_(DINT|LINT|UDINT|ULINT)$", "");
            add(new Entry(d.name(), cat, Kind.FB, pins, false, DOC.getOrDefault(d.name(), DOC.getOrDefault(base, "")), false));
        }
        // ---- functions: category, name, result type, doc, then the inputs "NAME:TYPE"
        for (String c : new String[] {"GT", "GE", "EQ", "LE", "LT"})
            cond(c, "IN1:REAL", "IN2:REAL");
        cond("NE", "IN1:REAL", "IN2:REAL");
        func("math", "ADD", "REAL", "Sum of the inputs.", true, "IN1:REAL", "IN2:REAL");
        func("math", "SUB", "REAL", "IN1 - IN2.", false, "IN1:REAL", "IN2:REAL");
        func("math", "MUL", "REAL", "Product of the inputs.", true, "IN1:REAL", "IN2:REAL");
        func("math", "DIV", "REAL", "IN1 / IN2 (a division by zero faults the CPU for integers).", false, "IN1:REAL", "IN2:REAL");
        func("math", "MOD", "INT", "Remainder of IN1 / IN2.", false, "IN1:INT", "IN2:INT");
        func("math", "ABS", "REAL", "Absolute value.", false, "IN:REAL");
        func("math", "SQRT", "REAL", "Square root.", false, "IN:REAL");
        func("math", "EXPT", "REAL", "IN1 to the power IN2.", false, "IN1:REAL", "IN2:REAL");
        func("math", "LN", "REAL", "Natural logarithm.", false, "IN:REAL");
        func("math", "LOG", "REAL", "Base 10 logarithm.", false, "IN:REAL");
        func("math", "EXP", "REAL", "e to the power IN.", false, "IN:REAL");
        func("math", "SIN", "REAL", "Sine (radians).", false, "IN:REAL");
        func("math", "COS", "REAL", "Cosine (radians).", false, "IN:REAL");
        func("math", "TAN", "REAL", "Tangent (radians).", false, "IN:REAL");
        func("math", "ASIN", "REAL", "Arc sine.", false, "IN:REAL");
        func("math", "ACOS", "REAL", "Arc cosine.", false, "IN:REAL");
        func("math", "ATAN", "REAL", "Arc tangent.", false, "IN:REAL");
        func("math", "ATAN2", "REAL", "Arc tangent of Y / X.", false, "Y:REAL", "X:REAL");
        func("math", "MIN", "REAL", "Smallest of the inputs.", true, "IN1:REAL", "IN2:REAL");
        func("math", "MAX", "REAL", "Largest of the inputs.", true, "IN1:REAL", "IN2:REAL");
        func("math", "TRUNC", "DINT", "Real to integer, towards zero.", false, "IN:REAL");
        func("math", "FLOOR", "DINT", "Real to integer, rounded down.", false, "IN:REAL");
        func("math", "CEIL", "DINT", "Real to integer, rounded up.", false, "IN:REAL");
        func("math", "ROUND", "DINT", "Real to integer, to the nearest.", false, "IN:REAL");
        func("move", "MOVE", "REAL", "Copies IN to the target.", false, "IN:REAL");
        func("move", "LIMIT", "REAL", "IN limited to MN..MX.", false, "MN:REAL", "IN:REAL", "MX:REAL");
        func("move", "SEL", "REAL", "IN0 when G is FALSE, IN1 when TRUE.", false, "G:BOOL", "IN0:REAL", "IN1:REAL");
        func("move", "MUX", "REAL", "The input number K (0, 1, 2 ...).", true, "K:INT", "IN0:REAL", "IN1:REAL");
        POSITIONAL.add("MUX");
        func("bits", "AND", "WORD", "Bitwise AND (also on BOOL).", true, "IN1:WORD", "IN2:WORD");
        func("bits", "OR", "WORD", "Bitwise OR (also on BOOL).", true, "IN1:WORD", "IN2:WORD");
        func("bits", "XOR", "WORD", "Bitwise exclusive OR (also on BOOL).", true, "IN1:WORD", "IN2:WORD");
        func("bits", "SHL", "WORD", "Shift IN left by N bits.", false, "IN:WORD", "N:INT");
        func("bits", "SHR", "WORD", "Shift IN right by N bits.", false, "IN:WORD", "N:INT");
        func("bits", "ROL", "WORD", "Rotate IN left by N bits.", false, "IN:WORD", "N:INT");
        func("bits", "ROR", "WORD", "Rotate IN right by N bits.", false, "IN:WORD", "N:INT");
        func("scale", "NORM_X", "REAL", "VALUE between MIN and MAX as 0.0 .. 1.0.", false, "MIN:REAL", "VALUE:REAL", "MAX:REAL");
        func("scale", "SCALE_X", "REAL", "0.0 .. 1.0 (VALUE) as MIN .. MAX.", false, "MIN:REAL", "VALUE:REAL", "MAX:REAL");
        func("scale", "SCALE", "REAL", "Integer IN (raw analog value) to HI_LIM .. LO_LIM.", false, "IN:INT", "HI_LIM:REAL", "LO_LIM:REAL", "BIPOLAR:BOOL");
        func("scale", "UNSCALE", "INT", "A real IN between LO_LIM and HI_LIM back to the raw integer.", false, "IN:REAL", "HI_LIM:REAL", "LO_LIM:REAL", "BIPOLAR:BOOL");
        for (String[] c : new String[][] {{"INT", "REAL"}, {"REAL", "INT"}, {"DINT", "REAL"}, {"REAL", "DINT"}, {"BOOL", "INT"}, {"INT", "BOOL"}, {"BOOL", "REAL"},
                {"INT", "DINT"}, {"DINT", "INT"}, {"WORD", "INT"}, {"INT", "WORD"}, {"TIME", "DINT"}, {"DINT", "TIME"}, {"INT", "STRING"}, {"REAL", "STRING"},
                {"STRING", "INT"}, {"STRING", "REAL"}, {"BYTE", "INT"}, {"INT", "BYTE"}})
            func("convert", c[0] + "_TO_" + c[1], c[1], "Converts a " + c[0] + " to a " + c[1] + ".", false, "IN:" + c[0]);
        func("strings", "LEN", "INT", "Length of a string.", false, "IN:STRING");
        func("strings", "LEFT", "STRING", "The L first characters.", false, "IN:STRING", "L:INT");
        func("strings", "RIGHT", "STRING", "The L last characters.", false, "IN:STRING", "L:INT");
        func("strings", "MID", "STRING", "L characters from position P.", false, "IN:STRING", "L:INT", "P:INT");
        func("strings", "CONCAT", "STRING", "The strings one after the other.", true, "IN1:STRING", "IN2:STRING");
        func("strings", "INSERT", "STRING", "IN2 inserted in IN1 after position P.", false, "IN1:STRING", "IN2:STRING", "P:INT");
        func("strings", "DELETE", "STRING", "L characters removed from position P.", false, "IN:STRING", "L:INT", "P:INT");
        func("strings", "REPLACE", "STRING", "L characters of IN1 from P replaced by IN2.", false, "IN1:STRING", "IN2:STRING", "L:INT", "P:INT");
        func("strings", "FIND", "INT", "Position of IN2 in IN1 (0: not found).", false, "IN1:STRING", "IN2:STRING");
        func("strings", "UPPER", "STRING", "Upper case.", false, "IN:STRING");
        func("strings", "LOWER", "STRING", "Lower case.", false, "IN:STRING");
        func("time", "ADD_TIME", "TIME", "IN1 + IN2.", false, "IN1:TIME", "IN2:TIME");
        func("time", "SUB_TIME", "TIME", "IN1 - IN2.", false, "IN1:TIME", "IN2:TIME");
        func("time", "GAME_TOD", "TOD", "Time of day of the Minecraft world.", false);
        func("time", "GAME_DAY", "DINT", "Day number of the Minecraft world.", false);
        func("time", "DT_NOW", "DT", "Real date and time (UTC).", false);
        func("time", "SCAN_TIME", "TIME", "Duration of a scan.", false);
        func("time", "FIRST_SCAN", "BOOL", "TRUE during the first scan after a start.", false);
    }

    private static void cond(String name, String... ins) {
        List<Pin> pins = new ArrayList<>();
        for (String s : ins) pins.add(new Pin(s.substring(0, s.indexOf(':')), s.substring(s.indexOf(':') + 1), false, ""));
        pins.add(new Pin("OUT", "BOOL", true, ""));
        String doc = switch (name) {
            case "GT" -> "TRUE when IN1 > IN2.";
            case "GE" -> "TRUE when IN1 >= IN2.";
            case "EQ" -> "TRUE when IN1 = IN2.";
            case "LE" -> "TRUE when IN1 <= IN2.";
            case "LT" -> "TRUE when IN1 < IN2.";
            default -> "TRUE when IN1 <> IN2.";
        };
        add(new Entry(name, "compare", Kind.COND, pins, !name.equals("NE"), doc, false));
    }

    private static void func(String cat, String name, String result, String doc, boolean variadic, String... ins) {
        List<Pin> pins = new ArrayList<>();
        for (String s : ins) pins.add(new Pin(s.substring(0, s.indexOf(':')), s.substring(s.indexOf(':') + 1), false, ""));
        pins.add(new Pin("OUT", result, true, ""));
        add(new Entry(name, cat, Kind.FUNC, pins, variadic, doc, false));
    }

    // ------------------------------------------------------------------ queries

    public static boolean positional(String name) {
        return POSITIONAL.contains(name.toUpperCase(Locale.ROOT));
    }

    /** The standard boxes, in menu order. */
    public static List<Entry> standard() {
        return ALL;
    }

    public static Entry find(String name) {
        return BY_NAME.get(name.toUpperCase(Locale.ROOT));
    }

    /** The standard boxes of one category. */
    public static List<Entry> inCategory(String category) {
        List<Entry> l = new ArrayList<>();
        for (Entry e : ALL) if (e.category.equals(category)) l.add(e);
        return l;
    }

    /** Boxes whose name, category or description contains every word of the query (names starting with it first). */
    public static List<Entry> search(String query, List<Entry> pool) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Entry> first = new ArrayList<>(), later = new ArrayList<>();
        for (Entry e : pool) {
            String n = e.name.toLowerCase(Locale.ROOT);
            if (q.isEmpty() || n.startsWith(q)) first.add(e);
            else {
                String hay = n + " " + e.category + " " + e.doc.toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String w : q.split("\\s+")) all &= hay.contains(w);
                if (all) later.add(e);
            }
        }
        first.addAll(later);
        return first;
    }

    // ------------------------------------------------------------------ the program's own blocks

    private static final Pattern POU = Pattern.compile("(?is)\\bFUNCTION(_BLOCK)?\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*(?::\\s*([A-Za-z_][A-Za-z0-9_]*(?:\\[\\d+\\])?))?\\s*(.*?)\\bEND_FUNCTION(?:_BLOCK)?\\b");
    private static final Pattern SECTION = Pattern.compile("(?is)\\b(VAR_INPUT|VAR_OUTPUT|VAR_IN_OUT)\\b(.*?)\\bEND_VAR\\b");
    private static final Pattern DECL = Pattern.compile("(?is)\\s*([A-Za-z_][A-Za-z0-9_]*(?:\\s*,\\s*[A-Za-z_][A-Za-z0-9_]*)*)\\s*:\\s*([^:;=]+?)\\s*(?::=[^;]*)?;");

    /** The function blocks and functions defined in the sources (the Structured Text blocks of the program), with their pins. */
    public static List<Entry> user(List<String> sources) {
        List<Entry> out = new ArrayList<>();
        for (String src : sources) {
            String text = src.replaceAll("(?s)\\(\\*.*?\\*\\)", " ").replaceAll("//[^\n]*", " ");
            Matcher m = POU.matcher(text);
            while (m.find()) {
                boolean fb = m.group(1) != null;
                List<Pin> pins = new ArrayList<>();
                Matcher s = SECTION.matcher(m.group(4));
                while (s.find()) {
                    boolean isOut = s.group(1).equalsIgnoreCase("VAR_OUTPUT");
                    Matcher d = DECL.matcher(s.group(2));
                    while (d.find()) {
                        String type = d.group(2).trim().toUpperCase(Locale.ROOT);
                        for (String n : d.group(1).split("\\s*,\\s*")) pins.add(new Pin(n.trim(), type, isOut, ""));
                    }
                }
                if (!fb) pins.add(new Pin("OUT", m.group(3) == null ? "REAL" : m.group(3).toUpperCase(Locale.ROOT), true, ""));
                out.add(new Entry(m.group(2), "user", fb ? Kind.FB : Kind.FUNC, pins, false, fb ? "Function block of this program." : "Function of this program.", true));
            }
        }
        return out;
    }

    /** Name of the extra input of a variadic box (IN3 after IN1, IN2), given the names it already has. */
    public static String nextInput(List<String> names) {
        String last = names.isEmpty() ? "IN0" : names.get(names.size() - 1);
        Matcher m = Pattern.compile("^(.*?)(\\d+)$").matcher(last);
        return m.matches() ? m.group(1) + (Integer.parseInt(m.group(2)) + 1) : last + "1";
    }

    /** A sample value of a type (for tests and for the first value of a pin that has no recommended one). */
    public static String sample(String type) {
        return switch (type.toUpperCase(Locale.ROOT)) {
            case "BOOL" -> "FALSE";
            case "TIME" -> "T#1s";
            case "STRING" -> "'a'";
            case "REAL", "LREAL" -> "1.0";
            case "WORD", "BYTE", "DWORD" -> type.toUpperCase(Locale.ROOT) + "#1";
            case "TOD" -> "TOD#12:00:00";
            case "DT" -> "DT#2024-03-15-12:30:15";
            default -> "1";
        };
    }
}
