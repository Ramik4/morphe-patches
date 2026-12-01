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
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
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
import android.view.SurfaceView;
import android.view.TextureView;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.shared.theme.ThemeUtils;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.shared.NavigationBar;
import app.morphe.extension.youtube.shared.PlayerType;
import app.morphe.extension.youtube.shared.ShortsPlayerState;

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
            return this != NONE && Settings.INTERFACE_AMBIENT_COLORS.get();
        }
    }

    private static final String[] FEED_BROWSE_IDS = {
            "FEwhat_to_watch", "FEsubscriptions", "FEtrending", "FEexplore"
    };
    private static final int CHANNEL_ID_LENGTH = 24;

    /** Images load after the page, so the first color is taken again a few times. */
    private static final long[] FIRST_SAMPLES_MS = {300, 900, 1800, 3200, 5000};
    private static final long[] CHANNEL_SAMPLES_MS = {300, 900, 1800, 3200, 5000, 7500, 10000, 14000};
    /** While a feed is scrolled, its color is taken again this often. */
    private static final long SCROLL_SAMPLE_INTERVAL_MS = 250;
    /** And once more when it stopped. */
    private static final long SCROLL_SAMPLE_DELAY_MS = 150;
    private static final long FADE_MS = 500;
    private static final long CLEAR_DELAY_MS = 120;

    /** How far down the window the glow reaches, of its height. */
    private static final float REACH = 0.86f;
    /** Width of the readback of the page, in pixels. */
    private static final int SAMPLE_WIDTH = 48;
    private static final int HUE_BINS = 24;
    /** A pixel this close to the glow as it was drawn shows the glow, and not an image. */
    private static final int GLOW_DISTANCE = 48;
    /** A new color closer than this to the one shown is not worth a change. */
    private static final int MIN_COLOR_CHANGE = 40;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Map<Object, Page> fragmentPages = new WeakHashMap<>();
    private static final Map<Object, WeakReference<View>> fragmentViews = new WeakHashMap<>();
    private static final Map<View, PageLight> lights = new WeakHashMap<>();

    private static WeakReference<Object> browseFragmentRef = new WeakReference<>(null);
    private static WeakReference<Object> creatingFragmentRef = new WeakReference<>(null);
    /**
     * The fragment of the page last shown. A page that is left is given its browse id again just
     * before the page that is shown, so only this one glows.
     */
    private static WeakReference<Object> currentFragmentRef = new WeakReference<>(null);
    /** Views at the top of the page whose background is drawn with the glow over it. */
    private static final Map<View, Boolean> overlayViews = new WeakHashMap<>();

    private static final PorterDuffXfermode SRC_ATOP = new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP);

    /**
     * The blur behind the bar at the top of a page, shown once the page is scrolled. It blurs
     * the list, but not the glow behind it.
     */
    private static final String[] OVERLAY_ID_NAMES = {"frosted_top_bar_backdrop"};
    private static int[] overlayIds;

    private static boolean isOverlayId(int id) {
        if (id == View.NO_ID) return false;
        if (overlayIds == null) {
            overlayIds = new int[OVERLAY_ID_NAMES.length];
            for (int i = 0; i < OVERLAY_ID_NAMES.length; i++) {
                overlayIds[i] = ResourceUtils.getIdentifier(ResourceType.ID, OVERLAY_ID_NAMES[i]);
            }
        }
        for (int overlayId : overlayIds) {
            if (overlayId != 0 && overlayId == id) return true;
        }
        return false;
    }

    /** Toolbars filled with the page color and the glow. */
    private static final Map<View, Boolean> opaqueViews = new WeakHashMap<>();
    private static int toolbarId = -1;

    private static int toolbarId() {
        if (toolbarId == -1) toolbarId = ResourceUtils.getIdentifier(ResourceType.ID, "toolbar");
        return toolbarId;
    }

    private static boolean loggedStatusBar;
    private static final Map<View, Boolean> scrimsChecked = new WeakHashMap<>();

    /**
     * A CoordinatorLayout, a CollapsingToolbarLayout or an AppBarLayout can draw the status bar
     * area with a color of its own, which is not their background. That color is hidden when it
     * is the page color.
     */
    private static void hideStatusBarScrims(View view) {
        if (scrimsChecked.containsKey(view)) return;
        boolean candidate = false;
        for (Class<?> type = view.getClass(); type != null && type != ViewGroup.class; type = type.getSuperclass()) {
            String name = type.getSimpleName();
            if (name.contains("CoordinatorLayout") || name.contains("CollapsingToolbarLayout")
                    || name.contains("AppBarLayout") || name.contains("DrawerLayout")
                    || name.contains("ScrimInsets") || name.contains("Insets")) {
                candidate = true;
                break;
            }
        }
        scrimsChecked.put(view, Boolean.TRUE);
        if (!candidate) return;
        final int pageColor = ThemeUtils.getAppBackgroundColor();
        List<String> found = new ArrayList<>();
        try {
            for (Class<?> type = view.getClass(); type != null && type != ViewGroup.class; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || !Drawable.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    field.setAccessible(true);
                    if (!(field.get(view) instanceof ColorDrawable color) || color == view.getBackground()) continue;
                    found.add(field.getName() + "=" + Integer.toHexString(color.getColor()));
                    if (Color.alpha(color.getColor()) == 255 && distance(color.getColor(), pageColor) <= 12) {
                        color.setAlpha(0);
                    }
                }
            }
        } catch (Exception ex) {
            Logger.printDebug(() -> "Page ambient colors: scrim fields not readable", ex);
        }
        if (!found.isEmpty()) {
            Logger.printDebug(() -> "Page ambient colors scrims of " + view.getClass().getSimpleName()
                    + "/" + PageLight.idName(view) + ": " + found);
        }
        view.invalidate();
    }

    /** The status bar color the app had, while it is transparent over the glow. */
    @Nullable
    private static Integer savedStatusBarColor;

    /**
     * The app gives the status bar of some pages, as those of a channel, the page color. Over a
     * glowing page it is transparent, and the window background under it shows the glow.
     */
    private static void updateStatusBar(boolean glow) {
        try {
            Activity activity = Utils.getActivity();
            if (activity == null) return;
            Window window = activity.getWindow();
            final int color = window.getStatusBarColor();
            if (glow) {
                if (color != Color.TRANSPARENT && Color.alpha(color) == 255
                        && distance(color, ThemeUtils.getAppBackgroundColor()) <= 12) {
                    savedStatusBarColor = color;
                    window.setStatusBarColor(Color.TRANSPARENT);
                }
                View decor = window.getDecorView();
                Drawable background = decor.getBackground();
                if (!(background instanceof Overlay)) {
                    // Without a background the window is filled with the page color.
                    ToolbarLight light = new ToolbarLight(decor, background, background == null);
                    light.outsidePage = true;
                    decor.setBackground(light);
                }
                if (!loggedStatusBar) {
                    loggedStatusBar = true;
                    Logger.printDebug(() -> "Page ambient colors status bar: " + Integer.toHexString(color)
                            + " decor background: " + background);
                }
            } else if (savedStatusBarColor != null) {
                if (color == Color.TRANSPARENT) window.setStatusBarColor(savedStatusBarColor);
                savedStatusBarColor = null;
            }
        } catch (Exception ex) {
            Logger.printException(() -> "Page ambient colors updateStatusBar failure", ex);
        }
    }

    private static boolean isAppBar(View view) {
        for (Class<?> type = view.getClass(); type != null && type != ViewGroup.class; type = type.getSuperclass()) {
            if (type.getSimpleName().contains("AppBarLayout")) return true;
        }
        return false;
    }

    private static final Map<Class<?>, List<Field>> appBarFields = new java.util.HashMap<>();
    /** The fills of app bars with the glow, and their bars. */
    private static final Map<ToolbarLight, WeakReference<View>> appBarLights = new WeakHashMap<>();

    /**
     * The bar at the top of a page fills itself and the status bar with a color of its own while
     * the app starts or the page is scrolled. The glow is drawn over that fill, which is not its
     * background.
     */
    private static void wrapAppBar(View appBar, @Nullable List<String> wrapped) {
        // Not its background, which the app may expect to be of its own type.
        try {
            List<Field> fields = appBarFields.get(appBar.getClass());
            if (fields == null) {
                fields = new ArrayList<>();
                for (Class<?> type = appBar.getClass(); type != null && type != ViewGroup.class;
                     type = type.getSuperclass()) {
                    for (Field field : type.getDeclaredFields()) {
                        if (Modifier.isStatic(field.getModifiers()) || field.getType() != Drawable.class) continue;
                        field.setAccessible(true);
                        fields.add(field);
                    }
                }
                appBarFields.put(appBar.getClass(), fields);
            }
            for (Field field : fields) {
                if (!(field.get(appBar) instanceof Drawable drawable) || drawable == appBar.getBackground()
                        || drawable instanceof Overlay || ShortsAmbientColors.isShortsLight(drawable)) continue;
                ToolbarLight light = new ToolbarLight(appBar, drawable);
                light.setBounds(drawable.getBounds());
                light.setCallback(appBar);
                field.set(appBar, light);
                appBarLights.put(light, new WeakReference<>(appBar));
                final String name = field.getName() + "=" + drawable.getClass().getSimpleName();
                Logger.printDebug(() -> "Page ambient colors app bar drawable: " + name);
            }
        } catch (Exception ex) {
            Logger.printDebug(() -> "Page ambient colors: app bar drawables not readable", ex);
        }
    }

    static String idNameOf(View view) {
        return PageLight.idName(view);
    }

    /** Backgrounds above the page, as under the status bar, that show the glow around the page. */
    private static final Map<View, Boolean> aroundViews = new WeakHashMap<>();
    private static WeakReference<View> loggedBandRef = new WeakReference<>(null);

    private static void setOutsidePage(Drawable overlay) {
        if (overlay instanceof ColorLight color) {
            color.outsidePage = true;
        } else if (overlay instanceof ToolbarLight toolbar) {
            toolbar.outsidePage = true;
        }
    }

    /**
     * The views above the top of the page, as a container that fills the status bar with the page
     * color, show the glow there over their background.
     */
    private static int statusBarViewId = -1;

    private static void glowAroundPage(View root) {
        root.getLocationInWindow(bandLocation);
        final int pageTop = bandLocation[1];
        View window = root.getRootView();
        // The app darkens the status bar with a view over everything, which is not drawn while a
        // page glows: the glow of the page, or of the views around it, shows there.
        if (statusBarViewId == -1) {
            statusBarViewId = ResourceUtils.getIdentifier(ResourceType.ID, "global_status_bar_view");
        }
        View statusBar = statusBarViewId == 0 ? null : window.findViewById(statusBarViewId);
        if (statusBar != null) {
            Drawable background = statusBar.getBackground();
            if (background instanceof ColorLight light && !light.hiddenWhenLit) {
                background = light.original();
            }
            if (background instanceof ColorDrawable color && !(background instanceof ColorLight)) {
                ColorLight light = new ColorLight(statusBar, color, false);
                light.hiddenWhenLit = true;
                statusBar.setBackground(light);
                aroundViews.put(statusBar, Boolean.TRUE);
            }
        }
        if (pageTop > 0) {
            glowAroundPage(window, root, pageTop, root.getWidth() / 2, ThemeUtils.getAppBackgroundColor(), 0);
        }
        if (loggedBandRef.get() != root) {
            loggedBandRef = new WeakReference<>(root);
            final int band = Math.max(pageTop, Math.round(24 * root.getResources().getDisplayMetrics().density));
            List<String> found = new ArrayList<>();
            collectBand(window, 0, band, found, 0);
            Logger.printDebug(() -> "Page ambient colors status bar band: page top " + pageTop + " views: " + found);
        }
    }

    private static final int[] bandLocation = new int[2];

    private static void glowAroundPage(View view, View root, int pageTop, int minWidth, int pageColor, int depth) {
        if (view == root || depth > 30 || view.getVisibility() != View.VISIBLE) return;
        view.getLocationInWindow(bandLocation);
        if (bandLocation[1] >= pageTop) return;
        if (view.getWidth() >= minWidth) {
            if (view instanceof ViewGroup) hideStatusBarScrims(view);
            Drawable background = view.getBackground();
            // The window background is done by updateStatusBar.
            if (background != null && depth > 0 && view.getId() != statusBarViewId && !(background instanceof Overlay)
                    && !ShortsAmbientColors.isShortsLight(background)
                    && !(background instanceof PageLight)) {
                Drawable overlay = PageLight.overlayFor(view, background, pageColor, false);
                if (overlay != null) {
                    // A view over the page, as the one that covers the window while the app
                    // starts, is drawn with the whole glow.
                    if (!isDrawnAfter(view, root)) setOutsidePage(overlay);
                    view.setBackground(overlay);
                    aroundViews.put(view, Boolean.TRUE);
                }
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                glowAroundPage(group.getChildAt(i), root, pageTop, minWidth, pageColor, depth + 1);
            }
        }
    }

    /** @return If the view is drawn after the page, over it, in the order of their common parent. */
    private static boolean isDrawnAfter(View view, View root) {
        List<View> rootPath = new ArrayList<>();
        for (View v = root; v != null; v = v.getParent() instanceof View parent ? parent : null) {
            rootPath.add(v);
        }
        View child = view;
        for (View v = view.getParent() instanceof View parent ? parent : null; v != null;
             child = v, v = v.getParent() instanceof View parent ? parent : null) {
            final int index = rootPath.indexOf(v);
            if (index > 0 && v instanceof ViewGroup group) {
                return group.indexOfChild(child) > group.indexOfChild(rootPath.get(index - 1));
            }
        }
        return false;
    }

    /** Those the app gave a background again are drawn with the glow again. */
    private static void rewrapAroundViews(View root) {
        for (View view : aroundViews.keySet()) {
            if (view == null || view == root || isInside(view, root)) continue;
            Drawable background = view.getBackground();
            if (background == null || background instanceof Overlay
                    || ShortsAmbientColors.isShortsLight(background)) continue;
            if (view.getId() == statusBarViewId) {
                if (background instanceof ColorDrawable color) {
                    ColorLight light = new ColorLight(view, color, false);
                    light.hiddenWhenLit = true;
                    view.setBackground(light);
                }
                continue;
            }
            Drawable overlay = PageLight.overlayFor(view, background, ThemeUtils.getAppBackgroundColor(), false);
            if (overlay != null) {
                if (!isDrawnAfter(view, root)) setOutsidePage(overlay);
                view.setBackground(overlay);
            }
        }
    }

    /** For the debug log: the views with a background, or a video, between the window positions given. */
    private static void collectBand(View view, int top, int bottom, List<String> found, int depth) {
        if (depth > 40 || found.size() >= 40 || view.getVisibility() != View.VISIBLE) return;
        int[] location = new int[2];
        view.getLocationInWindow(location);
        if (location[1] >= bottom || location[1] + view.getHeight() <= top) return;
        Drawable background = view.getBackground();
        final boolean video = view instanceof SurfaceView || view instanceof TextureView;
        if (background != null || video) {
            found.add(depth + ":" + view.getClass().getSimpleName() + "/" + PageLight.idName(view)
                    + " y" + location[1] + " " + view.getWidth() + "x" + view.getHeight()
                    + (background == null ? "" : " " + background.getClass().getSimpleName()
                    + "/" + PageLight.colorOf(background)));
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                collectBand(group.getChildAt(i), top, bottom, found, depth + 1);
            }
        }
    }

    /**
     * For the debug log: the views drawn at a point of the window, in the order they are drawn,
     * and the color the screen shows there.
     */
    @SuppressLint("NewApi")
    static void probe(String label, int x, int y) {
        try {
            Activity activity = Utils.getActivity();
            if (activity == null) return;
            Window window = activity.getWindow();
            View decor = window.getDecorView();
            List<String> found = new ArrayList<>();
            probe(decor, x, y, found, 0);
            Bitmap bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            PixelCopy.request(window, new Rect(x, y, x + 1, y + 1), bitmap, result -> {
                final String shown = result == PixelCopy.SUCCESS ? Integer.toHexString(bitmap.getPixel(0, 0)) : "?";
                bitmap.recycle();
                Logger.printDebug(() -> "Page ambient colors probe " + label + " " + x + "," + y
                        + " screen: " + shown + " views: " + found);
            }, handler);
        } catch (Exception ex) {
            Logger.printException(() -> "Page ambient colors probe failure", ex);
        }
    }

    private static void probe(View view, int x, int y, List<String> found, int depth) {
        if (found.size() >= 60 || view.getVisibility() != View.VISIBLE) return;
        int[] location = new int[2];
        view.getLocationInWindow(location);
        if (x < location[0] || x >= location[0] + view.getWidth()
                || y < location[1] || y >= location[1] + view.getHeight()) {
            return;
        }
        Drawable background = view.getBackground();
        String entry = depth + ":" + view.getClass().getSimpleName() + "/" + PageLight.idName(view);
        if (view.getAlpha() < 1f) entry += " a" + view.getAlpha();
        if (background != null) {
            entry += " " + background.getClass().getSimpleName() + "/" + PageLight.colorOf(background);
            if (background instanceof Overlay overlay) {
                Drawable original = overlay.original();
                entry += "(" + (original == null ? null : original.getClass().getSimpleName() + "/"
                        + PageLight.colorOf(original)) + (overlay.drewUnlit() ? " unlit" : "") + ")";
            }
        } else if (view.willNotDraw() && !(view instanceof SurfaceView)) {
            // Draws nothing of its own, only its children.
            entry = null;
        } else if (!(view instanceof ViewGroup)) {
            entry += " draws";
        }
        if (entry != null) found.add(entry);
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                probe(group.getChildAt(i), x, y, found, depth + 1);
            }
        }
    }

    /**
     * For the debug log: what is drawn above and below a Short, whose bars could take its colors.
     */
    private static void logShortsBars() {
        try {
            if (!ShortsPlayerState.isOpen()) return;
            Activity activity = Utils.getActivity();
            if (activity == null) return;
            Window window = activity.getWindow();
            View decor = window.getDecorView();
            final int height = decor.getHeight();
            List<String> top = new ArrayList<>();
            List<String> bottom = new ArrayList<>();
            collectBand(decor, 0, height / 6, top, 0);
            collectBand(decor, height - height / 6, height, bottom, 0);
            Logger.printDebug(() -> "Page ambient colors Shorts status bar: "
                    + Integer.toHexString(window.getStatusBarColor()) + " navigation bar: "
                    + Integer.toHexString(window.getNavigationBarColor()) + " top: " + top);
            Logger.printDebug(() -> "Page ambient colors Shorts bottom: " + bottom);
        } catch (Exception ex) {
            Logger.printException(() -> "Page ambient colors logShortsBars failure", ex);
        }
    }

    /** The colors of the page shown last, which a new page starts with. */
    private static boolean hasSeedColors;
    private static int seedPrimary, seedAccent;

    /** The new content indicators of the top bar, which have a ring of the page color. */
    private static final String[] INDICATOR_ID_NAMES = {"new_content_count", "new_content_dot"};
    private static int[] indicatorIds;
    private static final Map<Drawable, Boolean> ringsRemoved = new WeakHashMap<>();

    private static boolean isIndicatorId(int id) {
        if (id == View.NO_ID) return false;
        if (indicatorIds == null) {
            indicatorIds = new int[INDICATOR_ID_NAMES.length];
            for (int i = 0; i < INDICATOR_ID_NAMES.length; i++) {
                indicatorIds[i] = ResourceUtils.getIdentifier(ResourceType.ID, INDICATOR_ID_NAMES[i]);
            }
        }
        for (int indicatorId : indicatorIds) {
            if (indicatorId != 0 && indicatorId == id) return true;
        }
        return false;
    }

    /**
     * The ring of an indicator is drawn with the page color, which is a dark ring on the glow.
     * On a page without the glow the ring is not seen, so it is not given back.
     */
    private static void removeIndicatorRing(View indicator) {
        if (!(indicator.getBackground() instanceof GradientDrawable shape) || ringsRemoved.containsKey(shape)) return;
        GradientDrawable mutated = (GradientDrawable) shape.mutate();
        mutated.setStroke(0, Color.TRANSPARENT);
        ringsRemoved.put(mutated, Boolean.TRUE);
    }

    private static boolean isCurrent(@Nullable Object fragment) {
        return !navigatingAway && fragment != null && fragment == currentFragmentRef.get();
    }

    /**
     * A tab of the navigation bar that is not a feed was selected, and its page is not given yet.
     * The page left stops glowing at once, as the You tab shows a glow of its own.
     */
    private static boolean navigatingAway;

    static {
        ShortsPlayerState.getOnChange().addObserver(open -> {
            if (open && Settings.INTERFACE_AMBIENT_COLORS.get()) {
                handler.postDelayed(PageAmbientColors::logShortsBars, 1500);
            }
            if (isAvailable()) Utils.runOnMainThread(() -> ShortsAmbientColors.setOpen(open));
        });
        NavigationBar.addOnNavigationButtonChangedListener(button -> Utils.runOnMainThread(() -> {
            final boolean away = button != NavigationBar.NavigationButton.HOME
                    && button != NavigationBar.NavigationButton.SUBSCRIPTIONS;
            if (away == navigatingAway) return;
            navigatingAway = away;
            for (PageLight light : lights.values()) {
                light.onCurrentChanged();
            }
            invalidateToolbar();
        }));
    }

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
                Object previous = currentFragmentRef.get();
                currentFragmentRef = new WeakReference<>(fragment);
                // The page left is given its browse id again before the new page, and stays dark.
                if (previous != fragment) navigatingAway = false;
                fragmentPages.put(fragment, page);
                if (previous != fragment) {
                    // The page left stops glowing at once, and does not show over the new one.
                    for (PageLight light : lights.values()) {
                        light.onCurrentChanged();
                    }
                }
                applyWhenShown(fragment, 0);
                if (page == Page.NONE || !page.isEnabled()) updateStatusBar(false);
                invalidateToolbar();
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
            light.fragmentRef = new WeakReference<>(fragment);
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
            if (root != null && light.isLit() && light.hasColors && light.isCurrent() && root.isShown()) {
                return light;
            }
        }
        return null;
    }

    private static void invalidateToolbar() {
        for (View view : overlayViews.keySet()) {
            if (view != null) view.invalidate();
        }
        // These are not redrawn when the page is, and would keep an old or a fading glow.
        for (View view : aroundViews.keySet()) {
            if (view != null) view.invalidate();
        }
        View toolbar = NavigationBar.getToolbarLayout();
        if (toolbar == null) return;
        if (!(toolbar.getBackground() instanceof Overlay)) {
            if (lights.isEmpty()) return;
            toolbar.setBackground(new ToolbarLight(toolbar, toolbar.getBackground()));
        }
        toolbar.invalidate();
    }

    /** Litho backgrounds of the page color that wait to be mounted in the page. Main thread. */
    private static final Map<Drawable, Boolean> lithoPending = new WeakHashMap<>();
    private static final java.util.Set<String> loggedLithoColors = new java.util.HashSet<>();
    /** Litho backgrounds of the page color the glow shows through. Main thread. */
    private static final Map<Drawable, Boolean> lithoSeeThrough = new WeakHashMap<>();

    /**
     * Injection point, from the Litho color hook of the Ambient mode patch.
     * <p>
     * Litho draws backgrounds such as those of the Shorts shelf, the bar of the channels of the
     * subscriptions feed and the cards of the feed card layout itself, and not as the
     * background of a view. Those of the page color are transparent in a glowing page.
     *
     * @return The color to draw the drawable with.
     */
    public static int getLithoColor(Drawable drawable, int color) {
        if (!isAvailable() || !Settings.INTERFACE_AMBIENT_COLORS.get()) return color;
        try {
            final int pageColor = ThemeUtils.getAppBackgroundColor();
            // The page color, a darker one, and a slightly raised one, which is drawn as a
            // translucent fill, as the Enhanced ambient mode does on the watch page.
            final int replacement = AmbientLightMath.seeThroughColor(color, pageColor, pageColor);
            if (Looper.myLooper() != Looper.getMainLooper()) {
                if (replacement != color) {
                    final Drawable pending = drawable;
                    handler.post(() -> lithoPending.put(pending, Boolean.TRUE));
                }
                return color;
            }
            if (replacement == color) {
                lithoSeeThrough.remove(drawable);
                lithoPending.remove(drawable);
                return color;
            }
            View host = hostOf(drawable);
            PageLight light = shownLight();
            View root = light == null ? null : light.rootRef.get();
            if (host == null || !host.isAttachedToWindow() || root == null) {
                // The color is often chosen before the drawable is mounted.
                lithoSeeThrough.remove(drawable);
                lithoPending.put(drawable, Boolean.TRUE);
                return color;
            }
            lithoPending.remove(drawable);
            // Not the small backgrounds of buttons.
            final boolean inPage = isInside(host, root);
            final int width = drawable.getBounds().width();
            if (inPage && loggedLithoColors.size() < 30 && loggedLithoColors.add(color + "/" + (width >= root.getWidth() / 2))) {
                Logger.printDebug(() -> "Page ambient colors Litho fill: " + Integer.toHexString(color)
                        + " -> " + Integer.toHexString(replacement) + " width: " + width
                        + " host: " + host.getClass().getSimpleName());
            }
            if (!inPage || width < root.getWidth() / 2) {
                lithoSeeThrough.remove(drawable);
                return color;
            }
            lithoSeeThrough.put(drawable, Boolean.TRUE);
            // A drawable keeps the color it has when it is given the color 0.
            return replacement == 0 ? color & 0x00FFFFFF : replacement;
        } catch (Exception ex) {
            Logger.printException(() -> "Page ambient colors getLithoColor failure", ex);
            return color;
        }
    }

    @Nullable
    private static View hostOf(Drawable drawable) {
        Drawable.Callback callback = drawable.getCallback();
        while (callback instanceof Drawable parent) {
            callback = parent.getCallback();
        }
        return callback instanceof View view ? view : null;
    }

    /**
     * Litho mounts a drawable again elsewhere and keeps its color while its bounds stay the same.
     * The drawables that left the page get their color back, and those mounted in it lose it.
     */
    private static void updateLithoDrawables(View root) {
        if (lithoPending.isEmpty() && lithoSeeThrough.isEmpty()) return;
        List<Drawable> changed = new ArrayList<>();
        for (Iterator<Drawable> iterator = lithoSeeThrough.keySet().iterator(); iterator.hasNext(); ) {
            Drawable drawable = iterator.next();
            if (drawable == null) continue;
            View host = hostOf(drawable);
            if (host == null || !isInside(host, root)) {
                iterator.remove();
                changed.add(drawable);
            }
        }
        for (Iterator<Drawable> iterator = lithoPending.keySet().iterator(); iterator.hasNext(); ) {
            Drawable drawable = iterator.next();
            if (drawable == null) continue;
            View host = hostOf(drawable);
            if (host == null || !host.isAttachedToWindow()) continue;
            iterator.remove();
            if (isInside(host, root)) changed.add(drawable);
        }
        // This calls getLithoColor, which adds the drawables to the maps again.
        for (Drawable drawable : changed) {
            chooseColorAgain(drawable);
        }
    }

    private static void restoreLithoDrawables() {
        List<Drawable> drawables = new ArrayList<>(lithoSeeThrough.keySet());
        lithoSeeThrough.clear();
        for (Drawable drawable : drawables) {
            if (drawable != null) chooseColorAgain(drawable);
        }
    }

    /**
     * The color of a drawable is chosen when its bounds change.
     */
    private static void chooseColorAgain(Drawable drawable) {
        Rect bounds = new Rect(drawable.getBounds());
        drawable.setBounds(0, 0, 0, 0);
        drawable.setBounds(bounds);
        drawable.invalidateSelf();
    }

    private static boolean isInside(View view, View ancestor) {
        for (View parent = view; parent != null; parent = parentOf(parent)) {
            if (parent == ancestor) return true;
        }
        return false;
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

    /**
     * @return The banner of a channel: the largest image as wide as the page near its top.
     */
    @Nullable
    private static View findBanner(View view, int pageWidth) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof android.widget.ImageView && view.getWidth() >= pageWidth * 0.9f
                && view.getHeight() >= view.getWidth() * 0.12f && view.getHeight() <= view.getWidth() * 0.8f) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            View best = null;
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                View banner = findBanner(group.getChildAt(i), pageWidth);
                if (banner != null && (best == null
                        || (long) banner.getWidth() * banner.getHeight() > (long) best.getWidth() * best.getHeight())) {
                    best = banner;
                }
            }
            return best;
        }
        return null;
    }

    /**
     * @return The avatar of a channel: the largest square image in the area given.
     */
    @Nullable
    private static View findAvatar(View view, Rect area, int pageWidth, @Nullable View best) {
        if (view.getVisibility() != View.VISIBLE) return best;
        if (view instanceof android.widget.ImageView) {
            final int width = view.getWidth();
            final int height = view.getHeight();
            if (width >= pageWidth * 0.08f && width <= pageWidth * 0.45f
                    && Math.abs(width - height) <= width / 10
                    && (best == null || width > best.getWidth())) {
                int[] location = new int[2];
                view.getLocationInWindow(location);
                if (area.contains(location[0] + width / 2, location[1] + height / 2)) return view;
            }
            return best;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                best = findAvatar(group.getChildAt(i), area, pageWidth, best);
            }
        }
        return best;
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
            hsv[2] = 0.52f;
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
        WeakReference<Object> fragmentRef = new WeakReference<>(null);
        @Nullable
        private final Drawable original;
        private Page page = Page.NONE;
        private boolean scrollSamplePending;
        /** The window position of the banner of a channel when it was first found, or else -1. */
        private int bannerTop = -1;

        /** Colors as shown, faded from {@code from} to {@code to}. */
        private int fromPrimary, fromAccent, toPrimary, toAccent;
        private long fadeStart;
        boolean hasColors;
        /** When the page was last set, for the first samples of a channel. */
        private long pageSetTime;
        private boolean sampledColors;
        private static boolean coldStartProbed;

        private final Paint verticalPaint = new Paint(Paint.DITHER_FLAG);
        private final Paint cornerPaint = new Paint(Paint.DITHER_FLAG);
        private final Paint accentPaint = new Paint(Paint.DITHER_FLAG);
        private int shaderPrimary, shaderAccent, shaderWidth, shaderHeight;
        private boolean shaderDark;

        private final Runnable clearRunnable = this::clearPageBackgrounds;
        private final Runnable sampleRunnable = this::sample;
        private final ViewTreeObserver.OnGlobalLayoutListener layoutListener = this::onLayout;
        private final ViewTreeObserver.OnPreDrawListener preDrawListener = this::onPreDraw;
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
            // A new page, as the home page that is made again when its tab is selected, starts
            // with the colors of the page shown last, and does not fade in from nothing.
            if (hasSeedColors) {
                fromPrimary = toPrimary = seedPrimary;
                fromAccent = toAccent = seedAccent;
                hasColors = true;
            }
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

        boolean isCurrent() {
            return PageAmbientColors.isCurrent(fragmentRef.get());
        }

        void onCurrentChanged() {
            View root = rootRef.get();
            if (root == null) return;
            if (!isCurrent()) {
                handler.removeCallbacks(sampleRunnable);
                scrollSamplePending = false;
            }
            invalidateSelf();
            root.invalidate();
        }

        void setPage(Page page) {
            this.page = page;
            pageSetTime = SystemClock.uptimeMillis();
            sampledColors = false;
            View root = rootRef.get();
            if (root == null) return;
            if (root.getBackground() != this) {
                root.setBackground(this);
            }
            handler.removeCallbacks(sampleRunnable);
            if (isLit()) {
                listen(true);
                if (isCurrent()) clearPageBackgrounds();
                handler.postDelayed(clearRunnable, CLEAR_DELAY_MS);
                handler.postDelayed(() -> {
                    View shown = rootRef.get();
                    if (shown == null || !isCurrent() || !shown.isShown()) return;
                    final int x = shown.getWidth() / 2;
                    final int statusBar = shown.getRootView().getRootWindowInsets() == null ? 40
                            : shown.getRootView().getRootWindowInsets().getSystemWindowInsetTop() / 2;
                    probe(this.page + " status bar", x, statusBar);
                    probe(this.page + " top bar", x, statusBar * 2 + Math.round(40 * shown.getResources().getDisplayMetrics().density));
                }, 3000);
                if (!coldStartProbed) {
                    // The top of the first page is at times not lit after a cold start.
                    coldStartProbed = true;
                    for (long delay : new long[]{500, 1500, 6000, 12000}) {
                        handler.postDelayed(() -> {
                            View shown = rootRef.get();
                            if (shown == null || !shown.isShown()) return;
                            final int width = shown.getRootView().getWidth();
                            final int statusBar = shown.getRootView().getRootWindowInsets() == null ? 40
                                    : shown.getRootView().getRootWindowInsets().getSystemWindowInsetTop() / 2;
                            final int topBar = statusBar * 2 + Math.round(40 * shown.getResources().getDisplayMetrics().density);
                            final String label = "cold start " + delay + " " + this.page + " lit " + isLit()
                                    + " current " + isCurrent() + " colors " + hasColors;
                            for (int x : new int[]{width / 16, width / 2, width - width / 16}) {
                                probe(label + " status bar", x, statusBar);
                                probe(label + " top bar", x, topBar);
                            }
                        }, delay);
                    }
                }
                for (long delay : page == Page.CHANNEL ? CHANNEL_SAMPLES_MS : FIRST_SAMPLES_MS) {
                    handler.postDelayed(() -> {
                        if (this.page == page) sample();
                    }, delay);
                }
                if (page == Page.CHANNEL) {
                    handler.postDelayed(() -> {
                        if (this.page == page && !sampledColors && isCurrent()) fadeOut();
                    }, CHANNEL_SAMPLES_MS[CHANNEL_SAMPLES_MS.length - 1] + 800);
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
                observer.addOnPreDrawListener(preDrawListener);
            } else {
                observer.removeOnGlobalLayoutListener(layoutListener);
                observer.removeOnScrollChangedListener(scrollListener);
                observer.removeOnPreDrawListener(preDrawListener);
            }
        }

        /**
         * Before the frame is drawn, so that a new background never shows without the glow.
         */
        private void onLayout() {
            View root = rootRef.get();
            if (root == null || !root.isShown() || !isCurrent()) return;
            handler.removeCallbacks(clearRunnable);
            clearPageBackgrounds();
        }

        /**
         * The app sets some backgrounds again without a layout, as the blur behind the top bar
         * when the page starts to scroll. They are drawn with the glow over them again before
         * the frame is drawn.
         */
        private boolean onPreDraw() {
            try {
                View root = rootRef.get();
                if (root == null || !isLit() || !isCurrent() || !root.isShown()) return true;
                updateStatusBar(true);
                rewrapAroundViews(root);
                // When the app starts, the toolbar can be made after the page.
                View toolbar = NavigationBar.getToolbarLayout();
                if (toolbar != null && !(toolbar.getBackground() instanceof Overlay)) invalidateToolbar();
                if (hasColors) {
                    redrawUnlit(toolbar);
                    for (View view : aroundViews.keySet()) redrawUnlit(view);
                    for (View view : overlayViews.keySet()) redrawUnlit(view);
                    for (Map.Entry<ToolbarLight, WeakReference<View>> entry : appBarLights.entrySet()) {
                        View appBar = entry.getValue().get();
                        if (entry.getKey() != null && appBar != null && entry.getKey().drewUnlit()) appBar.invalidate();
                    }
                    View decor = root.getRootView();
                    redrawUnlit(decor);
                }
                for (View view : overlayViews.keySet()) {
                    if (view == null) continue;
                    Drawable background = view.getBackground();
                    if (background instanceof Overlay || !isInside(view, root)) continue;
                    if (opaqueViews.containsKey(view)) {
                        makeOpaqueToolbar(view, null);
                        continue;
                    }
                    if (background == null) continue;
                    Drawable overlay = overlayFor(view, background, ThemeUtils.getAppBackgroundColor(),
                            isOverlayId(view.getId()));
                    if (overlay != null) view.setBackground(overlay);
                }
                updateLithoDrawables(root);
            } catch (Exception ex) {
                Logger.printException(() -> "Page ambient colors onPreDraw failure", ex);
            }
            return true;
        }

        private final Runnable scrollSampleRunnable = () -> {
            scrollSamplePending = false;
            sample();
        };

        /**
         * A feed follows the images in view while it is scrolled, and not only once it stopped.
         */
        private void onScrolled() {
            View root = rootRef.get();
            if (page != Page.FEED || root == null || !root.isShown() || !isCurrent()) return;
            if (!scrollSamplePending) {
                scrollSamplePending = true;
                handler.postDelayed(scrollSampleRunnable, SCROLL_SAMPLE_INTERVAL_MS);
            }
            handler.removeCallbacks(sampleRunnable);
            handler.postDelayed(sampleRunnable, SCROLL_SAMPLE_INTERVAL_MS + SCROLL_SAMPLE_DELAY_MS);
        }

        /**
         * Draws the glow over the page colored backgrounds in the page, such as the bar of the
         * tabs, the toolbar of a channel and the blur behind the top bar. These keep their own
         * background, which the app can still change, as the toolbar of a channel that is filled
         * once the page is scrolled: the glow is drawn only where they are filled, and on the
         * page color it looks the same as the glow behind them.
         */
        private void clearPageBackgrounds() {
            try {
                View root = rootRef.get();
                if (root == null || !isLit() || !root.isShown()) return;
                List<String> kept = loggedBackgrounds ? null : new ArrayList<>();
                List<String> wrapped = loggedBackgrounds ? null : new ArrayList<>();
                clearPageBackgrounds(root, root, root.getWidth() / 2, ThemeUtils.getAppBackgroundColor(),
                        kept, wrapped, 0);
                if (isCurrent()) glowAroundPage(root);
                if (kept != null) {
                    loggedBackgrounds = true;
                    Logger.printDebug(() -> "Page ambient colors glow over: " + wrapped + " kept backgrounds: " + kept);
                }
            } catch (Exception ex) {
                Logger.printException(() -> "clearPageBackgrounds failure", ex);
            }
        }

        private void clearPageBackgrounds(View view, View root, int minWidth, int pageColor,
                                          @Nullable List<String> kept, @Nullable List<String> wrapped,
                                          int depth) {
            if (depth > 40) return;
            final int id = view.getId();
            if (view != root && isOverlayId(id)) {
                // Also while hidden, as it is shown when the page starts to scroll.
                wrapBackground(view, pageColor, minWidth, kept, wrapped);
            }
            if (view.getVisibility() != View.VISIBLE) return;
            if (view instanceof ViewGroup && depth < 6) hideStatusBarScrims(view);
            if (view != root && page == Page.CHANNEL && isTopToolbar(view, root, minWidth)) {
                makeOpaqueToolbar(view, wrapped);
            } else if (view != root && !isOverlayId(id)) {
                if (isIndicatorId(id)) {
                    removeIndicatorRing(view);
                } else {
                    wrapBackground(view, pageColor, minWidth, kept, wrapped);
                }
            }
            if (view != root && view.getWidth() >= minWidth && isAppBar(view)) wrapAppBar(view, wrapped);
            if (view instanceof ViewGroup group) {
                // Of a list only its pages and rows as wide as the page, and not the cards of a shelf.
                final boolean list = view instanceof RecyclerView;
                for (int i = 0, count = group.getChildCount(); i < count; i++) {
                    View child = group.getChildAt(i);
                    if (list && child.getWidth() < minWidth) continue;
                    clearPageBackgrounds(child, root, minWidth, pageColor, kept, wrapped, depth + 1);
                }
            }
        }

        /**
         * The toolbar of a channel, which the header and the tabs are scrolled under. It is
         * transparent, and a blur shows the page under it. On the glow it is filled with the page
         * color and the glow, as the bars of the home page look.
         */
        private static boolean isTopToolbar(View view, View root, int minWidth) {
            if (view.getWidth() < minWidth) return false;
            if (!(view instanceof android.widget.Toolbar) && !"Toolbar".equals(view.getClass().getSimpleName())
                    && !(toolbarId() != 0 && view.getId() == toolbarId())) {
                return false;
            }
            int[] location = new int[2];
            view.getLocationInWindow(location);
            return location[1] < root.getRootView().getHeight() / 4;
        }

        private static void makeOpaqueToolbar(View view, @Nullable List<String> wrapped) {
            Drawable background = view.getBackground();
            if (background instanceof Overlay overlay) {
                if (overlay.isOpaque()) return;
                background = overlay.original();
            }
            view.setBackground(background instanceof ColorDrawable color
                    ? new ColorLight(view, color, true)
                    : new ToolbarLight(view, background, true));
            overlayViews.put(view, Boolean.TRUE);
            opaqueViews.put(view, Boolean.TRUE);
            if (wrapped != null && wrapped.size() < 20) {
                wrapped.add("opaque " + view.getClass().getSimpleName() + "/" + idName(view));
            }
        }

        private void wrapBackground(View view, int pageColor, int minWidth,
                                    @Nullable List<String> kept, @Nullable List<String> wrapped) {
            Drawable background = view.getBackground();
            if (background == null || background instanceof Overlay || background instanceof PageLight) return;
            final boolean overlayId = isOverlayId(view.getId());
            if (!overlayId && view.getWidth() < minWidth) return;
            Drawable overlay = overlayFor(view, background, pageColor, overlayId);
            if (overlay != null) {
                view.setBackground(overlay);
                overlayViews.put(view, Boolean.TRUE);
                if (wrapped != null && wrapped.size() < 20) {
                    wrapped.add(view.getClass().getSimpleName() + "/" + idName(view) + "/"
                            + background.getClass().getSimpleName() + "/" + colorOf(background));
                }
            } else if (kept != null && kept.size() < 20) {
                kept.add(view.getClass().getSimpleName() + "/" + idName(view) + "/"
                        + background.getClass().getSimpleName() + "/" + colorOf(background));
            }
        }

        static String idName(View view) {
            try {
                return view.getId() == View.NO_ID ? "" : view.getResources().getResourceEntryName(view.getId());
            } catch (Exception ex) {
                return Integer.toHexString(view.getId());
            }
        }

        @Nullable
        static String colorOf(Drawable background) {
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

        /**
         * @return The background with the glow drawn over it, or null if it is not of the page.
         *         A transparent color is of the page too, as the app can fill it later.
         */
        @Nullable
        static Drawable overlayFor(View view, Drawable background, int pageColor, boolean always) {
            if (background instanceof ColorDrawable color) {
                final int value = color.getColor();
                if (always || Color.alpha(value) == 0 || distance(value, pageColor) <= 12) {
                    // Still a ColorDrawable, which the app may expect its background to be.
                    return new ColorLight(view, color, false);
                }
                return null;
            }
            if (always) return new ToolbarLight(view, background);
            if (background instanceof GradientDrawable) {
                Integer color = solidColor(background);
                if (color != null && Color.alpha(color) > 0 && distance(color, pageColor) <= 12) {
                    return new ToolbarLight(view, background);
                }
            }
            return null;
        }

        private void restoreBackgrounds() {
            View root = rootRef.get();
            if (root == null) return;
            for (View view : new ArrayList<>(overlayViews.keySet())) {
                if (view != null && isInside(view, root) && view.getBackground() instanceof Overlay overlay) {
                    view.setBackground(overlay.original());
                    overlayViews.remove(view);
                }
            }
            restoreLithoDrawables();
        }

        /**
         * Draws the glow into a canvas whose origin is at the window position given.
         * Only the area of the bounds is drawn.
         */
        void drawGlow(Canvas canvas, Rect bounds, int viewWindowX, int viewWindowY, boolean animate) {
            drawGlow(canvas, bounds, viewWindowX, viewWindowY, animate, false);
        }

        /**
         * @param atop Draw only over what the canvas already has, as over a background that may
         *             be transparent or filled.
         */
        void drawGlow(Canvas canvas, Rect bounds, int viewWindowX, int viewWindowY, boolean animate,
                      boolean atop) {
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
                // With the light of the corner, about 85% at the top.
                final int strength = dark ? 0xB8 : 0xA8;
                // An eased fall off, so that the glow has no visible end.
                // A long and soft fall off over most of the screen, with the same strength at the top.
                verticalPaint.setShader(new LinearGradient(0, 0, 0, reach,
                        new int[]{withAlpha(primary, strength), withAlpha(primary, strength * 88 / 100),
                                withAlpha(primary, strength * 68 / 100), withAlpha(primary, strength * 46 / 100),
                                withAlpha(primary, strength * 27 / 100), withAlpha(primary, strength * 13 / 100),
                                withAlpha(primary, strength * 4 / 100), withAlpha(primary, 0)},
                        new float[]{0f, 0.12f, 0.27f, 0.43f, 0.59f, 0.74f, 0.88f, 1f}, Shader.TileMode.CLAMP));
                // Brighter in the top left corner, as light falling in.
                int bright = brighter(primary, dark);
                // Both lights end above the end of the glow, also on a wide screen,
                // so that they are not cut off there.
                float cornerX = width * 0.08f;
                float cornerRadius = Math.max(width * 0.9f, reach * 0.7f);
                RadialGradient corner = new RadialGradient(cornerX, 0, cornerRadius,
                        new int[]{withAlpha(bright, 0x70), withAlpha(bright, 0x2A), withAlpha(bright, 0)},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                corner.setLocalMatrix(verticalScale(cornerX, 0, Math.min(1f, reach * 0.85f / cornerRadius)));
                cornerPaint.setShader(corner);
                if (accent == primary) {
                    accentPaint.setShader(null);
                } else {
                    float accentX = width * 0.98f;
                    float accentY = reach * 0.08f;
                    float accentRadius = width * 0.85f;
                    RadialGradient accentLight = new RadialGradient(accentX, accentY, accentRadius,
                            new int[]{withAlpha(accent, strength * 50 / 100), withAlpha(accent, strength * 16 / 100),
                                    withAlpha(accent, 0)},
                            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
                    accentLight.setLocalMatrix(verticalScale(accentX, accentY,
                            Math.min(1f, (reach * 0.8f - accentY) / accentRadius)));
                    accentPaint.setShader(accentLight);
                }
            }

            float dx = rootX - viewWindowX;
            float dy = -viewWindowY;
            if (dy + reach <= bounds.top || dy >= bounds.bottom) return;

            PorterDuffXfermode mode = atop ? SRC_ATOP : null;
            verticalPaint.setXfermode(mode);
            cornerPaint.setXfermode(mode);
            accentPaint.setXfermode(mode);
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

        private static Matrix verticalScale(float x, float y, float scale) {
            Matrix matrix = new Matrix();
            matrix.setScale(1f, scale, x, y);
            return matrix;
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
            if (root == null || !isLit() || !isCurrent() || isInsideLitPage(root)) return;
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
                if (root == null || !isLit() || !isCurrent() || !root.isShown()) return;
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
                    // Banners load slowly, and a page without colors yet is sampled for longer.
                    if (SystemClock.uptimeMillis() - pageSetTime > CHANNEL_SAMPLES_MS[CHANNEL_SAMPLES_MS.length - 1] + 500) {
                        return;
                    }
                    // The header scrolls with the page, and what is at the top then are videos.
                    View banner = findBanner(root, rect.width());
                    if (banner != null) {
                        int[] bannerLocation = new int[2];
                        banner.getLocationInWindow(bannerLocation);
                        if (bannerTop < 0) bannerTop = bannerLocation[1];
                        if (bannerLocation[1] < bannerTop - windowHeight / 50) return;
                    } else if (bannerTop >= 0) {
                        // Scrolled out of the list.
                        return;
                    }
                    RecyclerView list = findList(root, new Rect(), rect.width() / 2, windowHeight / 4);
                    if (list != null && list.computeVerticalScrollOffset() > 0) return;
                    rect.bottom = Math.min(rect.bottom, rect.top + Math.round(rect.width() * 0.5f));
                    if (banner == null) {
                        // Without a banner, the colors are those of the avatar, which is small
                        // among the dark page and the texts around it.
                        View avatar = findAvatar(root, rect, rect.width(), null);
                        if (avatar != null) {
                            int[] avatarLocation = new int[2];
                            avatar.getLocationInWindow(avatarLocation);
                            Rect avatarRect = new Rect(avatarLocation[0], avatarLocation[1],
                                    avatarLocation[0] + avatar.getWidth(), avatarLocation[1] + avatar.getHeight());
                            if (avatarRect.intersect(rect)) rect.set(avatarRect);
                        }
                    }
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
                        if (page != sampledPage || !isCurrent()) return;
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
                    // Dark pixels are mostly the glow itself, which would keep its old color.
                    if (hsv[1] < 0.18f || hsv[2] < 0.28f) continue;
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
            // A channel without a banner has only its small avatar among the dark page.
            if (total < pixels.length * (page == Page.CHANNEL ? 0.003f : 0.01f)) {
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
            sampledColors = true;
            setColors(primary, accentColor);
        }

        /** The page had no colors of its own, and does not keep those of the page before. */
        private void fadeOut() {
            if (!hasColors || Color.alpha(toPrimary) == 0) return;
            float fraction = Math.min(1f, (SystemClock.uptimeMillis() - fadeStart) / (float) FADE_MS);
            fromPrimary = mix(fromPrimary, toPrimary, fraction);
            fromAccent = mix(fromAccent, toAccent, fraction);
            toPrimary &= 0x00FFFFFF;
            toAccent &= 0x00FFFFFF;
            fadeStart = SystemClock.uptimeMillis();
            Logger.printDebug(() -> "Page ambient colors: " + page + " no colors, fading out");
            invalidateSelf();
            invalidateToolbar();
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
            if (hasColors && Color.alpha(toPrimary) != 0 && distance(primary, toPrimary) < MIN_COLOR_CHANGE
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
            if (isCurrent()) {
                hasSeedColors = true;
                seedPrimary = primary;
                seedAccent = accent;
                View root = rootRef.get();
                if (root != null) updateLithoDrawables(root);
            }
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
    /**
     * A background that is drawn with the part of the glow of the page behind it over it.
     */
    private interface Overlay {
        @Nullable
        Drawable original();

        boolean isOpaque();

        /** If it was last drawn while no page glowed, and is drawn again once one does. */
        boolean drewUnlit();
    }

    /** Views drawn before the page had its glow, as when the app starts, are drawn again. */
    private static void redrawUnlit(@Nullable View view) {
        if (view != null && view.getBackground() instanceof Overlay overlay && overlay.drewUnlit()) {
            view.invalidate();
        }
    }

    private static final int[] overlayLocation = new int[2];

    /**
     * @param opaque Fill the bounds with the page color and the glow, whatever the background is,
     *               as a toolbar the content of the page is scrolled under.
     */
    private static void drawOverlay(Canvas canvas, @Nullable View view, @Nullable Drawable original, Rect bounds,
                                    boolean opaque) {
        drawOverlay(canvas, view, original, bounds, opaque, false);
    }

    private static final int[] pageLocation = new int[2];

    /**
     * @param outsidePage Only around the page, which draws the glow itself, as the window
     *                    background under the status bar.
     */
    private static void drawOverlay(Canvas canvas, @Nullable View view, @Nullable Drawable original, Rect bounds,
                                    boolean opaque, boolean outsidePage) {
        if (original != null) {
            original.setBounds(bounds);
        }
        PageLight light = shownLight();
        if (view == null || light == null) {
            if (original != null) original.draw(canvas);
            return;
        }
        view.getLocationInWindow(overlayLocation);
        if (outsidePage) {
            View root = light.rootRef.get();
            if (root == null) return;
            root.getLocationInWindow(pageLocation);
            final int left = pageLocation[0] - overlayLocation[0];
            final int top = pageLocation[1] - overlayLocation[1];
            if (opaque) {
                canvas.save();
                canvas.clipOutRect(left, top, left + root.getWidth(), top + root.getHeight());
                drawOverlay(canvas, view, original, bounds, true, false);
                canvas.restore();
                return;
            }
            if (original == null) return;
            // The background is still drawn under the page, which can have none of its own.
            final int alpha = original instanceof ColorDrawable color
                    ? Color.alpha(color.getColor()) * color.getAlpha() / 255 : -1;
            if (alpha == 0) return;
            final int layer = alpha == 255 ? -1
                    : canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
            original.draw(canvas);
            canvas.save();
            canvas.clipOutRect(left, top, left + root.getWidth(), top + root.getHeight());
            light.drawGlow(canvas, bounds, overlayLocation[0], overlayLocation[1], false, alpha != 255);
            canvas.restore();
            if (layer >= 0) canvas.restoreToCount(layer);
            return;
        }
        if (opaque) {
            canvas.save();
            canvas.clipRect(bounds);
            canvas.drawColor(ThemeUtils.getAppBackgroundColor());
            canvas.restore();
            light.drawGlow(canvas, bounds, overlayLocation[0], overlayLocation[1], false);
            return;
        }
        {
            // The page already glows behind it. The glow is only drawn over what the background
            // fills, as the bar that is filled when the page is scrolled, and not twice. Also
            // outside the page, where a background without a fill would show a cut glow.
            if (original == null) return;
            if (original instanceof ColorDrawable color) {
                final int alpha = Color.alpha(color.getColor()) * color.getAlpha() / 255;
                if (alpha == 0) return;
                if (alpha == 255) {
                    // Filled: the same without a layer.
                    original.draw(canvas);
                    light.drawGlow(canvas, bounds, overlayLocation[0], overlayLocation[1], false);
                    return;
                }
            }
            int layer = canvas.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, null);
            original.draw(canvas);
            light.drawGlow(canvas, bounds, overlayLocation[0], overlayLocation[1], false, true);
            canvas.restoreToCount(layer);
        }
    }

    /**
     * A color background with the glow over it. It is still a ColorDrawable, and its color and
     * alpha are those of the background it draws.
     */
    private static final class ColorLight extends ColorDrawable implements Overlay, Drawable.Callback {
        private final WeakReference<View> viewRef;
        @Nullable
        private ColorDrawable original;
        final boolean opaque;
        boolean outsidePage;
        /** Draws nothing while a page glows. */
        boolean hiddenWhenLit;

        ColorLight(View view, ColorDrawable background, boolean opaque) {
            super(background.getColor());
            viewRef = new WeakReference<>(view);
            original = background;
            this.opaque = opaque;
            background.setCallback(this);
        }

        @Nullable
        @Override
        public Drawable original() {
            return original;
        }

        @Override
        public boolean isOpaque() {
            return opaque;
        }

        private boolean drewUnlit;

        @Override
        public boolean drewUnlit() {
            return drewUnlit;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            drewUnlit = shownLight() == null;
            if (hiddenWhenLit) {
                if (shownLight() == null && original != null) {
                    original.setBounds(getBounds());
                    original.draw(canvas);
                }
                return;
            }
            drawOverlay(canvas, viewRef.get(), original, getBounds(), opaque, outsidePage);
        }

        @Override
        public void setColor(int color) {
            if (original == null) {
                // From the constructor of ColorDrawable.
                super.setColor(color);
            } else {
                original.setColor(color);
            }
        }

        @Override
        public int getColor() {
            return original == null ? super.getColor() : original.getColor();
        }

        @Override
        public void setAlpha(int alpha) {
            if (original == null) {
                super.setAlpha(alpha);
            } else {
                original.setAlpha(alpha);
            }
        }

        @Override
        public int getAlpha() {
            return original == null ? super.getAlpha() : original.getAlpha();
        }

        @Override
        public void setTintList(@Nullable ColorStateList tint) {
            if (original == null) {
                super.setTintList(tint);
            } else {
                original.setTintList(tint);
            }
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            if (original == null) {
                super.setColorFilter(colorFilter);
            } else {
                original.setColorFilter(colorFilter);
            }
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @NonNull
        @Override
        public Drawable mutate() {
            return this;
        }

        @Override
        protected void onBoundsChange(@NonNull Rect bounds) {
            if (original != null) original.setBounds(bounds);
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

    private static final class ToolbarLight extends Drawable implements Overlay, Drawable.Callback {
        private final WeakReference<View> viewRef;
        @Nullable
        final Drawable original;
        final boolean opaque;
        boolean outsidePage;

        ToolbarLight(View view, @Nullable Drawable background) {
            this(view, background, false);
        }

        ToolbarLight(View view, @Nullable Drawable background, boolean opaque) {
            viewRef = new WeakReference<>(view);
            original = background;
            this.opaque = opaque;
            if (background != null) {
                background.setCallback(this);
            }
        }

        @Nullable
        @Override
        public Drawable original() {
            return original;
        }

        @Override
        public boolean isOpaque() {
            return opaque;
        }

        private boolean drewUnlit;

        @Override
        public boolean drewUnlit() {
            return drewUnlit;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            drewUnlit = shownLight() == null;
            drawOverlay(canvas, viewRef.get(), original, getBounds(), opaque, outsidePage);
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
        protected boolean onStateChange(@NonNull int[] state) {
            return original != null && original.setState(state);
        }

        @Override
        public boolean isStateful() {
            return original != null && original.isStateful();
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            if (original != null) original.setVisible(visible, restart);
            return super.setVisible(visible, restart);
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
