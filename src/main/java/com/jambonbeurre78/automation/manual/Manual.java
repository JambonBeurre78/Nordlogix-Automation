package com.jambonbeurre78.automation.manual;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The chapters of the Nordlogix manual, read from assets/mcautomation/manual/chapters.json. Texts are lang keys
 * ({@code manual.mcautomation.<id>.title} and {@code .body}); a chapter with an example has a Structured Text file {@code <id>.st}.
 */
public final class Manual {
    public record Chapter(String id, boolean example) {
        public String titleKey() { return "manual.mcautomation." + id + ".title"; }
        public String bodyKey() { return "manual.mcautomation." + id + ".body"; }
    }

    public static final String DIR = "/assets/mcautomation/manual/";
    public static final List<Chapter> CHAPTERS = new ArrayList<>();

    static {
        try (var in = Manual.class.getResourceAsStream(DIR + "chapters.json")) {
            if (in != null) {
                JsonArray a = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
                for (JsonElement e : a) {
                    var o = e.getAsJsonObject();
                    CHAPTERS.add(new Chapter(o.get("id").getAsString(), o.get("example").getAsBoolean()));
                }
            }
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("chapters.json", ex);
        }
    }

    private Manual() {}

    /** The example program of a chapter, or null. */
    public static String example(String id) {
        try (var in = Manual.class.getResourceAsStream(DIR + id + ".st")) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }
}
