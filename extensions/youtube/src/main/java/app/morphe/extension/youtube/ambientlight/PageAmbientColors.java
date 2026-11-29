/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.ambientlight;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.support.v7.widget.RecyclerView;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.shared.NavigationBar;
import app.morphe.extension.youtube.shared.PlayerType;

/**
 * Spreads the colors of the images of the home page and of channel pages from the top of the page,
 * as the You tab does with the color of the avatar.
 * <p>
 * The home page takes its colors from the thumbnails that are in view, and follows them when the
 * page is scrolled. A channel page takes them from its banner and avatar, and its light scrolls
 * away with them.
 */
@SuppressWarnings("unused")
public final class PageAmbientColors {
    private PageAmbientColors() {
    }

    private enum Page {
        NONE, HOME, CHANNEL;

        boolean isEnabled() {
            return switch (this) {
                case HOME -> Settings.AMBIENT_HOME_PAGE.get();
                case CHANNEL -> Settings.AMBIENT_CHANNEL_PAGE.get();
                default -> false;
            };
        }
    }

    private static final String HOME_BROWSE_ID = "FEwhat_to_watch";
    private static final int CHANNEL_ID_LENGTH = 24;

    /** Looks for the list of a new page this often, until it is in view. */
    private static final long SCAN_INTERVAL_MS = 150;
    /** Gives up on a list other than the one shown when the page was created after this many looks. */
    private static final int MAX_SCANS = 16;
    /** Images load after the page, so the first colors are taken again a few times. */
    private static final long[] FIRST_SAMPLES_MS = {350, 1000, 2200, 4000};
    /** The home page takes new colors once it was not scrolled for this long. */
    private static final long SCROLL_SAMPLE_DELAY_MS = 450;
    private static final long FADE_MS = 450;

    /** Width of the readback of the page, in pixels. */
    private static final int SAMPLE_WIDTH = 48;
    private static final int HUE_BINS = 18;
    /** A pixel this close to the light as it was drawn shows the light, and not an image. */
    private static final int LIGHT_DISTANCE = 30;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Map<View, PageLight> lights = new WeakHashMap<>();

    private static Page pendingPage = Page.NONE;
    private static WeakReference<View> listBeforeRef = new WeakReference<>(null);
    private static int scans;
    private static final Runnable scanRunnable = PageAmbientColors::scan;

    /** The light of the list that was drawn last, which the toolbar continues. */
    private static WeakReference<PageLight> activeLightRef = new WeakReference<>(null);
    private static WeakReference<View> toolbarRef = new WeakReference<>(null);

