/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-patches
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import static app.morphe.extension.shared.StringRef.str;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.videoplayer.ShortsDownloadButton;

/**
 * Adds buttons above the action buttons on the right side of the Shorts player:
 * the clear screen of the Shorts player menu, and a download button.
 * <p>
 * The action buttons are Litho components, so the buttons are views on top of the overlay of the Short,
 * placed above the topmost action button.
 */
@SuppressWarnings("unused")
public final class ShortsActionButtonsPatch {

    private static final String CLEAR_SCREEN_ICON = "gs_expand_content_vd_theme_24";

    private static final int ICON_SIZE_DP = 28;
    private static final int MIN_CELL_WIDTH_DP = 48;
    private static final int CELL_PADDING_DP = 6;
    private static final int LABEL_TEXT_SIZE_SP = 12;
    private static final int GAP_DP = 4;

    /** An action button ends this close to the right side of the overlay. */
    private static final int ACTION_BUTTON_END_DP = 48;
    private static final int MAX_ACTION_BUTTON_WIDTH_DP = 110;
    private static final int MIN_ACTION_BUTTON_HEIGHT_DP = 28;
    private static final int MAX_ACTION_BUTTON_HEIGHT_DP = 140;
    /** The action buttons are in the lower part of the Short. */
    private static final float ACTION_BUTTONS_MIN_TOP_FRACTION = 0.25f;
    /** Like, dislike, comment, share, remix and sound: other views at the right side are fewer. */
    private static final int MIN_ACTION_BUTTONS = 3;

    private static final long SCAN_INTERVAL_MILLISECONDS = 250;

    /** The Shorts fragment that started playback last, which the clear screen is turned on for. */
    private static WeakReference<Object> reelWatchFragmentRef = new WeakReference<>(null);

    /** Roots of the Shorts fragments with a listener. */
    private static final Map<View, Boolean> roots = new WeakHashMap<>();

    /** Columns of buttons, by the overlay of the Short they are in. */
    private static final Map<ViewGroup, Column> columns = new WeakHashMap<>();

    private static int overlayContainerId;

    private ShortsActionButtonsPatch() {
    }

    @SuppressWarnings("SameReturnValue")
    public static boolean isClearScreenIncluded() {
        return false; // Modified during patching.
    }

    /**
     * Turns on the clear screen of a Shorts fragment, the same as its item in the Shorts player menu.
     */
    @SuppressWarnings("unused")
    private static void enterClearScreen(Object fragment) {
        // Modified during patching.
    }

    private static boolean showClearScreenButton() {
        return isClearScreenIncluded() && Settings.SHORTS_CLEAR_SCREEN_BUTTON.get();
    }

    private static boolean showDownloadButton() {
        return ShortsDownloadButton.isPatchIncluded()
                && Settings.SHORTS_DOWNLOAD_ACTION_BUTTON.get()
                && Settings.SHORTS_DOWNLOAD_ACTION_BUTTON.isAvailable();
    }

    /**
     * Injection point. Called when a Shorts fragment starts playback.
     */
    public static void setReelWatchFragment(Object fragment) {
        reelWatchFragmentRef = new WeakReference<>(fragment);
    }

