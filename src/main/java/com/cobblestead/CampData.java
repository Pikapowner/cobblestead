package com.cobblestead;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Every camp of the world. A camp belongs to a team, not to the block, so moving the hall keeps its level. */
public final class CampData extends SavedData {
    public static final class Camp {
        public UUID owner;
        public final UUID founder;
        public int level = 1;
        /** Supplies already handed in for the next level. */
        public final Map<String, Integer> delivered = new HashMap<>();
        /** Where the hall stands; null while it's picked up. */
        public ResourceKey<Level> dimension;
        public BlockPos hall;

        Camp(UUID owner, UUID founder) {
            this.owner = owner;
            this.founder = founder;
        }

        public boolean isAt(Level world, BlockPos pos) {
            return hall != null && hall.equals(pos) && world.dimension().equals(dimension);
        }

        public boolean covers(Level world, BlockPos pos, int radius) {
            return hall != null && world.dimension().equals(dimension) && Math.abs(hall.getX() - pos.getX()) <= radius
                && Math.abs(hall.getY() - pos.getY()) <= radius && Math.abs(hall.getZ() - pos.getZ()) <= radius;
        }
    }

    private final Map<UUID, Camp> camps = new LinkedHashMap<>();

    public static CampData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(CampData::new, CampData::load, null), "cobblestead_camps");
    }

    public Collection<Camp> all() {
        return camps.values();
    }

    public Camp of(UUID owner) {
        return camps.get(owner);
    }

    public Camp create(UUID owner, UUID founder) {
        Camp camp = camps.computeIfAbsent(owner, id -> new Camp(id, founder));
        setDirty();
        return camp;
    }

    /** The best camp this player founded whose party no longer exists, or null. */
    public Camp abandonedBy(UUID founder) {
        Camp best = null;
        for (Camp camp : camps.values()) {
            if (camp.founder.equals(founder) && !camp.owner.equals(founder) && !Teams.exists(camp.owner) && (best == null || camp.level > best.level)) best = camp;
        }
        return best;
    }

    /** Hands a camp to another team: a solo player joins a party that has none, or a party ended. */
    public void transfer(Camp camp, UUID owner) {
        camps.remove(camp.owner);
        camp.owner = owner;
        camps.put(owner, camp);
        setDirty();
    }

    public Camp withHallAt(Level world, BlockPos pos) {
        for (Camp camp : camps.values()) if (camp.isAt(world, pos)) return camp;
        return null;
    }

    /** Every change to a camp goes through here: it saves the world's camps and refreshes what workers read. */
    @Override
    public void setDirty() {
        super.setDirty();
        Halls.rebuild(camps.values());
    }

    private static CampData load(CompoundTag tag, HolderLookup.Provider registries) {
        CampData data = new CampData();
        for (Tag entry : tag.getList("camps", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) entry;
            Camp camp = new Camp(t.getUUID("owner"), t.getUUID("founder"));
            camp.level = Math.max(1, t.getInt("level"));
            CompoundTag delivered = t.getCompound("delivered");
            for (String key : delivered.getAllKeys()) camp.delivered.put(key, delivered.getInt(key));
            if (t.contains("hall")) {
                camp.hall = BlockPos.of(t.getLong("hall"));
                camp.dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dimension")));
            }
            data.camps.put(camp.owner, camp);
        }
        Halls.rebuild(data.camps.values());
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Camp camp : camps.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("owner", camp.owner);
            t.putUUID("founder", camp.founder);
            t.putInt("level", camp.level);
            CompoundTag delivered = new CompoundTag();
            camp.delivered.forEach(delivered::putInt);
            t.put("delivered", delivered);
            if (camp.hall != null) {
                t.putLong("hall", camp.hall.asLong());
                t.putString("dimension", camp.dimension.location().toString());
            }
            list.add(t);
        }
        tag.put("camps", list);
        return tag;
    }
}
