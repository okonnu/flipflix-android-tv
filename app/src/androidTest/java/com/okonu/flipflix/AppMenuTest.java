package com.okonu.flipflix;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class AppMenuTest {
    @Rule public ActivityTestRule<MainActivity> rule = new ActivityTestRule<>(MainActivity.class);
    private AppMenu menu;
    private final AtomicInteger actions = new AtomicInteger();
    private void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private void key(int key) { InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key); SystemClock.sleep(80); }
    private void show() {
        main(() -> {
            List<AppMenu.Action> items = new ArrayList<>();
            String[] labels = {"Return to web player", "Change source", "Retry playback", "Start from beginning", "Previous episode", "Next episode", "Close playback"};
            for (String label : labels) items.add(new AppMenu.Action(label, AppStyle.iconFor(label), actions::incrementAndGet));
            menu = new AppMenu(rule.getActivity(), "Bolt - Web", "Everybody Hates Chris / Season 2, Episode 3", items, 0);
            menu.show();
        });
        SystemClock.sleep(500);
    }
    private void focus(String label) { main(() -> assertEquals(label, menu.getCurrentFocus().getContentDescription().toString())); }
    private void capture() throws Exception {
        capture("darkflix-episode-grid.png");
    }
    private void capture(String name) throws Exception {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("captureUi"))) return;
        android.graphics.Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(
                rule.getActivity().getExternalFilesDir("test-screenshots"), name))) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        } finally { bitmap.recycle(); }
    }
    @Test public void backdropKeepsBrightArtworkSubduedAcrossTheWholeMenu() {
        show();
        try {
            main(() -> {
                android.graphics.drawable.Drawable background = menu.getWindow().getDecorView()
                    .findViewWithTag("playback-menu-surface").getBackground();
                android.graphics.Rect original = new android.graphics.Rect(background.getBounds());
                android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(256, 64,
                    android.graphics.Bitmap.Config.ARGB_8888);
                try {
                    android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
                    canvas.drawColor(android.graphics.Color.WHITE);
                    background.setBounds(0, 0, 256, 64); background.draw(canvas);
                    for (int x : new int[]{8, 64, 128, 192, 248}) {
                        int color = bitmap.getPixel(x, 32);
                        int brightest = Math.max(android.graphics.Color.red(color),
                            Math.max(android.graphics.Color.green(color), android.graphics.Color.blue(color)));
                        assertTrue("Bright artwork must stay dark behind labels at x=" + x + ": " + brightest,
                            brightest <= 42);
                    }
                } finally { background.setBounds(original); bitmap.recycle(); }
            });
        } finally { main(() -> menu.dismissImmediately()); }
    }
    @Test public void brandedServicesKeepShortLabelsDistinctVectorsAndRemoteSelection() throws Exception {
        main(() -> {
            List<AppMenu.Action> items = new ArrayList<>();
            for (ServiceCatalog.Service service : ServiceCatalog.SERVICES)
                items.add(new AppMenu.Action(service.title(), "browse", actions::incrementAndGet,
                    AppStyle.serviceArtwork(service.title())));
            menu = new AppMenu(rule.getActivity(), "Browse", "Choose where to explore", items, 0, true);
            menu.show();
        });
        SystemClock.sleep(500);
        try {
            main(() -> {
                java.util.Set<Integer> resources = new java.util.HashSet<>();
                for (int i = 0; i < ServiceCatalog.SERVICES.length; i++) {
                    ServiceCatalog.Service service = ServiceCatalog.SERVICES[i];
                    assertEquals(service.name, service.title());
                    assertTrue(resources.add(AppStyle.serviceArtwork(service.title())));
                    Button option = menu.getWindow().getDecorView().findViewWithTag("menu-option-" + i);
                    assertEquals(service.name, option.getContentDescription());
                    assertTrue(option.getCompoundDrawables()[0] instanceof android.graphics.drawable.VectorDrawable);
                    assertEquals(AppStyle.dp(rule.getActivity(), 40), option.getCompoundDrawables()[0].getBounds().width());
                    IconStyleTest.assertColor(option.getCompoundDrawables()[0], option.hasFocus() ? AppStyle.BG : android.graphics.Color.WHITE);
                }
                assertFalse(resources.contains(0));
                assertEquals(0, AppStyle.serviceArtwork("Home"));
            });
            capture("darkflix-service-icons.png");
            focus("Netflix"); key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("HBO Max");
            key(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(400);
            assertEquals(1, actions.get());
        } finally { main(() -> menu.dismissImmediately()); }
    }
    private void visibleText(View view, java.util.Set<String> found) {
        if (view instanceof android.widget.TextView) {
            String value = ((android.widget.TextView) view).getText().toString();
            if (!value.isEmpty()) found.add(value);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) visibleText(group.getChildAt(i), found);
        }
    }
    @Test public void genreSelectionKeepsItsIconAndBadgeWithoutExtraHeadingsOrDescriptions() throws Exception {
        List<CatalogFilters.Option> options = new CatalogFilters("movie").options(CatalogFilters.GENRE);
        String[] labels = new String[options.size()];
        for (int i = 0; i < options.size(); i++) labels[i] = options.get(i).label;
        main(() -> {
            menu = AppMenu.choices(rule.getActivity(), "Genre", null, labels, 5, "settings",
                GenreArtwork.forOptions(options), actions::set);
            menu.show();
        });
        SystemClock.sleep(500);
        try {
            main(() -> {
                View root = menu.getWindow().getDecorView();
                java.util.Set<String> expected = new java.util.HashSet<>(java.util.Arrays.asList(labels));
                expected.add("Genre"); expected.add("Press Back to return");
                java.util.Set<String> actual = new java.util.HashSet<>(); visibleText(root, actual);
                assertEquals("Only the title, genre names and existing Back hint are shown", expected, actual);
                Button selected = (Button) menu.getCurrentFocus();
                assertTrue(selected.isSelected());
                assertTrue("Selection does not replace the genre artwork with a check", selected.getCompoundDrawables()[0]
                    instanceof android.graphics.drawable.VectorDrawable);
                View badge = root.findViewWithTag("menu-selected-5");
                assertTrue(badge.isShown()); assertFalse(badge.isFocusable()); assertFalse(badge.isClickable());
                assertTrue("Selection badge stays above the raised button", badge.getElevation() > selected.getElevation());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, badge.getImportantForAccessibility());
                assertNull(root.findViewWithTag("menu-selected-6"));
            });
            capture("darkflix-genre-icons.png");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Fantasy");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Mystery");
            key(KeyEvent.KEYCODE_DPAD_LEFT); focus("Music");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Thriller");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("War");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Western");
            SystemClock.sleep(500);
            main(() -> {
                View cell = (View) menu.getCurrentFocus().getParent().getParent();
                android.graphics.Rect visible = new android.graphics.Rect();
                assertTrue(cell.getGlobalVisibleRect(visible));
                assertEquals("Focused icon and its caption are fully on screen", cell.getHeight(), visible.height());
            });
            capture("darkflix-genre-icons-bottom.png");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Western");
            main(() -> {
                View last = menu.getCurrentFocus();
                View third = menu.getWindow().getDecorView().findViewWithTag("menu-option-2");
                int[] lastPosition = new int[2], thirdPosition = new int[2];
                last.getLocationOnScreen(lastPosition); third.getLocationOnScreen(thirdPosition);
                assertEquals("Last row keeps the same four-column alignment", thirdPosition[0], lastPosition[0]);
            });
            key(KeyEvent.KEYCODE_DPAD_UP); focus("Romance");
            key(KeyEvent.KEYCODE_DPAD_UP); focus("History");
            key(KeyEvent.KEYCODE_DPAD_UP); focus("Documentary");
            key(KeyEvent.KEYCODE_DPAD_LEFT);
            focus("Crime"); key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Documentary");
            main(() -> {
                assertFalse(menu.getCurrentFocus().isSelected());
                assertTrue(menu.getWindow().getDecorView().findViewWithTag("menu-option-5").isSelected());
            });
            key(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(400);
            assertEquals(6, actions.get());
        } finally { main(() -> menu.dismissImmediately()); }
    }
    @Test public void fullscreenGridHasPredictableRemoteFocusAndReturnsWithoutAction() throws Exception {
        show();
        try {
            main(() -> {
                View surface = menu.findViewById(android.R.id.content);
                View screen = rule.getActivity().getWindow().getDecorView();
                assertEquals(screen.getWidth(), surface.getWidth());
                assertEquals(screen.getHeight(), surface.getHeight());
                assertEquals(1f, menu.getWindow().getDecorView().findViewWithTag("playback-menu-surface").getAlpha(), .01f);
                View first = menu.getWindow().getDecorView().findViewWithTag("menu-option-0");
                View third = menu.getWindow().getDecorView().findViewWithTag("menu-option-2");
                View last = menu.getWindow().getDecorView().findViewWithTag("menu-option-6");
                int[] left = new int[2], right = new int[2], bottom = new int[2];
                first.getLocationOnScreen(left); third.getLocationOnScreen(right); last.getLocationOnScreen(bottom);
                assertEquals("Full row is centered", screen.getWidth() / 2f, (left[0] + right[0] + third.getWidth()) / 2f, 2f);
                assertEquals("Incomplete row keeps the first column; trailing cells stay empty", left[0], bottom[0]);
                menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
                menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MENU));
            });
            SystemClock.sleep(300);
            main(() -> assertTrue("Opening key-up does not close the new menu", menu.isShowing()));
            capture();
            focus("Return to web player"); key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Change source");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Previous episode");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Next episode");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Close playback");
            key(KeyEvent.KEYCODE_DPAD_LEFT); focus("Close playback");
            key(KeyEvent.KEYCODE_DPAD_UP); focus("Start from beginning");
            key(KeyEvent.KEYCODE_BACK); SystemClock.sleep(350);
            main(() -> { assertFalse(menu.isShowing()); assertEquals(0, actions.get()); });
        } finally { main(() -> menu.dismissImmediately()); }
    }
    @Test public void fiveIconActionsKeepThreeColumnsAndOnlyFocusedIconHasBackground() throws Exception {
        main(() -> {
            List<AppMenu.Action> items = new ArrayList<>();
            for (String label : new String[]{"Return to web player", "Change source", "Retry", "Start from beginning", "Close playback"})
                items.add(new AppMenu.Action(label, AppStyle.iconFor(label), actions::incrementAndGet));
            menu = new AppMenu(rule.getActivity(), "Rift - Web", "Movie", items, 0); menu.show();
        });
        SystemClock.sleep(500);
        try {
            main(() -> {
                View root = menu.getWindow().getDecorView();
                Button first = root.findViewWithTag("menu-option-0"), fourth = root.findViewWithTag("menu-option-3");
                int[] top = new int[2], bottom = new int[2];
                first.getLocationOnScreen(top); fourth.getLocationOnScreen(bottom);
                assertEquals("Second row begins in the same column", top[0], bottom[0]);
                android.view.ViewGroup lastRow = root.findViewWithTag("menu-row-1");
                assertEquals(3, lastRow.getChildCount());
                View empty = root.findViewWithTag("menu-empty-5");
                assertNotNull(empty); assertFalse(empty.isFocusable()); assertFalse(empty.isClickable());
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, empty.getImportantForAccessibility());
                assertEquals("Idle icons have no background plate", 0, android.graphics.Color.alpha(backgroundPixel(fourth)));
                assertTrue("Focused icon gets a light highlight", android.graphics.Color.red(backgroundPixel(first)) >= 190);
                fourth.setSelected(true);
                assertEquals("Selection alone must not create a focus plate", 0, android.graphics.Color.alpha(backgroundPixel(fourth)));
            });
            capture("darkflix-five-icon-grid.png");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Retry");
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Close playback");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Close playback");
            key(KeyEvent.KEYCODE_DPAD_LEFT); focus("Start from beginning");
            key(KeyEvent.KEYCODE_DPAD_UP); focus("Return to web player");
        } finally { main(() -> menu.dismissImmediately()); }
    }
    private int backgroundPixel(View view) {
        android.graphics.drawable.Drawable background = view.getBackground();
        android.graphics.Rect previous = new android.graphics.Rect(background.getBounds());
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888);
        try {
            background.setBounds(0, 0, 32, 32); background.draw(new android.graphics.Canvas(bitmap));
            return bitmap.getPixel(16, 16);
        } finally { background.setBounds(previous); bitmap.recycle(); }
    }
    @Test public void responsiveIconGridKeepsFullTracksAndEmptySlotsInsideViewport() throws Exception {
        main(() -> {
            List<AppMenu.Action> items = new ArrayList<>();
            for (String label : new String[]{"Return to player", "Change source", "Retry", "Start over", "Close"})
                items.add(new AppMenu.Action(label, AppStyle.iconFor(label), actions::incrementAndGet));
            menu = new AppMenu(rule.getActivity(), "Playback", null, items, 4); menu.show();
        });
        SystemClock.sleep(500);
        try {
            main(() -> {
                View root = menu.getWindow().getDecorView();
                android.view.ViewGroup first = root.findViewWithTag("menu-row-0");
                int columns = first.getChildCount();
                assertTrue(columns == 2 || columns == 3);
                android.view.ViewGroup last = root.findViewWithTag("menu-row-" + 4 / columns);
                assertEquals(columns, last.getChildCount());
                int[] left = new int[2], lastLeft = new int[2];
                first.getLocationOnScreen(left); last.getLocationOnScreen(lastLeft);
                assertEquals(left[0], lastLeft[0]); assertEquals(first.getWidth(), last.getWidth());
                assertEquals(root.getWidth() / 2f, left[0] + first.getWidth() / 2f, 2f);
                assertTrue(left[0] >= 0 && left[0] + first.getWidth() <= root.getWidth());
                View empty = root.findViewWithTag("menu-empty-5");
                assertNotNull(empty); assertFalse(empty.isFocusable()); assertFalse(empty.isClickable());
            });
            capture("darkflix-icon-grid-responsive.png");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Close");
            key(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(350);
            assertEquals(1, actions.get());
        } finally { main(() -> menu.dismissImmediately()); }
    }
    @Test public void genreChoicesKeepIconsAndLabelsInsideViewportWhileScrolling() throws Exception {
        List<CatalogFilters.Option> options = new CatalogFilters("tv").options(CatalogFilters.GENRE);
        String[] labels = new String[options.size()];
        for (int i = 0; i < options.size(); i++) labels[i] = options.get(i).label;
        main(() -> {
            menu = AppMenu.choices(rule.getActivity(), "Genre", null, labels, labels.length - 1, "settings",
                GenreArtwork.forOptions(options), actions::set);
            menu.show();
        });
        SystemClock.sleep(700);
        try {
            focus("Western");
            main(() -> {
                View cell = (View) menu.getCurrentFocus().getParent().getParent();
                android.graphics.Rect visible = new android.graphics.Rect();
                assertTrue(cell.getGlobalVisibleRect(visible));
                assertEquals(cell.getHeight(), visible.height());
                assertEquals(cell.getWidth(), visible.width());
                View first = menu.getWindow().getDecorView().findViewWithTag("menu-option-0");
                int[] firstPosition = new int[2], lastPosition = new int[2];
                first.getLocationOnScreen(firstPosition); menu.getCurrentFocus().getLocationOnScreen(lastPosition);
                assertEquals("Final row starts at the first column, leaving trailing cells empty", firstPosition[0], lastPosition[0]);
                View row = (View) cell.getParent();
                int[] rowPosition = new int[2]; row.getLocationOnScreen(rowPosition);
                View surface = menu.getWindow().getDecorView().findViewWithTag("playback-menu-surface");
                assertEquals("The entire grid stays centered", surface.getWidth() / 2f,
                    rowPosition[0] + row.getWidth() / 2f, 2f);
            });
            capture("darkflix-genre-responsive.png");
            key(KeyEvent.KEYCODE_DPAD_UP);
            main(() -> assertNotEquals("Western", menu.getCurrentFocus().getContentDescription()));
            key(KeyEvent.KEYCODE_BACK); SystemClock.sleep(350);
            main(() -> assertFalse(menu.isShowing()));
            assertEquals(0, actions.get());
        } finally { main(() -> menu.dismissImmediately()); }
    }
    @Test public void fadesAreContinuousAndRepeatedClicksDispatchOnlyAfterFade() {
        java.util.concurrent.atomic.AtomicBoolean intermediateFrame = new java.util.concurrent.atomic.AtomicBoolean();
        main(() -> {
            List<AppMenu.Action> items = new ArrayList<>();
            items.add(new AppMenu.Action("Return to web player", "play", actions::incrementAndGet));
            menu = new AppMenu(rule.getActivity(), "Bolt - Web", "Playback", items, 0); menu.show();
            if (StartupIntro.motionEnabled(rule.getActivity())) assertEquals(0f,
                menu.getWindow().getDecorView().findViewWithTag("playback-menu-surface").getAlpha(), .01f);
        });
        SystemClock.sleep(500);
        main(() -> {
            View surface = menu.getWindow().getDecorView().findViewWithTag("playback-menu-surface");
            surface.animate().setUpdateListener(frame -> {
                float opacity = surface.getAlpha();
                if (opacity > 0f && opacity < 1f) intermediateFrame.set(true);
            });
            Button button = (Button) menu.getCurrentFocus(); button.performClick(); button.performClick();
            if (StartupIntro.motionEnabled(rule.getActivity())) { assertTrue(menu.isShowing()); assertEquals(0, actions.get()); }
        });
        SystemClock.sleep(600);
        main(() -> {
            assertFalse(menu.isShowing()); assertEquals(1, actions.get());
            if (StartupIntro.motionEnabled(rule.getActivity())) assertTrue("Fade renders intermediate opacity", intermediateFrame.get());
        });
    }
    @Test public void teardownCancelsPendingAction() {
        show();
        main(() -> {
            ((Button) menu.getCurrentFocus()).performClick(); menu.dismissImmediately();
        });
        SystemClock.sleep(400);
        assertEquals(0, actions.get());
    }
    @Test public void longChoiceGridScrollsToSelectionAndKeepsAllLabelsReachable() {
        main(() -> {
            String[] labels = new String[250];
            for (int i = 0; i < labels.length; i++) labels[i] = "Country " + i;
            menu = AppMenu.choices(rule.getActivity(), "Country", "Movies", labels, 230, "web", actions::set);
            menu.show();
        });
        SystemClock.sleep(700);
        try {
            focus("Country 230");
            main(() -> {
                assertTrue(menu.getCurrentFocus().isSelected());
                android.graphics.Rect visible = new android.graphics.Rect();
                assertTrue(menu.getCurrentFocus().getGlobalVisibleRect(visible));
                assertEquals(menu.getCurrentFocus().getHeight(), visible.height());
            });
            key(KeyEvent.KEYCODE_DPAD_DOWN); focus("Country 234");
            key(KeyEvent.KEYCODE_DPAD_RIGHT); focus("Country 235");
            key(KeyEvent.KEYCODE_DPAD_CENTER); SystemClock.sleep(400);
            assertEquals(235, actions.get());
        } finally { main(() -> menu.dismissImmediately()); }
    }
}
