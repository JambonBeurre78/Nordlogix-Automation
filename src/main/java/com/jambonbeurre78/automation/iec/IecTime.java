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

    // ---- IEC 61131-3 values of the ST language: TIME in ms, LTIME in ns, DATE / DT in ms since 1970-01-01, TOD in ms since midnight

    public static final long DAY_MS = 86_400_000L;

    /** T#1d2h3m4s5ms (a negative duration: T#-5s). */
    public static String formatMs(long ms) {
        if (ms == 0) return "T#0ms";
        StringBuilder sb = new StringBuilder(ms < 0 ? "T#-" : "T#");
        long a = Math.abs(ms);
        long d = a / DAY_MS, h = a / 3_600_000 % 24, m = a / 60_000 % 60, s = a / 1000 % 60, r = a % 1000;
        if (d > 0) sb.append(d).append('d');
        if (h > 0) sb.append(h).append('h');
        if (m > 0) sb.append(m).append('m');
        if (s > 0) sb.append(s).append('s');
        if (r > 0) sb.append(r).append("ms");
        return sb.toString();
    }

    /** LT#1s500ms10us5ns. */
    public static String formatNs(long ns) {
        if (ns == 0) return "LT#0ns";
        StringBuilder sb = new StringBuilder(ns < 0 ? "LT#-" : "LT#");
        long a = ns == Long.MIN_VALUE ? Long.MAX_VALUE : Math.abs(ns);
        long[] div = {86_400_000_000_000L, 3_600_000_000_000L, 60_000_000_000L, 1_000_000_000L, 1_000_000L, 1_000L, 1L};
        String[] unit = {"d", "h", "m", "s", "ms", "us", "ns"};
        long[] mod = {Long.MAX_VALUE, 24, 60, 60, 1000, 1000, 1000};
        for (int i = 0; i < div.length; i++) {
            long v = a / div[i] % mod[i];
            if (v > 0) sb.append(v).append(unit[i]);
        }
        return sb.toString();
    }

    public static String formatDate(long ms) { return "D#" + java.time.LocalDate.ofEpochDay(Math.floorDiv(ms, DAY_MS)); }

    public static String formatTod(long ms) {
        long t = Math.floorMod(ms, DAY_MS);
        String f = String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", t / 3_600_000, t / 60_000 % 60, t / 1000 % 60);
        return "TOD#" + f + (t % 1000 != 0 ? String.format(java.util.Locale.ROOT, ".%03d", t % 1000) : "");
    }

    public static String formatDt(long ms) {
        return "DT#" + java.time.LocalDate.ofEpochDay(Math.floorDiv(ms, DAY_MS)) + "-" + formatTod(Math.floorMod(ms, DAY_MS)).substring(4);
    }

    /** Day of the week of a DATE / DT value, 0 = Sunday ... 6 = Saturday (like DAY_OF_WEEK of the standard). */
    public static int dayOfWeek(long ms) { return (int) Math.floorMod(Math.floorDiv(ms, DAY_MS) + 4, 7L); }

    /** Date of a calendar day in ms since 1970, or Long.MIN_VALUE when the day does not exist. */
    public static long dateMs(int y, int mo, int d) {
        try {
            return java.time.LocalDate.of(y, mo, d).toEpochDay() * DAY_MS;
        } catch (java.time.DateTimeException e) {
            return Long.MIN_VALUE;
        }
    }

    /** Time of day from h:m:s(.fraction), or -1 when it is not a time of day. */
    public static long todMs(String t) {
        var m = java.util.regex.Pattern.compile("(\\d{1,2}):(\\d{1,2})(?::(\\d{1,2})(?:\\.(\\d{1,3})\\d*)?)?").matcher(t);
        if (!m.matches()) return -1;
        int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2)), s = m.group(3) == null ? 0 : Integer.parseInt(m.group(3));
        int ms = m.group(4) == null ? 0 : Integer.parseInt((m.group(4) + "00").substring(0, 3));
        if (h > 23 || mi > 59 || s > 59) return -1;
        return h * 3_600_000L + mi * 60_000L + s * 1000L + ms;
    }

    /** Milliseconds of a duration text (T#1m30s, 500ms, 2.5s), Long.MIN_VALUE when it is none. */
    public static long parseMs(String text) {
        String t = text.trim().toLowerCase(java.util.Locale.ROOT).replace(" ", "");
        if (t.startsWith("t#")) t = t.substring(2);
        else if (t.startsWith("time#")) t = t.substring(5);
        boolean neg = t.startsWith("-");
        if (neg) t = t.substring(1);
        if (t.isEmpty()) return Long.MIN_VALUE;
        var m = java.util.regex.Pattern.compile("([0-9]+(?:\\.[0-9]+)?)(ms|d|h|m|s)").matcher(t);
        double ms = 0;
        int end = 0;
        while (m.find()) {
            if (m.start() != end) return Long.MIN_VALUE;
            double v = Double.parseDouble(m.group(1));
            ms += switch (m.group(2)) {
                case "d" -> v * DAY_MS;
                case "h" -> v * 3_600_000;
                case "m" -> v * 60_000;
                case "s" -> v * 1000;
                default -> v;
            };
            end = m.end();
        }
        return end == t.length() && end > 0 ? Math.round(neg ? -ms : ms) : Long.MIN_VALUE;
    }
}
