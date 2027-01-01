package com.example.addon.utils;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collections;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;

public final class ContainerMemory {
    public record Key(String world, String dimension, int x, int y, int z) {}
    private record Entry(Key key, String block) {}
    private record Cache(int version, List<Entry> entries) {}

    private final Path path;
    private final Map<Key, String> entries = new HashMap<>();
    private boolean dirty;

    public ContainerMemory(Path path) {
        this.path = path;
    }

    public void load() throws IOException {
        if (!Files.exists(path)) return;
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Cache cache = new Gson().fromJson(reader, Cache.class);
            if (cache == null || cache.version() != 1 || cache.entries() == null) {
                throw new IOException("Invalid container memory format");
            }
            Map<Key, String> loaded = new HashMap<>();
            for (Entry entry : cache.entries()) {
                if (entry == null || entry.key() == null || entry.key().world() == null
                    || entry.key().dimension() == null || entry.block() == null) {
                    throw new IOException("Invalid container memory entry");
                }
                loaded.put(entry.key(), entry.block());
            }
            entries.clear();
            entries.putAll(loaded);
        } catch (JsonParseException e) {
            throw new IOException("Invalid container memory JSON", e);
        }
    }

    public boolean contains(Key key, String block) {
        return block.equals(entries.get(key));
    }

    public Set<Key> keys() {
        return Collections.unmodifiableSet(entries.keySet());
    }

    public void remember(Key key, String block) {
        if (!block.equals(entries.put(key, block))) dirty = true;
    }

    public boolean forget(Key key) {
        if (entries.remove(key) == null) return false;
        dirty = true;
        return true;
    }

    public int clear(String world, String dimension) {
        int before = entries.size();
        entries.keySet().removeIf(key -> key.world().equals(world) && key.dimension().equals(dimension));
        int removed = before - entries.size();
        if (removed > 0) dirty = true;
        return removed;
    }

    public void save() throws IOException {
        if (!dirty) return;
        List<Entry> records = new ArrayList<>();
        entries.forEach((key, block) -> records.add(new Entry(key, block)));
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        Files.createDirectories(path.getParent());
        Files.writeString(temporary, new Gson().toJson(new Cache(1, records)), StandardCharsets.UTF_8);
        try {
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
        dirty = false;
    }
}
