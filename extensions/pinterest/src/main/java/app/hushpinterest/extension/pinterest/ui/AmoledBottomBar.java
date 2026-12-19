/*
 * Original HushPinterest implementation, 2026.
 * Copyright 2026 HushPinterest contributors
 * https://github.com/SysAdminDoc/HushPinterest
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.hushpinterest.extension.pinterest.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import app.hushpinterest.extension.pinterest.settings.FamilyNames;
import app.hushpinterest.extension.pinterest.settings.Settings;
import app.hushpinterest.extension.shared.Utils;
import app.hushpinterest.extension.shared.diagnostics.HookStatus;

/**
 * Black bottom bar for {@link AmoledBlack}: the bar's own fill, the plain row that holds its tabs,
 * each tab's rounded background and the search pill turn black in dark mode, and frosted glass
 * under the bar washes black. The main screen looks for its bar before each frame as it starts, and
 * a bar under Pinterest's launch logo stays out of sight until the logo leaves (#48).
 */
final class AmoledBottomBar {
    private AmoledBottomBar() {}

    // Pinterest's ids, read by name the first time: -1 before that, 0 when this build has none.
    static int tabRoot = -1;
    static int searchText = -1;
    static int searchContainer = -1;

    /**
     * The bars drawn so far, each with whether it was painted black last. Each one repaints after
     * its layout passes and before its frames, and glass under one washes black.
     */
    private static final Map<View, Boolean> bars = new WeakHashMap<>();
    /** Main screens searched for their bottom bar before each frame until it turns up. */
    private static final Map<View, Boolean> barsStarting = new WeakHashMap<>();
    /** The bars kept out of sight under Pinterest's launch logo, each with its alpha before. */
    private static final Map<View, Float> veiled = new WeakHashMap<>();
    /** Pinterest's bottom bar, told apart by its simple name. */
    private static final String BOTTOM_BAR = "FloatingBottomNavBar";

    /**
     * Pinterest fills the row again, styles its tabs and builds new ones whenever the screen above
     * the bar changes, and each of those asks for a layout. A change inside the bar redraws only
     * the view that changed, so the bar's own draw doesn't run again and a new tab would keep
     * Pinterest's gray. The layout pass comes before that tab's first frame.
     */
    private static final View.OnLayoutChangeListener REPAINT =
            (bar, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                try {
                    boolean black = wanted(bar);
                    paintBar(bar, black);
                    veil(bar, black);
                } catch (Throwable failure) {
                    HookStatus.threw(FamilyNames.AMOLED_BLACK, "bottom bar layout", failure);
                }
            };

