package com.jambonbeurre78.automation.iec;

/** IEC 61131-3 durations as NX Studio shows and reads them (TIA Portal style), in game ticks of 50 ms. */
public final class IecTime {
    private IecTime() {}

    /** A duration the TIA way: T#5s, T#1m30s, T#250ms (ticks of 50 ms). */
    public static String format(int ticks) {
        long ms = ticks * 50L;
        if (ms == 0) return "T#0s";
        StringBuilder sb = new StringBuilder("T#");
        long h = ms / 3_600_000, m = ms / 60_000 % 60, sec = ms / 1000 % 60, rest = ms % 1000;
        if (h > 0) sb.append(h).append('h');
        if (m > 0) sb.append(m).append('m');
        if (sec > 0) sb.append(sec).append('s');
        if (rest > 0) sb.append(rest).append("ms");
        return sb.toString();
    }

    /** Ticks from T#1m30s, T#500ms, 5s, 2.5 (seconds), or -1 when it is not a duration. */
    public static int parse(String text) {
        String t = text.trim().toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        if (t.startsWith("t#")) t = t.substring(2);
        else if (t.startsWith("time#")) t = t.substring(5);
        if (t.isEmpty()) return -1;
        try {
            if (t.matches("[0-9]+(\\.[0-9]+)?")) return (int) Math.round(Double.parseDouble(t) * 20);
            var m = java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]+)?)(ms|h|m|s)").matcher(t);
            double ms = 0;
            int end = 0;
            while (m.find()) {
                if (m.start() != end) return -1;
                double v = Double.parseDouble(m.group(1));
                ms += switch (m.group(2)) {
                    case "h" -> v * 3_600_000;
                    case "m" -> v * 60_000;
                    case "s" -> v * 1000;
                    default -> v;
                };
                end = m.end();
            }
            return end == t.length() && end > 0 ? (int) Math.round(ms / 50) : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
