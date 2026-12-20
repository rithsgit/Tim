package com.example.addon.utils.exploration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;

class TunnelersHaloTest {
    @Test
    void shaftAtEitherChunkEdgeRequiresLoadedNeighbourWalls() throws Exception {
        ClassLoader loader = getClass().getClassLoader();
        boolean mojang = loader.getResource("net/minecraft/world/level/block/Blocks.class") != null;
        Assumptions.assumeTrue(mojang, "Yarn's remapped Minecraft registries cannot bootstrap in the unit-test JVM");
        Class<?> constants = Class.forName("net.minecraft.SharedConstants");
        constants.getMethod(mojang ? "tryDetectVersion" : "createGameVersion").invoke(null);
        Class.forName(mojang ? "net.minecraft.server.Bootstrap" : "net.minecraft.Bootstrap")
            .getMethod(mojang ? "bootStrap" : "initialize").invoke(null);
        Class<?> blocks = Class.forName(mojang ? "net.minecraft.world.level.block.Blocks" : "net.minecraft.block.Blocks");
        Object stoneBlock = blocks.getField("STONE").get(null);
        Object airBlock = blocks.getField("AIR").get(null);
        Method stateMethod = stoneBlock.getClass().getMethod(mojang ? "defaultBlockState" : "getDefaultState");
        Object stone = stateMethod.invoke(stoneBlock), air = stateMethod.invoke(airBlock);
        Class<?> state = Class.forName(mojang ? "net.minecraft.world.level.block.state.BlockState" : "net.minecraft.block.BlockState");
        Class<?> sectionArray = Array.newInstance(state, 0, 0).getClass();
        Class<?> snapshot = Class.forName("com.example.addon.modules.exploration.Tunnelers$ChunkSnapshot");
        Constructor<?> snapshotCtor = snapshot.getDeclaredConstructor(sectionArray, int.class, int.class, int.class, int.class);
        snapshotCtor.setAccessible(true);
        Class<?> context = Class.forName("com.example.addon.modules.exploration.Tunnelers$ScanContext");
        Constructor<?> contextCtor = context.getDeclaredConstructor(Array.newInstance(snapshot, 0).getClass(),
            int.class, int.class, int.class, int.class, int.class);
        contextCtor.setAccessible(true);
        Method hole = Class.forName("com.example.addon.modules.exploration.Tunnelers")
            .getDeclaredMethod("isHole", int.class, int.class, int.class, context, int.class);
        hole.setAccessible(true);

        for (int axis = 0; axis < 2; axis++) for (int edge : new int[]{0, 15}) {
            int x = axis == 0 ? edge : 8;
            int z = axis == 0 ? 8 : edge;
            Object sections = Array.newInstance(state, 1, 4096);
            Object[] center = (Object[]) Array.get(sections, 0);
            Arrays.fill(center, stone);
            for (int y = 1; y <= 4; y++) center[x + z * 16 + y * 256] = air;
            Object snapshots = Array.newInstance(snapshot, 9);
            Array.set(snapshots, 4, snapshotCtor.newInstance(sections, 0, 0, 16, 16));
            Object missing = contextCtor.newInstance(snapshots, 0, 0, 16, 0, 0);
            assertFalse((boolean) hole.invoke(null, x, 4, z, missing, 4));

            int width = edge == 0 ? 1 : 5;
            int widthX = axis == 0 ? width : 16;
            int widthZ = axis == 0 ? 16 : width;
            Object neighbours = Array.newInstance(state, 1, widthX * widthZ * 16);
            Arrays.fill((Object[]) Array.get(neighbours, 0), stone);
            int index = axis == 0 ? (edge == 0 ? 1 : 7) : (edge == 0 ? 3 : 5);
            Array.set(snapshots, index, snapshotCtor.newInstance(neighbours,
                axis == 0 && edge == 0 ? 15 : 0, axis == 1 && edge == 0 ? 15 : 0, widthX, widthZ));
            Object loaded = contextCtor.newInstance(snapshots, 0, 0, 16, 0, 0);
            assertTrue((boolean) hole.invoke(null, x, 4, z, loaded, 4));
        }
    }
}
