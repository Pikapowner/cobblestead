package com.cobblestead;

import com.cobblestead.CampData.Camp;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** /cobblestead here (everyone) and /cobblestead level &lt;player&gt; [level] (operators). */
public final class CobblesteadCommands {
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cobblestead")
            .then(Commands.literal("here").executes(c -> here(c.getSource())))
            .then(Commands.literal("level").requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                    .executes(c -> level(c.getSource(), EntityArgument.getPlayer(c, "player"), 0))
                    .then(Commands.argument("level", IntegerArgumentType.integer(1, 100))
                        .executes(c -> level(c.getSource(), EntityArgument.getPlayer(c, "player"), IntegerArgumentType.getInteger(c, "level")))))));
    }

    private static int here(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        CampData data = CampData.get(player.server);
        int level = Halls.levelAt(player.level(), player.blockPosition());
        boolean inCamp = data.all().stream().anyMatch(c -> c.covers(player.level(), player.blockPosition(), CobblesteadConfig.radius()));
        source.sendSuccess(() -> Component.translatable(inCamp ? "cobblestead.here" : "cobblestead.here.none", level), false);
        return level;
    }

    private static int level(CommandSourceStack source, ServerPlayer player, int level) {
        Camp camp = Camps.of(player);
        if (camp == null) {
            source.sendFailure(Component.translatable("cobblestead.no_camp", player.getDisplayName()));
            return 0;
        }
        if (level > 0) {
            camp.level = level;
            camp.delivered.clear();
            CampData.get(player.server).setDirty();
            Camps.award(player.server, camp);
        }
        source.sendSuccess(() -> Component.translatable("cobblestead.level_of", player.getDisplayName(), camp.level), true);
        return camp.level;
    }

    private CobblesteadCommands() {}
}
