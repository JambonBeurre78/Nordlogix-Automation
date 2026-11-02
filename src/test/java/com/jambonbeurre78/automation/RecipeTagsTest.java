package com.jambonbeurre78.automation;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Total unification: the recipes take the common c: tag of a material, never the plain vanilla item; and no two recipes make the same item (Almost Unified keeps one). */
class RecipeTagsTest {
    private static Path dir() throws Exception {
        return Path.of(RecipeTagsTest.class.getResource("/data/mcautomation/recipe").toURI());
    }

    /** Plain items that have a common tag (NeoForge c: tags, filled by vanilla and by the materials mods). */
    private static final Map<String, String> TAGGED = Map.ofEntries(
            Map.entry("minecraft:iron_ingot", "c:ingots/iron"), Map.entry("minecraft:copper_ingot", "c:ingots/copper"),
            Map.entry("minecraft:gold_ingot", "c:ingots/gold"), Map.entry("minecraft:redstone", "c:dusts/redstone"),
            Map.entry("minecraft:quartz", "c:gems/quartz"), Map.entry("minecraft:glass_pane", "c:glass_panes"),
            Map.entry("minecraft:glowstone_dust", "c:dusts/glowstone"), Map.entry("minecraft:iron_block", "c:storage_blocks/iron"),
            Map.entry("minecraft:copper_block", "c:storage_blocks/copper"), Map.entry("ae2:fluix_crystal", "c:gems/fluix"),
            Map.entry("minecraft:glass", "c:glass_blocks"), Map.entry("minecraft:bucket", "c:buckets/empty"),
            Map.entry("minecraft:stone", "c:stones"), Map.entry("minecraft:lapis_lazuli", "c:gems/lapis"),
            Map.entry("minecraft:diamond", "c:gems/diamond"), Map.entry("minecraft:emerald", "c:gems/emerald"),
            Map.entry("minecraft:netherite_ingot", "c:ingots/netherite"), Map.entry("minecraft:iron_nugget", "c:nuggets/iron"),
            Map.entry("minecraft:gold_nugget", "c:nuggets/gold"), Map.entry("minecraft:redstone_block", "c:storage_blocks/redstone"));

    private static List<Path> recipes() throws Exception {
        try (Stream<Path> s = Files.list(dir())) { return s.filter(p -> p.toString().endsWith(".json")).sorted().toList(); }
    }

    private static void items(JsonElement e, List<String> out) {
        if (e.isJsonArray()) e.getAsJsonArray().forEach(x -> items(x, out));
        else if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("item")) out.add(o.get("item").getAsString());
            else o.entrySet().forEach(x -> items(x.getValue(), out));
        }
    }

    @Test
    void noPlainItemWhereACommonTagExists() throws Exception {
        List<String> bad = new ArrayList<>();
        for (Path p : recipes()) {
            JsonObject r = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            List<String> used = new ArrayList<>();
            for (String k : List.of("key", "ingredients", "ingredient")) if (r.has(k)) items(r.get(k), used);
            for (String it : used) if (TAGGED.containsKey(it)) bad.add(p.getFileName() + ": " + it + " -> #" + TAGGED.get(it));
        }
        assertTrue(bad.isEmpty(), "use the common tag: " + bad);
    }

    @Test
    void oneRecipePerResult() throws Exception {
        Set<String> seen = new HashSet<>();
        int n = 0;
        for (Path p : recipes()) {
            JsonObject r = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
            String id = r.getAsJsonObject("result").get("id").getAsString();
            assertTrue(seen.add(id), "two recipes for " + id);
            n++;
        }
        assertEquals(n, seen.size());
    }
}
