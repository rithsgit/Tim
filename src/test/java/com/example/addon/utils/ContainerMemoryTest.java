package com.example.addon.utils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ContainerMemoryTest {
    @TempDir Path directory;

    @Test
    void persistsAndSeparatesWorldsDimensionsAndBlockTypes() throws IOException {
        Path path = directory.resolve("memory.json");
        ContainerMemory.Key key = new ContainerMemory.Key("world-a", "overworld", 1, 2, 3);
        ContainerMemory.Key otherWorld = new ContainerMemory.Key("world-b", "overworld", 1, 2, 3);
        ContainerMemory.Key otherDimension = new ContainerMemory.Key("world-a", "nether", 1, 2, 3);
        ContainerMemory memory = new ContainerMemory(path);
        memory.remember(key, "minecraft:chest");
        memory.remember(otherWorld, "minecraft:barrel");
        memory.remember(otherDimension, "minecraft:hopper");
        memory.save();

        ContainerMemory loaded = new ContainerMemory(path);
        loaded.load();
        assertTrue(loaded.contains(key, "minecraft:chest"));
        assertFalse(loaded.contains(key, "minecraft:barrel"));
        assertTrue(loaded.contains(otherWorld, "minecraft:barrel"));
        assertTrue(loaded.contains(otherDimension, "minecraft:hopper"));
        assertEquals(1, loaded.clear("world-a", "overworld"));
        loaded.save();

        ContainerMemory reloaded = new ContainerMemory(path);
        reloaded.load();
        assertFalse(reloaded.contains(key, "minecraft:chest"));
        assertTrue(reloaded.contains(otherWorld, "minecraft:barrel"));
        assertTrue(reloaded.contains(otherDimension, "minecraft:hopper"));
        reloaded.forget(otherWorld);
        reloaded.save();
        loaded.load();
        assertFalse(loaded.contains(otherWorld, "minecraft:barrel"));
    }

    @Test
    void rejectsCorruptMemoryWithoutOverwritingIt() throws IOException {
        Path path = directory.resolve("memory.json");
        Files.writeString(path, "{invalid");
        ContainerMemory memory = new ContainerMemory(path);
        assertThrows(IOException.class, memory::load);
        assertEquals("{invalid", Files.readString(path));
    }
}
