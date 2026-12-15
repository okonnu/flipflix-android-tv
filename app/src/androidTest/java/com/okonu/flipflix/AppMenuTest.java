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
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("captureUi"))) return;
        android.graphics.Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(
                rule.getActivity().getExternalFilesDir("test-screenshots"), "darkflix-episode-grid.png"))) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        } finally { bitmap.recycle(); }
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
                assertEquals("Incomplete row is centered", screen.getWidth() / 2f, bottom[0] + last.getWidth() / 2f, 2f);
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
            key(KeyEvent.KEYCODE_DPAD_UP); focus("Previous episode");
            key(KeyEvent.KEYCODE_BACK); SystemClock.sleep(350);
            main(() -> { assertFalse(menu.isShowing()); assertEquals(0, actions.get()); });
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
