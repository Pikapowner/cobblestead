package com.cobblestead;

import accieo.cobbleworkers.job.JobRegistry;
import accieo.cobbleworkers.job.context.JobContextManager;
import accieo.cobbleworkers.job.context.JobState;
import accieo.cobbleworkers.job.definition.Job;
import com.cobblemon.mod.common.block.entity.PokemonPastureBlockEntity;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Decides which Cobbleworkers jobs a camp may do. */
public final class JobGate {
    /**
     * Runs for every worker on every tick, so it stays cheap: no world access, no saved data, and nothing
     * allocated unless a job is locked. A locked job then costs Cobbleworkers nothing at all.
     */
    public static List<Job> filter(List<Job> jobs, Level world, BlockPos pasture, PokemonEntity worker) {
        int count = jobs.size();
        if (count == 0 || !CobblesteadConfig.lockJobs()) return jobs;
        int camp = Halls.levelAt(world, pasture);
        if (camp >= CampLevels.highest()) return jobs;
        List<Job> allowed = null;
        for (int i = 0; i < count; i++) {
            Job job = jobs.get(i);
            boolean keep = CampLevels.levelFor(job.getId()) <= camp || Halls.justRemoved(world) && busy(job, pasture, worker);
            if (keep) {
                if (allowed != null) allowed.add(job);
            } else if (allowed == null) {
                allowed = new ArrayList<>(count - 1);
                for (int k = 0; k < i; k++) allowed.add(jobs.get(k));
            }
        }
        return allowed == null ? jobs : allowed;
    }

    /** A worker already carrying something finishes the job, so removing the hall never eats items. */
    private static boolean busy(Job job, BlockPos pasture, PokemonEntity worker) {
        return JobContextManager.INSTANCE.get(worker, job, pasture).getState() != JobState.IDLE;
    }

    /** Jobs this Pasture's Pokémon could do if the camp were bigger, with the level each needs; null if none. */
    public static Component lockedIn(ServerLevel level, PokemonPastureBlockEntity pasture) {
        if (!CobblesteadConfig.lockJobs()) return null;
        int camp = Halls.levelAt(level, pasture.getBlockPos());
        TreeMap<Integer, List<String>> locked = new TreeMap<>();
        for (Job job : JobRegistry.INSTANCE.all()) {
            int needed = CampLevels.levelFor(job.getId());
            if (needed <= camp) continue;
            for (var tether : pasture.getTetheredPokemon()) {
                var pokemon = tether.getPokemon();
                PokemonEntity entity = pokemon == null ? null : pokemon.getEntity();
                if (entity != null && job.getRequirements().matches(entity)) {
                    locked.computeIfAbsent(needed, l -> new ArrayList<>()).add(job.getId());
                    break;
                }
            }
        }
        if (locked.isEmpty()) return null;
        MutableComponent text = Component.translatable("cobblestead.locked");
        locked.forEach((needed, ids) -> text.append("\n").append(Component.translatable("cobblestead.locked.line", needed, names(ids))));
        return text;
    }

    public static Component name(String job) {
        ResourceLocation id = ResourceLocation.parse(job);
        return Component.translatableWithFallback("cobblestead.job." + id.getNamespace() + "." + id.getPath(), id.getPath().replace('_', ' '));
    }

    /** "Mints, Amethyst". Jobs that share a name, such as the three tumblestones, are listed once. */
    public static Component names(List<String> jobs) {
        MutableComponent list = Component.empty();
        List<String> seen = new ArrayList<>();
        for (String job : jobs) {
            Component name = name(job);
            if (seen.contains(name.getString())) continue;
            if (!seen.isEmpty()) list.append(", ");
            seen.add(name.getString());
            list.append(name);
        }
        return list;
    }

    private JobGate() {}
}
