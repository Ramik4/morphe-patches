/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.ambientlight;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.support.v7.widget.RecyclerView;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.shared.NavigationBar;
import app.morphe.extension.youtube.shared.PlayerType;

/**
 * Spreads a glow of the main color of the images of a page from its top, as the You tab does
 * with the color of the avatar.
 * <p>
 * Feed pages (home, subscriptions) take the color of the thumbnails near the top of the screen,
 * and follow them when the page is scrolled. Channel pages take it from the banner and avatar.
 * The glow is the background of the whole page with all its tabs, and the page colored
 * backgrounds in it, such as the bar of the tabs, are made transparent.
 */
@SuppressWarnings("unused")
public final class PageAmbientColors {
    private PageAmbientColors() {
    }

    private enum Page {
        NONE, FEED, CHANNEL;

        boolean isEnabled() {
            return switch (this) {
                case FEED -> Settings.AMBIENT_HOME_PAGE.get();
                case CHANNEL -> Settings.AMBIENT_CHANNEL_PAGE.get();
                default -> false;
            };
        }
    }

    private static final String[] FEED_BROWSE_IDS = {
            "FEwhat_to_watch", "FEsubscriptions", "FEtrending", "FEexplore"
    };
    private static final int CHANNEL_ID_LENGTH = 24;

    /** Images load after the page, so the first color is taken again a few times. */
    private static final long[] FIRST_SAMPLES_MS = {300, 900, 1800, 3200, 5000};
    /** A feed takes a new color once it was not scrolled for this long. */
    private static final long SCROLL_SAMPLE_DELAY_MS = 600;
    private static final long FADE_MS = 900;
    private static final long CLEAR_DELAY_MS = 120;

    /** How far down the window the glow reaches, of its height. */
    private static final float REACH = 0.72f;
    /** Width of the readback of the page, in pixels. */
    private static final int SAMPLE_WIDTH = 48;
    private static final int HUE_BINS = 24;
    /** A pixel this close to the glow as it was drawn shows the glow, and not an image. */
    private static final int GLOW_DISTANCE = 30;
    /** A new color closer than this to the one shown is not worth a change. */
    private static final int MIN_COLOR_CHANGE = 40;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Map<Object, Page> fragmentPages = new WeakHashMap<>();
    private static final Map<Object, WeakReference<View>> fragmentViews = new WeakHashMap<>();
    private static final Map<View, PageLight> lights = new WeakHashMap<>();

    private static WeakReference<Object> browseFragmentRef = new WeakReference<>(null);
    private static WeakReference<Object> creatingFragmentRef = new WeakReference<>(null);

