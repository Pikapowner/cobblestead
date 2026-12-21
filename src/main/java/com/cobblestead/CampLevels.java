package com.cobblestead;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Loads the camp levels from datapacks. */
public final class CampLevels extends SimpleJsonResourceReloadListener {
    private static volatile Map<Integer, CampLevel> levels = Map.of();
    private static volatile Map<String, Integer> jobLevels = Map.of();
    private static volatile int highest = 1;

    public CampLevels() {
        super(new Gson(), "cobblestead/camp_levels");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Integer, CampLevel> loaded = new TreeMap<>();
        Map<String, Integer> jobs = new HashMap<>();
        files.forEach((id, json) -> CampLevel.CODEC.parse(JsonOps.INSTANCE, json)
            .resultOrPartial(error -> Cobblestead.LOGGER.error("Camp level {} ignored: {}", id, error))
            .ifPresent(level -> {
                if (loaded.putIfAbsent(level.level(), level) != null) {
                    Cobblestead.LOGGER.error("Camp level {} ignored: another file already defines level {}", id, level.level());
                    return;
                }
                level.unlocks().forEach(job -> jobs.merge(job, level.level(), Math::min));
            }));
        levels = loaded;
        jobLevels = jobs;
        highest = jobs.values().stream().max(Integer::compare).orElse(1);
        Cobblestead.LOGGER.info("Loaded {} camp levels covering {} jobs", loaded.size(), jobs.size());
    }

    /** The level's data, or null when the pack doesn't define it. */
    public static CampLevel get(int level) {
        return levels.get(level);
    }

    /** The last level that unlocks a job: a camp this big has nothing left to check. */
    public static int highest() {
        return highest;
    }

    /** Camp level a job needs. A job no file mentions is never locked. */
    public static int levelFor(String job) {
        return jobLevels.getOrDefault(job, 1);
    }

    public static List<CampLevel> all() {
        return List.copyOf(levels.values());
    }
}
