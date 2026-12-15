package com.okonu.flipflix;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class IconStyleTest {
    @Rule public ActivityTestRule<MainActivity> rule = new ActivityTestRule<>(MainActivity.class);
    private void main(Runnable action) { InstrumentationRegistry.getInstrumentation().runOnMainSync(action); }
    private LinearLayout surface() {
        try {
            java.lang.reflect.Field generation = MainActivity.class.getDeclaredField("generation");
            generation.setAccessible(true); generation.set(rule.getActivity(), 999999);
        } catch (Exception e) { throw new AssertionError(e); }
        LinearLayout surface = new LinearLayout(rule.getActivity());
        surface.setOrientation(LinearLayout.VERTICAL); rule.getActivity().setContentView(surface);
        return surface;
    }
    private Object invoke(Object owner, String name, Class<?>[] types, Object... arguments) {
        try {
            java.lang.reflect.Method method = owner.getClass().getDeclaredMethod(name, types);
            method.setAccessible(true); return method.invoke(owner, arguments);
        } catch (Exception e) { throw new AssertionError(e); }
    }
    static void assertColor(Drawable drawable, int expected) {
        Rect bounds = new Rect(drawable.getBounds());
        Bitmap bitmap = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888);
        try {
            drawable.setBounds(0, 0, 80, 80); drawable.draw(new Canvas(bitmap));
            int opaque = 0;
            for (int y = 0; y < 80; y++) for (int x = 0; x < 80; x++) {
                int pixel = bitmap.getPixel(x, y);
                if (expected == Color.TRANSPARENT) assertEquals(0, Color.alpha(pixel));
                else if (Color.alpha(pixel) == 255) {
                    // Software canvas anti-aliasing can round premultiplied channels by one.
                    assertEquals(Color.red(expected), Color.red(pixel), 1);
                    assertEquals(Color.green(expected), Color.green(pixel), 1);
                    assertEquals(Color.blue(expected), Color.blue(pixel), 1);
                    opaque++;
                }
            }
            if (expected != Color.TRANSPARENT) assertTrue("Artwork must be visible", opaque > 10);
        } finally { drawable.setBounds(bounds); bitmap.recycle(); }
    }
    @Test public void railAndMainActionsShareWhiteIdleIconsAndFocusOnlyHighlight() {
        main(() -> {
            LinearLayout surface = surface();
            NavigationRail rail = new NavigationRail(rule.getActivity(), ignored -> {}, () -> {});
            surface.addView(rail, new LinearLayout.LayoutParams(90, 400));
            Button play = (Button) invoke(rule.getActivity(), "button",
                new Class<?>[]{String.class, Runnable.class, boolean.class}, "Play", (Runnable) () -> {}, true);
            surface.addView(play);
            play.setFocusableInTouchMode(true); play.requestFocus();
            ImageButton search = rail.buttons.get(0);
            assertColor(search.getBackground(), Color.TRANSPARENT); assertColor(search.getDrawable(), Color.WHITE);
            assertColor(play.getBackground(), AppStyle.ICON_FOCUS);
            assertColor(play.getCompoundDrawables()[0], AppStyle.BG);
            search.requestFocus();
            assertColor(search.getBackground(), AppStyle.ICON_FOCUS); assertColor(search.getDrawable(), AppStyle.BG);
            assertColor(play.getBackground(), Color.TRANSPARENT); assertColor(play.getCompoundDrawables()[0], Color.WHITE);
            play.setSelected(true);
            assertColor(play.getBackground(), Color.TRANSPARENT);
            play.setPressed(true); assertColor(play.getBackground(), AppStyle.ICON_FOCUS);
            play.setPressed(false); assertColor(play.getBackground(), Color.TRANSPARENT);
        });
    }
    @Test public void changingPlaybackIconsRetainsFocusAndIdleColors() {
        main(() -> {
            LinearLayout surface = surface();
            PlaybackBackend.State state = new PlaybackBackend.State(); state.available = true;
            PlaybackBackend backend = new PlaybackBackend() {
                @Override public State state() { return state; }
                @Override public void command(String name, String value) { }
            };
            PlaybackControls controls = new PlaybackControls(rule.getActivity(), () -> backend, () -> {},
                "Test", null, null, () -> {}, () -> {}, () -> {});
            surface.addView(controls);
            controls.activate();
            try {
                LinearLayout actions = (LinearLayout) controls.getChildAt(1);
                ImageButton play = (ImageButton) actions.getChildAt(0), mute = (ImageButton) actions.getChildAt(3);
                assertColor(play.getBackground(), AppStyle.ICON_FOCUS); assertColor(play.getDrawable(), AppStyle.BG);
                state.paused = false; state.muted = true; controls.show(false);
                assertEquals("Pause", play.getContentDescription()); assertEquals("Unmute", mute.getContentDescription());
                assertColor(play.getDrawable(), AppStyle.BG); assertColor(mute.getDrawable(), Color.WHITE);
                mute.requestFocus();
                assertColor(play.getBackground(), Color.TRANSPARENT); assertColor(play.getDrawable(), Color.WHITE);
                assertColor(mute.getBackground(), AppStyle.ICON_FOCUS); assertColor(mute.getDrawable(), AppStyle.BG);
            } finally { controls.deactivate(); }
        });
    }
    @Test public void catalogLastRowRetainsSameCardWidthsAndColumnPositions() {
        main(() -> {
            LinearLayout surface = surface();
            int columns = (Integer) invoke(rule.getActivity(), "gridColumns", new Class<?>[]{});
            org.json.JSONArray entries = new org.json.JSONArray();
            try {
                for (int i = 0; i < columns + 2; i++) entries.put(new org.json.JSONObject()
                    .put("id", i + 1).put("title", "Test " + i).put("media_type", "movie"));
            } catch (org.json.JSONException e) { throw new AssertionError(e); }
            invoke(rule.getActivity(), "fillGrid", new Class<?>[]{LinearLayout.class, org.json.JSONArray.class, String.class},
                surface, entries, "movie");
            int width = rule.getActivity().getResources().getDisplayMetrics().widthPixels;
            surface.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1200, View.MeasureSpec.EXACTLY));
            surface.layout(0, 0, width, 1200);
            LinearLayout first = (LinearLayout) surface.getChildAt(0), last = (LinearLayout) surface.getChildAt(1);
            assertEquals(columns, first.getChildCount()); assertEquals(2, last.getChildCount());
            for (int i = 0; i < 2; i++) {
                assertEquals(first.getChildAt(i).getLeft(), last.getChildAt(i).getLeft());
                assertEquals(first.getChildAt(i).getWidth(), last.getChildAt(i).getWidth());
            }
        });
    }
}
