package com.okonu.flipflix;

import org.json.JSONObject;

/** Posters belong to cards; widescreen backdrops remain exclusive to heroes. */
final class PosterArtwork {
    static String path(JSONObject catalog) {
        return catalog == null || catalog.isNull("poster_path") ? "" : catalog.optString("poster_path", "");
    }
    static String url(String path) { return path == null || path.isEmpty() ? "" : "https://image.tmdb.org/t/p/w500" + path; }
    static String card(DiscoveryItem item) {
        String poster = path(item.catalog);
        return !poster.isEmpty() ? url(poster) : item.thumbnail;
    }
    static boolean contain(DiscoveryItem item) { return item.live || path(item.catalog).isEmpty(); }
}
