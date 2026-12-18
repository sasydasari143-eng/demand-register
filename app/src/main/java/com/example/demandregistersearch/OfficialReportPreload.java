package com.example.demandregistersearch;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class OfficialReportPreload {
    interface Result {
        void ready(JSONObject report, String message);
    }

    interface Source {
        Runnable start(Result result);
    }

    private static final class Pending {
        final List<Result> listeners = new ArrayList<>();
        Runnable cancel;
    }

    private final Map<String, JSONObject> saved = new HashMap<>();
    private final Map<String, Pending> pending = new HashMap<>();

    boolean isReady(String key) {
        return saved.containsKey(key) && !pending.containsKey(key);
    }

    void load(String key, boolean refresh, Source source, Result listener) {
        Pending request = pending.get(key);
        if (request != null) {
            request.listeners.add(listener);
            return;
        }
        JSONObject cached = saved.get(key);
        if (!refresh && cached != null) {
            listener.ready(cached, "");
            return;
        }
        Pending started = new Pending();
        started.listeners.add(listener);
        pending.put(key, started);
        started.cancel = source.start((report, message) -> {
            if (pending.get(key) != started) return;
            pending.remove(key);
            if (report != null) saved.put(key, report);
            for (Result callback : started.listeners) callback.ready(report, message);
        });
    }

    void clear() {
        for (Pending request : pending.values()) request.cancel.run();
        pending.clear();
        saved.clear();
    }
}
