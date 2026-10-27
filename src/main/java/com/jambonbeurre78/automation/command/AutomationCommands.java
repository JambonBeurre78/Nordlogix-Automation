package com.jambonbeurre78.automation.command;

import com.jambonbeurre78.automation.demo.Demos;
import com.jambonbeurre78.automation.io.ModuleNode;
import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** /mca demo <name>: builds a ready installation (cabinet, cable, modules, program) north of the player. */
public final class AutomationCommands {
    private AutomationCommands() {}

    /** The head cabinet the player looks at (6 blocks), or null. */
    private static com.jambonbeurre78.automation.cabinet.SectionBlockEntity lookedAt(CommandSourceStack s) {
        if (!(s.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)) return null;
        if (!(p.pick(6, 0, false) instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        var st = p.level().getBlockState(hit.getBlockPos());
        if (!(st.getBlock() instanceof com.jambonbeurre78.automation.cabinet.CabinetSectionBlock)) return null;
        return com.jambonbeurre78.automation.cabinet.SectionBlockEntity.headOf(p.level(), com.jambonbeurre78.automation.cabinet.CabinetSectionBlock.lower(hit.getBlockPos(), st));
    }

    private static int lock(CommandContext<CommandSourceStack> c, boolean lock) {
        var s = c.getSource();
        var head = lookedAt(s);
        if (head == null) {
            s.sendFailure(Component.translatable("command.mcautomation.no_cabinet"));
            return 0;
        }
        if (head.ownerId() != null && !com.jambonbeurre78.automation.security.PlcAccess.mayControl(head, s.getPlayer()) && !s.hasPermission(2)) {
            s.sendFailure(Component.translatable("message.mcautomation.locked", head.ownerName()));
            return 0;
        }
        if (head.ownerId() == null && s.getPlayer() != null) head.claim(s.getPlayer());
        head.setLocked(lock);
        s.sendSuccess(() -> Component.translatable(lock ? "command.mcautomation.locked" : "command.mcautomation.unlocked", head.ownerName()), false);
        return 1;
    }

    /** Sets the scale of the analog module the player looks at. */
    private static int analog(CommandContext<CommandSourceStack> c, int mode, float lo, float hi) {
        var s = c.getSource();
        if (!(s.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)
                || !(p.pick(6, 0, false) instanceof net.minecraft.world.phys.BlockHitResult hit)
                || !(p.level().getBlockEntity(hit.getBlockPos()) instanceof ModuleNode n) || !n.isAnalog()) {
            s.sendFailure(Component.translatable("command.mcautomation.no_analog"));
            return 0;
        }
        if (mode == ModuleNode.RANGE && lo == hi) {
            s.sendFailure(Component.translatable("command.mcautomation.bad_range"));
            return 0;
        }
        n.setScale(mode, lo, hi);
        s.sendSuccess(() -> mode == ModuleNode.RANGE ? Component.translatable("message.mcautomation.analog.range", lo, hi)
                : Component.translatable(mode == ModuleNode.PERCENT ? "message.mcautomation.analog.percent" : "message.mcautomation.analog.raw"), false);
        return 1;
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        // /plc lock | unlock | owner: the cabinet you look at (its owner, the owner's team and operators)
        d.register(Commands.literal("plc")
                .then(Commands.literal("lock").executes(c -> lock(c, true)))
                .then(Commands.literal("unlock").executes(c -> lock(c, false)))
                .then(Commands.literal("analog")
                        .then(Commands.literal("raw").executes(c -> analog(c, ModuleNode.RAW, 0, 0)))
                        .then(Commands.literal("percent").executes(c -> analog(c, ModuleNode.PERCENT, 0, 0)))
                        .then(Commands.literal("range")
                                .then(Commands.argument("lo", com.mojang.brigadier.arguments.FloatArgumentType.floatArg())
                                        .then(Commands.argument("hi", com.mojang.brigadier.arguments.FloatArgumentType.floatArg())
                                                .executes(c -> analog(c, ModuleNode.RANGE, com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "lo"),
                                                        com.mojang.brigadier.arguments.FloatArgumentType.getFloat(c, "hi")))))))
                .then(Commands.literal("owner").executes(c -> {
                    var head = lookedAt(c.getSource());
                    if (head == null) {
                        c.getSource().sendFailure(Component.translatable("command.mcautomation.no_cabinet"));
                        return 0;
                    }
                    c.getSource().sendSuccess(() -> head.ownerId() == null ? Component.translatable("command.mcautomation.no_owner")
                            : Component.translatable(head.isLocked() ? "command.mcautomation.owner_locked" : "command.mcautomation.owner", head.ownerName()), false);
                    return 1;
                })));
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
                    com.jambonbeurre78.automation.Log.LOGGER.info(dump.toString());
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
                                .executes(c -> demo(c, "st"))
                                .then(Commands.argument("view", StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(List.of("st", "lad", "fbd"), b))
                                        .executes(c -> demo(c, StringArgumentType.getString(c, "view")))))
                        .executes(c -> {
                            for (Component l : Demos.listing()) c.getSource().sendSuccess(() -> l, false);
                            return 1;
                        })));
    }

    /** /mca demo <name> [st|lad|fbd]: the lesson with its program in Structured Text, LAD or FBD (when the lesson has that version). */
    private static int demo(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c, String view) {
        String name = StringArgumentType.getString(c, "name");
        var s = c.getSource();
        if (!List.of("st", "lad", "fbd").contains(view)) {
            s.sendFailure(Component.translatable("demo.mcautomation.bad_view", view));
            return 0;
        }
        com.jambonbeurre78.automation.demo.LessonView.view = view;
        java.util.List<Component> lines;
        try {
            lines = Demos.build(s.getLevel(), net.minecraft.core.BlockPos.containing(s.getPosition()), name);
        } finally {
            com.jambonbeurre78.automation.demo.LessonView.view = "st";
        }
        if (lines == null) {
            s.sendFailure(Component.translatable("demo.mcautomation.unknown", name));
            for (Component l : Demos.listing()) s.sendSuccess(() -> l, false);
            return 0;
        }
        for (Component l : lines) s.sendSuccess(() -> l, false);
        if (!view.equals("st"))
            s.sendSuccess(() -> Component.translatable(com.jambonbeurre78.automation.demo.LessonView.used ? "demo.mcautomation.view_used" : "demo.mcautomation.view_missing", view.toUpperCase(java.util.Locale.ROOT)), false);
        return 1;
    }
}
