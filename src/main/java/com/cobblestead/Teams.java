package com.cobblestead;

import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.event.TeamEvent;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

/** Who shares a camp: the FTB team when FTB Teams is installed, otherwise each player alone. */
public final class Teams {
    private static final boolean FTB = ModList.get().isLoaded("ftbteams");

    /** The player's team id. For someone without a party it's their own id, with or without FTB Teams. */
    public static UUID of(ServerPlayer player) {
        return FTB ? Ftb.of(player) : player.getUUID();
    }

    public static Collection<ServerPlayer> online(MinecraftServer server, UUID team) {
        if (FTB) {
            Collection<ServerPlayer> members = Ftb.online(team);
            if (!members.isEmpty()) return members;
        }
        ServerPlayer alone = server.getPlayerList().getPlayer(team);
        return alone == null ? List.of() : List.of(alone);
    }

    /** Everyone in the team, online or not. */
    public static Collection<UUID> members(UUID team) {
        if (FTB) {
            Collection<UUID> members = Ftb.members(team);
            if (!members.isEmpty()) return members;
        }
        return List.of(team);
    }

    /** Whether a party still exists. Without FTB Teams there are none. */
    static boolean exists(UUID party) {
        return FTB && Ftb.exists(party);
    }

    /** Tells when a player joins a party. */
    static void onJoin(Consumer<ServerPlayer> action) {
        if (FTB) Ftb.onJoin(action);
    }

    /** Kept apart so its classes only load when the mod is there. */
    private static final class Ftb {
        static UUID of(ServerPlayer player) {
            return FTBTeamsAPI.api().getManager().getTeamForPlayer(player).map(team -> team.getId()).orElse(player.getUUID());
        }

        static boolean exists(UUID team) {
            return FTBTeamsAPI.api().getManager().getTeamByID(team).isPresent();
        }

        static void onJoin(Consumer<ServerPlayer> action) {
            TeamEvent.PLAYER_JOINED_PARTY.register(event -> {
                if (event.getPlayer() != null) action.accept(event.getPlayer());
            });
        }

        static Collection<UUID> members(UUID team) {
            return FTBTeamsAPI.api().getManager().getTeamByID(team).<Collection<UUID>>map(found -> found.getMembers()).orElse(List.of());
        }

        static Collection<ServerPlayer> online(UUID team) {
            return FTBTeamsAPI.api().getManager().getTeamByID(team).map(found -> found.getOnlineMembers()).orElse(List.of());
        }
    }

    private Teams() {}
}
