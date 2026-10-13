package com.jambonbeurre78.automation.station;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import javax.annotation.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The folder of a laptop in the world save: mcautomation/laptops/&lt;id&gt;/ with project.json (the project, read and
 * written), errors.txt (result of the last reload), status.json (live state of the connected controller) and README.md
 * (the file format, for people and AI assistants). Plain files: an AI coding assistant can write the program there.
 */
public final class ProjectFiles {
    private ProjectFiles() {}

    public static final int MAX_BYTES = 256 * 1024;

    public static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("mcautomation");
    }

    public static Path folder(MinecraftServer server, int id) {
        return root(server).resolve("laptops").resolve(String.valueOf(id));
    }

    /** The folder relative to the world save, for display. */
    public static String shown(int id) {
        return "<world>/mcautomation/laptops/" + id + "/";
    }

    public static void ensure(Path dir) throws IOException {
        Files.createDirectories(dir);
        copyResource("README.md", dir.resolve("README.md"));
        copyResource("plc_bridge.lua", dir.resolve("plc_bridge.lua"));
    }

    /** Writes a bundled file into a folder when it is missing or outdated. */
    public static void copyResource(String name, Path target) throws IOException {
        String doc = resource(name);
        if (doc != null && (!Files.exists(target) || !Files.readString(target).equals(doc)))
            Files.writeString(target, doc, StandardCharsets.UTF_8);
    }

    @Nullable
    public static String resource(String name) {
        try (InputStream in = ProjectFiles.class.getResourceAsStream("/mcautomation_ai/" + name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** Writes through a temporary file, so a reader never sees half a file. */
    public static void write(Path file, String text) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** status.json: what the connected controller is doing, for the one writing the program. */
    public static String status(int id, @Nullable SectionBlockEntity head, String plcName, Plc project) {
        JsonObject o = new JsonObject();
        o.addProperty("laptop", id);
        Compiler.Result c = Compiler.check(project);
        JsonObject comp = new JsonObject();
        comp.addProperty("errors", c.errors);
        comp.addProperty("warnings", c.warnings);
        if (c.network > 0) comp.addProperty("first", "network " + c.network + ": "
                + net.minecraft.network.chat.Component.translatable(c.key, c.detail).getString());
        o.add("compile", comp);
        if (head == null) {
            o.addProperty("connected", false);
        } else {
            Plc p = head.plc;
            o.addProperty("connected", plcName);
            o.addProperty("position", head.getBlockPos().toShortString());
            o.addProperty("mode", p.running ? "RUN" : "STOP");
            o.addProperty("fault", head.fault().name());
            o.addProperty("energy", head.energy());
            o.addProperty("sameProgram", p.codeTag().equals(project.codeTag()));
            var hw = head.hardware();
            o.addProperty("channels", "I " + hw.inputs + ", Q " + hw.outputs + ", drives " + hw.drives.size());
            JsonObject tags = new JsonObject();
            for (var e : project.tags.entrySet()) {
                int op = e.getKey();
                int a = Operand.area(op), i = Operand.index(op);
                if (a == Operand.T) {
                    JsonObject t = new JsonObject();
                    t.addProperty("q", p.bit(op));
                    t.addProperty("et", p.timerEt[i] / 20f);
                    tags.add(e.getValue()[0], t);
                } else if (a == Operand.C) {
                    JsonObject t = new JsonObject();
                    t.addProperty("q", p.bit(op));
                    t.addProperty("cv", p.counter[i]);
                    tags.add(e.getValue()[0], t);
                } else if (Operand.numeric(op)) tags.addProperty(e.getValue()[0], Math.round(p.value(op) * 1000) / 1000.0);
                else tags.addProperty(e.getValue()[0], p.bit(op));
            }
            o.add("tags", tags);
            o.addProperty("ccBridgeSecondsAgo", head.ccAge() < 0 ? -1 : head.ccAge() / 20);
            o.addProperty("I", bits(p.in));
            o.addProperty("Q", bits(p.out));
            o.addProperty("M", bits(p.mem));
            JsonArray drives = new JsonArray();
            for (int k = 0; k < hw.drives.size(); k++) {
                JsonObject d = new JsonObject();
                d.addProperty("rpm", p.driveSpeed[k]);
                d.addProperty("run", p.driveRun[k]);
                d.addProperty("fast", p.driveFast[k]);
                drives.add(d);
            }
            o.add("drives", drives);
        }
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o) + "\n";
    }

    /** "1001 0000 ..." from bit 0, in groups of 8 (one byte per group). */
    private static String bits(boolean[] b) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < b.length; i++) {
            if (i > 0 && i % 8 == 0) s.append(' ');
            s.append(b[i] ? '1' : '0');
        }
        return s.toString();
    }
}
