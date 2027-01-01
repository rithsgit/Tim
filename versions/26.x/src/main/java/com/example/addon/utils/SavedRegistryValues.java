package com.example.addon.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

public final class SavedRegistryValues {
    private record Missing(int index, String id) {}

    private final List<Missing> missing = new ArrayList<>();
    private boolean single;

    public List<String> capture(List<String> values, boolean single, Predicate<String> available) {
        clear();
        this.single = single;
        List<String> present = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            String id = values.get(i);
            if (available.test(id)) present.add(id);
            else missing.add(new Missing(i, id));
        }
        return present;
    }

    public List<String> restore(List<String> values) {
        List<String> result = new ArrayList<>(values);
        for (Missing entry : missing) result.add(Math.min(entry.index(), result.size()), entry.id());
        return result;
    }

    public boolean hasMissing() {
        return !missing.isEmpty();
    }

    public boolean hasMissingSingle() {
        return single && hasMissing();
    }

    public static boolean isTrulyEmpty(Collection<?> values, boolean hasMissing) {
        return values.isEmpty() && !hasMissing;
    }

    public void clear() {
        missing.clear();
        single = false;
    }
}
