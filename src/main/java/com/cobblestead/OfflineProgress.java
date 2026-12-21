package com.cobblestead;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Advancements of players who aren't online, from the file the game saves when they leave. Read again only when it changes. */
final class OfflineProgress {
    private record Saved(long time, long size, Set<String> done) {}

    private static final Map<UUID, Saved> CACHE = new HashMap<>();

    static boolean has(MinecraftServer server, UUID player, ResourceLocation advancement) {
        Path file = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(player + ".json");
        try {
            if (!Files.isRegularFile(file)) return false;
            long time = Files.getLastModifiedTime(file).toMillis(), size = Files.size(file);
            Saved saved = CACHE.get(player);
            if (saved == null || saved.time != time || saved.size != size) {
                saved = new Saved(time, size, read(file));
                CACHE.put(player, saved);
            }
            return saved.done.contains(advancement.toString());
        } catch (IOException | IllegalStateException e) {
            Cobblestead.LOGGER.warn("Couldn't read the advancements of {}: {}", player, e.toString());
            return false;
        }
    }

    /** The file maps each advancement to {"criteria": {...}, "done": true}. */
    private static Set<String> read(Path file) throws IOException {
        Set<String> done = new HashSet<>();
        try (JsonReader json = new JsonReader(Files.newBufferedReader(file))) {
            json.beginObject();
            while (json.hasNext()) {
                String id = json.nextName();
                if (json.peek() != JsonToken.BEGIN_OBJECT) {
                    json.skipValue();
                    continue;
                }
                json.beginObject();
                while (json.hasNext()) {
                    if (json.nextName().equals("done") && json.peek() == JsonToken.BOOLEAN) {
                        if (json.nextBoolean()) done.add(id);
                    } else {
                        json.skipValue();
                    }
                }
                json.endObject();
            }
        }
        return done;
    }

    static void clear() {
        CACHE.clear();
    }

    private OfflineProgress() {}
}
