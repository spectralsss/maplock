package com.maplock;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Хранит заблокированные карты (id карты -> UUID владельца) в файле maplock.txt в папке мира. */
public final class LockStorage {
    private static final Map<Integer, UUID> LOCKS = new ConcurrentHashMap<>();
    private static Path file;

    private LockStorage() {}

    public static void load(MinecraftServer server) {
        LOCKS.clear();
        file = server.getWorldPath(LevelResource.ROOT).resolve("maplock.txt");
        if (!Files.exists(file)) return;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.trim().split("\\s+");
                if (p.length != 2) continue;
                try {
                    LOCKS.put(Integer.parseInt(p[0]), UUID.fromString(p[1]));
                } catch (IllegalArgumentException ignored) {}
            }
        } catch (IOException e) {
            MapLock.LOGGER.error("Не удалось прочитать maplock.txt", e);
        }
    }

    public static void unload() {
        LOCKS.clear();
        file = null;
    }

    private static void save() {
        if (file == null) return;
        List<String> lines = new ArrayList<>();
        LOCKS.forEach((id, owner) -> lines.add(id + " " + owner));
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            MapLock.LOGGER.error("Не удалось сохранить maplock.txt", e);
        }
    }

    public static boolean isLocked(int id) { return LOCKS.containsKey(id); }

    public static boolean isLocked(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        MapId id = stack.get(DataComponents.MAP_ID);
        return id != null && LOCKS.containsKey(id.id());
    }

    public static UUID owner(int id) { return LOCKS.get(id); }

    public static void lock(int id, UUID owner) { LOCKS.put(id, owner); save(); }

    public static void unlock(int id) { LOCKS.remove(id); save(); }

    public static Map<Integer, UUID> all() { return Map.copyOf(LOCKS); }
}
