package com.cobblestead;

import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * The standing halls above level 1, in flat arrays. Workers ask for their camp's level every tick, while halls
 * change a few times a day: {@link CampData} rebuilds this on every change, and reading it is a few comparisons.
 */
public final class Halls {
    /** How long workers may finish what they carry after a hall goes away: Cobbleworkers gives up on a delivery sooner. */
    private static final long GRACE_TICKS = 20 * 120;

    private record Index(ResourceKey<Level>[] dimension, int[] x, int[] y, int[] z, int[] level) {}

    @SuppressWarnings("unchecked")
    private static final Index EMPTY = new Index(new ResourceKey[0], new int[0], new int[0], new int[0], new int[0]);
    private static volatile Index index = EMPTY;
    private static volatile long graceUntil = Long.MIN_VALUE;

    @SuppressWarnings("unchecked")
    static void rebuild(Collection<CampData.Camp> camps) {
        var halls = camps.stream().filter(c -> c.hall != null && c.level > 1).toList();
        int n = halls.size();
        Index next = new Index(new ResourceKey[n], new int[n], new int[n], new int[n], new int[n]);
        for (int i = 0; i < n; i++) {
            CampData.Camp camp = halls.get(i);
            next.dimension[i] = camp.dimension;
            next.x[i] = camp.hall.getX();
            next.y[i] = camp.hall.getY();
            next.z[i] = camp.hall.getZ();
            next.level[i] = camp.level;
        }
        index = next;
    }

    /** Level of the best camp covering this spot; 1 where there's none, so a lone Pasture still does the basic jobs. */
    public static int levelAt(Level world, BlockPos pos) {
        Index halls = index;
        int n = halls.level.length;
        if (n == 0) return 1;
        int best = 1, radius = CobblesteadConfig.radius(), x = pos.getX(), y = pos.getY(), z = pos.getZ();
        ResourceKey<Level> dimension = world.dimension();
        for (int i = 0; i < n; i++) {
            if (Math.abs(halls.x[i] - x) <= radius && Math.abs(halls.z[i] - z) <= radius && Math.abs(halls.y[i] - y) <= radius
                && halls.level[i] > best && halls.dimension[i] == dimension) best = halls.level[i];
        }
        return best;
    }

    static void removed(long now) {
        graceUntil = now + GRACE_TICKS;
    }

    static boolean justRemoved(Level world) {
        long until = graceUntil;
        return until != Long.MIN_VALUE && world.getGameTime() < until;
    }

    /** Another world may be opened next in single-player. */
    static void clear() {
        index = EMPTY;
        graceUntil = Long.MIN_VALUE;
    }

    private Halls() {}
}
