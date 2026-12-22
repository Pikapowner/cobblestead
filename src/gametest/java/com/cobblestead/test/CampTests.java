package com.cobblestead.test;

import accieo.cobbleworkers.job.JobRegistry;
import accieo.cobbleworkers.job.context.JobContextManager;
import accieo.cobbleworkers.job.definition.Job;
import accieo.cobbleworkers.job.definition.LootGenerationComponent;
import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.block.entity.PokemonPastureBlockEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblestead.CampData;
import com.cobblestead.CampLevel;
import com.cobblestead.CampLevels;
import com.cobblestead.Camps;
import com.cobblestead.Cobblestead;
import com.cobblestead.DeliverAll;
import com.cobblestead.HallView;
import com.cobblestead.Halls;
import com.cobblestead.JobGate;
import com.cobblestead.Need;
import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Heights: the floor is at 1, so everything stands at 2. Each test has its own batch: camps reach 64 blocks, so two at once would see each other. */
@Mod("cobblestead_gametest")
@GameTestHolder("cobblestead_gametest")
@PrefixGameTestTemplate(false)
public class CampTests {
    private static final BlockPos HALL = new BlockPos(1, 2, 1), PASTURE = new BlockPos(7, 2, 7), CHEST = new BlockPos(9, 2, 7);

    @GameTest(template = "floor", batch = "data")
    public static void levelsLoad(GameTestHelper t) {
        t.assertTrue(CampLevels.all().size() == 5, "5 levels, got " + CampLevels.all().size());
        t.assertTrue(Boolean.getBoolean(Cobblestead.HOOKED), "hook landed in Cobbleworkers");
        for (var level : CampLevels.all()) {
            for (String job : level.unlocks()) t.assertTrue(JobRegistry.INSTANCE.get(job) != null, "job exists: " + job);
        }
        var listed = CampLevels.all().stream().flatMap(l -> l.unlocks().stream()).toList();
        for (var job : JobRegistry.INSTANCE.all()) t.assertTrue(listed.contains(job.getId()), "job has a level: " + job.getId());
        t.succeed();
    }

    /** "Crops" means Cobblemon's too, and a tall plant counts once. */
    @GameTest(template = "floor", batch = "crops")
    public static void everyCropCounts(GameTestHelper t) {
        Need crops = CampLevels.get(2).buildings().get(1);
        for (String id : List.of("minecraft:wheat", "minecraft:carrots", "cobblemon:revival_herb", "cobblemon:vivichoke_seeds", "cobblemon:medicinal_leek",
            "cobblemon:red_mint", "cobblemon:hearty_grains", "cobblemon:pep_up_flower", "cobblemon:mistleaf", "cobblemon:verdroot", "cobblemon:lucibell", "cobblemon:voltaconia")) {
            for (BlockState state : block(id).getStateDefinition().getPossibleStates()) {
                var half = block(id).getStateDefinition().getProperty("half");
                boolean upper = half != null && state.getValue(half).toString().equalsIgnoreCase("upper");
                t.assertTrue(crops.matches(state) != upper, id + " counts once: " + state);
            }
        }
        t.assertTrue(!crops.matches(block("cobblemon:oran_berry").defaultBlockState()), "berries have their own line");
        t.assertTrue(!crops.matches(Blocks.GRASS_BLOCK.defaultBlockState()), "grass doesn't count");
        t.succeed();
    }

