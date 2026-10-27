package com.jambonbeurre78.automation.robot;

import java.util.function.Predicate;

/** The item filter of a pick step: empty = anything, "#namespace:tag", "namespace:item", "item" (minecraft) or "namespace:*". */
public final class ItemFilter {
    private ItemFilter() {}

    /** Matches an item given by its id and a tag test (tag id without the #). */
    public static boolean matches(String filter, String itemId, Predicate<String> hasTag) {
        if (filter == null) return true;
        String f = filter.trim().toLowerCase(java.util.Locale.ROOT);
        if (f.isEmpty() || f.equals("*")) return true;
        if (f.startsWith("#")) return hasTag.test(f.substring(1).contains(":") ? f.substring(1) : "minecraft:" + f.substring(1));
        if (f.endsWith(":*")) return itemId.startsWith(f.substring(0, f.length() - 1));
        return itemId.equals(f.contains(":") ? f : "minecraft:" + f);
    }
}
