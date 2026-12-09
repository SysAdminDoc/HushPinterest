/*
 * Original HushPinterest implementation, 2026.
 * Copyright 2026 HushPinterest contributors
 * https://github.com/SysAdminDoc/HushPinterest
 * SPDX-License-Identifier: GPL-3.0-only
 */
package app.hushpinterest.extension.pinterest.ads;

import android.graphics.Canvas;
import android.view.View;

import org.robolectric.RuntimeEnvironment;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import app.hushpinterest.extension.pinterest.settings.Settings;

/** Reaches the blurred pins' package-level parts from other packages' tests. */
public final class BlurredPinsForTests {
    private BlurredPinsForTests() {}

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Json {
        String value();
    }

    /** A pin with an ID, which a blurred cell is told apart by, and Pinterest's AI label. */
    static final class Pin {
        @Json("id") String id;
        @Json("grid_title") String gridTitle = "";
        @Json("ai_disclosures") List<Integer> aiDisclosures;

        Pin(String id, boolean labeled) {
            this.id = id;
            this.aiDisclosures = labeled ? Collections.singletonList(1) : null;
        }
    }

    /** Forgets every mark and every pin shown. */
    public static void clear() {
        BlurredPins.clearForTests();
    }

    /**
     * Whether a page with an AI-labeled pin keeps it in place with its grid cell blurred, so a tap
     * shows it rather than opening it. Blur AI pins only acts on what Hide AI-labeled pins takes out,
     * so that switch is turned on for the run.
     */
    public static boolean blursAiPin() {
        boolean hide = Settings.HIDE_AI_PINS.savedValue();
        if (!hide) Settings.HIDE_AI_PINS.save(true);
        BlurredPins.clearForTests();
        try {
            Pin labeled = new Pin("4848", true);
            FeedFilter.filter(new ArrayList<>(Arrays.asList(labeled, new Pin("4949", false))));
            View cell = new View(RuntimeEnvironment.getApplication());
            BlurredPins.hostForTests = new BlurredPins.Host() {
                @Override public Object pinOf(Object asked) {
                    return asked == cell ? labeled : null;
                }

                @Override public void drawCell(Object asked, Canvas canvas) {}
            };
            return BlurredPins.click(cell);
        } finally {
            BlurredPins.clearForTests();
            if (!hide) Settings.HIDE_AI_PINS.save(false);
        }
    }
}