    /** Settle, build, deliver, level up; then break the hall and place it again. */
    @GameTest(template = "floor", batch = "climb")
    public static void climbToLevelTwo(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        CampLevel two = CampLevels.get(2);
        t.assertTrue(camp.level() == 1 && has(player, 1) && !has(player, 2), "starts at level 1");
        use(t, player, ItemStack.EMPTY);
        t.assertTrue(camp.level() == 1, "nothing built: stays level 1");

        for (int i = 0; i < 16; i++) crop(t, new BlockPos(i % 8 + 3, 2, i / 8 + 10), block("cobblemon:oran_berry"));
        for (int i = 0; i < 31; i++) crop(t, new BlockPos(i % 8 + 3, 2, i / 8 + 2), Blocks.WHEAT);
        t.setBlock(new BlockPos(12, 2, 12), block("cobblemon:campfire_pot_red"));
        int[] built = Camps.countBlocks(t.getLevel(), t.absolutePos(HALL), two.buildings());
        t.assertTrue(built[0] == 16 && built[1] == 31 && built[2] == 1, "counts 16/31/1, got " + java.util.Arrays.toString(built));
        crop(t, new BlockPos(13, 2, 1), Blocks.CARROTS);

        ItemStack berries = stack("cobblemon:oran_berry", two.supplies().getFirst().count() + 8), dirt = new ItemStack(Items.DIRT, 5);
        use(t, player, berries);
        t.assertTrue(berries.getCount() == 8, "takes only the berries it needs, left " + berries.getCount());
        use(t, player, berries);
        t.assertTrue(berries.getCount() == 8, "never takes more than needed");
        use(t, player, dirt);
        t.assertTrue(dirt.getCount() == 5, "ignores other items");
        use(t, player, stack("cobblemon:red_apricorn", 10));
        use(t, player, stack("cobblemon:blue_apricorn", 6));
        t.assertTrue(camp.level() == 1, "potions still missing");

        boolean badge = !two.advancements().isEmpty();
        use(t, player, stack("cobblemon:potion", 4));
        if (badge) {
            t.assertTrue(camp.level() == 1, "badge still missing");
            var brock = player.server.getAdvancements().get(two.advancements().getFirst().id());
            t.assertTrue(brock != null, "badge advancement exists");
            brock.value().criteria().keySet().forEach(c -> player.getAdvancements().award(brock, c));
            use(t, player, ItemStack.EMPTY);
        }
        t.assertTrue(camp.level() == 2 && has(player, 2) && !has(player, 3), "level 2 with its advancement");
        t.assertTrue(Halls.levelAt(t.getLevel(), t.absolutePos(PASTURE)) == 2, "covers the pasture");

        // A second hall is refused while the first stands.
        t.assertTrue(place(t, player, new BlockPos(14, 2, 14)) == null, "one hall per team");
        t.destroyBlock(HALL);
        t.assertTrue(Halls.levelAt(t.getLevel(), t.absolutePos(PASTURE)) == 1, "no hall, no bonus");
        t.assertTrue(place(t, player, new BlockPos(14, 2, 14)) != null, "can be placed again");
        Camps.settle(player, t.absolutePos(HALL));
        t.assertTrue(camp.level() == 2, "moving keeps the level");
        var data = CampData.get(player.server);
        var saved = data.save(new net.minecraft.nbt.CompoundTag(), t.getLevel().registryAccess());
        t.assertTrue(saved.toString().contains("level:2"), "level is saved");
        camp.close();
        t.succeed();
    }

