package com.cobblestead;

import com.cobblestead.CampData.Camp;
import com.cobblestead.HallView.Kind;
import com.cobblestead.HallView.Line;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.neoforge.network.PacketDistributor;

/** What players do with a camp: place its hall, deliver supplies, read the checklist, level up. */
public final class Camps {
    /**
     * The player's camp. A solo player who joined a party without a camp brings theirs along, and the founder of a
     * camp whose party ended gets it back.
     */
    public static Camp of(ServerPlayer player) {
        CampData data = CampData.get(player.server);
        UUID team = Teams.of(player);
        Camp camp = data.of(team);
        if (camp != null) return camp;
        camp = data.of(player.getUUID());
        if (camp == null) camp = data.abandonedBy(player.getUUID());
        if (camp != null) {
            data.transfer(camp, team);
            raise(player.server, camp, Teams.members(team));
        }
        return camp;
    }

    /** Someone joined a party: its camp takes the highest level reached on either side, and they get the levels it has. */
    static void joined(ServerPlayer player) {
        Camp camp = of(player);
        if (camp == null) return;
        if (raise(player.server, camp, List.of(player.getUUID()))) {
            CampLevel reached = CampLevels.get(camp.level);
            if (reached != null) tell(player.server, camp, levelMessage(reached));
        }
        award(player.server, camp);
    }

    /** Players keep the levels they reached, whatever happens to their party: a camp is never below its members' best. */
    private static boolean raise(MinecraftServer server, Camp camp, Collection<UUID> players) {
        int best = players.stream().mapToInt(id -> reached(server, id)).max().orElse(0);
        if (best <= camp.level) return false;
        camp.level = best;
        camp.delivered.clear();
        CampData.get(server).setDirty();
        return true;
    }

    /** The highest camp level a player has the advancement of, online or not; 0 if none. */
    private static int reached(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        for (int level = CampLevels.last(); level > 0; level--) {
            AdvancementHolder advancement = advancement(server, level);
            if (advancement != null && (online != null ? isDone(online, advancement) : OfflineProgress.has(server, id, advancement.id()))) return level;
        }
        return 0;
    }

