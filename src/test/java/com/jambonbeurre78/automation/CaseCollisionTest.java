package com.jambonbeurre78.automation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Windows / macOS file systems are case-insensitive: two types or files differing only by case overwrite each other in the jar. */
class CaseCollisionTest {
    private static final Pattern TYPE = Pattern.compile("\\b(?:class|interface|enum|record)\\s+([A-Za-z_][A-Za-z0-9_]*)");

    private static Path root() {
        Path p = Paths.get("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("src/main/java"))) p = p.getParent();
        return p == null ? Paths.get("").toAbsolutePath() : p;
    }

    private static void collide(Path root, Map<String, String> seen, java.util.List<String> bad, boolean dirsToo) throws IOException {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> s = Files.walk(root)) {
            s.filter(p -> dirsToo || Files.isRegularFile(p)).forEach(p -> {
                String rel = root.relativize(p).toString().replace('\\', '/');
                String prev = seen.putIfAbsent(rel.toLowerCase(Locale.ROOT), rel);
                if (prev != null && !prev.equals(rel)) bad.add(prev + " / " + rel);
            });
        }
    }

    @Test
    void noFileNamesDifferOnlyByCase() throws IOException {
        java.util.List<String> bad = new java.util.ArrayList<>();
        for (String r : new String[]{"src/main/java", "src/main/resources", "build/classes/java/main"})
            collide(root().resolve(r), new HashMap<>(), bad, true);
        assertTrue(bad.isEmpty(), "case-only file collisions: " + bad);
    }

    @Test
    void noTypesInOneSourceFileDifferOnlyByCase() throws IOException {
        java.util.List<String> bad = new java.util.ArrayList<>();
        Path root = root().resolve("src/main/java");
        try (Stream<Path> s = Files.walk(root)) {
            for (Path p : (Iterable<Path>) s.filter(f -> f.toString().endsWith(".java"))::iterator) {
                Map<String, String> seen = new HashMap<>();
                Matcher m = TYPE.matcher(Files.readString(p));
                Set<String> same = new HashSet<>();
                while (m.find()) {
                    String n = m.group(1);
                    if (!same.add(n)) continue;
                    String prev = seen.putIfAbsent(n.toLowerCase(Locale.ROOT), n);
                    if (prev != null && !prev.equals(n)) bad.add(p.getFileName() + ": " + prev + " / " + n);
                }
            }
        }
        assertTrue(bad.isEmpty(), "case-only type collisions: " + bad);
    }
}