    private static boolean isAvailable() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
    }

    private static Page pageOf(@Nullable String browseId) {
        if (browseId == null) return Page.NONE;
        if (HOME_BROWSE_ID.equals(browseId)) return Page.HOME;
        if (browseId.length() == CHANNEL_ID_LENGTH && browseId.startsWith("UC")) return Page.CHANNEL;
        return Page.NONE;
    }

    /**
     * Injection point. Called when the view of a browse page is created.
     */
    public static void setBrowseId(@Nullable String browseId) {
        onPageCreated(pageOf(browseId));
    }

    /**
     * Injection point. Called when the search results are shown, which are not a browse page.
     */
    public static void clearBrowseId() {
        onPageCreated(Page.NONE);
    }

    private static void onPageCreated(Page page) {
        if (!isAvailable()) return;
        Utils.runOnMainThread(() -> {
            try {
                if (page == Page.NONE && lights.isEmpty()) return;
                if (page != Page.NONE && !page.isEnabled() && lights.isEmpty()) return;

                pendingPage = page;
                listBeforeRef = new WeakReference<>(findPageList());
                scans = 0;
                handler.removeCallbacks(scanRunnable);
                handler.postDelayed(scanRunnable, SCAN_INTERVAL_MS);
            } catch (Exception ex) {
                Logger.printException(() -> "onPageCreated failure", ex);
            }
        });
    }

    private static void scan() {
        try {
            View list = PlayerType.getCurrent().isMaximizedOrFullscreen() ? null : findPageList();
            if (list == null || (list == listBeforeRef.get() && scans < MAX_SCANS)) {
                if (++scans <= MAX_SCANS * 2) {
                    handler.postDelayed(scanRunnable, SCAN_INTERVAL_MS);
                }
                return;
            }
            listBeforeRef = new WeakReference<>(null);

            final Page page = pendingPage;
            PageLight existing = lights.get(list);
            if (existing == null) {
                // Lists of other pages get a light too, so that the toolbar stops showing
                // the light of the page before.
                existing = new PageLight(list);
                lights.put(list, existing);
            }
            final PageLight light = existing;
            light.setPage(page);
            Logger.printDebug(() -> "Page ambient colors: " + page + " list: " + list.getClass().getSimpleName()
                    + " " + list.getWidth() + "x" + list.getHeight()
                    + " background: " + light.original);
        } catch (Exception ex) {
            Logger.printException(() -> "scan failure", ex);
        }
    }

    /**
     * @return The vertical list that fills most of the window, which is the list of the page shown.
     */
    @Nullable
    private static View findPageList() {
        Activity activity = Utils.getActivity();
        if (activity == null) return null;
        View root = activity.getWindow().getDecorView();
        Rect rect = new Rect();
        View[] best = {null};
        long[] bestArea = {0};
        findPageList(root, root.getWidth(), root.getHeight(), rect, best, bestArea, 0);
        return best[0];
    }

    private static void findPageList(View view, int rootWidth, int rootHeight, Rect rect,
                                     View[] best, long[] bestArea, int depth) {
        if (view.getVisibility() != View.VISIBLE || depth > 40) return;
        if (view instanceof RecyclerView) {
            if (view.isShown() && view.getGlobalVisibleRect(rect)
                    && rect.width() >= rootWidth * 0.8f && rect.height() >= rootHeight * 0.4f) {
                long area = (long) rect.width() * rect.height();
                if (area > bestArea[0]) {
                    bestArea[0] = area;
                    best[0] = view;
                }
            }
            // The lists in a list are shelves.
            return;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                findPageList(group.getChildAt(i), rootWidth, rootHeight, rect, best, bestArea, depth + 1);
            }
        }
    }

    private static boolean isDarkTheme() {
        return Utils.isDarkModeEnabled();
    }

    /**
     * The toolbar above the list shows the top of the light, so that it does not start at an edge.
     */
    private static void updateToolbar(@Nullable PageLight light) {
        View layout = NavigationBar.getToolbarLayout();
        if (layout == null) return;
        if (toolbarRef.get() != layout) {
            toolbarRef = new WeakReference<>(layout);
        }
        Drawable background = layout.getBackground();
        if (!(background instanceof ToolbarLight)) {
            if (light == null) return;
            ToolbarLight toolbarLight = new ToolbarLight(layout, background);
            layout.setBackground(toolbarLight);
            Logger.printDebug(() -> "Page ambient colors toolbar background: " + toolbarLight.original);
        }
        layout.invalidate();
    }

    private static int[] locationInWindow(View view, int[] location) {
        view.getLocationInWindow(location);
        return location;
    }

    /**
     * Ambient color of a hue: deep on a dark page, pale on a light one.
     */
    private static int ambientColor(int color, boolean dark) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (dark) {
            hsv[1] = Math.max(0.45f, Math.min(0.9f, hsv[1] * 1.1f));
            hsv[2] = 0.5f;
        } else {
            hsv[1] = Math.max(0.12f, Math.min(0.35f, hsv[1] * 0.4f));
            hsv[2] = 1f;
        }
        return Color.HSVToColor(hsv);
    }

    private static int mix(int from, int to, float fraction) {
        if (fraction >= 1f) return to;
        if (fraction <= 0f) return from;
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * fraction),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * fraction),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * fraction),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * fraction));
    }

    /**
     * The light of one page list. It is the background of the list, and draws the background
     * the list had under it.
     */
    private static final class PageLight extends Drawable implements Drawable.Callback {
        private final WeakReference<View> listRef;
        @Nullable
        final Drawable original;
        private Page page = Page.NONE;

        /** Colors as shown, faded from {@code from} to {@code to}. Transparent while not known. */
        private int fromPrimary, fromSecondary, toPrimary, toSecondary;
        private long fadeStart;
        private boolean hasColors;

        private final Paint primaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private final Paint secondaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        private int shaderPrimary, shaderSecondary, shaderWidth, shaderHeight;
        private boolean shaderDark;
        /** Height of the light, from its origin. */
        private float reach;

        private int lastScroll = Integer.MIN_VALUE;
        private final Runnable sampleRunnable = this::sample;
        private final int[] location = new int[2];

        PageLight(View list) {
            listRef = new WeakReference<>(list);
            original = list.getBackground();
            install(list);
        }

        private void install(View list) {
            if (list.getBackground() == this) return;
            if (original != null) {
                original.setCallback(this);
            }
            list.setBackground(this);
        }

        void setPage(Page page) {
            this.page = page;
            View list = listRef.get();
            if (list == null) return;
            install(list);
            handler.removeCallbacks(sampleRunnable);
            if (page != Page.NONE) {
                for (long delay : FIRST_SAMPLES_MS) {
                    handler.postDelayed(() -> {
                        if (this.page == page) sample();
                    }, delay);
                }
            }
            invalidateSelf();
        }

        private boolean isLit() {
            return page != Page.NONE && page.isEnabled();
        }

        private int scrollOffset(View list) {
            return list instanceof RecyclerView recycler ? recycler.computeVerticalScrollOffset() : 0;
        }

        /** Window y of the top of the light. */
        int originY(View list) {
            int top = locationInWindow(list, location)[1];
            View toolbar = NavigationBar.getToolbarLayout();
            if (toolbar != null && toolbar.isShown()) {
                int[] toolbarLocation = locationInWindow(toolbar, new int[2]);
                int toolbarBottom = toolbarLocation[1] + toolbar.getHeight();
                if (toolbarBottom <= top + 2 && toolbarBottom >= top - toolbar.getHeight()) {
                    top = Math.min(top, toolbarLocation[1]);
                }
            }
            if (page == Page.CHANNEL) {
                top -= scrollOffset(list);
            }
            return top;
        }

        /**
         * Draws the light into a canvas whose origin is at the window position given.
         * Only the area of the bounds is drawn.
         */
        void drawLight(Canvas canvas, Rect bounds, int viewWindowX, int viewWindowY, boolean animate) {
            View list = listRef.get();
            if (list == null || !hasColors) return;

            float fraction = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
            int primary = mix(fromPrimary, toPrimary, fraction);
            int secondary = mix(fromSecondary, toSecondary, fraction);

            int listX = locationInWindow(list, location)[0];
            int originY = originY(list);
            int width = list.getWidth();
            int height = list.getRootView().getHeight();
            boolean dark = isDarkTheme();
            if (primary != shaderPrimary || secondary != shaderSecondary || width != shaderWidth
                    || height != shaderHeight || dark != shaderDark) {
                shaderPrimary = primary;
                shaderSecondary = secondary;
                shaderWidth = width;
                shaderHeight = height;
                shaderDark = dark;
                reach = Math.max(width * 0.9f, height * 0.5f);
                int strength = dark ? 0xE6 : 0xC0;
                primaryPaint.setShader(new RadialGradient(width * 0.12f, 0, reach * 1.15f,
                        new int[]{withAlpha(primary, strength), withAlpha(primary, strength * 55 / 100),
                                withAlpha(primary, strength * 18 / 100), withAlpha(primary, 0)},
                        new float[]{0f, 0.4f, 0.72f, 1f}, Shader.TileMode.CLAMP));
                secondaryPaint.setShader(new RadialGradient(width * 0.95f, 0, reach * 0.9f,
                        new int[]{withAlpha(secondary, strength * 70 / 100),
                                withAlpha(secondary, strength * 25 / 100), withAlpha(secondary, 0)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            }

            float dx = listX - viewWindowX;
            float dy = originY - viewWindowY;
            float lightBottom = dy + reach * 1.15f;
            if (lightBottom <= bounds.top || dy >= bounds.bottom) return;

            canvas.save();
            canvas.clipRect(bounds);
            canvas.translate(dx, dy);
            float bottom = Math.min(reach * 1.15f, bounds.bottom - dy);
            float top = Math.max(0, bounds.top - dy);
            canvas.drawRect(0, top, width, bottom, primaryPaint);
            canvas.drawRect(0, top, width, Math.min(reach * 0.9f, bottom), secondaryPaint);
            canvas.restore();

            if (animate && fraction < 1f) {
                invalidateSelf();
                View toolbar = toolbarRef.get();
                if (toolbar != null) toolbar.invalidate();
            }
        }

        /** The color with its alpha scaled by the alpha given. */
        private static int withAlpha(int color, int alpha) {
            alpha = Math.max(0, Math.min(255, alpha)) * Color.alpha(color) / 255;
            return (color & 0x00FFFFFF) | (alpha << 24);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (original != null) {
                original.setBounds(getBounds());
                original.draw(canvas);
            }
            View list = listRef.get();
            if (list == null || !isLit()) {
                // A page without light is shown, so the toolbar shows none.
                if (list != null && list.isShown() && activeLightRef.get() != null) {
                    activeLightRef = new WeakReference<>(null);
                    updateToolbarIfLit(null);
                }
                return;
            }

            if (activeLightRef.get() != this) {
                activeLightRef = new WeakReference<>(this);
                updateToolbarIfLit(this);
            }

            int scroll = scrollOffset(list);
            if (scroll != lastScroll) {
                boolean first = lastScroll == Integer.MIN_VALUE;
                lastScroll = scroll;
                if (!first) {
                    if (page == Page.HOME) {
                        handler.removeCallbacks(sampleRunnable);
                        handler.postDelayed(sampleRunnable, SCROLL_SAMPLE_DELAY_MS);
                    } else {
                        // The light of a channel scrolls under the toolbar.
                        View toolbar = toolbarRef.get();
                        if (toolbar != null) toolbar.invalidate();
                    }
                }
            }

            int[] listLocation = locationInWindow(list, new int[2]);
            drawLight(canvas, getBounds(), listLocation[0], listLocation[1], true);
        }

        private void updateToolbarIfLit(@Nullable PageLight light) {
            View toolbar = NavigationBar.getToolbarLayout();
            if (light == null && (toolbar == null || !(toolbar.getBackground() instanceof ToolbarLight))) return;
            updateToolbar(light);
        }

        /**
         * Reads back the page as it is on screen, and takes the colors of its images.
         */
        @SuppressLint("NewApi")
        private void sample() {
            try {
                View list = listRef.get();
                if (list == null || !isLit() || !list.isShown()) return;
                if (PlayerType.getCurrent().isMaximizedOrFullscreen()) return;
                Activity activity = Utils.getActivity();
                if (activity == null) return;
                Window window = activity.getWindow();

                Rect rect = new Rect();
                if (!list.getGlobalVisibleRect(rect) || rect.width() <= 0 || rect.height() <= 0) return;
                int[] listLocation = locationInWindow(list, new int[2]);
                final Page sampledPage = page;
                if (sampledPage == Page.CHANNEL) {
                    // The banner and the avatar are at the top. Once they are scrolled away
                    // the colors stay.
                    int scroll = scrollOffset(list);
                    int headerHeight = Math.round(Math.max(rect.width() * 0.62f, rect.height() * 0.28f));
                    if (scroll >= headerHeight / 2) return;
                    rect.bottom = Math.min(rect.bottom, rect.top + headerHeight - scroll);
                }
                if (rect.height() <= 0) return;

                final int sampleWidth = SAMPLE_WIDTH;
                final int sampleHeight = Math.max(8, Math.min(160,
                        Math.round(SAMPLE_WIDTH * rect.height() / (float) rect.width())));
                Bitmap bitmap = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888);
                // What the light looks like there now, so that it is not taken for an image.
                Bitmap expected = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(expected);
                canvas.drawColor(ThemeUtils.getAppBackgroundColor());
                canvas.scale(sampleWidth / (float) rect.width(), sampleHeight / (float) rect.height());
                Rect area = new Rect(0, 0, rect.width(), rect.height());
                drawLight(canvas, area, rect.left, rect.top, false);

                final Rect captured = new Rect(rect);
                PixelCopy.request(window, captured, bitmap, result -> {
                    try {
                        if (result != PixelCopy.SUCCESS) {
                            Logger.printDebug(() -> "Page ambient colors readback failed: " + result);
                            return;
                        }
                        if (page != sampledPage) return;
                        analyze(bitmap, expected);
                    } catch (Exception ex) {
                        Logger.printException(() -> "Page ambient colors analyze failure", ex);
                    } finally {
                        bitmap.recycle();
                        expected.recycle();
                    }
                }, handler);
            } catch (Exception ex) {
                Logger.printException(() -> "Page ambient colors sample failure", ex);
            }
        }

        private void analyze(Bitmap bitmap, Bitmap expected) {
            final int width = bitmap.getWidth();
            final int height = bitmap.getHeight();
            int[] pixels = new int[width * height];
            int[] lightPixels = new int[width * height];
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
            expected.getPixels(lightPixels, 0, width, 0, 0, width, height);

            float[] weights = new float[HUE_BINS];
            float[] reds = new float[HUE_BINS];
            float[] greens = new float[HUE_BINS];
            float[] blues = new float[HUE_BINS];
            float[] hsv = new float[3];
            float total = 0;
            for (int i = 0; i < pixels.length; i++) {
                int pixel = pixels[i];
                int light = lightPixels[i];
                int distance = Math.abs(Color.red(pixel) - Color.red(light))
                        + Math.abs(Color.green(pixel) - Color.green(light))
                        + Math.abs(Color.blue(pixel) - Color.blue(light));
                if (distance < LIGHT_DISTANCE) continue;
                Color.colorToHSV(pixel, hsv);
                if (hsv[1] < 0.2f || hsv[2] < 0.15f) continue;
                float weight = hsv[1] * hsv[2];
                int bin = Math.min(HUE_BINS - 1, (int) (hsv[0] / 360f * HUE_BINS));
                weights[bin] += weight;
                reds[bin] += Color.red(pixel) * weight;
                greens[bin] += Color.green(pixel) * weight;
                blues[bin] += Color.blue(pixel) * weight;
                total += weight;
            }

            // Too little color, as with gray images or images still loading.
            if (total < pixels.length * 0.02f) {
                final float seen = total;
                Logger.printDebug(() -> "Page ambient colors: too little color " + seen + " of " + pixels.length);
                return;
            }

            int top = -1;
            float topScore = 0;
            float[] scores = new float[HUE_BINS];
            for (int bin = 0; bin < HUE_BINS; bin++) {
                scores[bin] = weights[bin]
                        + 0.5f * (weights[(bin + 1) % HUE_BINS] + weights[(bin + HUE_BINS - 1) % HUE_BINS]);
                if (scores[bin] > topScore) {
                    topScore = scores[bin];
                    top = bin;
                }
            }
            int second = -1;
            float secondScore = 0;
            for (int bin = 0; bin < HUE_BINS; bin++) {
                int apart = Math.abs(bin - top);
                apart = Math.min(apart, HUE_BINS - apart);
                if (apart >= 3 && scores[bin] > secondScore && scores[bin] >= topScore * 0.25f) {
                    secondScore = scores[bin];
                    second = bin;
                }
            }

            int primary = averageColor(top, weights, reds, greens, blues);
            int secondary = second >= 0 ? averageColor(second, weights, reds, greens, blues) : primary;
            boolean dark = isDarkTheme();
            setColors(ambientColor(primary, dark), ambientColor(secondary, dark));
        }

        private static int averageColor(int bin, float[] weights, float[] reds, float[] greens, float[] blues) {
            float weight = 0, red = 0, green = 0, blue = 0;
            for (int offset = -1; offset <= 1; offset++) {
                int index = (bin + offset + HUE_BINS) % HUE_BINS;
                float factor = offset == 0 ? 1f : 0.5f;
                weight += weights[index] * factor;
                red += reds[index] * factor;
                green += greens[index] * factor;
                blue += blues[index] * factor;
            }
            if (weight <= 0) return Color.GRAY;
            return Color.rgb(Math.round(red / weight), Math.round(green / weight), Math.round(blue / weight));
        }

        private void setColors(int primary, int secondary) {
            if (hasColors && primary == toPrimary && secondary == toSecondary) return;
            float fraction = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
            if (hasColors) {
                fromPrimary = mix(fromPrimary, toPrimary, fraction);
                fromSecondary = mix(fromSecondary, toSecondary, fraction);
            } else {
                // Fade in from nothing.
                fromPrimary = primary & 0x00FFFFFF;
                fromSecondary = secondary & 0x00FFFFFF;
            }
            toPrimary = primary;
            toSecondary = secondary;
            hasColors = true;
            fadeStart = SystemClock.uptimeMillis();
            Logger.printDebug(() -> "Page ambient colors: " + page + " "
                    + Integer.toHexString(primary) + " " + Integer.toHexString(secondary));
            invalidateSelf();
            View toolbar = toolbarRef.get();
            if (toolbar != null) toolbar.invalidate();
        }

        @Override
        protected void onBoundsChange(@NonNull Rect bounds) {
            if (original != null) original.setBounds(bounds);
        }

        @Override
        public void setAlpha(int alpha) {
            if (original != null) original.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            if (original != null) original.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public boolean getPadding(@NonNull Rect padding) {
            return false;
        }

        @Override
        public void invalidateDrawable(@NonNull Drawable who) {
            invalidateSelf();
        }

        @Override
        public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {
            scheduleSelf(what, when);
        }

        @Override
        public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {
            unscheduleSelf(what);
        }
    }

    /**
     * The background of the toolbar, which shows the part of the light of the page behind it.
     */
    private static final class ToolbarLight extends Drawable implements Drawable.Callback {
        private final WeakReference<View> viewRef;
        @Nullable
        final Drawable original;
        private final int[] location = new int[2];

        ToolbarLight(View view, @Nullable Drawable original) {
            viewRef = new WeakReference<>(view);
            this.original = original;
            if (original != null) {
                original.setCallback(this);
            }
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (original != null) {
                original.setBounds(getBounds());
                original.draw(canvas);
            }
            View view = viewRef.get();
            PageLight light = activeLightRef.get();
            if (view == null || light == null || !light.isLit()) return;
            View list = light.listRef.get();
            if (list == null || !list.isShown()) return;

            view.getLocationInWindow(location);
            light.drawLight(canvas, getBounds(), location[0], location[1], false);
        }

        @Override
        protected void onBoundsChange(@NonNull Rect bounds) {
            if (original != null) original.setBounds(bounds);
        }

        @Override
        public void setAlpha(int alpha) {
            if (original != null) original.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            if (original != null) original.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public boolean getPadding(@NonNull Rect padding) {
            return original != null && original.getPadding(padding);
        }

        @Override
        public void invalidateDrawable(@NonNull Drawable who) {
            invalidateSelf();
        }

        @Override
        public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) {
            scheduleSelf(what, when);
        }

        @Override
        public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) {
            unscheduleSelf(what);
        }
    }
}