    /** The screen's data survives the network, and its button only works for the owner, at the hall. */
    @GameTest(template = "floor", batch = "screen")
    public static void screenAndHandIn(GameTestHelper t) {
        ServerPlayer player = player(t), stranger = player(t);
        Camp camp = new Camp(t, player);
        CampLevel two = CampLevels.get(2);
        BlockPos hall = t.absolutePos(HALL);
        var data = CampData.get(player.server).of(player.getUUID());
        HallView view = Camps.view(t.getLevel(), player, data);
        var goal = view.next().orElseThrow();
        t.assertTrue(view.level() == 1 && view.lastLevel() == 5 && goal.level() == 2 && !goal.ready(), "shows level 1 of 5");
        t.assertTrue(goal.lines().size() == two.advancements().size() + two.buildings().size() + two.supplies().size(), "one line per need");
        for (var line : goal.lines()) {
            if (line.kind() != HallView.Kind.MILESTONE) t.assertTrue(!Need.icons(line.target(), line.kind() == HallView.Kind.BUILD).isEmpty(), "icon for " + line.target());
        }
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), t.getLevel().registryAccess());
        HallView.CODEC.encode(buffer, view);
        HallView back = HallView.CODEC.decode(buffer);
        t.assertTrue(buffer.readableBytes() == 0 && back.hall().equals(hall) && back.next().orElseThrow().lines().size() == goal.lines().size()
            && back.next().get().lines().getLast().text().equals(goal.lines().getLast().text()), "same after the network");

        int need = two.supplies().getFirst().count();
        for (ServerPlayer p : List.of(player, stranger)) {
            p.getInventory().clearContent();
            p.getInventory().setItem(20, stack("cobblemon:oran_berry", need + 3));
            p.getInventory().setItem(21, new ItemStack(Items.DIRT, 5));
            p.moveTo(hall.getX() + 1.5, hall.getY(), hall.getZ() + 0.5);
        }
        DeliverAll.handle(stranger, hall);
        t.assertTrue(stranger.getInventory().getItem(20).getCount() == need + 3 && data.delivered.isEmpty(), "strangers can't hand in");
        player.moveTo(hall.getX() + 30, hall.getY(), hall.getZ());
        DeliverAll.handle(player, hall);
        t.assertTrue(data.delivered.isEmpty(), "nor can the owner from far away");
        player.moveTo(hall.getX() + 1.5, hall.getY(), hall.getZ() + 0.5);
        DeliverAll.handle(player, hall);
        t.assertTrue(player.getInventory().getItem(20).getCount() == 3 && player.getInventory().getItem(21).getCount() == 5, "takes only what's needed");
        t.assertTrue(data.delivered.getOrDefault(two.supplies().getFirst().target(), 0) == need, "counts it");
        camp.close();
        t.succeed();
    }

    /** A real FTB party: one camp for all, and a member's win counts while they're offline, until they leave the party. */
    @GameTest(template = "floor", batch = "party")
    public static void partySharesProgress(GameTestHelper t) throws Exception {
        ServerPlayer owner = player(t), friend = player(t);
        var server = owner.server;
        Camp camp = new Camp(t, owner);
        UUID friendId = friend.getUUID();
        var brock = server.getAdvancements().get(ResourceLocation.parse("rctmod:trainers/defeat_leader_brock"));
        t.assertTrue(brock != null, "badge advancement exists");
        var data = CampData.get(server).of(owner.getUUID());
        t.assertTrue(!Camps.canManage(friend, data), "a friend is a stranger before the party");

        PartyTeam party = TeamManagerImpl.INSTANCE.createParty(owner, "Testers");
        party.invite(owner, List.of(friend.getGameProfile()));
        party.join(friend);
        t.assertTrue(Camps.of(owner) == data && data.owner.equals(party.getId()), "the owner's camp becomes the party's");
        t.assertTrue(Camps.of(friend) == data && Camps.canManage(friend, data), "the friend shares it");
        t.assertTrue(!Camps.teamHas(server, data, brock), "nobody beat Brock yet");

        brock.value().criteria().keySet().forEach(c -> friend.getAdvancements().award(brock, c));
        t.assertTrue(Camps.teamHas(server, data, brock), "a win counts while the friend is online");
        server.getPlayerList().remove(friend);
        t.assertTrue(server.getPlayerList().getPlayer(friendId) == null && !owner.getAdvancements().getOrStartProgress(brock).isDone(), "the friend left, the owner has no win");
        t.assertTrue(Camps.teamHas(server, data, brock), "and still counts once they're offline");
        if (!CampLevels.get(2).advancements().isEmpty()) {
            t.assertTrue(Camps.view(t.getLevel(), owner, data).next().orElseThrow().lines().getFirst().done(), "the owner's screen ticks it");
        }
        party.leave(friendId);
        t.assertTrue(!Camps.teamHas(server, data, brock), "it goes with them when they leave the party");
        Camps.pickedUp(server, data);
        t.succeed();
    }

    /** A camp outlives its party: the founder gets the hall back, and everyone keeps the level. */
    @GameTest(template = "floor", batch = "disband")
    public static void levelOutlivesTheParty(GameTestHelper t) throws Exception {
        ServerPlayer founder = player(t), friend = player(t);
        var server = founder.server;
        Camp camp = new Camp(t, founder);
        PartyTeam party = TeamManagerImpl.INSTANCE.createParty(founder, "Disband");
        party.invite(founder, List.of(friend.getGameProfile()));
        party.join(friend);
        var data = Camps.of(founder);
        data.level = 4;
        data.delivered.put("minecraft:nether_wart", 7);
        Camps.award(server, data);

        party.leave(friend.getUUID());
        t.assertTrue(Camps.withHall(friend) == null, "someone who left has no hall");
        var theirs = Camps.settle(friend, t.absolutePos(PASTURE));
        t.assertTrue(theirs != data && theirs.level == 4 && theirs.delivered.isEmpty(), "their new camp starts at the level they reached, got " + theirs.level);
        t.assertTrue(Camps.of(founder) == data && data.owner.equals(party.getId()), "the party keeps its camp");

        party.leave(founder.getUUID());
        t.assertTrue(Camps.of(founder) == data && data.owner.equals(founder.getUUID()), "the founder gets the camp back");
        t.assertTrue(data.level == 4 && data.delivered.get("minecraft:nether_wart") == 7 && Camps.withHall(founder) == data, "with its level, supplies and hall");
        t.assertTrue(CampData.get(server).all().stream().noneMatch(c -> c.owner.equals(party.getId())), "nothing stays behind");
        Camps.pickedUp(server, theirs);
        camp.close();
        t.succeed();
    }

    /** Teaming up never costs a level, and newcomers get the camp's levels at once. */
    @GameTest(template = "floor", batch = "teamup")
    public static void teamingUpKeepsTheBestLevel(GameTestHelper t) throws Exception {
        ServerPlayer low = player(t), high = player(t), late = player(t);
        var server = low.server;
        Camp camp = new Camp(t, low);
        var own = Camps.settle(high, t.absolutePos(PASTURE));
        own.level = 4;
        Camps.award(server, own);

        PartyTeam party = TeamManagerImpl.INSTANCE.createParty(low, "Teamup");
        var shared = Camps.of(low);
        party.invite(low, List.of(high.getGameProfile(), late.getGameProfile()));
        party.join(high);
        t.assertTrue(Camps.of(high) == shared && shared.level == 4, "the party's camp takes the best level, got " + shared.level);
        t.assertTrue(has(low, 4), "and everyone gets it");
        t.assertTrue(shared.isAt(t.getLevel(), t.absolutePos(HALL)), "the party's hall stays where it is");
        party.join(late);
        t.assertTrue(has(late, 1) && has(late, 4), "a newcomer gets the levels right away");
        party.leave(high.getUUID());
        t.assertTrue(Camps.of(high) == own && own.hall != null, "whoever leaves finds their own camp again");
        Camps.pickedUp(server, own);
        Camps.pickedUp(server, shared);
        t.succeed();
    }

    /** The client takes the item before the server refuses the second hall, so the server must send it back. */
    @GameTest(template = "floor", batch = "second")
    public static void refusedHallComesBack(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        BlockPos floor = new BlockPos(5, 1, 5), at = t.absolutePos(floor);
        var channel = (EmbeddedChannel) player.connection.getConnection().channel();
        channel.runPendingTasks();
        // The server ignores a player who hasn't confirmed where they spawned
        channel.outboundMessages().stream().filter(ClientboundPlayerPositionPacket.class::isInstance).map(ClientboundPlayerPositionPacket.class::cast).toList()
            .forEach(spawn -> player.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(spawn.getId())));
        player.moveTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Cobblestead.CAMP_HALL.get()));
        player.containerMenu.broadcastChanges();
        channel.runPendingTasks();
        channel.outboundMessages().clear();
        player.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false), 1));
        channel.runPendingTasks();
        t.assertTrue(t.getBlockState(floor.above()).isAir() && player.getMainHandItem().getCount() == 1, "refused, and the item isn't used up");
        t.assertTrue(channel.outboundMessages().stream().anyMatch(ClientboundSystemChatPacket.class::isInstance), "the player is told why");
        t.assertTrue(channel.outboundMessages().stream().anyMatch(ClientboundContainerSetContentPacket.class::isInstance), "the inventory is sent again, got " + channel.outboundMessages().stream().map(m -> m.getClass().getName()).toList());
        camp.close();
        t.succeed();
    }

    /** An operator can lower a camp for good. */
    @GameTest(template = "floor", batch = "lowered")
    public static void operatorLowersALevel(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        var server = player.server;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "cobblestead level " + player.getGameProfile().getName() + " 4");
        t.assertTrue(camp.level() == 4 && has(player, 4), "raised to 4");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "cobblestead level " + player.getGameProfile().getName() + " 2");
        t.assertTrue(camp.level() == 2 && has(player, 2) && !has(player, 3) && !has(player, 4), "lowered to 2, with its advancements");
        camp.close();
        t.succeed();
    }

    @GameTest(template = "floor", batch = "strangers")
    public static void strangersCantUseIt(GameTestHelper t) {
        ServerPlayer owner = player(t), stranger = player(t);
        Camp camp = new Camp(t, owner);
        ItemStack berries = stack("cobblemon:oran_berry", 10);
        use(t, stranger, berries);
        t.assertTrue(berries.getCount() == 10, "a stranger's items stay theirs");
        t.assertTrue(CampData.get(owner.server).of(stranger.getUUID()) == null, "and no camp is made for them");
        camp.close();
        t.succeed();
    }

    /** The real thing: a Bug type and ripe apricorns. Nothing happens at level 1, apricorns land in the chest at level 2. */
    @GameTest(template = "floor", batch = "locked", timeoutTicks = 2400)
    public static void apricornsWaitForLevelTwo(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        apricorns(t);
        work(t, player, "caterpie level=10");
        t.runAfterDelay(800, () -> {
            t.assertTrue(chest(t) == 0, "locked at level 1, but the chest holds " + chest(t));
            camp.set(2);
            t.succeedWhen(() -> {
                t.assertTrue(chest(t) > 0, "apricorns harvested at level 2: " + state(t));
                camp.close();
            });
        });
    }

    /** Level 1 jobs must work with no camp at all: Act I depends on it. */
    @GameTest(template = "floor", batch = "basic", timeoutTicks = 1600)
    public static void cropsNeedNoCamp(GameTestHelper t) {
        ServerPlayer player = player(t);
        for (int i = 0; i < 4; i++) {
            t.setBlock(new BlockPos(4 + i, 1, 4), Blocks.FARMLAND);
            t.setBlock(new BlockPos(4 + i, 2, 4), ripe(Blocks.WHEAT.defaultBlockState()));
        }
        work(t, player, "oddish level=10");
        t.succeedWhen(() -> t.assertTrue(chest(t) > 0, "wheat harvested without a camp: " + state(t)));
    }

    /** A looting job: its table, the level that opens it, and the level each of these items first appears at. */
    private record Looting(String job, String table, int opens, Map<String, Integer> first) {}

    private static final List<Looting> LOOTING = List.of(
        new Looting("pickup_looter", "pickup", 1, Map.of("poke_ball", 1, "great_ball", 2, "ultra_ball", 3, "revive", 3, "fire_gem", 4, "fire_stone", 4, "focus_sash", 5, "ability_capsule", 5)),
        new Looting("fishing_looter", "fishing", 2, Map.of("cod", 2, "relic_coin", 2, "dive_ball", 3, "water_gem", 4, "water_stone", 4, "prism_scale", 5)),
        new Looting("archaeologist", "dig_site", 3, Map.of("bone", 3, "helix_fossil", 3, "tumblestone", 4, "heat_rock", 4, "raw_iron", 3, "redstone", 3, "diamond", 4, "emerald", 5, "dragon_fang", 5)),
        new Looting("dive_looter", "diving", 4, Map.of("relic_coin", 4, "enchanted_book", 4, "water_stone", 4, "dragon_scale", 5, "heart_of_the_sea", 5)),
        new Looting("honey_collection", "honey", 2, Map.of("honeycomb", 2)));

    /** Finds get better with the camp, and only with the camp: same worker, every table, every level. */
    @GameTest(template = "floor", batch = "loot")
    public static void lootFollowsTheCamp(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        work(t, player, "zigzagoon level=10");
        PokemonPastureBlockEntity home = t.getBlockEntity(PASTURE);
        t.runAfterDelay(20, () -> {
            PokemonEntity worker = home.getTetheredPokemon().getFirst().getPokemon().getEntity();
            // Far outside the camp: its Pasture decides.
            var params = new LootParams.Builder(t.getLevel()).withParameter(LootContextParams.ORIGIN, worker.position().add(500, 0, 0))
                .withParameter(LootContextParams.THIS_ENTITY, worker).create(LootContextParamSets.CHEST);
            for (Looting looting : LOOTING) {
                Job job = JobRegistry.INSTANCE.all().stream().filter(j -> j.getId().equals("cobbleworkers:" + looting.job)).findFirst().orElseThrow();
                var tables = job.getComponents().stream().map(c -> (Object) c.getComponent()).filter(LootGenerationComponent.class::isInstance).map(c -> ((LootGenerationComponent) c).getLootTables()).toList();
                t.assertTrue(tables.equals(List.of(List.of("cobblestead:" + looting.table))), looting.job + " uses our table: " + tables);
                t.assertTrue(CampLevels.levelFor(job.getId()) == looting.opens, looting.job + " opens at " + CampLevels.levelFor(job.getId()));
                var table = player.server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.parse("cobblestead:" + looting.table)));
                Map<String, Integer> before = Map.of();
                for (int level = looting.opens; level <= 5; level++) {
                    camp.set(level);
                    Map<String, Integer> found = new java.util.TreeMap<>();
                    for (int i = 0; i < 20_000; i++) {
                        var items = table.getRandomItems(params);
                        t.assertTrue(!items.isEmpty(), looting.job + ": every run finds something");
                        for (ItemStack item : items) found.merge(BuiltInRegistries.ITEM.getKey(item.getItem()).getPath(), item.getCount(), Integer::sum);
                    }
                    for (var e : looting.first.entrySet()) {
                        t.assertTrue(found.containsKey(e.getKey()) == (level >= e.getValue()), looting.job + ", " + e.getKey() + " at level " + level + ": " + found);
                    }
                    // A bigger camp never finds less of anything, give or take some luck
                    for (var e : before.entrySet()) {
                        int now = found.getOrDefault(e.getKey(), 0);
                        t.assertTrue(now >= e.getValue() - 5 * Math.sqrt(8.0 * e.getValue()), looting.job + " finds less " + e.getKey() + " at level " + level + ": " + e.getValue() + " -> " + now);
                    }
                    before = found;
                    double perHour = (job.getCooldown() == 0 ? 1 : 3600.0 / job.getCooldown()) / 20_000;
                    Cobblestead.LOGGER.info("SPEED {} level {} {}: stones {}, fossils {}, coins {}, capsules {}, combs {}, iron {}, diamonds {}, fish {}, books {}", looting.job, level, job.getCooldown() == 0 ? "per run" : "per hour",
                        sum(found, "_stone", perHour), sum(found, "fossil", perHour), sum(found, "relic_coin", perHour), sum(found, "ability_capsule", perHour), sum(found, "honeycomb", perHour),
                        sum(found, "raw_iron", perHour), sum(found, "diamond", perHour), sum(found, "cod", perHour) + "+" + sum(found, "salmon", perHour), sum(found, "enchanted_book", perHour));
                }
            }
            camp.close();
            t.succeed();
        });
    }

    private static String sum(Map<String, Integer> found, String part, double perRun) {
        return String.format("%.2f", perRun * found.entrySet().stream().filter(e -> e.getKey().contains(part)).mapToInt(Map.Entry::getValue).sum());
    }

    /** Heavy load: 100 other camps, every job of the game on one worker, and a camp packed with matching blocks. */
    @GameTest(template = "floor", batch = "speed", timeoutTicks = 6000)
    public static void speed(GameTestHelper t) {
        ServerPlayer player = player(t);
        Camp camp = new Camp(t, player);
        CampData data = CampData.get(player.server);
        for (int i = 0; i < 100; i++) {
            CampData.Camp other = data.create(UUID.randomUUID(), UUID.randomUUID());
            other.level = 3;
            other.dimension = t.getLevel().dimension();
            other.hall = t.absolutePos(HALL).offset(1000 + 100 * i, 0, 0);
        }
        data.setDirty();
        work(t, player, "caterpie level=10");
        PokemonPastureBlockEntity home = t.getBlockEntity(PASTURE);
        CampData.Camp gone = data.create(UUID.randomUUID(), UUID.randomUUID());
        Camps.pickedUp(player.server, gone);
        t.runAfterDelay(40, () -> measure(t, camp, home, "a hall was just removed", 100_000));
        // Two minutes later workers are back to the normal check.
        t.runAfterDelay(2500, () -> {
            measure(t, camp, home, "normal", 1_000_000);
            buildings(t);
            data.all().removeIf(c -> c != data.of(player.getUUID()));
            camp.close();
            t.succeed();
        });
    }

    private static void measure(GameTestHelper t, Camp camp, PokemonPastureBlockEntity home, String when, int times) {
        PokemonEntity worker = home.getTetheredPokemon().getFirst().getPokemon().getEntity();
        List<Job> all = JobRegistry.INSTANCE.all();
        List<Job> own = all.stream().filter(job -> job.getRequirements().matches(worker)).toList();
        BlockPos pasture = t.absolutePos(PASTURE);
        for (int level : new int[] {1, 5}) {
            camp.set(level);
            for (List<Job> jobs : List.of(own, all)) {
                long kept = 0;
                for (int i = 0; i < times / 3; i++) kept += JobGate.filter(jobs, t.getLevel(), pasture, worker).size();
                long start = System.nanoTime();
                for (int i = 0; i < times; i++) kept += JobGate.filter(jobs, t.getLevel(), pasture, worker).size();
                double ns = (System.nanoTime() - start) / (double) times;
                Cobblestead.LOGGER.info("SPEED worker check, {}, camp level {}, {} jobs, 101 camps: {} ns {}", when, level, jobs.size(), Math.round(ns), kept > 0);
                t.assertTrue(ns < 10_000, "worker check too slow: " + ns + " ns");
            }
        }
    }

    private static void buildings(GameTestHelper t) {
        List<Need> needs = CampLevels.all().stream().flatMap(l -> l.buildings().stream()).toList();
        time(t, needs, "almost empty");
        BlockPos hall = t.absolutePos(HALL);
        BlockState wheat = Blocks.WHEAT.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(hall.offset(-64, 20, -64), hall.offset(64, 32, 64))) {
            t.getLevel().setBlock(pos, (pos.getX() + pos.getZ()) % 2 == 0 ? wheat : stone, Block.UPDATE_KNOWN_SHAPE);
        }
        time(t, needs, "packed");
        for (BlockPos pos : BlockPos.betweenClosed(hall.offset(-64, 20, -64), hall.offset(64, 32, 64))) {
            t.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static void time(GameTestHelper t, List<Need> needs, String name) {
        long first = System.nanoTime();
        int[] counts = Camps.countBlocks(t.getLevel(), t.absolutePos(HALL), needs);
        double cold = (System.nanoTime() - first) / 1e6;
        long start = System.nanoTime();
        for (int i = 0; i < 100; i++) Camps.countBlocks(t.getLevel(), t.absolutePos(HALL), needs);
        double ms = (System.nanoTime() - start) / 1e8;
        Cobblestead.LOGGER.info("SPEED building count, {} camp: {} ms, first time {} ms {}", name, String.format("%.2f", ms), String.format("%.2f", cold), java.util.Arrays.toString(counts));
        t.assertTrue(ms < 10, "building count too slow: " + ms + " ms");
    }

    /** NeoForge only finds and advances tests in a development setup; we run them on a real server. */
    public CampTests() {
        if (!Boolean.getBoolean("neoforge.gameTestServer")) return;
        GameTestRegistry.register(CampTests.class);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> GameTestTicker.SINGLETON.tick());
    }

    // ---- helpers

    /** A camp settled at HALL, removed at the end so that later batches start clean. */
    private record Camp(GameTestHelper t, ServerPlayer player) {
        Camp {
            t.setBlock(HALL, Cobblestead.CAMP_HALL.get());
            Camps.settle(player, t.absolutePos(HALL));
        }

        int level() {
            return CampData.get(player.server).of(player.getUUID()).level;
        }

        void set(int level) {
            CampData.get(player.server).of(player.getUUID()).level = level;
            CampData.get(player.server).setDirty();
        }

        void close() {
            Camps.pickedUp(player.server, CampData.get(player.server).of(player.getUUID()));
        }
    }

    /** A survival player that Cobblemon can log in: its connection accepts every mod's messages and drops them. */
    private static ServerPlayer player(GameTestHelper t) {
        var server = t.getLevel().getServer();
        var id = UUID.randomUUID();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(id, "t" + id.toString().substring(0, 8)), false);
        ServerPlayer player = new ServerPlayer(server, t.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void crop(GameTestHelper t, BlockPos pos, Block crop) {
        t.setBlock(pos.below(), Blocks.FARMLAND);
        t.setBlock(pos, crop);
    }

    private static Block block(String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        if (block == Blocks.AIR) throw new IllegalArgumentException("no block " + id);
        return block;
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), count);
    }

    private static boolean has(ServerPlayer player, int level) {
        var advancement = player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("cobblestead", "camp/level_" + level));
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    private static BlockHitResult hit(GameTestHelper t, BlockPos pos) {
        BlockPos at = t.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
    }

    /** A right click on the hall, the way the server handles one. */
    private static void use(GameTestHelper t, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, t.getLevel(), stack, InteractionHand.MAIN_HAND, hit(t, HALL));
    }

    private static BlockState place(GameTestHelper t, ServerPlayer player, BlockPos pos) {
        return Cobblestead.CAMP_HALL.get().getStateForPlacement(
            new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(Cobblestead.CAMP_HALL), hit(t, pos.below())));
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState state, String name, String value) {
        Property<T> property = (Property<T>) state.getBlock().getStateDefinition().getProperty(name);
        return state.setValue(property, property.getValue(value).orElseThrow());
    }

    private static BlockState ripe(BlockState state) {
        Property<?> age = state.getBlock().getStateDefinition().getProperty("age");
        return with(state, "age", String.valueOf(age.getPossibleValues().size() - 1));
    }

    private static void apricorns(GameTestHelper t) {
        for (int i = 0; i < 4; i++) {
            BlockPos leaves = new BlockPos(4 + i, 2, 4);
            t.setBlock(leaves, with(block("cobblemon:apricorn_leaves").defaultBlockState(), "persistent", "true"));
            t.setBlock(leaves.south(), with(ripe(block("cobblemon:red_apricorn").defaultBlockState()), "facing", "north"));
        }
    }

    /** A chest, and a Pasture with one Pokémon in it. */
    private static void work(GameTestHelper t, ServerPlayer player, String pokemon) {
        t.setBlock(CHEST, Blocks.CHEST);
        BlockState pasture = with(block("cobblemon:pasture").defaultBlockState(), "waterlogged", "false");
        t.setBlock(PASTURE, with(pasture, "part", "bottom"));
        t.setBlock(PASTURE.above(), with(pasture, "part", "top"));
        PokemonPastureBlockEntity entity = t.getBlockEntity(PASTURE);
        var worker = PokemonProperties.Companion.parse(pokemon).create(null);
        Cobblemon.INSTANCE.getStorage().getPC(player).add(worker);
        t.assertTrue(entity.tether(player, worker, Direction.NORTH), "worker pastured");
    }

    /** What the worker is up to, for a test that fails. */
    private static String state(GameTestHelper t) {
        PokemonPastureBlockEntity pasture = t.getBlockEntity(PASTURE);
        var workers = pasture.getTetheredPokemon().stream().map(w -> w.getPokemon() == null ? "no pokemon" : w.getPokemon().getSpecies().getName() + " " + w.getPokemon().getEntity()).toList();
        var jobs = JobContextManager.INSTANCE.all().stream().map(c -> c.getJob().getId() + "=" + c.getState() + "@" + c.getTether()).toList();
        return "camp " + Halls.levelAt(t.getLevel(), t.absolutePos(PASTURE)) + ", crop " + t.getBlockState(new BlockPos(4, 2, 5)) + " / " + t.getBlockState(new BlockPos(4, 2, 4)) + ", workers " + workers + ", jobs " + jobs;
    }

    private static int chest(GameTestHelper t) {
        ChestBlockEntity chest = t.getBlockEntity(CHEST);
        int items = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) items += chest.getItem(i).getCount();
        return items;
    }
}