    private static boolean isAvailable() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
    }

    private static Page pageOf(@Nullable String browseId) {
        if (browseId == null) return Page.NONE;
        for (String id : FEED_BROWSE_IDS) {
            if (id.equals(browseId)) return Page.FEED;
        }
        if (browseId.length() == CHANNEL_ID_LENGTH && browseId.startsWith("UC")) return Page.CHANNEL;
        return Page.NONE;
    }

    /**
     * Injection point. The browse fragment that is given a page, just before {@link #setBrowseId}.
     */
    public static void setBrowseFragment(Object fragment) {
        browseFragmentRef = new WeakReference<>(fragment);
    }

    /**
     * Injection point. Called with every browse page that is shown, including cached ones.
     */
    public static void setBrowseId(@Nullable String browseId) {
        if (!isAvailable()) return;
        try {
            Object fragment = browseFragmentRef.get();
            browseFragmentRef = new WeakReference<>(null);
            Page page = pageOf(browseId);
            Logger.printDebug(() -> "Page ambient colors browse id: " + browseId + " " + page
                    + " fragment: " + (fragment == null ? null : fragment.getClass().getSimpleName()));
            if (fragment == null) return;
            Utils.runOnMainThread(() -> {
                fragmentPages.put(fragment, page);
                applyWhenShown(fragment, 0);
                invalidateToolbarSoon();
            });
        } catch (Exception ex) {
            Logger.printException(() -> "setBrowseId failure", ex);
        }
    }

    /**
     * Injection point. Called when the search results are shown, which are not a browse page.
     */
    public static void clearBrowseId() {
        if (!isAvailable()) return;
        Utils.runOnMainThread(PageAmbientColors::invalidateToolbarSoon);
    }

    /**
     * Injection point. The browse fragment whose view {@link #onBrowseViewCreated} is given next.
     */
    public static void setCreatingFragment(Object fragment) {
        creatingFragmentRef = new WeakReference<>(fragment);
    }

    /**
     * Injection point. The view a browse fragment created.
     */
    public static void onBrowseViewCreated(@Nullable View view) {
        if (!isAvailable()) return;
        try {
            Object fragment = creatingFragmentRef.get();
            creatingFragmentRef = new WeakReference<>(null);
            Logger.printDebug(() -> "Page ambient colors view created: "
                    + (view == null ? null : view.getClass().getSimpleName())
                    + " fragment: " + (fragment == null ? null : fragment.getClass().getSimpleName()));
            if (fragment == null || view == null) return;
            fragmentViews.put(fragment, new WeakReference<>(view));
            Utils.runOnMainThread(() -> applyWhenShown(fragment, 0));
        } catch (Exception ex) {
            Logger.printException(() -> "onBrowseViewCreated failure", ex);
        }
    }

    /** Looks for the view of the page this often, until it is in the window. */
    private static final long VIEW_RETRY_MS = 200;
    private static final int MAX_VIEW_RETRIES = 15;

    private static void applyWhenShown(Object fragment, int tries) {
        Page page = fragmentPages.get(fragment);
        if (page == null) return;
        if (page != Page.NONE && page.isEnabled() && viewOf(fragment) == null) {
            if (tries < MAX_VIEW_RETRIES) {
                handler.postDelayed(() -> applyWhenShown(fragment, tries + 1), VIEW_RETRY_MS);
            } else {
                Logger.printDebug(() -> "Page ambient colors: no view for " + page);
            }
            return;
        }
        apply(fragment);
    }

    /**
     * @return The view of the fragment. The view it returned when created, or else the largest
     *         view in the window that a field of the fragment holds.
     */
    @Nullable
    private static View viewOf(Object fragment) {
        WeakReference<View> viewRef = fragmentViews.get(fragment);
        View view = viewRef == null ? null : viewRef.get();
        if (view != null) return view;

        // The fragment also holds the container of all pages, which is as large as its own view.
        // Its own view is the deepest of the largest ones.
        List<View> candidates = new ArrayList<>();
        long maxArea = 0;
        try {
            for (Class<?> type = fragment.getClass(); type != null && type != Object.class;
                 type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || !View.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    field.setAccessible(true);
                    if (field.get(fragment) instanceof View candidate && candidate.isAttachedToWindow()) {
                        candidates.add(candidate);
                        maxArea = Math.max(maxArea, (long) candidate.getWidth() * candidate.getHeight());
                    }
                }
            }
        } catch (Exception ex) {
            Logger.printDebug(() -> "Page ambient colors: fragment fields not readable", ex);
        }
        View best = null;
        int bestDepth = -1;
        for (View candidate : candidates) {
            if ((long) candidate.getWidth() * candidate.getHeight() < maxArea * 0.8f) continue;
            int depth = 0;
            for (View parent = parentOf(candidate); parent != null; parent = parentOf(parent)) depth++;
            if (depth > bestDepth) {
                bestDepth = depth;
                best = candidate;
            }
        }
        if (best != null && maxArea > 0) {
            final View found = best;
            Logger.printDebug(() -> "Page ambient colors: view from fragment field: "
                    + found.getClass().getSimpleName() + " " + found.getWidth() + "x" + found.getHeight());
            fragmentViews.put(fragment, new WeakReference<>(best));
        }
        return best;
    }

    private static void apply(Object fragment) {
        try {
            Page page = fragmentPages.get(fragment);
            View view = viewOf(fragment);
            if (page == null || view == null) return;

            PageLight light = lights.get(view);
            if (light == null) {
                if (page == Page.NONE || !page.isEnabled()) return;
                // A page in a page, such as a tab, shows the glow of the page around it.
                if (isInsideLitPage(view)) return;
                light = new PageLight(view);
                lights.put(view, light);
            }
            light.setPage(page);
            Logger.printDebug(() -> "Page ambient colors: " + page + " page: " + view.getClass().getSimpleName()
                    + " " + view.getWidth() + "x" + view.getHeight());
        } catch (Exception ex) {
            Logger.printException(() -> "apply failure", ex);
        }
    }

    private static boolean isInsideLitPage(View view) {
        for (View parent = parentOf(view); parent != null; parent = parentOf(parent)) {
            PageLight light = lights.get(parent);
            if (light != null && light.isLit()) return true;
        }
        return false;
    }

    @Nullable
    private static View parentOf(View view) {
        return view.getParent() instanceof View parent ? parent : null;
    }

    /** The glow of the page in view, which the toolbar continues. */
    @Nullable
    private static PageLight shownLight() {
        for (PageLight light : lights.values()) {
            View root = light.rootRef.get();
            if (root != null && light.isLit() && light.hasColors && root.isShown()) return light;
        }
        return null;
    }

    private static void invalidateToolbar() {
        View toolbar = NavigationBar.getToolbarLayout();
        if (toolbar == null) return;
        if (!(toolbar.getBackground() instanceof ToolbarLight)) {
            if (lights.isEmpty()) return;
            toolbar.setBackground(new ToolbarLight(toolbar, toolbar.getBackground()));
        }
        toolbar.invalidate();
    }

    private static void invalidateToolbarSoon() {
        handler.postDelayed(PageAmbientColors::invalidateToolbar, 150);
        handler.postDelayed(PageAmbientColors::invalidateToolbar, 500);
    }

    @Nullable
    private static RecyclerView findList(View view, Rect rect, int minWidth, int minHeight) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof RecyclerView list) {
            return list.getGlobalVisibleRect(rect) && rect.width() >= minWidth && rect.height() >= minHeight
                    ? list : null;
        }
        if (view instanceof ViewGroup group) {
            RecyclerView best = null;
            long bestArea = 0;
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                RecyclerView list = findList(group.getChildAt(i), rect, minWidth, minHeight);
                if (list != null) {
                    list.getGlobalVisibleRect(rect);
                    long area = (long) rect.width() * rect.height();
                    if (area > bestArea) {
                        bestArea = area;
                        best = list;
                    }
                }
            }
            return best;
        }
        return null;
    }

    private static boolean isDarkTheme() {
        return Utils.isDarkModeEnabled();
    }

    /**
     * The glow color of an image color: deep and rich on a dark page, pale on a light one.
     */
    private static int glowColor(int color, boolean dark) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        if (dark) {
            hsv[1] = Math.max(0.5f, Math.min(0.88f, hsv[1] * 1.35f));
            hsv[2] = 0.56f;
        } else {
            hsv[1] = Math.max(0.14f, Math.min(0.32f, hsv[1] * 0.45f));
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

    private static int distance(int first, int second) {
        return Math.abs(Color.red(first) - Color.red(second))
                + Math.abs(Color.green(first) - Color.green(second))
                + Math.abs(Color.blue(first) - Color.blue(second));
    }

    /** The color with its alpha scaled by the alpha given. */
    private static int withAlpha(int color, int alpha) {
        alpha = Math.max(0, Math.min(255, alpha)) * Color.alpha(color) / 255;
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /**
     * The glow of one page. It is the background of the view of the page, and draws the
     * background the view had under it.
     */
    private static final class PageLight extends Drawable implements Drawable.Callback {
        final WeakReference<View> rootRef;
        @Nullable
        private final Drawable original;
        private Page page = Page.NONE;

        /** Colors as shown, faded from {@code from} to {@code to}. */
        private int fromPrimary, fromAccent, toPrimary, toAccent;
        private long fadeStart;
        boolean hasColors;
        /** When the page was last set, for the first samples of a channel. */
        private long pageSetTime;

        private final Paint verticalPaint = new Paint(Paint.DITHER_FLAG);
        private final Paint cornerPaint = new Paint(Paint.DITHER_FLAG);
        private final Paint accentPaint = new Paint(Paint.DITHER_FLAG);
        private int shaderPrimary, shaderAccent, shaderWidth, shaderHeight;
        private boolean shaderDark;

        private final IdentityHashMap<View, Drawable> cleared = new IdentityHashMap<>();
        private final Runnable clearRunnable = this::clearPageBackgrounds;
        private final Runnable sampleRunnable = this::sample;
        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::onLayout;
        private final ViewTreeObserver.OnScrollChangedListener scrollListener = this::onScrolled;
        private boolean listening;
        private boolean loggedBackgrounds;
        private final int[] location = new int[2];

        PageLight(View root) {
            rootRef = new WeakReference<>(root);
            original = root.getBackground();
            if (original != null) {
                original.setCallback(this);
            }
            root.setBackground(this);
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View view) {
                    listen(isLit());
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View view) {
                    listen(false);
                }
            });
        }

        boolean isLit() {
            return page != Page.NONE && page.isEnabled();
        }

        void setPage(Page page) {
            this.page = page;
            pageSetTime = SystemClock.uptimeMillis();
            View root = rootRef.get();
            if (root == null) return;
            if (root.getBackground() != this) {
                root.setBackground(this);
            }
            handler.removeCallbacks(sampleRunnable);
            if (isLit()) {
                listen(true);
                handler.postDelayed(clearRunnable, CLEAR_DELAY_MS);
                for (long delay : FIRST_SAMPLES_MS) {
                    handler.postDelayed(() -> {
                        if (this.page == page) sample();
                    }, delay);
                }
            } else {
                listen(false);
                restoreBackgrounds();
            }
            invalidateSelf();
        }

        private void listen(boolean listen) {
            View root = rootRef.get();
            if (root == null || listen == listening) return;
            ViewTreeObserver observer = root.getViewTreeObserver();
            if (!observer.isAlive()) return;
            listening = listen;
            if (listen) {
                observer.addOnGlobalLayoutListener(layoutListener);
                observer.addOnScrollChangedListener(scrollListener);
            } else {
                observer.removeOnGlobalLayoutListener(layoutListener);
                observer.removeOnScrollChangedListener(scrollListener);
            }
        }

        private void onLayout() {
            View root = rootRef.get();
            if (root == null || !root.isShown()) return;
            handler.removeCallbacks(clearRunnable);
            handler.postDelayed(clearRunnable, CLEAR_DELAY_MS);
        }

        private void onScrolled() {
            View root = rootRef.get();
            if (page != Page.FEED || root == null || !root.isShown()) return;
            handler.removeCallbacks(sampleRunnable);
            handler.postDelayed(sampleRunnable, SCROLL_SAMPLE_DELAY_MS);
        }

        /**
         * Makes the page colored backgrounds in the page transparent, such as the bar of the
         * tabs and the header of a channel, so the glow shows through them.
         */
        private void clearPageBackgrounds() {
            try {
                View root = rootRef.get();
                if (root == null || !isLit() || !root.isShown()) return;
                List<String> kept = loggedBackgrounds ? null : new ArrayList<>();
                clearPageBackgrounds(root, root, root.getWidth() / 2, ThemeUtils.getAppBackgroundColor(), kept, 0);
                if (kept != null) {
                    loggedBackgrounds = true;
                    final int count = cleared.size();
                    Logger.printDebug(() -> "Page ambient colors cleared: " + count + " kept backgrounds: " + kept);
                }
            } catch (Exception ex) {
                Logger.printException(() -> "clearPageBackgrounds failure", ex);
            }
        }

        private void clearPageBackgrounds(View view, View root, int minWidth, int pageColor,
                                          @Nullable List<String> kept, int depth) {
            if (view.getVisibility() != View.VISIBLE || depth > 40) return;
            if (view != root) {
                Drawable background = view.getBackground();
                if (background != null && view.getWidth() >= minWidth
                        && !(background instanceof PageLight) && !cleared.containsKey(view)) {
                    if (isPageColored(background, pageColor)) {
                        cleared.put(view, background);
                        view.setBackground(null);
                    } else if (kept != null && kept.size() < 20) {
                        kept.add(view.getClass().getSimpleName() + "/" + idName(view) + "/"
                                + background.getClass().getSimpleName() + "/" + colorOf(background));
                    }
                }
            }
            if (view instanceof ViewGroup group) {
                // Of a list only its pages and rows as wide as the page, and not the cards of a shelf.
                final boolean list = view instanceof RecyclerView;
                for (int i = 0, count = group.getChildCount(); i < count; i++) {
                    View child = group.getChildAt(i);
                    if (list && child.getWidth() < minWidth) continue;
                    clearPageBackgrounds(child, root, minWidth, pageColor, kept, depth + 1);
                }
            }
        }

        private static String idName(View view) {
            try {
                return view.getId() == View.NO_ID ? "" : view.getResources().getResourceEntryName(view.getId());
            } catch (Exception ex) {
                return Integer.toHexString(view.getId());
            }
        }

        @Nullable
        private static String colorOf(Drawable background) {
            Integer color = solidColor(background);
            return color == null ? null : Integer.toHexString(color);
        }

        @Nullable
        private static Integer solidColor(Drawable background) {
            if (background instanceof ColorDrawable color) {
                return color.getColor();
            }
            if (background instanceof GradientDrawable gradient) {
                ColorStateList colors = gradient.getColor();
                return colors == null ? null : colors.getDefaultColor();
            }
            return null;
        }

        private static boolean isPageColored(Drawable background, int pageColor) {
            Integer color = solidColor(background);
            return color != null && Color.alpha(color) == 255 && distance(color, pageColor) <= 12;
        }

        private void restoreBackgrounds() {
            for (Map.Entry<View, Drawable> entry : cleared.entrySet()) {
                if (entry.getKey().getBackground() == null) {
                    entry.getKey().setBackground(entry.getValue());
                }
            }
            cleared.clear();
        }

        /**
         * Draws the glow into a canvas whose origin is at the window position given.
         * Only the area of the bounds is drawn.
         */
        void drawGlow(Canvas canvas, Rect bounds, int viewWindowX, int viewWindowY, boolean animate) {
            View root = rootRef.get();
            if (root == null || !hasColors) return;

            float fraction = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
            int primary = mix(fromPrimary, toPrimary, fraction);
            int accent = mix(fromAccent, toAccent, fraction);

            root.getLocationInWindow(location);
            int rootX = location[0];
            int width = root.getWidth();
            int height = root.getRootView().getHeight();
            boolean dark = isDarkTheme();
            final float reach = height * REACH;
            if (primary != shaderPrimary || accent != shaderAccent || width != shaderWidth
                    || height != shaderHeight || dark != shaderDark) {
                shaderPrimary = primary;
                shaderAccent = accent;
                shaderWidth = width;
                shaderHeight = height;
                shaderDark = dark;
                final int strength = dark ? 0xD8 : 0xC8;
                // An eased fall off, so that the glow has no visible end.
                verticalPaint.setShader(new LinearGradient(0, 0, 0, reach,
                        new int[]{withAlpha(primary, strength), withAlpha(primary, strength * 80 / 100),
                                withAlpha(primary, strength * 50 / 100), withAlpha(primary, strength * 22 / 100),
                                withAlpha(primary, strength * 6 / 100), withAlpha(primary, 0)},
                        new float[]{0f, 0.18f, 0.4f, 0.62f, 0.82f, 1f}, Shader.TileMode.CLAMP));
                // Brighter in the top left corner, as light falling in.
                int bright = brighter(primary, dark);
                cornerPaint.setShader(new RadialGradient(width * 0.08f, 0, Math.max(width, reach * 0.7f),
                        new int[]{withAlpha(bright, 0xA0), withAlpha(bright, 0x40), withAlpha(bright, 0)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                accentPaint.setShader(accent == primary ? null
                        : new RadialGradient(width * 0.98f, height * 0.06f, width * 0.85f,
                        new int[]{withAlpha(accent, strength * 55 / 100), withAlpha(accent, strength * 18 / 100),
                                withAlpha(accent, 0)},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            }

            float dx = rootX - viewWindowX;
            float dy = -viewWindowY;
            if (dy + reach <= bounds.top || dy >= bounds.bottom) return;

            canvas.save();
            canvas.clipRect(bounds);
            canvas.translate(dx, dy);
            float top = Math.max(0, bounds.top - dy);
            float bottom = Math.min(reach, bounds.bottom - dy);
            canvas.drawRect(0, top, width, bottom, verticalPaint);
            canvas.drawRect(0, top, width, bottom, cornerPaint);
            if (accentPaint.getShader() != null) {
                canvas.drawRect(0, top, width, bottom, accentPaint);
            }
            canvas.restore();

            if (animate && fraction < 1f) {
                invalidateSelf();
                invalidateToolbar();
            }
        }

        private static int brighter(int color, boolean dark) {
            float[] hsv = new float[3];
            Color.colorToHSV(color, hsv);
            if (dark) {
                hsv[2] = Math.min(1f, hsv[2] * 1.4f);
            } else {
                hsv[1] = Math.min(1f, hsv[1] * 1.3f);
            }
            return Color.HSVToColor(Color.alpha(color), hsv);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (original != null) {
                original.setBounds(getBounds());
                original.draw(canvas);
            }
            View root = rootRef.get();
            // A page in a lit page shows the glow of that page.
            if (root == null || !isLit() || isInsideLitPage(root)) return;
            root.getLocationInWindow(location);
            drawGlow(canvas, getBounds(), location[0], location[1], true);
        }

        /**
         * Reads back the page as it is on screen, and takes the main color of its images.
         */
        @SuppressLint("NewApi")
        private void sample() {
            try {
                View root = rootRef.get();
                if (root == null || !isLit() || !root.isShown()) return;
                if (PlayerType.getCurrent().isMaximizedOrFullscreen()) return;
                Activity activity = Utils.getActivity();
                if (activity == null) return;
                Window window = activity.getWindow();
                final int windowHeight = root.getRootView().getHeight();

                Rect rect = new Rect();
                if (!root.getGlobalVisibleRect(rect)) return;
                // Below the toolbar.
                View toolbar = NavigationBar.getToolbarLayout();
                if (toolbar != null && toolbar.isShown()) {
                    int[] toolbarLocation = new int[2];
                    toolbar.getLocationInWindow(toolbarLocation);
                    int toolbarBottom = toolbarLocation[1] + toolbar.getHeight();
                    if (toolbarBottom < rect.top + windowHeight / 3) {
                        rect.top = Math.max(rect.top, toolbarBottom);
                    }
                }

                final Page sampledPage = page;
                if (sampledPage == Page.CHANNEL) {
                    // The banner and the avatar, which are at the top while the page is new.
                    if (SystemClock.uptimeMillis() - pageSetTime > FIRST_SAMPLES_MS[FIRST_SAMPLES_MS.length - 1] + 500) {
                        return;
                    }
                    RecyclerView list = findList(root, new Rect(), rect.width() / 2, windowHeight / 4);
                    if (list != null && list.computeVerticalScrollOffset() > 0) return;
                    rect.bottom = Math.min(rect.bottom, rect.top + Math.round(rect.width() * 0.5f));
                } else {
                    // The images near the top, where the glow is.
                    rect.bottom = Math.min(rect.bottom, Math.round(windowHeight * 0.6f));
                }
                if (rect.width() <= 0 || rect.height() <= 0) return;

                final int sampleWidth = SAMPLE_WIDTH;
                final int sampleHeight = Math.max(8, Math.min(160,
                        Math.round(SAMPLE_WIDTH * rect.height() / (float) rect.width())));
                Bitmap bitmap = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888);
                // What the glow looks like there now, so that it is not taken for an image.
                Bitmap expected = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(expected);
                canvas.drawColor(ThemeUtils.getAppBackgroundColor());
                canvas.scale(sampleWidth / (float) rect.width(), sampleHeight / (float) rect.height());
                drawGlow(canvas, new Rect(0, 0, rect.width(), rect.height()), rect.left, rect.top, false);

                PixelCopy.request(window, new Rect(rect), bitmap, result -> {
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
            int[] glowPixels = new int[width * height];
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
            expected.getPixels(glowPixels, 0, width, 0, 0, width, height);

            float[] weights = new float[HUE_BINS];
            float[] reds = new float[HUE_BINS];
            float[] greens = new float[HUE_BINS];
            float[] blues = new float[HUE_BINS];
            float[] hsv = new float[3];
            float total = 0;
            for (int y = 0; y < height; y++) {
                // The images higher up count more, as the glow is there.
                float rowWeight = 1.5f - y / (float) height;
                for (int x = 0; x < width; x++) {
                    int i = y * width + x;
                    int pixel = pixels[i];
                    if (distance(pixel, glowPixels[i]) < GLOW_DISTANCE) continue;
                    Color.colorToHSV(pixel, hsv);
                    if (hsv[1] < 0.18f || hsv[2] < 0.15f) continue;
                    // Vivid colors stand out more than large dull areas.
                    float weight = hsv[1] * hsv[1] * hsv[2] * rowWeight;
                    int bin = Math.min(HUE_BINS - 1, (int) (hsv[0] / 360f * HUE_BINS));
                    weights[bin] += weight;
                    reds[bin] += Color.red(pixel) * weight;
                    greens[bin] += Color.green(pixel) * weight;
                    blues[bin] += Color.blue(pixel) * weight;
                    total += weight;
                }
            }

            // Too little color, as with gray images or images still loading.
            if (total < pixels.length * 0.01f) {
                final float seen = total;
                Logger.printDebug(() -> "Page ambient colors: too little color " + seen + " of " + pixels.length);
                return;
            }

            float[] scores = new float[HUE_BINS];
            int top = 0;
            for (int bin = 0; bin < HUE_BINS; bin++) {
                scores[bin] = weights[bin]
                        + 0.6f * (weights[(bin + 1) % HUE_BINS] + weights[(bin + HUE_BINS - 1) % HUE_BINS]);
                if (scores[bin] > scores[top]) top = bin;
            }
            int accent = -1;
            for (int bin = 0; bin < HUE_BINS; bin++) {
                int apart = Math.abs(bin - top);
                apart = Math.min(apart, HUE_BINS - apart);
                if (apart >= HUE_BINS / 6 && scores[bin] >= scores[top] * 0.5f
                        && (accent < 0 || scores[bin] > scores[accent])) {
                    accent = bin;
                }
            }

            boolean dark = isDarkTheme();
            int primary = glowColor(averageColor(top, weights, reds, greens, blues), dark);
            int accentColor = accent >= 0
                    ? glowColor(averageColor(accent, weights, reds, greens, blues), dark)
                    : primary;
            setColors(primary, accentColor);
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

        private void setColors(int primary, int accent) {
            if (hasColors && distance(primary, toPrimary) < MIN_COLOR_CHANGE
                    && distance(accent, toAccent) < MIN_COLOR_CHANGE) {
                return;
            }
            float fraction = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
            if (hasColors) {
                fromPrimary = mix(fromPrimary, toPrimary, fraction);
                fromAccent = mix(fromAccent, toAccent, fraction);
            } else {
                // Fade in from nothing.
                fromPrimary = primary & 0x00FFFFFF;
                fromAccent = accent & 0x00FFFFFF;
            }
            toPrimary = primary;
            toAccent = accent;
            hasColors = true;
            fadeStart = SystemClock.uptimeMillis();
            Logger.printDebug(() -> "Page ambient colors: " + page + " "
                    + Integer.toHexString(primary) + " " + Integer.toHexString(accent));
            invalidateSelf();
            invalidateToolbar();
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

    /**
     * The background of the toolbar, which shows the part of the glow of the page behind it.
     */
    private static final class ToolbarLight extends Drawable implements Drawable.Callback {
        private final WeakReference<View> viewRef;
        @Nullable
        private final Drawable original;
        private final int[] location = new int[2];

        ToolbarLight(View view, @Nullable Drawable background) {
            viewRef = new WeakReference<>(view);
            original = background;
            if (background != null) {
                background.setCallback(this);
            }
            Logger.printDebug(() -> "Page ambient colors toolbar background: " + background);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (original != null) {
                original.setBounds(getBounds());
                original.draw(canvas);
            }
            View view = viewRef.get();
            PageLight light = shownLight();
            if (view == null || light == null) return;
            view.getLocationInWindow(location);
            light.drawGlow(canvas, getBounds(), location[0], location[1], false);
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
