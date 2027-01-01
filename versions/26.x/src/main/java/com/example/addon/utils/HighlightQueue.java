package com.example.addon.utils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HighlightQueue<K> {
    private record Request(int priority, String tie, Runnable render) {}

    private final Map<K, Request> requests = new HashMap<>();
    private final List<Runnable> after = new ArrayList<>();

    public void submit(K key, int priority, String tie, Runnable render) {
        Request next = new Request(priority, tie, render);
        requests.merge(key, next, (old, candidate) ->
            candidate.priority > old.priority || candidate.priority == old.priority && candidate.tie.compareTo(old.tie) < 0
                ? candidate : old);
    }

    public void after(Runnable render) {
        after.add(render);
    }

    public void clear() {
        requests.clear();
        after.clear();
    }

    public void flush() {
        List<Request> pending = new ArrayList<>(requests.values());
        pending.sort(java.util.Comparator.comparing(Request::tie));
        List<Runnable> finish = new ArrayList<>(after);
        clear();
        pending.forEach(request -> request.render.run());
        finish.forEach(Runnable::run);
    }
}
