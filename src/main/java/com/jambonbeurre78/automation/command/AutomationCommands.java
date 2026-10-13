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
                                    s.sendSuccess(() -> Component.literal("Installation posee au nord de toi (regarde vers le nord)."), false);
                                    for (String l : lines) s.sendSuccess(() -> Component.literal(l), false);
                                    return 1;
                                }))
                        .executes(c -> {
                            c.getSource().sendFailure(Component.literal("/mca demo <" + String.join("|", Demos.NAMES) + ">"));
                            return 0;
                        })));
    }
}
