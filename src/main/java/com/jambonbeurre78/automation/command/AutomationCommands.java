package com.jambonbeurre78.automation.command;

import com.jambonbeurre78.automation.demo.Demos;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** /mca demo <name>: builds a ready installation (cabinet, cable, modules, program) north of the player. */
public final class AutomationCommands {
    private AutomationCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("mca").requires(s -> s.hasPermission(2))
                .then(Commands.literal("bridge")
                        .then(Commands.argument("computer", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0))
                                .executes(c -> {
                                    int id = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "computer");
                                    var s = c.getSource();
                                    try {
                                        java.nio.file.Path dir = s.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                                                .resolve("computercraft").resolve("computer").resolve(String.valueOf(id));
                                        java.nio.file.Files.createDirectories(dir);
                                        com.jambonbeurre78.automation.station.ProjectFiles.copyResource("plc_bridge.lua", dir.resolve("startup.lua"));
                                    } catch (java.io.IOException e) {
                                        s.sendFailure(Component.literal("Impossible d'ecrire le script : " + e.getMessage()));
                                        return 0;
                                    }
                                    s.sendSuccess(() -> Component.literal("plc_bridge installe comme startup.lua sur l'ordinateur " + id
                                            + " : redemarre-le (Ctrl+R dans son terminal)."), true);
                                    return 1;
                                })))
                .then(Commands.literal("netcheck").executes(c -> {
                    // walks the ME cables from the nearest cabinet: how many cable blocks and couplers it reaches, and where
                    // the nearest cable it does not reach is (a broken run)
                    var s = c.getSource();
                    var level = s.getLevel();
                    var at = net.minecraft.core.BlockPos.containing(s.getPosition());
                    java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>();
                    java.util.ArrayDeque<net.minecraft.core.BlockPos> todo = new java.util.ArrayDeque<>();
                    for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed(at.offset(-6, -3, -6), at.offset(6, 3, 6)))
                        if (appeng.api.parts.PartHelper.getPartHost(level, q) != null) { todo.add(q.immutable()); seen.add(q.immutable()); }
                    int adapters = 0;
                    while (!todo.isEmpty() && seen.size() < 200_000) {
                        var q = todo.poll();
                        var host = appeng.api.parts.PartHelper.getPartHost(level, q);
                        if (host != null) for (var dd : net.minecraft.core.Direction.values())
                            if (host.getPart(dd) instanceof com.jambonbeurre78.automation.part.NetworkAdapterPart) adapters++;
                        for (var dd : net.minecraft.core.Direction.values()) {
                            var n = q.relative(dd);
                            if (!seen.contains(n) && level.isLoaded(n) && (appeng.api.parts.PartHelper.getPartHost(level, n) != null
                                    || level.getBlockEntity(n) instanceof appeng.api.networking.IInWorldGridNodeHost)) {
                                seen.add(n.immutable());
                                todo.add(n.immutable());
                            }
                        }
                    }
                    int cables = seen.size(), found = adapters;
                    StringBuilder dump = new StringBuilder("NETCHECK");
                    for (var q : seen) dump.append(' ').append(q.getX()).append(',').append(q.getY()).append(',').append(q.getZ());
                    org.slf4j.LoggerFactory.getLogger("mcautomation").info(dump.toString());
                    s.sendSuccess(() -> Component.literal("ME walk from here: " + cables + " cable / device blocks, " + found + " couplers"), false);
                    return 1;
                }))
                .then(Commands.literal("io")
                        .then(Commands.argument("unit", StringArgumentType.word())
                                .executes(c -> {
                                    // the I/O list of a named machine, as the programs see it (UNIT.SIGNAL), from the nearest cabinet's network
                                    String unit = StringArgumentType.getString(c, "unit").toUpperCase(java.util.Locale.ROOT);
                                    var s = c.getSource();
                                    var level = s.getLevel();
                                    var at = net.minecraft.core.BlockPos.containing(s.getPosition());
                                    for (int cx = (at.getX() >> 4) - 3; cx <= (at.getX() >> 4) + 3; cx++)
                                        for (int cz = (at.getZ() >> 4) - 3; cz <= (at.getZ() >> 4) + 3; cz++) {
                                            if (!level.hasChunk(cx, cz)) continue;
                                            for (var be : level.getChunk(cx, cz).getBlockEntities().values()) {
                                                if (!(be instanceof com.jambonbeurre78.automation.cabinet.SectionBlockEntity h) || !h.isHead()) continue;
                                                java.util.List<String> names = new java.util.ArrayList<>();
                                                for (var a : h.gridAdapters()) {
                                                    names.add(a.unitName());
                                                    if (!a.unitName().equals(unit)) continue;
                                                    StringBuilder b = new StringBuilder(unit + " @ " + a.target().toShortString() + ":");
                                                    for (var e : a.signals().entrySet())
                                                        b.append(' ').append(e.getKey()).append('=').append(String.format(java.util.Locale.ROOT, "%.1f", e.getValue()));
                                                    s.sendSuccess(() -> Component.literal(b.toString()), false);
                                                    return 1;
                                                }
                                                java.util.Collections.sort(names);
                                                s.sendFailure(Component.literal("No " + unit + " on this network: " + String.join(" ", names)));
                                                return 0;
                                            }
                                        }
                                    s.sendFailure(Component.literal("No cabinet within 48 blocks"));
                                    return 0;
                                })))
                .then(Commands.literal("demo")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Demos.NAMES, b))
                                .executes(c -> {
                                    String name = StringArgumentType.getString(c, "name");
                                    var s = c.getSource();
                                    var lines = Demos.build(s.getLevel(), net.minecraft.core.BlockPos.containing(s.getPosition()), name);
                                    if (lines == null) {
                                        s.sendFailure(Component.literal("Demos : " + String.join(", ", Demos.NAMES)));
                                        return 0;
                                    }
                                    if (!name.equals("refinery_plant")) s.sendSuccess(() -> Component.literal("Installation posee au nord de toi (regarde vers le nord)."), false);
                                    for (String l : lines) s.sendSuccess(() -> Component.literal(l), false);
                                    return 1;
                                }))
                        .executes(c -> {
                            c.getSource().sendFailure(Component.literal("/mca demo <" + String.join("|", Demos.NAMES) + ">"));
                            return 0;
                        })));
    }
}