    /** See {@link AmoledBlack#bottomBar}. */
    static void bottomBar(View bar) {
        try {
            if (bar == null) return;
            if (!bars.containsKey(bar)) {
                bar.addOnLayoutChangeListener(REPAINT);
                AmoledFrames.watch(bar, "bottom bar frame", AmoledBottomBar::barFrame);
            }
            boolean black = UiHooks.enabled(FamilyNames.AMOLED_BLACK, Settings.BLACK_BOTTOM_BAR) && AmoledPaint.night(bar);
            paintBar(bar, black);
            veil(bar, black);
            View strip = AmoledStrip.gestureStrip(bar);
            if (strip != null) AmoledStrip.paintStrip(strip, AmoledStrip.stripWanted(bar.getRootView(), null));
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.AMOLED_BLACK, "bottom bar", failure);
        }
    }

    /** Whether a bottom bar has drawn in this window. */
    static boolean barIn(View root) {
        for (View bar : bars.keySet()) if (bar != null && bar.getRootView() == root) return true;
        return false;
    }

    /**
     * Before each frame of a bar on show. Pinterest tints a tab again after a pin's menu closes, and
     * fills the search pill again as search results come in, with no layout pass and no draw of the
     * bar itself, since only the view that changed redraws (#48, Galaxy S22, 14.45.0). A bar that
     * isn't black and wasn't last time is left alone, so off costs one check of the switch.
     */
    private static void barFrame(View bar) {
        if (!AmoledPaint.visible(bar)) return;
        boolean black = wanted(bar);
        veil(bar, black);
        if (black || Boolean.TRUE.equals(bars.get(bar))) paintBar(bar, black);
    }

    /** See {@link AmoledBlack#blurFill}. */
    static int blurFill(View glass, int color) {
        try {
            return glass != null && underBar(glass) && wanted(glass) ? Color.BLACK : color;
        } catch (Throwable failure) {
            HookStatus.threw(FamilyNames.AMOLED_BLACK, "bottom bar glass", failure);
            return color;
        }
    }

    /**
     * Pinterest's main screen is starting in dark mode with Black bottom bar on and no bar drawn in
     * its window yet. The bar was painted in its own first draw, so its tabs showed Pinterest's gray
     * for a moment as Pinterest started (#48). Before each frame the window is searched for the bar,
     * which is handed over the moment it turns up, before its first frame, until the hold runs out.
     */
    static void barStarting(Activity activity, View root) {
        if (!"MainActivity".equals(activity.getClass().getSimpleName()) || barsStarting.containsKey(root) || barIn(root)) return;
        if (!UiHooks.enabled(FamilyNames.AMOLED_BLACK, Settings.BLACK_BOTTOM_BAR) || !AmoledPaint.night(root)) return;
        barsStarting.put(root, Boolean.TRUE);
        root.getViewTreeObserver().addOnPreDrawListener(new BarStart(root));
    }

    private static final class BarStart implements ViewTreeObserver.OnPreDrawListener {
        private final WeakReference<View> root;
        private final long until = SystemClock.uptimeMillis() + AmoledBlack.START_HOLD_MS;

        BarStart(View root) {
            this.root = new WeakReference<>(root);
        }

        @Override public boolean onPreDraw() {
            View window = root.get();
            try {
                if (window == null) return true;
                if (barIn(window) || SystemClock.uptimeMillis() > until || !wanted(window)) {
                    done(window);
                    return true;
                }
                View bar = barUnder(window);
                if (bar == null) return true;
                done(window);
                bottomBar(bar);
            } catch (Throwable failure) {
                HookStatus.threw(FamilyNames.AMOLED_BLACK, "bottom bar start", failure);
                if (window != null) done(window);
            }
            return true;
        }

        private void done(View window) {
            window.getViewTreeObserver().removeOnPreDrawListener(this);
            barsStarting.remove(window);
        }
    }

    /** Pinterest's bottom bar in this view or under it, or null. */
    private static View barUnder(View view) {
        if (BOTTOM_BAR.equals(view.getClass().getSimpleName())) return view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            View bar = child == null ? null : barUnder(child);
            if (bar != null) return bar;
        }
        return null;
    }

    /**
     * A black bar under Pinterest's launch logo is kept out of sight until the logo leaves, since the
     * bar drew over the logo on a cold start (#48). Anything else shows it again as it was.
     */
    private static void veil(View bar, boolean black) {
        if (black && AmoledLaunch.launchScreenUp(bar)) {
            if (!veiled.containsKey(bar)) veiled.put(bar, bar.getAlpha());
            if (bar.getAlpha() != 0f) bar.setAlpha(0f);
            return;
        }
        Float alpha = veiled.remove(bar);
        if (alpha != null && bar.getAlpha() == 0f) bar.setAlpha(alpha);
    }

    private static boolean underBar(View view) {
        if (bars.isEmpty()) return false;
        for (ViewParent parent = view.getParent(); parent instanceof View; parent = parent.getParent()) {
            if (bars.containsKey(parent)) return true;
        }
        return false;
    }

    /**
     * The switch read again for a layout pass or a frame of glass, which come far more often than
     * the bar's own draw, so it isn't counted as another call.
     */
    private static boolean wanted(View view) {
        return Utils.settingsReady() && Settings.BLACK_BOTTOM_BAR.get() && AmoledPaint.night(view);
    }

    /** The bar, its tab row and its tabs. The strip behind the gesture handle is no part of it (#56). */
    private static void paintBar(View bar, boolean black) {
        bars.put(bar, black);
        AmoledPaint.paint(bar, black);
        if (!(bar instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) bar;
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            // The tab row is a plain LinearLayout. Pinterest's own views beside it keep their colors.
            if (child == null || child.getClass() != LinearLayout.class) continue;
            AmoledPaint.paint(child, black);
            tabs((ViewGroup) child, black);
        }
    }

    /**
     * Where the bar shows its tabs apart, each tab tints its own rounded background gray. A search
     * tab is a plain frame around Pinterest's search pill instead, and the pill carries the gray
     * itself or on the container inside it.
     */
    private static void tabs(ViewGroup row, boolean black) {
        if (tabRoot < 0) tabRoot = AmoledPaint.id(row, "tab_item_root");
        if (searchText < 0) searchText = AmoledPaint.id(row, "static_search_text");
        if (searchContainer < 0) searchContainer = AmoledPaint.id(row, "static_search_bar_container");
        for (int index = 0; index < row.getChildCount(); index++) {
            View tab = row.getChildAt(index);
            if (tab == null) continue;
            View background = tabRoot == 0 ? null : tab.findViewById(tabRoot);
            if (background != null) {
                AmoledPaint.paint(background, black);
                continue;
            }
            View text = searchText == 0 ? null : tab.findViewById(searchText);
            if (text == null) continue;
            paintPill(childHolding(tab, text), black);
            if (searchContainer != 0) paintPill(tab.findViewById(searchContainer), black);
        }
    }

    /**
     * Where the bar floats over the page and the phone doesn't blur, the pill is a shape filled
     * with Pinterest's half see-through wash, and that wash is its gray. A pill with no fill at
     * all sits over glass and is left alone.
     */
    private static void paintPill(View pill, boolean black) {
        if (pill == null) return;
        Drawable background = pill.getBackground();
        boolean tinted = AmoledPaint.tinted(pill);
        if (!tinted && background instanceof GradientDrawable) AmoledPaint.paint((GradientDrawable) background, black, true);
        else AmoledPaint.paint(pill, black);
    }

    /** The direct child of the tab that the inner view sits in, or null when that view isn't under the tab. */
    private static View childHolding(View tab, View inner) {
        View child = inner;
        while (child != null && child.getParent() != tab) {
            child = child.getParent() instanceof View ? (View) child.getParent() : null;
        }
        return child;
    }
}
