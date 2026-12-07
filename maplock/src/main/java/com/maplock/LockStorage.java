package com.maplock;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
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

/**
 * Хранит защиту в папке мира:
 * maplock.txt — защищённые карты (id карты -> владелец),
 * maplock_areas.txt — защищённые зоны 128x128 (измерение;клетка X;клетка Z -> владелец).
 */
public final class LockStorage {
    private static final Map<Integer, UUID> LOCKS = new ConcurrentHashMap<>();
    private static final Map<String, UUID> AREAS = new ConcurrentHashMap<>();
    private static Path mapsFile;
    private static Path areasFile;

    private LockStorage() {}

    public static void load(MinecraftServer server) {
        unload();
        Path root = server.getWorldPath(LevelResource.ROOT);
        mapsFile = root.resolve("maplock.txt");
        areasFile = root.resolve("maplock_areas.txt");
        for (String[] p : read(mapsFile)) {
            try { LOCKS.put(Integer.parseInt(p[0]), UUID.fromString(p[1])); }
            catch (IllegalArgumentException ignored) {}
        }
        for (String[] p : read(areasFile)) {
            try { AREAS.put(p[0], UUID.fromString(p[1])); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    public static void unload() {
        LOCKS.clear();
        AREAS.clear();
        mapsFile = null;
        areasFile = null;
    }

    private static List<String[]> read(Path file) {
        List<String[]> out = new ArrayList<>();
        if (file == null || !Files.exists(file)) return out;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.trim().split("\\s+");
                if (p.length == 2) out.add(p);
            }
        } catch (IOException e) {
            MapLock.LOGGER.error("Не удалось прочитать " + file, e);
        }
        return out;
    }

    private static void write(Path file, Map<?, UUID> data) {
        if (file == null) return;
        List<String> lines = new ArrayList<>();
        data.forEach((k, owner) -> lines.add(k + " " + owner));
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            MapLock.LOGGER.error("Не удалось сохранить " + file, e);
        }
    }

    // ---------- карты ----------

    public static boolean isLocked(int id) { return LOCKS.containsKey(id); }

    public static boolean isLocked(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        MapId id = stack.get(DataComponents.MAP_ID);
        return id != null && LOCKS.containsKey(id.id());
    }

    public static UUID owner(int id) { return LOCKS.get(id); }

    public static void lock(int id, UUID owner) { LOCKS.put(id, owner); write(mapsFile, LOCKS); }

    public static void unlock(int id) { LOCKS.remove(id); write(mapsFile, LOCKS); }

    public static Map<Integer, UUID> all() { return Map.copyOf(LOCKS); }

    // ---------- зоны ----------

    /** Номер клетки карты 128x128 (так игра делит мир для новых карт). */
    public static int cell(int coord) { return Math.floorDiv(coord + 64, 128); }

    public static String areaKey(Level level, int x, int z) {
        String dim = level.dimension().toString().replaceAll("\\s+", "");
        return dim + ";" + cell(x) + ";" + cell(z);
    }

    public static UUID areaOwner(String key) { return AREAS.get(key); }

    public static void lockArea(String key, UUID owner) { AREAS.put(key, owner); write(areasFile, AREAS); }

    public static void unlockArea(String key) { AREAS.remove(key); write(areasFile, AREAS); }

    public static Map<String, UUID> allAreas() { return Map.copyOf(AREAS); }
}
