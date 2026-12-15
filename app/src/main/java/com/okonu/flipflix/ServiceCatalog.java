package com.okonu.flipflix;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Regional subscription discovery only. Never used to select a playback source. */
final class ServiceCatalog {
    static final String REGION = "US";
    static final String CREDIT = "US subscription catalog | Availability by JustWatch";
    // Curated direct-service IDs verified against both provider lists on 2026-12-03.
    // Excludes rental storefronts and third-party channel subscriptions.
    static final Service[] SERVICES = {
        new Service("Netflix", 8), new Service("HBO Max", 1899),
        new Service("Prime Video", 9), new Service("Disney+", 337),
        new Service("Hulu", 15), new Service("Apple TV", 350)
    };
    static final class Service {
        final String name;
        final int id;
        Service(String name, int id) { this.name = name; this.id = id; }
        String title() { return name; }
        String path(String kind) {
            if (!kind.equals("movie") && !kind.equals("tv")) throw new IllegalArgumentException("Unsupported catalog");
            return "/api/tmdb/discover/" + kind + "?watch_region=" + REGION + "&with_watch_providers=" + id
                + "&with_watch_monetization_types=flatrate&sort_by=popularity.desc&include_adult=false&page=";
        }
    }
    static Service find(String title) {
        for (Service service : SERVICES) if (service.title().equals(title) || ("Popular on " + service.name).equals(title)) return service;
        return null;
    }
    private static double popularity(JSONObject item) {
        double value = item.optDouble("popularity", 0);
        return Double.isNaN(value) || Double.isInfinite(value) ? 0 : value;
    }

    /** Merge two independently paginated popularity-ordered feeds, without losing
     * buffered titles or advancing either cursor if a request fails. */
    static final class Feed {
        private final Service service;
        private Stream movies = new Stream("movie"), shows = new Stream("tv");
        private Set<String> seen = new HashSet<>();
        private int page;
        private boolean loading;
        private boolean closed;
        Feed(Service service) { this.service = service; }
        void close() { closed = true; }
        private static final class Stream {
            final String kind;
            final ArrayDeque<JSONObject> items = new ArrayDeque<>();
            int next = 1;
            boolean complete;
            Stream(String kind) { this.kind = kind; }
            Stream(Stream previous) {
                kind = previous.kind; items.addAll(previous.items);
                next = previous.next; complete = previous.complete;
            }
        }
        void load(CatalogApi api, CatalogApi.Result callback) {
            if (loading || closed) return;
            loading = true;
            new Batch(api, callback).pump();
        }
        private final class Batch {
            final CatalogApi api;
            final CatalogApi.Result callback;
            final Stream movie = new Stream(movies), tv = new Stream(shows);
            final Set<String> keys = new HashSet<>(seen);
            final JSONArray output = new JSONArray();
            boolean finished;
            Batch(CatalogApi api, CatalogApi.Result callback) { this.api = api; this.callback = callback; }
            void pump() {
                if (finished || closed) return;
                while (output.length() < 20) {
                    if (movie.items.isEmpty() && !movie.complete) { fetch(movie); return; }
                    if (tv.items.isEmpty() && !tv.complete) { fetch(tv); return; }
                    if (movie.items.isEmpty() && tv.items.isEmpty()) break;
                    Stream chosen = tv.items.isEmpty() || (!movie.items.isEmpty()
                        && popularity(movie.items.peek()) >= popularity(tv.items.peek())) ? movie : tv;
                    JSONObject item = chosen.items.remove();
                    if (keys.add(chosen.kind + ":" + item.optInt("id"))) output.put(item);
                }
                try {
                    boolean complete = movie.complete && tv.complete && movie.items.isEmpty() && tv.items.isEmpty();
                    JSONObject result = new JSONObject().put("results", output).put("page", page + 1)
                        .put("total_pages", complete ? page + 1 : page + 2);
                    movies = movie; shows = tv; seen = keys; page++;
                    finished = true; loading = false; callback.done(result, null);
                } catch (org.json.JSONException error) { fail(error); }
            }
            void fetch(Stream stream) {
                try { api.object(service.path(stream.kind) + stream.next, (data, error) -> {
                    if (finished || closed) return;
                    if (error != null) { fail(error); return; }
                    JSONArray entries = data == null ? null : data.optJSONArray("results");
                    if (entries == null) { fail(new java.io.IOException("Service catalog returned no results field")); return; }
                    try {
                        ArrayList<JSONObject> ordered = new ArrayList<>();
                        for (int i = 0; i < entries.length(); i++) {
                            JSONObject entry = entries.optJSONObject(i);
                            if (entry == null || entry.optInt("id") <= 0) continue;
                            JSONObject item = new JSONObject(entry.toString()).put("media_type", stream.kind);
                            ordered.add(item);
                        }
                        // The proxy can return a page out of score order even
                        // with sort_by=popularity.desc. Normalize before merging.
                        java.util.Collections.sort(ordered, (a, b) -> Double.compare(popularity(b), popularity(a)));
                        stream.items.addAll(ordered);
                        stream.complete = entries.length() == 0 || stream.next >= Math.min(500, data.optInt("total_pages", 1));
                        stream.next++;
                        pump();
                    } catch (org.json.JSONException failure) { fail(failure); }
                }); } catch (java.util.concurrent.RejectedExecutionException error) { fail(error); }
            }
            void fail(Exception error) {
                finished = true; loading = false; callback.done(null, error);
            }
        }
    }
}