    private static AdvancementHolder advancement(MinecraftServer server, int level) {
        return server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Cobblestead.MOD_ID, "camp/level_" + level));
    }

    public static boolean canManage(ServerPlayer player, Camp camp) {
        return camp.owner.equals(Teams.of(player)) || camp.founder.equals(player.getUUID());
    }

    /** The team's camp if its hall already stands somewhere, or null when a new hall may be placed. */
    public static Camp withHall(ServerPlayer player) {
        Camp camp = of(player);
        if (camp == null || camp.hall == null) return null;
        ServerLevel world = player.server.getLevel(camp.dimension);
        // Something removed the block without telling us: forget it, or the team could never place another.
        if (world == null || world.isLoaded(camp.hall) && !(world.getBlockState(camp.hall).getBlock() instanceof CampHallBlock)) {
            pickedUp(player.server, camp);
            return null;
        }
        return camp;
    }

    public static Camp settle(ServerPlayer player, BlockPos pos) {
        CampData data = CampData.get(player.server);
        Camp camp = of(player);
        if (camp == null) {
            camp = data.create(Teams.of(player), player.getUUID());
            raise(player.server, camp, Teams.members(camp.owner));
        }
        camp.hall = pos.immutable();
        camp.dimension = player.serverLevel().dimension();
        data.setDirty();
        award(player.server, camp);
        return camp;
    }

    public static void pickedUp(MinecraftServer server, Camp camp) {
        camp.hall = null;
        camp.dimension = null;
        CampData.get(server).setDirty();
        Halls.removed(server.overworld().getGameTime());
    }

    /** Takes what the next level still needs out of the stack. Returns how many items were taken. */
    public static int deliver(MinecraftServer server, Camp camp, ItemStack stack) {
        CampLevel next = CampLevels.get(camp.level + 1);
        if (next == null) return 0;
        int taken = 0;
        for (Need need : next.supplies()) {
            if (stack.isEmpty()) break;
            if (!need.matches(stack)) continue;
            int have = camp.delivered.getOrDefault(need.target(), 0);
            int take = Math.min(need.count() - have, stack.getCount());
            if (take <= 0) continue;
            camp.delivered.put(need.target(), have + take);
            stack.shrink(take);
            taken += take;
        }
        if (taken > 0) CampData.get(server).setDirty();
        return taken;
    }

    /** Hands in everything the player carries that the next level still needs. */
    public static int deliverAll(ServerPlayer player, Camp camp) {
        Inventory inventory = player.getInventory();
        int taken = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) taken += deliver(player.server, camp, inventory.getItem(slot));
        if (taken > 0) {
            inventory.setChanged();
            player.serverLevel().playSound(null, camp.hall, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.8f, 1.2f);
        }
        return taken;
    }

    /** Everything the next level asks for, with progress. */
    public static List<Line> checklist(ServerLevel world, ServerPlayer player, Camp camp, CampLevel next) {
        List<Line> lines = new ArrayList<>();
        for (CampLevel.Milestone milestone : next.advancements()) {
            AdvancementHolder advancement = world.getServer().getAdvancements().get(milestone.id());
            if (advancement == null) {
                // A missing mod must not block a camp forever.
                Cobblestead.LOGGER.warn("Camp level {} asks for unknown advancement {}: ignored", next.level(), milestone.id());
                continue;
            }
            Component name = milestone.name().orElseGet(() -> advancement.value().name().orElse(Component.literal(milestone.id().toString())));
            boolean done = isDone(player, advancement) || teamHas(world.getServer(), camp, advancement);
            ItemStack icon = advancement.value().display().map(DisplayInfo::getIcon).orElse(ItemStack.EMPTY);
            lines.add(new Line(Kind.MILESTONE, "", icon, name, done ? 1 : 0, 1));
        }
        int[] built = countBlocks(world, camp.hall, next.buildings());
        for (int i = 0; i < built.length; i++) {
            Need need = next.buildings().get(i);
            lines.add(line(Kind.BUILD, need, built[i]));
        }
        for (Need need : next.supplies()) {
            lines.add(line(Kind.DELIVER, need, camp.delivered.getOrDefault(need.target(), 0)));
        }
        return lines;
    }

    private static boolean isDone(ServerPlayer player, AdvancementHolder advancement) {
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    /** Whether anyone in the team has the advancement, online or not. */
    public static boolean teamHas(MinecraftServer server, Camp camp, AdvancementHolder advancement) {
        for (UUID id : Teams.members(camp.owner)) {
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            if (online != null ? isDone(online, advancement) : OfflineProgress.has(server, id, advancement.id())) return true;
        }
        return false;
    }

    private static Line line(Kind kind, Need need, int have) {
        return new Line(kind, need.target(), ItemStack.EMPTY, need.label(), Math.min(have, need.count()), need.count());
    }

    /** Counts matching blocks in the camp. Runs only when someone uses the hall; unrelated sections are skipped. */
    public static int[] countBlocks(ServerLevel world, BlockPos hall, List<Need> needs) {
        int[] counts = new int[needs.size()];
        if (counts.length == 0) return counts;
        Map<BlockState, int[]> known = new Reference2ObjectOpenHashMap<>();
        int r = CobblesteadConfig.radius();
        int minY = Math.max(world.getMinBuildHeight(), hall.getY() - r);
        int maxY = Math.min(world.getMaxBuildHeight() - 1, hall.getY() + r);
        for (int cx = SectionPos.blockToSectionCoord(hall.getX() - r); cx <= SectionPos.blockToSectionCoord(hall.getX() + r); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(hall.getZ() - r); cz <= SectionPos.blockToSectionCoord(hall.getZ() + r); cz++) {
                LevelChunk chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                int x0 = Math.max(cx << 4, hall.getX() - r), x1 = Math.min((cx << 4) + 15, hall.getX() + r);
                int z0 = Math.max(cz << 4, hall.getZ() - r), z1 = Math.min((cz << 4) + 15, hall.getZ() + r);
                for (int sy = SectionPos.blockToSectionCoord(minY); sy <= SectionPos.blockToSectionCoord(maxY); sy++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(state -> matching(state, needs, known) != NONE)) continue;
                    int y0 = Math.max(sy << 4, minY), y1 = Math.min((sy << 4) + 15, maxY);
                    if (x1 - x0 == 15 && z1 - z0 == 15 && y1 - y0 == 15) {
                        section.getStates().count((state, n) -> add(counts, matching(state, needs, known), n));
                        continue;
                    }
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                add(counts, matching(section.getBlockState(x & 15, y & 15, z & 15), needs, known), 1);
                            }
                        }
                    }
                }
            }
        }
        return counts;
    }

    private static final int[] NONE = {};

    /** Which needs a block counts for. Remembered per kind of block, since an area holds few kinds and many blocks. */
    private static int[] matching(BlockState state, List<Need> needs, Map<BlockState, int[]> known) {
        int[] found = known.get(state);
        if (found == null) {
            found = IntStream.range(0, needs.size()).filter(i -> needs.get(i).matches(state)).toArray();
            if (found.length == 0) found = NONE;
            known.put(state, found);
        }
        return found;
    }

    private static void add(int[] counts, int[] which, int n) {
        for (int i : which) counts[i] += n;
    }

    /** Levels the camp up when nothing is missing, then shows its state on the player's screen. */
    public static void visit(ServerPlayer player, Camp camp) {
        award(player.server, camp);
        ServerLevel world = player.serverLevel();
        HallView view = view(world, player, camp);
        if (view.next().isPresent() && view.next().get().ready()) {
            levelUp(world, camp, CampLevels.get(camp.level + 1));
            view = view(world, player, camp);
        }
        PacketDistributor.sendToPlayer(player, view);
    }

    public static HallView view(ServerLevel world, ServerPlayer player, Camp camp) {
        CampLevel current = CampLevels.get(camp.level), next = CampLevels.get(camp.level + 1);
        return new HallView(camp.hall, camp.level, current == null ? Component.empty() : current.name(), Math.max(CampLevels.last(), camp.level),
            Optional.ofNullable(next).map(goal -> new HallView.Goal(goal.level(), goal.name(), checklist(world, player, camp, goal),
                goal.unlocks().isEmpty() ? Optional.empty() : Optional.of(JobGate.names(goal.unlocks())), goal.improves())));
    }

    private static void levelUp(ServerLevel world, Camp camp, CampLevel reached) {
        camp.level = reached.level();
        camp.delivered.clear();
        CampData.get(world.getServer()).setDirty();
        MinecraftServer server = world.getServer();
        tell(server, camp, levelMessage(reached));
        if (!reached.unlocks().isEmpty()) {
            tell(server, camp, Component.translatable("cobblestead.unlocked", JobGate.names(reached.unlocks())).withStyle(ChatFormatting.AQUA));
        }
        reached.improves().ifPresent(text -> tell(server, camp, Component.translatable("cobblestead.improved", text).withStyle(ChatFormatting.AQUA)));
        BlockPos hall = camp.hall;
        world.playSound(null, hall, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.7f, 1f);
        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, hall.getX() + 0.5, hall.getY() + 1.2, hall.getZ() + 0.5, 40, 0.8, 0.6, 0.8, 0);
        award(world.getServer(), camp);
    }

    private static Component levelMessage(CampLevel reached) {
        return Component.translatable("cobblestead.levelup", reached.level(), reached.name()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
    }

    private static void tell(MinecraftServer server, Camp camp, Component text) {
        for (ServerPlayer member : Teams.online(server, camp.owner)) member.sendSystemMessage(text);
    }

    public static void award(MinecraftServer server, Camp camp) {
        for (ServerPlayer member : Teams.online(server, camp.owner)) award(member, camp);
    }

    /** Gives the advancement of every level reached. Quests check these. */
    public static void award(ServerPlayer player, Camp camp) {
        for (int level = 1; level <= camp.level; level++) {
            AdvancementHolder advancement = advancement(player.server, level);
            if (advancement == null) continue;
            for (String criterion : player.getAdvancements().getOrStartProgress(advancement).getRemainingCriteria()) {
                player.getAdvancements().award(advancement, criterion);
            }
        }
    }

    /** An operator set the level: online members lose the advancements above it, or their next camp would start there. */
    static void setLevel(MinecraftServer server, Camp camp, int level) {
        camp.level = level;
        camp.delivered.clear();
        CampData.get(server).setDirty();
        for (ServerPlayer member : Teams.online(server, camp.owner)) {
            for (int above = level + 1; above <= CampLevels.last(); above++) {
                AdvancementHolder advancement = advancement(server, above);
                if (advancement == null) continue;
                for (String criterion : completed(member, advancement)) member.getAdvancements().revoke(advancement, criterion);
            }
            award(member, camp);
        }
    }

    private static List<String> completed(ServerPlayer player, AdvancementHolder advancement) {
        List<String> done = new ArrayList<>();
        player.getAdvancements().getOrStartProgress(advancement).getCompletedCriteria().forEach(done::add);
        return done;
    }

    private Camps() {}
}
