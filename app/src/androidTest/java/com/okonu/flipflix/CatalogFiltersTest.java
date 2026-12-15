package com.okonu.flipflix;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class CatalogFiltersTest {
    @Rule public ActivityTestRule<MainActivity> rule = new ActivityTestRule<>(MainActivity.class);
    private FakeApi fake;
    private Map<String, ?> saved;
    private MainActivity activity() { return rule.getActivity(); }
    private Instrumentation instrumentation() { return InstrumentationRegistry.getInstrumentation(); }
    private void main(Runnable action) { instrumentation().runOnMainSync(action); }
    private void key(int code) { instrumentation().sendKeyDownUpSync(code); instrumentation().waitForIdleSync(); }
    private Object field(Object object, String name) {
        try { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object); }
        catch (Exception e) { throw new AssertionError(e); }
    }
    private void set(String name, Object value) {
        try { Field f = MainActivity.class.getDeclaredField(name); f.setAccessible(true); f.set(activity(), value); }
        catch (Exception e) { throw new AssertionError(e); }
    }
    private Object invoke(String name, Object... args) {
        try {
            for (Method method : MainActivity.class.getDeclaredMethods()) {
                if (!method.getName().equals(name)) continue;
                method.setAccessible(true); return method.invoke(activity(), args);
            }
            throw new NoSuchMethodException(name);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    @SuppressWarnings("unchecked") private List<Button> buttons() { return (List<Button>) field(activity(), "filterButtons"); }
    @SuppressWarnings("unchecked") private List<View> tiles() { return (List<View>) field(field(activity(), "fullCollection"), "tiles"); }
    private CatalogFilters filters() { return (CatalogFilters) field(activity(), "activeFilters"); }
    private TextView status() { return (TextView) field(activity(), "collectionStatus"); }
    private Button more() { return (Button) field(activity(), "loadMoreButton"); }
    private SharedPreferences prefs() { return activity().getSharedPreferences("catalog_filters", 0); }

    private static final class Request {
        final String path; final CatalogApi.Result callback;
        Request(String path, CatalogApi.Result callback) { this.path = path; this.callback = callback; }
    }
    private static final class FakeApi extends CatalogApi {
        final List<Request> requests = new ArrayList<>();
        @Override void object(String path, Result callback) { requests.add(new Request(path, callback)); }
        @Override void array(String path, ArrayResult callback) { callback.done(new JSONArray(), null); }
        @Override void image(ImageView view, String path, boolean sports) { }
        @Override void image(ImageView view, String path, boolean sports, int width) { }
        Request last() { return requests.get(requests.size() - 1); }
    }
    private JSONObject page(int start, int count, int totalPages) {
        try {
            JSONArray entries = new JSONArray();
            for (int i = 0; i < count; i++) entries.put(new JSONObject().put("id", start + i)
                .put("title", "Filter fixture " + (start + i)).put("release_date", "2024-01-01").put("vote_average", 8));
            return new JSONObject().put("results", entries).put("total_pages", totalPages).put("total_results", totalPages * 10);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    private void reply(int count) { fake.last().callback.done(page(1, count, 2), null); }
    private void choose(int index, String value) {
        main(() -> {
            assertTrue(filters().select(index, value));
            set("lastFilterIndex", index);
            invoke("applyCatalogFilters");
        });
        instrumentation().waitForIdleSync();
    }
    @Before public void setup() {
        instrumentation().setInTouchMode(false);
        saved = prefs().getAll();
        main(() -> {
            ((CatalogApi) field(activity(), "api")).close();
            fake = new FakeApi(); set("api", fake);
            ((CatalogFilters) field(activity(), "movieFilters")).reset();
            ((CatalogFilters) field(activity(), "tvFilters")).reset();
            invoke("openSection", "Movies");
        });
        instrumentation().waitForIdleSync();
        awaitActivityWindow();
    }
    @After public void restorePreferences() {
        SharedPreferences.Editor editor = prefs().edit().clear();
        for (Map.Entry<String, ?> entry : saved.entrySet()) editor.putString(entry.getKey(), (String) entry.getValue());
        assertTrue(editor.commit());
        activity().getSharedPreferences("filter_test", 0).edit().clear().commit();
    }

    @Test public void discoveryQueryUsesCorrectMovieAndSeriesParameters() {
        for (String kind : new String[]{"movie", "tv"}) {
            CatalogFilters filters = new CatalogFilters(kind);
            filters.select(CatalogFilters.GENRE, "18"); filters.select(CatalogFilters.YEAR, "2024");
            filters.select(CatalogFilters.RATING, "7"); filters.select(CatalogFilters.COUNTRY, "US");
            filters.select(CatalogFilters.SORT, "newest");
            Uri query = Uri.parse(filters.pathPrefix() + "2");
            assertEquals("/api/tmdb/discover/" + kind, query.getPath());
            assertEquals("18", query.getQueryParameter("with_genres"));
            assertEquals("2024", query.getQueryParameter(kind.equals("movie") ? "primary_release_year" : "first_air_date_year"));
            assertNull(query.getQueryParameter(kind.equals("movie") ? "first_air_date_year" : "primary_release_year"));
            assertEquals("7", query.getQueryParameter("vote_average.gte"));
            assertEquals("US", query.getQueryParameter("with_origin_country"));
            assertEquals("2", query.getQueryParameter("page"));
            String date = kind.equals("movie") ? "primary_release_date" : "first_air_date";
            assertEquals(date + ".desc", query.getQueryParameter("sort_by"));
            filters.select(CatalogFilters.SORT, "oldest"); assertTrue(filters.pathPrefix().contains("sort_by=" + date + ".asc"));
            filters.select(CatalogFilters.SORT, "rated"); assertTrue(filters.pathPrefix().contains("sort_by=vote_average.desc"));
            assertFalse(filters.select(CatalogFilters.COUNTRY, "US&include_adult=true"));
            filters.reset();
            assertFalse(filters.pathPrefix().contains("with_genres="));
            assertFalse(filters.pathPrefix().contains("vote_average.gte="));
            assertTrue(filters.pathPrefix().contains("sort_by=vote_average.desc"));
        }
        assertFalse(new CatalogFilters("tv").select(CatalogFilters.GENRE, "28"));
        assertTrue(new CatalogFilters("tv").select(CatalogFilters.GENRE, "10759"));
    }

    @Test public void preferencesRestoreEachSectionAndResetIndependently() {
        SharedPreferences preferences = activity().getSharedPreferences("filter_test", 0);
        preferences.edit().clear().commit();
        CatalogFilters movies = new CatalogFilters("movie"), tv = new CatalogFilters("tv");
        movies.select(CatalogFilters.GENRE, "28"); movies.select(CatalogFilters.YEAR, "2024"); movies.save(preferences);
        tv.select(CatalogFilters.GENRE, "10765"); tv.select(CatalogFilters.RATING, "8"); tv.save(preferences);
        movies = new CatalogFilters("movie"); tv = new CatalogFilters("tv");
        movies.restore(preferences); tv.restore(preferences);
        assertEquals("28", movies.value(CatalogFilters.GENRE)); assertEquals("2024", movies.value(CatalogFilters.YEAR));
        assertEquals("10765", tv.value(CatalogFilters.GENRE)); assertEquals("8", tv.value(CatalogFilters.RATING));
        movies.reset(); movies.save(preferences);
        tv = new CatalogFilters("tv"); tv.restore(preferences); assertEquals("8", tv.value(CatalogFilters.RATING));
        preferences.edit().putString("movie.0", "not-a-genre").commit();
        movies = new CatalogFilters("movie"); movies.restore(preferences); assertEquals("", movies.value(CatalogFilters.GENRE));
    }

    @Test public void removedPopularSortFallsBackWithoutDiscardingOtherFilters() {
        SharedPreferences preferences = activity().getSharedPreferences("filter_test", 0);
        for (String kind : new String[]{"movie", "tv"}) {
            assertTrue(preferences.edit().clear().putString(kind + ".4", "popular")
                .putString(kind + ".0", "18").putString(kind + ".2", "7").commit());
            CatalogFilters filters = new CatalogFilters(kind);
            filters.restore(preferences);
            assertEquals("rated", filters.value(CatalogFilters.SORT));
            assertEquals("Highest rated", filters.label(CatalogFilters.SORT));
            assertEquals("18", filters.value(CatalogFilters.GENRE));
            assertEquals("7", filters.value(CatalogFilters.RATING));
            assertEquals(3, filters.options(CatalogFilters.SORT).size());
            assertFalse(filters.select(CatalogFilters.SORT, "popular"));
            filters.save(preferences);
            assertEquals("rated", preferences.getString(kind + ".4", ""));
            for (String sort : new String[]{"rated", "newest", "oldest"}) {
                preferences.edit().putString(kind + ".4", sort).commit();
                CatalogFilters restored = new CatalogFilters(kind);
                restored.restore(preferences);
                assertEquals(sort, restored.value(CatalogFilters.SORT));
            }
        }
    }

    @Test public void remoteCanSelectEveryFilterAndReturnFromTheGrid() {
        key(KeyEvent.KEYCODE_DPAD_UP);
        main(() -> assertSame(field(activity(), "topAction"), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        for (int i = 0; i < 5; i++) {
            final int index = i;
            String[] names = new String[2];
            main(() -> {
                assertSame(buttons().get(index), activity().getCurrentFocus());
                names[0] = filters().options(index).get(0).label;
                names[1] = filters().options(index).get(1).label;
            });
            key(KeyEvent.KEYCODE_DPAD_CENTER); awaitDialogFocus(names[0]);
            key(KeyEvent.KEYCODE_DPAD_RIGHT); awaitDialogFocus(names[1]);
            key(KeyEvent.KEYCODE_DPAD_CENTER); awaitActivityWindow();
            main(() -> {
                assertEquals(filters().options(index).get(1).value, filters().value(index));
                reply(10);
                assertSame("Results never steal filter focus", buttons().get(index), activity().getCurrentFocus());
            });
            if (i < 4) key(KeyEvent.KEYCODE_DPAD_RIGHT);
        }
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        main(() -> assertSame(tiles().get(4), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_UP);
        main(() -> assertSame(buttons().get(4), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_CENTER); awaitDialogFocus("Newest first");
        key(KeyEvent.KEYCODE_DPAD_RIGHT); awaitDialogFocus("Oldest first");
        key(KeyEvent.KEYCODE_BACK); awaitActivityWindow();
        main(() -> assertEquals("newest", filters().value(CatalogFilters.SORT)));
        key(KeyEvent.KEYCODE_DPAD_RIGHT); key(KeyEvent.KEYCODE_DPAD_CENTER);
        main(() -> {
            assertEquals("", filters().value(CatalogFilters.GENRE));
            assertEquals("rated", filters().value(CatalogFilters.SORT));
            assertTrue(fake.last().path.endsWith("page=1"));
        });
    }

    @Test public void changesRejectStaleResponsesAndPaginationKeepsFilters() {
        Request[] old = new Request[1];
        main(() -> { old[0] = fake.last(); reply(10); });
        choose(CatalogFilters.GENRE, "28");
        main(() -> {
            assertTrue(tiles().isEmpty());
            old[0].callback.done(page(900, 5, 2), null);
            assertTrue("Old query must not append to the new grid", tiles().isEmpty());
            assertEquals("Loading...", status().getText().toString());
            reply(10);
            assertEquals(10, tiles().size());
            assertSame(buttons().get(0), activity().getCurrentFocus());
            more().requestFocus(); more().performClick();
            assertTrue(fake.last().path.contains("with_genres=28"));
            assertTrue(fake.last().path.endsWith("page=2"));
            fake.last().callback.done(page(11, 4, 2), null);
            assertEquals(14, tiles().size());
            assertSame(tiles().get(10), activity().getCurrentFocus());
            assertEquals(View.GONE, more().getVisibility());
        });
        choose(CatalogFilters.YEAR, "2024");
        main(() -> {
            assertTrue(fake.last().path.contains("with_genres=28"));
            assertTrue(fake.last().path.contains("primary_release_year=2024"));
            assertTrue(fake.last().path.endsWith("page=1"));
            assertEquals(0, tiles().size());
        });
    }

    @Test public void browseMenuSearchAndGenresOpenWhatTheirShortLabelsPromise() {
        // The rail's Browse action offers direct destinations while preserving the page if canceled.
        main(() -> ((NavigationRail) field(activity(), "navigationRail")).focusBrowse());
        key(KeyEvent.KEYCODE_DPAD_CENTER); awaitDialogFocus("Genres");
        key(KeyEvent.KEYCODE_DPAD_RIGHT); awaitDialogFocus("Search");
        key(KeyEvent.KEYCODE_DPAD_CENTER); awaitActivityWindow();
        main(() -> {
            assertEquals("Search", field(activity(), "section"));
            assertTrue(activity().getCurrentFocus() instanceof android.widget.EditText);
            invoke("showBrowseMenu");
        });
        awaitDialogFocus("Search");
        key(KeyEvent.KEYCODE_DPAD_LEFT); awaitDialogFocus("Genres");
        key(KeyEvent.KEYCODE_DPAD_CENTER); awaitDialogFocus("All genres");
        key(KeyEvent.KEYCODE_DPAD_RIGHT); awaitDialogFocus("Action");
        key(KeyEvent.KEYCODE_DPAD_CENTER); awaitActivityWindow();
        main(() -> {
            assertEquals("Movies", field(activity(), "section"));
            assertTrue(fake.last().path.startsWith("/api/tmdb/discover/movie?"));
            assertTrue(fake.last().path.contains("with_genres=28"));
            assertSame(buttons().get(0), activity().getCurrentFocus());
        });
        key(KeyEvent.KEYCODE_MENU); awaitDialogFocus("Genres");
        key(KeyEvent.KEYCODE_BACK); awaitActivityWindow();
        main(() -> assertSame(buttons().get(0), activity().getCurrentFocus()));
    }

    @Test public void browseKeepsUpdatesAndCreditsAvailableWithoutProfile() {
        main(() -> invoke("showBrowseMenu")); awaitDialogFocus("Genres");
        key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN);
        awaitDialogFocus("App updates");
        key(KeyEvent.KEYCODE_DPAD_RIGHT); awaitDialogFocus("Credits");
        capturePlay("Browse-no-profile");
        key(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(500);
        android.view.accessibility.AccessibilityNodeInfo root = instrumentation().getUiAutomation().getRootInActiveWindow();
        assertNotNull(root);
        assertFalse(root.findAccessibilityNodeInfosByText("Media credits").isEmpty());
        List<android.view.accessibility.AccessibilityNodeInfo> licenses = root.findAccessibilityNodeInfosByText("Software licenses");
        assertFalse(licenses.isEmpty());
        assertTrue(licenses.get(0).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK));
        SystemClock.sleep(500);
        root = instrumentation().getUiAutomation().getRootInActiveWindow();
        assertNotNull(root); assertFalse(root.findAccessibilityNodeInfosByText("Phosphor Icons").isEmpty());
        key(KeyEvent.KEYCODE_BACK); awaitActivityWindow();
    }

    @Test public void railReturnsToSameFilterAndCardWithConsistentUnclippedArtwork() {
        main(() -> reply(10)); instrumentation().waitForIdleSync();
        key(KeyEvent.KEYCODE_DPAD_LEFT);
        main(() -> assertTrue(((NavigationRail) field(activity(), "navigationRail")).hasFocus()));
        key(KeyEvent.KEYCODE_DPAD_RIGHT);
        main(() -> assertSame(buttons().get(0), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        main(() -> assertSame(tiles().get(0), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_LEFT); key(KeyEvent.KEYCODE_DPAD_RIGHT);
        SystemClock.sleep(300);
        main(() -> {
            assertSame(tiles().get(0), activity().getCurrentFocus());
            View tile = tiles().get(0), picture = tile.findViewWithTag("catalog-artwork"), label = tile.findViewWithTag("catalog-label");
            assertTrue("Labels sit beneath portrait artwork", label.getTop() >= picture.getBottom());
            assertEquals(2f / 3f, (float) picture.getWidth() / picture.getHeight(), .02f);
            assertTrue("No label clipping", label.getBottom() <= tile.getHeight());
            assertFalse(((android.view.ViewGroup) tile.getParent()).getClipChildren());
            assertNotNull(((android.widget.FrameLayout) picture).getForeground());
        });
    }

    @Test public void collectionSearchAndDetailsKeepSameRailAndButtonPalette() {
        main(() -> {
            assertNotNull(field(activity(), "navigationRail"));
            Button filter = buttons().get(0);
            assertTrue(filter.hasFocus()); assertEquals(AppStyle.BG, filter.getCurrentTextColor());
            reply(1); tiles().get(0).performClick();
            assertTrue(((NavigationRail) field(activity(), "navigationRail")).isAttachedToWindow());
            assertTrue(((android.view.ViewGroup) field(activity(), "pageChrome")).isShown());
            invoke("openSection", "Search");
            NavigationRail rail = (NavigationRail) field(activity(), "navigationRail");
            assertTrue(rail.isAttachedToWindow()); assertEquals(4, rail.buttons.size());
            assertEquals("Search", rail.buttons.get(0).getContentDescription());
            assertEquals("Browse", rail.buttons.get(1).getContentDescription());
            assertEquals("Library", rail.buttons.get(2).getContentDescription());
            assertEquals("History", rail.buttons.get(3).getContentDescription());
            Button home = (Button) field(activity(), "topAction"); home.requestFocus();
            assertEquals(AppStyle.BG, home.getCurrentTextColor());
        });
    }

    @Test @androidx.test.filters.SdkSuppress(minSdkVersion = 24)
    public void singlePlayButtonKeepsStyleAndStartsBoltWebForMoviesAndShows() {
        for (String section : new String[]{"Movies", "TV Shows"}) {
            Button[] play = new Button[1];
            Button[] back = new Button[1];
            main(() -> {
                invoke("openSection", section); reply(1); tiles().get(0).performClick();
                TextView meta = ((View) field(activity(), "root")).findViewWithTag("title-metadata");
                android.view.ViewGroup details = (android.view.ViewGroup) meta.getParent();
                play[0] = details.findViewWithTag("title-play");
                assertNotNull(play[0]); assertEquals("Play", play[0].getText().toString());
                assertNotNull(play[0].getCompoundDrawables()[0]);
                int actions = 0;
                for (int i = 0; i < details.getChildCount(); i++) if (details.getChildAt(i) instanceof Button) actions++;
                assertEquals("Only one title action, not provider rows", 1, actions);
                assertSame(play[0], details.getChildAt(details.getChildCount() - 1));
                android.view.ViewGroup content = (android.view.ViewGroup) field(activity(), "content");
                for (int i = 0; i < content.getChildCount(); i++) {
                    View child = content.getChildAt(i);
                    if (child instanceof Button && ((Button) child).getText().toString().startsWith("Back to ")) back[0] = (Button) child;
                }
                assertNotNull(back[0]);
                back[0].requestFocus();
                assertSourceStyle(play[0], false);
                play[0].requestFocus();
                assertSourceStyle(play[0], true);
            });
            instrumentation().waitForIdleSync();
            capturePlay(section);
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            main(() -> {
                assertEquals(PlaybackChoice.DEFAULT, field(activity(), "currentSourceIndex"));
                assertEquals(true, field(activity(), "providerInput"));
                assertEquals(false, field(activity(), "nativeOnlySource"));
                assertNull(field(activity(), "playerSourceDialog")); assertNull(field(activity(), "streamDiscovery"));
                ((android.webkit.WebView) field(activity(), "player")).stopLoading();
                invoke("closePlayer");
            });
        }
    }

    private void capturePlay(String section) {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("captureUi"))) return;
        SystemClock.sleep(400);
        android.graphics.Bitmap shot = instrumentation().getUiAutomation().takeScreenshot();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(
                activity().getExternalFilesDir("test-screenshots"), "darkflix-play-" + section.replace(" ", "-") + ".png"))) {
            shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) { throw new AssertionError(e); }
        finally { shot.recycle(); }
    }

    @Test public void episodeSelectionStartsBoltWebWithoutSourcePrompt() throws Exception {
        JSONObject detail = new JSONObject().put("seasons", new JSONArray().put(new JSONObject().put("season_number", 1)));
        JSONObject episodePage = new JSONObject().put("episodes", new JSONArray().put(new JSONObject()
            .put("episode_number", 3).put("name", "A new beginning")));
        main(() -> {
            invoke("openSection", "TV Shows"); reply(1); tiles().get(0).performClick();
            fake.last().callback.done(detail, null);
            fake.last().callback.done(episodePage, null);
            android.view.ViewGroup content = (android.view.ViewGroup) field(activity(), "content");
            android.view.ViewGroup episodes = (android.view.ViewGroup) content.getChildAt(content.getChildCount() - 1);
            episodes.getChildAt(0).performClick();
            assertEquals(PlaybackChoice.DEFAULT, field(activity(), "currentSourceIndex"));
            assertEquals(1, field(activity(), "season")); assertEquals(3, field(activity(), "episode"));
            assertEquals(true, field(activity(), "providerInput")); assertNull(field(activity(), "playerSourceDialog"));
            ((android.webkit.WebView) field(activity(), "player")).stopLoading(); invoke("closePlayer");
        });
    }

    @androidx.annotation.RequiresApi(24)
    private void assertSourceStyle(Button source, boolean focused) {
        assertEquals(source.getText() + " focus", focused, source.hasFocus());
        android.graphics.drawable.GradientDrawable background = (android.graphics.drawable.GradientDrawable) source.getBackground();
        assertEquals(source.getText() + " background", focused ? android.graphics.Color.WHITE : AppStyle.CONTROL,
            background.getColor().getDefaultColor());
        assertEquals(source.getText() + " text", focused ? AppStyle.BG : android.graphics.Color.WHITE, source.getCurrentTextColor());
    }

    @Test public void emptyLoadingAndFailureStatesKeepFiltersReachable() {
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        main(() -> assertSame(buttons().get(0), activity().getCurrentFocus()));
        main(() -> fake.last().callback.done(page(0, 0, 0), null));
        key(KeyEvent.KEYCODE_DPAD_RIGHT); key(KeyEvent.KEYCODE_DPAD_DOWN);
        main(() -> {
            assertTrue(status().getText().toString().startsWith("No matches"));
            assertSame(buttons().get(1), activity().getCurrentFocus());
        });
        choose(CatalogFilters.YEAR, "2024");
        main(() -> fake.last().callback.done(null, new IllegalStateException("Fixture offline")));
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        main(() -> assertSame(more(), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_UP);
        main(() -> assertSame(buttons().get(1), activity().getCurrentFocus()));
        key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_CENTER);
        main(() -> {
            assertTrue(fake.last().path.contains("primary_release_year=2024"));
            assertTrue(fake.last().path.endsWith("page=1"));
            reply(3);
            assertEquals(3, tiles().size());
            assertSame(tiles().get(0), activity().getCurrentFocus());
        });
    }

    @Test public void detailsBackAndSectionChangesPreserveIndependentSelections() {
        choose(CatalogFilters.GENRE, "28");
        main(() -> { reply(1); tiles().get(0).performClick(); });
        key(KeyEvent.KEYCODE_BACK);
        main(() -> {
            assertEquals("28", filters().value(CatalogFilters.GENRE));
            invoke("openSection", "TV Shows");
            assertEquals("", filters().value(CatalogFilters.GENRE));
        });
        choose(CatalogFilters.GENRE, "10759");
        main(() -> {
            assertTrue(fake.last().path.startsWith("/api/tmdb/discover/tv?"));
            invoke("openSection", "Movies"); assertEquals("28", filters().value(CatalogFilters.GENRE));
            invoke("openSection", "TV Shows"); assertEquals("10759", filters().value(CatalogFilters.GENRE));
            buttons().get(5).performClick();
            assertEquals("", filters().value(CatalogFilters.GENRE));
            invoke("openSection", "Movies"); assertEquals("28", filters().value(CatalogFilters.GENRE));
            invoke("openSection", "Home");
            assertTrue(buttons().isEmpty());
            for (Request request : fake.requests) if (request.path.equals(invoke("moviePath") + "1")) return;
            fail("Home still loads the unfiltered Movies row");
        });
    }

    @Test public void movieAndSeriesDetailsShowGenresImmediatelyThenRefreshNames() throws Exception {
        for (String kind : new String[]{"movie", "tv"}) {
            JSONObject response = page(1101383, 1, 1);
            response.getJSONArray("results").getJSONObject(0).put("genre_ids", new JSONArray(kind.equals("movie") ? "[878,9648,53,878,999999]" : "[10765,9648]"));
            JSONObject detail = new JSONObject("{\"genres\":[{\"name\":\"Science Fiction\"},{\"name\":\"Mystery\"},{\"name\":\"Mystery\"},null,{\"name\":null},{\"name\":123},{\"name\":\"  \"}]}");
            main(() -> {
                invoke("openSection", kind.equals("movie") ? "Movies" : "TV Shows");
                fake.last().callback.done(response, null);
                int before = fake.requests.size();
                tiles().get(0).performClick();
                TextView meta = ((View) field(activity(), "root")).findViewWithTag("title-metadata");
                String expected = kind.equals("movie") ? "2024  |  Movie  |  8.0  |  Sci-Fi, Mystery, Thriller" : "2024  |  TV show  |  8.0  |  Sci-Fi & fantasy, Mystery";
                assertEquals(expected, meta.getText().toString());
                assertEquals("Uses only the existing details request", before + 1, fake.requests.size());
                assertEquals("/api/tmdb/" + kind + "/1101383", fake.last().path);
                fake.last().callback.done(detail, null);
                assertTrue(meta.getText().toString().endsWith("Science Fiction, Mystery"));
                assertEquals(2, meta.getMaxLines());
                assertTrue("Metadata does not take source-button focus", activity().getCurrentFocus() instanceof Button);
            });
        }
    }

    @Test public void missingDetailGenresDoNotAddEmptyLabelsOrDiscardKnownGenres() throws Exception {
        JSONObject response = page(1, 1, 1);
        JSONObject missing = new JSONObject();
        JSONObject known = new JSONObject("{\"genres\":[{\"name\":\"Drama\"}]}");
        main(() -> {
            fake.last().callback.done(response, null); tiles().get(0).performClick();
            TextView meta = ((View) field(activity(), "root")).findViewWithTag("title-metadata");
            assertEquals("2024  |  Movie  |  8.0", meta.getText().toString());
            fake.last().callback.done(known, null);
            assertTrue(meta.getText().toString().endsWith("Drama"));
            fake.last().callback.done(missing, null);
            assertTrue(meta.getText().toString().endsWith("Drama"));
        });
    }

    @Test public void longTitleAndGenresDoNotClipTheDetailPanel() throws Exception {
        JSONObject response = page(1, 1, 1);
        response.getJSONArray("results").getJSONObject(0)
            .put("title", "A very long movie title that takes two lines on the television screen")
            .put("overview", "A family sets out on a journey to a distant world. Along the way they discover a mystery, face an unexpected danger, and must work together to make their way back home safely.")
            .put("genres", new JSONArray("[{\"name\":\"Science Fiction\"},{\"name\":\"Mystery\"},{\"name\":\"Thriller\"},{\"name\":\"Adventure\"}]"));
        main(() -> { fake.last().callback.done(response, null); tiles().get(0).performClick(); });
        instrumentation().waitForIdleSync();
        main(() -> {
            TextView meta = ((View) field(activity(), "root")).findViewWithTag("title-metadata");
            View panel = (View) meta.getParent(), preview = (View) panel.getParent();
            assertTrue(panel.getHeight() > 0);
            assertTrue("Title is not clipped above the preview", panel.getTop() >= 0);
            assertTrue("Source buttons fit inside the preview", panel.getBottom() <= preview.getHeight());
            assertTrue(meta.getText().toString().contains("Science Fiction, Mystery, Thriller, Adventure"));
        });
    }

    private void awaitDialogFocus(String text) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        String focused = "";
        while (SystemClock.uptimeMillis() < deadline) {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                boolean[] ready = {false};
                String[] selected = {""};
                main(() -> {
                    for (View window : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                        if (window == activity().getWindow().getDecorView() || !window.hasWindowFocus()) continue;
                        View input = window.findFocus();
                        if (input != null && input.getContentDescription() != null) selected[0] = input.getContentDescription().toString();
                        else if (input instanceof TextView) selected[0] = ((TextView) input).getText().toString();
                        if (text.equals(selected[0])) ready[0] = true;
                    }
                });
                if (ready[0]) return;
                focused = selected[0];
                SystemClock.sleep(50);
                continue;
            }
            android.view.accessibility.AccessibilityNodeInfo root = instrumentation().getUiAutomation().getRootInActiveWindow();
            android.view.accessibility.AccessibilityNodeInfo input = root == null ? null : root.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
            focused = input == null ? "" : String.valueOf(input.getContentDescription() == null ? input.getText() : input.getContentDescription());
            if (text.equals(focused)) return;
            SystemClock.sleep(50);
        }
        assertEquals("Filter dialog has remote focus", text, focused);
    }
    private void awaitActivityWindow() {
        long deadline = SystemClock.uptimeMillis() + 5000;
        boolean[] focused = {false};
        while (!focused[0] && SystemClock.uptimeMillis() < deadline) {
            main(() -> focused[0] = activity().hasWindowFocus());
            if (!focused[0]) SystemClock.sleep(50);
        }
        assertTrue("Dialog closed", focused[0]);
        instrumentation().waitForIdleSync();
    }
}