    /**
     * Injection point. Called when the view of the Shorts fragment is created.
     */
    public static void onShortsViewCreated(View view) {
        try {
            if (!(view instanceof ViewGroup root) || roots.containsKey(root)) {
                return;
            }
            if (!showClearScreenButton() && !showDownloadButton()) {
                return;
            }
            if (overlayContainerId == 0) {
                overlayContainerId = ResourceUtils.getIdIdentifier("reel_player_overlay_container");
                if (overlayContainerId == 0) {
                    Logger.printDebug(() -> "Shorts overlay container id not found");
                    return;
                }
            }

            roots.put(root, Boolean.TRUE);
            root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                private long lastScan;

                @Override
                public boolean onPreDraw() {
                    try {
                        final long now = System.currentTimeMillis();
                        final boolean scan = now - lastScan >= SCAN_INTERVAL_MILLISECONDS;
                        if (scan) {
                            lastScan = now;
                            attachColumns(root);
                        }
                        for (Column column : columns.values()) {
                            column.update(scan);
                        }
                    } catch (Exception ex) {
                        Logger.printException(() -> "onPreDraw failure", ex);
                    }
                    return true;
                }
            });
        } catch (Exception ex) {
            Logger.printException(() -> "onShortsViewCreated failure", ex);
        }
    }

    private static void attachColumns(ViewGroup root) {
        List<ViewGroup> overlays = new ArrayList<>();
        findOverlays(root, overlays);
        for (ViewGroup overlay : overlays) {
            if (!columns.containsKey(overlay)) {
                columns.put(overlay, new Column(overlay));
                Logger.printDebug(() -> "Shorts action buttons added to an overlay, overlays: " + columns.size());
            }
        }
    }

    private static void findOverlays(ViewGroup group, List<ViewGroup> overlays) {
        for (int i = 0, count = group.getChildCount(); i < count; i++) {
            View child = group.getChildAt(i);
            if (child.getId() == overlayContainerId && child instanceof FrameLayout overlay) {
                overlays.add(overlay);
            } else if (child instanceof ViewGroup childGroup) {
                findOverlays(childGroup, overlays);
            }
        }
    }

    private static int dp(Context context, float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                context.getResources().getDisplayMetrics()));
    }

    private static void enterClearScreen() {
        Object fragment = reelWatchFragmentRef.get();
        if (fragment == null) {
            Logger.printDebug(() -> "No Shorts fragment for the clear screen");
            return;
        }
        Logger.printDebug(() -> "Turning on the clear screen");
        enterClearScreen(fragment);
    }

    private static void download() {
        String videoId = VideoInformation.getVideoId();
        if (videoId.isEmpty()) {
            return;
        }
        DownloadsPatch.downloadVideoWithoutAppButton(videoId);
    }

    private static final class Column {
        private final WeakReference<ViewGroup> overlayRef;
        private final LinearLayout layout;
        private final int actionButtonEnd;
        private final int maxActionButtonWidth;
        private final int minActionButtonHeight;
        private final int maxActionButtonHeight;
        private final int gap;
        private final int minCellWidth;

        /** Topmost action button, found by the last scan. */
        private WeakReference<View> anchorRef = new WeakReference<>(null);
        private boolean anchorLogged;

        Column(ViewGroup overlay) {
            Context context = overlay.getContext();
            overlayRef = new WeakReference<>(overlay);
            actionButtonEnd = dp(context, ACTION_BUTTON_END_DP);
            maxActionButtonWidth = dp(context, MAX_ACTION_BUTTON_WIDTH_DP);
            minActionButtonHeight = dp(context, MIN_ACTION_BUTTON_HEIGHT_DP);
            maxActionButtonHeight = dp(context, MAX_ACTION_BUTTON_HEIGHT_DP);
            gap = dp(context, GAP_DP);
            minCellWidth = dp(context, MIN_CELL_WIDTH_DP);

            layout = new LinearLayout(context);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setGravity(Gravity.CENTER_HORIZONTAL);
            layout.setVisibility(View.GONE);

            if (showClearScreenButton()) {
                layout.addView(createCell(context, CLEAR_SCREEN_ICON,
                        str("morphe_shorts_clear_screen_button_label"),
                        v -> enterClearScreen()));
            }
            if (showDownloadButton()) {
                layout.addView(createCell(context, ShortsDownloadButton.DOWNLOAD_ICON,
                        str("morphe_download"),
                        v -> download()));
            }

            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.LEFT
            );
            overlay.addView(layout, params);
        }

        private View createCell(Context context, String iconName, String label, View.OnClickListener onClick) {
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setMinimumWidth(minCellWidth);
            final int padding = dp(context, CELL_PADDING_DP);
            cell.setPadding(0, padding, 0, padding);
            cell.setContentDescription(label);
            cell.setOnClickListener(onClick);

            TypedValue background = new TypedValue();
            if (context.getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackgroundBorderless, background, true)) {
                cell.setBackgroundResource(background.resourceId);
            }

            ImageView icon = new ImageView(context);
            Drawable drawable = ResourceUtils.getDrawable(iconName);
            if (drawable != null) {
                drawable = drawable.mutate();
                drawable.setTint(Color.WHITE);
                icon.setImageDrawable(drawable);
            }
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            final int iconSize = dp(context, ICON_SIZE_DP);
            cell.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

            TextView text = new TextView(context);
            text.setText(label);
            text.setTextColor(Color.WHITE);
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, LABEL_TEXT_SIZE_SP);
            text.setSingleLine(true);
            text.setGravity(Gravity.CENTER_HORIZONTAL);
            text.setShadowLayer(dp(context, 2), 0, dp(context, 1), 0x80000000);
            LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            textParams.topMargin = dp(context, 2);
            cell.addView(text, textParams);
            return cell;
        }

        void update(boolean scan) {
            ViewGroup overlay = overlayRef.get();
            if (overlay == null || !overlay.isAttachedToWindow()) {
                return;
            }

            View anchor = anchorRef.get();
            if (scan || anchor == null || !isDescendant(overlay, anchor)) {
                anchor = findTopActionButton(overlay);
                anchorRef = new WeakReference<>(anchor);
                logAnchor(overlay, anchor);
            }

            final float alpha = anchor == null ? 0 : getVisibleAlpha(overlay, anchor);
            if (alpha <= 0.01f) {
                if (layout.getVisibility() != View.GONE) {
                    layout.setVisibility(View.GONE);
                }
                return;
            }

            if (layout.getVisibility() != View.VISIBLE) {
                layout.setVisibility(View.VISIBLE);
            }
            if (layout.getAlpha() != alpha) {
                layout.setAlpha(alpha);
            }

            final int[] position = getPositionInOverlay(overlay, anchor);
            final int width = layout.getWidth();
            final int height = layout.getHeight();
            final float x = position[0] + (anchor.getWidth() - width) / 2f;
            final float y = position[1] - height - gap;
            if (layout.getX() != x) {
                layout.setX(x);
            }
            if (layout.getY() != y) {
                layout.setY(y);
            }
        }

        private void logAnchor(ViewGroup overlay, @Nullable View anchor) {
            final boolean found = anchor != null;
            if (found == anchorLogged) {
                return;
            }
            anchorLogged = found;
            Logger.printDebug(() -> {
                if (anchor == null) {
                    return "Shorts action buttons not found, overlay: "
                            + overlay.getWidth() + "x" + overlay.getHeight();
                }
                int[] position = getPositionInOverlay(overlay, anchor);
                return "Shorts top action button: " + anchor.getClass().getName()
                        + " description: " + anchor.getContentDescription()
                        + " bounds: " + position[0] + "," + position[1]
                        + " " + anchor.getWidth() + "x" + anchor.getHeight()
                        + " overlay: " + overlay.getWidth() + "x" + overlay.getHeight();
            });
        }

        /**
         * @return The topmost of the action buttons, or null if they are not found.
         */
        @Nullable
        private View findTopActionButton(ViewGroup overlay) {
            final int overlayWidth = overlay.getWidth();
            final int overlayHeight = overlay.getHeight();
            if (overlayWidth <= 0 || overlayHeight <= 0) {
                return null;
            }
            List<View> buttons = new ArrayList<>();
            collectActionButtons(overlay, 0, 0, overlayWidth, overlayHeight, buttons);
            if (buttons.size() < MIN_ACTION_BUTTONS) {
                return null;
            }
            View top = null;
            int topY = Integer.MAX_VALUE;
            for (View button : buttons) {
                final int y = getPositionInOverlay(overlay, button)[1];
                if (y < topY) {
                    topY = y;
                    top = button;
                }
            }
            return top;
        }

        private void collectActionButtons(ViewGroup group, int offsetX, int offsetY,
                                          int overlayWidth, int overlayHeight, List<View> buttons) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                View child = group.getChildAt(i);
                if (child == layout || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                final int left = offsetX + child.getLeft() + Math.round(child.getTranslationX());
                final int top = offsetY + child.getTop() + Math.round(child.getTranslationY());
                final int width = child.getWidth();
                final int height = child.getHeight();

                if (isActionButton(child, left, top, width, height, overlayWidth, overlayHeight)) {
                    buttons.add(child);
                    // Views inside a button are part of it.
                    continue;
                }
                if (child instanceof ViewGroup childGroup) {
                    collectActionButtons(childGroup,
                            left - child.getScrollX(), top - child.getScrollY(),
                            overlayWidth, overlayHeight, buttons);
                }
            }
        }

        private boolean isActionButton(View view, int left, int top, int width, int height,
                                       int overlayWidth, int overlayHeight) {
            if (width <= 0 || width > maxActionButtonWidth
                    || height < minActionButtonHeight || height > maxActionButtonHeight) {
                return false;
            }
            if (left + width < overlayWidth - actionButtonEnd || left < overlayWidth / 2) {
                return false;
            }
            if (top < overlayHeight * ACTION_BUTTONS_MIN_TOP_FRACTION || top + height > overlayHeight) {
                return false;
            }
            return view.isClickable() || Utils.isNotEmpty(view.getContentDescription());
        }

        private static boolean isDescendant(ViewGroup overlay, View view) {
            ViewParent parent = view.getParent();
            while (parent instanceof View parentView) {
                if (parentView == overlay) {
                    return true;
                }
                parent = parentView.getParent();
            }
            return false;
        }

        /**
         * @return The alpha the view is drawn with in the overlay, or 0 if it is not drawn.
         */
        private static float getVisibleAlpha(ViewGroup overlay, View view) {
            float alpha = 1;
            View current = view;
            while (current != null && current != overlay) {
                if (current.getVisibility() != View.VISIBLE) {
                    return 0;
                }
                alpha *= current.getAlpha();
                ViewParent parent = current.getParent();
                current = parent instanceof View parentView ? parentView : null;
            }
            return current == overlay ? alpha : 0;
        }

        private static int[] getPositionInOverlay(ViewGroup overlay, View view) {
            float x = 0;
            float y = 0;
            View current = view;
            while (current != null && current != overlay) {
                x += current.getLeft() + current.getTranslationX();
                y += current.getTop() + current.getTranslationY();
                ViewParent parent = current.getParent();
                if (parent instanceof View parentView) {
                    x -= parentView.getScrollX();
                    y -= parentView.getScrollY();
                    current = parentView;
                } else {
                    current = null;
                }
            }
            return new int[]{Math.round(x), Math.round(y)};
        }
    }
}
