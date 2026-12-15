package com.okonu.flipflix;

import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ServiceCatalogTest {
    private static final class Request {
        final String path; final CatalogApi.Result callback;
        Request(String path, CatalogApi.Result callback) { this.path = path; this.callback = callback; }
    }
    private static final class FakeApi extends CatalogApi {
        final List<Request> requests = new ArrayList<>();
        @Override void object(String path, Result callback) { requests.add(new Request(path, callback)); }
    }
    private final FakeApi api = new FakeApi();
    @After public void close() { api.close(); }
    private JSONObject page(int firstId, int count, int popularity, int totalPages) throws Exception {
        JSONArray titles = new JSONArray();
        for (int i = 0; i < count; i++) titles.put(new JSONObject().put("id", firstId + i)
            .put("title", "Title " + (firstId + i)).put("popularity", popularity - i * 2)
            .put("poster_path", "/poster.jpg").put("backdrop_path", "/backdrop.jpg"));
        return new JSONObject().put("results", titles).put("total_pages", totalPages);
    }
    @Test public void serviceQueriesKeepRegionSubscriptionAndPopularitySeparateFromPlayback() {
        assertEquals(6, ServiceCatalog.SERVICES.length);
        for (ServiceCatalog.Service service : ServiceCatalog.SERVICES) for (String kind : new String[]{"movie", "tv"}) {
            Uri query = Uri.parse(service.path(kind) + "3");
            assertEquals("/api/tmdb/discover/" + kind, query.getPath());
            assertEquals("US", query.getQueryParameter("watch_region"));
            assertEquals(String.valueOf(service.id), query.getQueryParameter("with_watch_providers"));
            assertEquals("flatrate", query.getQueryParameter("with_watch_monetization_types"));
            assertEquals("popularity.desc", query.getQueryParameter("sort_by"));
            assertEquals("false", query.getQueryParameter("include_adult"));
            assertEquals("3", query.getQueryParameter("page"));
            assertNull(query.getQueryParameter("with_genres")); assertNull(query.getQueryParameter("with_networks"));
            assertSame(service, ServiceCatalog.find(service.title()));
            assertEquals(service.name, service.title());
            assertSame("Old saved route names still resolve", service, ServiceCatalog.find("Popular on " + service.name));
        }
        assertNull(ServiceCatalog.find("Rift")); assertNull(ServiceCatalog.find("Crime TV"));
    }
    @Test public void mergesIndependentPagesInPopularityOrderAndRetainsMediaType() throws Exception {
        ServiceCatalog.Feed feed = new ServiceCatalog.Feed(ServiceCatalog.SERVICES[0]);
        List<JSONObject> pages = new ArrayList<>();
        CatalogApi.Result result = (data, error) -> { assertNull(error); pages.add(data); };
        feed.load(api, result); feed.load(api, result); assertEquals(1, api.requests.size());
        api.requests.get(0).callback.done(page(1, 20, 400, 2), null);
        api.requests.get(1).callback.done(page(1, 20, 399, 2), null);
        assertEquals(1, pages.size());
        feed.load(api, result);
        // Before choosing the last TV title, refill movie lookahead to compare
        // the next candidate. The second combined page is not committed yet.
        assertEquals(1, pages.size()); assertEquals(3, api.requests.size());
        assertTrue(api.requests.get(2).path.endsWith("page=2"));
        api.requests.get(2).callback.done(page(21, 20, 360, 2), null);
        assertEquals(2, pages.size());
        feed.load(api, result);
        assertTrue(api.requests.get(3).path.endsWith("page=2"));
        api.requests.get(3).callback.done(page(21, 20, 359, 2), null);
        feed.load(api, result);
        assertEquals(4, pages.size()); assertEquals(4, api.requests.size());
        java.util.Set<String> identities = new java.util.HashSet<>();
        double previous = Double.MAX_VALUE;
        for (JSONObject response : pages) {
            JSONArray titles = response.getJSONArray("results"); assertEquals(20, titles.length());
            for (int i = 0; i < titles.length(); i++) {
                JSONObject title = titles.getJSONObject(i);
                assertTrue(title.getDouble("popularity") <= previous); previous = title.getDouble("popularity");
                assertTrue(identities.add(title.getString("media_type") + ":" + title.getInt("id")));
            }
        }
        assertEquals(80, identities.size());
        assertEquals(4, pages.get(3).getInt("total_pages"));
    }
    @Test public void failureRollsBackBothFeedsAndRetryRetainsEveryTitle() throws Exception {
        ServiceCatalog.Feed feed = new ServiceCatalog.Feed(ServiceCatalog.SERVICES[1]);
        List<Exception> errors = new ArrayList<>(); List<JSONObject> pages = new ArrayList<>();
        CatalogApi.Result result = (data, error) -> { if (error != null) errors.add(error); else pages.add(data); };
        feed.load(api, result);
        api.requests.get(0).callback.done(page(10, 2, 100, 1), null);
        api.requests.get(1).callback.done(null, new java.io.IOException("offline"));
        assertEquals(1, errors.size()); assertTrue(pages.isEmpty());
        feed.load(api, result);
        assertEquals(api.requests.get(0).path, api.requests.get(2).path);
        api.requests.get(2).callback.done(page(10, 2, 100, 1), null);
        api.requests.get(3).callback.done(page(10, 1, 99, 1), null);
        assertEquals(3, pages.get(0).getJSONArray("results").length());
        assertEquals(1, pages.get(0).getInt("total_pages"));
    }
    @Test public void emptyAndMalformedResponsesNeverFallBackToUnfilteredTitles() throws Exception {
        ServiceCatalog.Feed feed = new ServiceCatalog.Feed(ServiceCatalog.SERVICES[0]);
        List<JSONObject> pages = new ArrayList<>(); List<Exception> errors = new ArrayList<>();
        CatalogApi.Result result = (data, error) -> { if (error != null) errors.add(error); else pages.add(data); };
        feed.load(api, result); api.requests.get(0).callback.done(new JSONObject(), null);
        assertEquals(1, errors.size()); assertEquals(1, api.requests.size());
        feed.load(api, result); api.requests.get(1).callback.done(page(0, 0, 0, 0), null);
        api.requests.get(2).callback.done(page(0, 0, 0, 0), null);
        assertEquals(0, pages.get(0).getJSONArray("results").length());
        assertEquals(1, pages.get(0).getInt("total_pages"));
        for (Request request : api.requests) assertTrue(request.path.contains("with_watch_providers=8"));
    }
    @Test public void closedFeedIgnoresLateResponsesAndDoesNotFetchMore() throws Exception {
        ServiceCatalog.Feed feed = new ServiceCatalog.Feed(ServiceCatalog.SERVICES[0]);
        feed.load(api, (data, error) -> fail("Closed feed delivered a result"));
        feed.close(); api.requests.get(0).callback.done(page(1, 20, 100, 2), null);
        assertEquals(1, api.requests.size());
    }
    @Test public void unsortedProxyPagesAreNormalizedBeforeMerging() throws Exception {
        ServiceCatalog.Feed feed = new ServiceCatalog.Feed(ServiceCatalog.SERVICES[0]);
        List<JSONObject> pages = new ArrayList<>();
        feed.load(api, (data, error) -> { assertNull(error); pages.add(data); });
        JSONObject movies = page(1, 3, 100, 1);
        movies.getJSONArray("results").getJSONObject(0).put("popularity", 1);
        api.requests.get(0).callback.done(movies, null);
        api.requests.get(1).callback.done(page(1, 2, 97, 1), null);
        JSONArray entries = pages.get(0).getJSONArray("results");
        assertEquals(5, entries.length());
        double previous = Double.MAX_VALUE;
        for (int i = 0; i < entries.length(); i++) {
            double score = entries.getJSONObject(i).getDouble("popularity");
            assertTrue(score <= previous); previous = score;
        }
    }
    @Test public void cardsPreferRealPostersIncludingOldLibrarySavesAndKeepHeroSeparate() throws Exception {
        DiscoveryItem item = new DiscoveryItem();
        item.thumbnail = "https://image.tmdb.org/t/p/w500/old-backdrop.jpg";
        item.heroImage = "https://image.tmdb.org/t/p/w1280/hero.jpg";
        item.catalog = new JSONObject().put("poster_path", "/portrait.jpg");
        DiscoveryItem restored = DiscoveryItem.from(item.json());
        assertEquals("https://image.tmdb.org/t/p/w500/portrait.jpg", PosterArtwork.card(restored));
        assertEquals(item.heroImage, restored.heroImage); assertFalse(PosterArtwork.contain(restored));
        restored.catalog.remove("poster_path");
        assertEquals(item.thumbnail, PosterArtwork.card(restored)); assertTrue(PosterArtwork.contain(restored));
        restored.catalog.put("poster_path", JSONObject.NULL);
        assertEquals(item.thumbnail, PosterArtwork.card(restored)); assertTrue(PosterArtwork.contain(restored));
        restored.live = true; assertTrue(PosterArtwork.contain(restored));
        assertEquals("", PosterArtwork.url(""));
    }
}
