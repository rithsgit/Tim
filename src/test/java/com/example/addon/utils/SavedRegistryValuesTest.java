package com.example.addon.utils;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SavedRegistryValuesTest {
    @Test
    void hidesMissingSelectionsAndRestoresThemInOrder() {
        SavedRegistryValues saved = new SavedRegistryValues();
        List<String> values = List.of("old:a", "new:a", "old:b", "new:b");
        List<String> visible = saved.capture(values, false, Set.of("old:a", "old:b")::contains);

        assertEquals(List.of("old:a", "old:b"), visible);
        assertTrue(saved.hasMissing());
        assertFalse(saved.hasMissingSingle());
        assertEquals(values, saved.restore(visible));
        assertEquals(List.of("old:b", "new:a", "new:b"), saved.restore(List.of("old:b")));
    }

    @Test
    void preservesAnUnavailableSingleUntilCleared() {
        SavedRegistryValues saved = new SavedRegistryValues();
        assertEquals(List.of(), saved.capture(List.of("new:block"), true, id -> false));
        assertTrue(saved.hasMissingSingle());
        assertEquals(List.of("new:block"), saved.restore(List.of()));

        saved.clear();
        assertFalse(saved.hasMissing());
        assertFalse(saved.hasMissingSingle());
        assertEquals(List.of("old:block"), saved.restore(List.of("old:block")));
    }

    @Test
    void reloadingOnNewerVersionMakesSelectionsAvailableAgain() {
        SavedRegistryValues saved = new SavedRegistryValues();
        saved.capture(List.of("old:item", "new:item"), false, "old:item"::equals);
        List<String> stored = saved.restore(List.of("old:item"));

        assertEquals(stored, saved.capture(stored, false, id -> true));
        assertFalse(saved.hasMissing());
    }

    @Test
    void hiddenOnlyListIsNotAnUnrestrictedEmptyList() {
        SavedRegistryValues saved = new SavedRegistryValues();
        List<String> visible = saved.capture(List.of("new:block"), false, id -> false);
        assertFalse(SavedRegistryValues.isTrulyEmpty(visible, saved.hasMissing()));
        saved.clear();
        assertTrue(SavedRegistryValues.isTrulyEmpty(visible, saved.hasMissing()));
        assertFalse(SavedRegistryValues.isTrulyEmpty(List.of("old:block"), false));
    }

    @Test
    void preservesListAndSingleIdsInMinecraftSettingTags() throws Exception {
        Method read = List.of(RegistrySettingCompat.class.getDeclaredMethods()).stream()
            .filter(method -> method.getName().equals("read")).findFirst().orElseThrow();
        Class<?> tagType = read.getParameterTypes()[0];
        Method write = RegistrySettingCompat.class.getMethod("write", tagType, boolean.class, List.class);
        Object tag = tagType.getConstructor().newInstance();

        List<String> original = List.of("minecraft:diamond", "minecraft:diamond_spear");
        write.invoke(null, tag, false, original);
        assertEquals(original, read.invoke(null, tag, false));

        SavedRegistryValues saved = new SavedRegistryValues();
        List<String> present = saved.capture(original, false, "minecraft:diamond"::equals);
        write.invoke(null, tag, false, saved.restore(present));
        assertEquals(original, read.invoke(null, tag, false));

        saved.capture(List.of("minecraft:diamond_spear"), true, id -> false);
        write.invoke(null, tag, true, saved.restore(List.of()));
        assertEquals(List.of("minecraft:diamond_spear"), read.invoke(null, tag, true));
    }

}
