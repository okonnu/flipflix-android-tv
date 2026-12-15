package com.okonu.flipflix;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Shared app menu: centered icon grids, long-choice scrolling, remote focus,
 * motion and single-dispatch dismissal behind one reusable interface. */
final class AppMenu extends Dialog {
    interface Selection { void choose(int index); }
    static final class Action {
        final String label, icon;
        final Runnable run;
        final boolean selected;
        final int artwork;
        Action(String label, String icon, Runnable run) {
            this(label, icon, run, false);
        }
        Action(String label, String icon, Runnable run, boolean selected) {
            this(label, icon, run, selected, 0);
        }
        Action(String label, String icon, Runnable run, int artwork) {
            this(label, icon, run, false, artwork);
        }
        private Action(String label, String icon, Runnable run, boolean selected, int artwork) {
            this.label = label; this.icon = icon; this.run = run; this.selected = selected; this.artwork = artwork;
        }
    }
    static AppMenu choices(Context context, String title, String subtitle, String[] labels,
                           int selected, String icon, Selection choose) {
        return choices(context, title, subtitle, labels, selected, icon, null, choose);
    }
    static AppMenu choices(Context context, String title, String subtitle, String[] labels,
                           int selected, String icon, int[] artwork, Selection choose) {
        if (artwork != null && artwork.length != labels.length) throw new IllegalArgumentException("Artwork must match choices");
        List<Action> actions = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            int resource = artwork == null ? 0 : artwork[i];
            actions.add(new Action(labels[i], i == selected && resource == 0 ? "check" : icon,
                () -> choose.choose(index), i == selected, resource));
        }
        return new AppMenu(context, title, subtitle, actions, selected, true);
    }
    private final FrameLayout surface;
    private final TextView focusedAction;
    private final List<Button> buttons = new ArrayList<>();
    private final int columns, initial;
    private final boolean alignChoiceColumns;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingAction;
    private boolean closing, disposed;
    private int dismissKey = -1;

    AppMenu(Context context, String title, String subtitle, List<Action> actions, int initial) {
        this(context, title, subtitle, actions, initial, false);
    }

    AppMenu(Context context, String title, String subtitle, List<Action> actions, int initial, boolean showNames) {
        super(context, R.style.AppMenuTheme);
        alignChoiceColumns = showNames;
        this.initial = Math.max(0, Math.min(initial, actions.size() - 1));
        boolean wide = context.getResources().getDisplayMetrics().widthPixels / context.getResources().getDisplayMetrics().density >= 600;
        columns = Math.max(1, Math.min(actions.size(), wide ? (showNames && actions.size() > 6 ? 4 : 3) : 2));
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCancelable(false);
        surface = new FrameLayout(context);
        surface.setTag("playback-menu-surface");
        surface.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            // Keep both edges dark: menu labels span the whole screen, unlike hero copy.
            new int[]{0xf5070a11, 0xed070a11, 0xf5070a11}));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(8), dp(8), dp(8), dp(8));
        // A null subtitle requests a title-only header, without branding or helper copy.
        if (subtitle != null) {
            TextView eyebrow = text("DARKFLIX", 12, AppStyle.MUTED);
            eyebrow.setLetterSpacing(.14f);
            content.addView(eyebrow);
        }
        TextView heading = text(title, 30, Color.WHITE);
        heading.setTypeface(AppStyle.MEDIUM);
        content.addView(heading, spaced(-1, -2, 8));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView contextLine = text(subtitle, 15, AppStyle.TEXT);
            contextLine.setMaxLines(2); contextLine.setEllipsize(TextUtils.TruncateAt.END);
            content.addView(contextLine, spaced(-1, -2, 6));
        }
        focusedAction = text(actions.isEmpty() ? "" : actions.get(this.initial).label, 16, Color.WHITE);
        focusedAction.setTypeface(AppStyle.MEDIUM);
        focusedAction.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int gridWidth = Math.min(dp(showNames && actions.size() > 6 ? 720 : 420), context.getResources().getDisplayMetrics().widthPixels - dp(96));
        LinearLayout row = null;
        for (int i = 0; i < actions.size(); i++) {
            if (i % columns == 0) {
                row = new LinearLayout(context);
                row.setGravity(alignChoiceColumns ? Gravity.START : Gravity.CENTER_HORIZONTAL);
                content.addView(row, spaced(gridWidth, -2, i == 0 ? 24 : 16));
            }
            Action action = actions.get(i);
            Button tile = tile(action);
            tile.setTag("menu-option-" + i);
            buttons.add(tile);
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER_HORIZONTAL);
            FrameLayout tileFrame = new FrameLayout(context);
            tileFrame.addView(tile, new FrameLayout.LayoutParams(-1, -1));
            if (action.selected && action.artwork != 0) {
                ImageView badge = new ImageView(context);
                badge.setTag("menu-selected-" + i);
                badge.setElevation(tile.getElevation() + dp(1));
                badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                badge.setImageDrawable(new ControlIcon("check", Color.WHITE));
                badge.setPadding(dp(3), dp(3), dp(3), dp(3));
                GradientDrawable badgeBackground = new GradientDrawable();
                badgeBackground.setShape(GradientDrawable.OVAL); badgeBackground.setColor(0xffb91c35);
                badge.setBackground(badgeBackground);
                FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.END);
                badgeParams.topMargin = dp(2); badgeParams.setMarginEnd(dp(2));
                tileFrame.addView(badge, badgeParams);
            }
            cell.addView(tileFrame, new LinearLayout.LayoutParams(dp(68), dp(68)));
            if (showNames) {
                TextView name = text(action.label, 14, Color.WHITE); name.setGravity(Gravity.CENTER);
                name.setTypeface(AppStyle.MEDIUM);
                name.setMaxLines(2); name.setEllipsize(TextUtils.TruncateAt.END);
                name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(name, spaced(-1, -2, 10));
            }
            row.addView(cell, new LinearLayout.LayoutParams(gridWidth / columns, showNames ? dp(112) : -2));
            tile.setOnFocusChangeListener((v, focused) -> {
                if (!focused) return;
                focusedAction.setText(action.label);
                // Scroll the whole item, not only its button, so the caption stays visible.
                cell.post(() -> {
                    if (tile.isFocused()) cell.requestRectangleOnScreen(
                        new Rect(0, 0, cell.getWidth(), cell.getHeight()), !StartupIntro.motionEnabled(context));
                });
            });
        }
        if (!showNames) content.addView(focusedAction, spaced(-1, -2, 20));
        TextView hint = text("Press Back to return", 12, AppStyle.MUTED);
        content.addView(hint, spaced(-1, -2, showNames ? 24 : 8));
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false);
        scroll.addView(content);
        int width = Math.min(dp(860), context.getResources().getDisplayMetrics().widthPixels - dp(64));
        FrameLayout.LayoutParams body = new FrameLayout.LayoutParams(width, -2, Gravity.CENTER);
        body.topMargin = dp(20); body.bottomMargin = dp(20);
        surface.addView(scroll, body);
        setContentView(surface);
    }

    private int dp(int value) { return AppStyle.dp(getContext(), value); }
    private TextView text(String value, int size, int color) {
        TextView view = new TextView(getContext()); view.setText(value); view.setTextSize(size);
        view.setTextColor(color); view.setTypeface(AppStyle.REGULAR); view.setGravity(Gravity.CENTER); return view;
    }
    private LinearLayout.LayoutParams spaced(int width, int height, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height); p.topMargin = dp(top); return p;
    }
    private Button tile(Action action) {
        Button button = new Button(getContext());
        button.setId(View.generateViewId()); button.setText(""); button.setContentDescription(action.label);
        button.setSelected(action.selected);
        int inset = dp(action.artwork == 0 ? 20 : 14);
        button.setGravity(Gravity.CENTER); button.setPadding(inset, inset, inset, inset);
        button.setMinWidth(0); button.setMinHeight(0); button.setStateListAnimator(null);
        int[][] states = {{android.R.attr.state_focused}, {android.R.attr.state_pressed}, {}};
        StateListDrawable background = new StateListDrawable();
        for (int i = 0; i < states.length; i++) background.addState(states[i],
            AppStyle.shape(getContext(), i < 2 ? 0xf238404e : 0xe61a202b, i < 2 ? 0xffdce1e9 : Color.TRANSPARENT));
        button.setBackground(background);
        Drawable icon = action.artwork == 0 ? new ControlIcon(action.icon, Color.WHITE)
            : getContext().getDrawable(action.artwork).mutate();
        int iconSize = dp(action.artwork == 0 ? 28 : 40);
        icon.setBounds(0, 0, iconSize, iconSize);
        button.setCompoundDrawables(icon, null, null, null);
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setDefaultFocusHighlightEnabled(false);
        button.setOnClickListener(v -> { if (!closing && !disposed) { pendingAction = action.run; dismiss(); } });
        return button;
    }

    @Override public void show() {
        super.show();
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.setWindowAnimations(0);
        window.setLayout(-1, -1);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        surface.setAlpha(StartupIntro.motionEnabled(getContext()) ? 0f : 1f);
        if (!buttons.isEmpty()) buttons.get(initial).requestFocus();
        if (StartupIntro.motionEnabled(getContext())) surface.animate().alpha(1f).setDuration(280)
            .setInterpolator(new AccelerateDecelerateInterpolator()).start();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (closing || disposed) return true;
        if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_MENU) {
            // The key-up that opened this window can arrive after focus transfers.
            // Only dismiss for a complete press received by this menu.
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) dismissKey = key;
            if (event.getAction() == KeyEvent.ACTION_UP && dismissKey == key) { dismissKey = -1; dismiss(); }
            return true;
        }
        if (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int index = buttons.indexOf(getCurrentFocus());
                if (index < 0) index = initial;
                int next = index;
                if (key == KeyEvent.KEYCODE_DPAD_LEFT && index % columns > 0) next--;
                if (key == KeyEvent.KEYCODE_DPAD_RIGHT && index % columns < columns - 1 && index + 1 < buttons.size()) next++;
                if (key == KeyEvent.KEYCODE_DPAD_UP && index >= columns) next = adjacentRow(index, -1);
                if (key == KeyEvent.KEYCODE_DPAD_DOWN && (index / columns + 1) * columns < buttons.size()) next = adjacentRow(index, 1);
                if (!buttons.isEmpty()) buttons.get(next).requestFocus();
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private int adjacentRow(int index, int direction) {
        int rowStart = index / columns * columns;
        int rowCount = Math.min(columns, buttons.size() - rowStart);
        int targetStart = rowStart + direction * columns;
        int targetCount = Math.min(columns, buttons.size() - targetStart);
        // Named choices keep fixed columns; unused trailing cells are not focus targets.
        if (alignChoiceColumns) return Math.min(targetStart + index % columns, buttons.size() - 1);
        // Match the nearest visual column even when the final row is centered.
        float x = (columns - rowCount) / 2f + index - rowStart;
        int targetColumn = Math.round(x - (columns - targetCount) / 2f);
        return targetStart + Math.max(0, Math.min(targetCount - 1, targetColumn));
    }

    @Override public void dismiss() {
        if (closing || disposed) return;
        closing = true;
        surface.animate().cancel();
        if (!StartupIntro.motionEnabled(getContext()) || !isShowing()) finishDismiss();
        else surface.animate().alpha(0f).setDuration(220).setInterpolator(new AccelerateDecelerateInterpolator())
            .withEndAction(this::finishDismiss).start();
    }
    private void finishDismiss() {
        if (disposed) return;
        disposed = true;
        super.dismiss();
        // Dialog's onDismiss restores owner state before the next menu/action opens.
        if (pendingAction != null) handler.post(() -> {
            Runnable run = pendingAction; pendingAction = null;
            if (run != null) run.run();
        });
    }
    void dismissImmediately() {
        pendingAction = null;
        surface.animate().cancel();
        finishDismiss();
    }
}
