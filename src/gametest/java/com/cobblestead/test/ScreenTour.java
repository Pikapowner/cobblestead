package com.cobblestead.test;

import com.cobblestead.CampData;
import com.cobblestead.Camps;
import com.cobblestead.Cobblestead;
import com.cobblestead.client.HallScreen;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** With -Dcobblestead.tour=true: makes a world, uses the hall's screen, saves screenshots and quits. */
@EventBusSubscriber(modid = "cobblestead_gametest", value = Dist.CLIENT)
public final class ScreenTour {
    private static final int GAP = 25;
    private static int ticks, step;
    private static boolean started;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("cobblestead.tour")) return;
        Minecraft game = Minecraft.getInstance();
        if (!started && game.screen instanceof TitleScreen && game.getOverlay() == null) {
            started = true;
            game.createWorldOpenFlows().createFreshLevel("tour", new LevelSettings("tour", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(),
                WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), WorldPresets::createNormalWorldDimensions, game.screen);
        }
        if (game.player == null || game.getSingleplayerServer() == null || ++ticks < 80 || ticks % GAP != 0) return;
        game.getToasts().clear();
        switch (step++) {
            case 0 -> { game.setScreen(null); server(ScreenTour::build); }
            case 1, 2 -> game.setScreen(null);
            case 3 -> shot("1-block");
            case 4 -> server(p -> Camps.visit(p, camp(p)));
            case 5 -> { check(game.screen instanceof HallScreen, "screen opens"); shot("2-tasks"); }
            case 6 -> press("Rewards");
            case 7 -> shot("3-rewards");
            case 8 -> press("Tasks");
            case 9 -> press("Hand in supplies");
            case 10 -> shot("4-handed-in");
            case 11 -> server(p -> level(p, 4));
            case 12 -> shot("5-level4");
            case 13 -> press("Rewards");
            case 14 -> shot("6-level4-rewards");
            case 15 -> server(p -> level(p, 5));
            case 16 -> shot("7-last-level");
            case 17 -> { Cobblestead.LOGGER.info("TOUR DONE"); game.stop(); }
            default -> { }
        }
    }

    private static void build(ServerPlayer p) {
        var world = p.serverLevel();
        BlockPos at = new BlockPos(0, 200, 0);
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-6, -1, -6), at.offset(6, -1, 6))) world.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
        for (int i = 0; i < 9; i++) {
            BlockPos pos = at.offset(i - 4, -1, -4);
            world.setBlockAndUpdate(pos, Blocks.FARMLAND.defaultBlockState());
            world.setBlock(pos.above(), Blocks.WHEAT.defaultBlockState(), 2);
        }
        world.setDayTime(5000);
        BlockPos hall = at.offset(0, 0, -1);
        world.setBlockAndUpdate(hall, Cobblestead.CAMP_HALL.get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, net.minecraft.core.Direction.SOUTH));
        p.teleportTo(world, 1.6, 200, 1.6, 145, 28);
        Camps.settle(p, hall);
        p.getInventory().clearContent();
        p.getInventory().add(new ItemStack(Cobblestead.CAMP_HALL.get()));
        p.getInventory().add(item("cobblemon:oran_berry", 5));
        p.getInventory().add(item("cobblemon:red_apricorn", 20));
    }

    private static ItemStack item(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), count);
    }

    private static CampData.Camp camp(ServerPlayer p) {
        return Camps.of(p);
    }

    private static void level(ServerPlayer p, int level) {
        camp(p).level = level;
        CampData.get(p.server).setDirty();
        Camps.visit(p, camp(p));
    }

    private static void server(Consumer<ServerPlayer> what) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> what.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    private static void press(String label) {
        var screen = Minecraft.getInstance().screen;
        for (var child : screen == null ? java.util.List.<Object>of() : screen.children()) {
            if (child instanceof Button b && b.getMessage().getString().equals(label)) {
                check(b.active, label + " can be pressed");
                b.onPress();
                return;
            }
        }
        check(false, "button " + label);
    }

    private static void check(boolean ok, String what) {
        if (ok) Cobblestead.LOGGER.info("TOUR ok: {}", what);
        else Cobblestead.LOGGER.error("TOUR FAILED: {}", what);
    }

    private static void shot(String name) {
        Minecraft game = Minecraft.getInstance();
        game.gui.getChat().clearMessages(true);
        Screenshot.grab(game.gameDirectory, name + ".png", game.getMainRenderTarget(), m -> { });
    }

    private ScreenTour() {}
}
