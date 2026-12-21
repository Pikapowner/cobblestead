package com.cobblestead;

import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class CobblesteadConfig {
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.IntValue RADIUS;
    private static final ModConfigSpec.BooleanValue LOCK_JOBS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        RADIUS = b.comment("How far a camp reaches from its hall, in blocks, in every direction. Pastures and buildings inside count.")
            .defineInRange("campRadius", 64, 8, 128);
        LOCK_JOBS = b.comment("Whether jobs wait for their camp level. When false, camps still level up but every job works everywhere.")
            .define("lockJobs", true);
        SPEC = b.build();
    }

    // Plain copies, because workers read these every tick.
    private static volatile int radius = 64;
    private static volatile boolean lockJobs = true;

    public static int radius() {
        return radius;
    }

    public static boolean lockJobs() {
        return lockJobs;
    }

    static void changed(ModConfigEvent event) {
        if (event instanceof ModConfigEvent.Unloading || event.getConfig().getSpec() != SPEC) return;
        radius = RADIUS.get();
        lockJobs = LOCK_JOBS.get();
    }

    private CobblesteadConfig() {}
}
