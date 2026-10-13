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
