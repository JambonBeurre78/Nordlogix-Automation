package com.jambonbeurre78.automation;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The mod's shared logger, and warn-once for failures that would otherwise repeat every tick (compat by reflection). */
public final class Log {
    private Log() {}

    public static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** Logs the warning the first time `key` is seen, never again. Returns true when it logged. */
    public static boolean warnOnce(String key, String message, Throwable cause) {
        if (!WARNED.add(key)) return false;
        if (cause == null) LOGGER.warn("[mcautomation] {}", message);
        else LOGGER.warn("[mcautomation] {} ({})", message, cause.toString());
        return true;
    }

    /** For tests: forget what was warned. */
    static void reset() {
        WARNED.clear();
    }
}
