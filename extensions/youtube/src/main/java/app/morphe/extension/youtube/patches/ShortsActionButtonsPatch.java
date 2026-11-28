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
import app.morphe.extension.shared.patches.components.ContextInterface;
import app.morphe.extension.youtube.settings.Settings;
import app.morphe.extension.youtube.videoplayer.ShortsDownloadButton;

/**
 * Adds buttons to the action buttons on the right side of the Shorts player:
 * the clear screen of the Shorts player menu, and a download button.
 * <p>
 * The action buttons are Litho components, so the buttons are views on top of the overlay of the Short,
 * placed above the sound button at the bottom, and the other action buttons are moved up to make room.
 * <p>
 * Also hides the labels of the action buttons, other than the like and comment counts.
 */
@SuppressWarnings("unused")
public final class ShortsActionButtonsPatch {

    private static final String CLEAR_SCREEN_ICON = "gs_expand_content_vd_theme_24";

    private static final int ICON_SIZE_DP = 28;
    private static final int MIN_CELL_WIDTH_DP = 48;
    private static final int CELL_PADDING_DP = 6;
    private static final int LABEL_TEXT_SIZE_SP = 12;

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

    private static final boolean HIDE_LABELS = Settings.SHORTS_HIDE_ACTION_BUTTON_LABELS.get();

    /** Labels that were hidden, to log each label once. */
    private static final Map<String, Boolean> hiddenLabels = Utils.createSizeRestrictedMap(20, true);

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

    /**
     * Injection point.
     * <p>
     * Called when a Litho text is created. Hides the labels of the Shorts action buttons.
     * The like and comment counts are kept.
     */
    public static CharSequence onLithoTextLoaded(ContextInterface contextInterface, CharSequence text) {
        try {
            if (!HIDE_LABELS || text == null || text.length() == 0) {
                return text;
            }
            StringBuilder path = contextInterface.patch_getPathBuilder();
            if (!Utils.contains(path, "shorts_action_bar.e") && !Utils.contains(path, "reel_action_bar.e")) {
                return text;
            }
            for (int i = 0, length = text.length(); i < length; i++) {
                if (Character.isDigit(text.charAt(i))) {
                    return text;
                }
            }
            String label = text.toString();
            if (hiddenLabels.put(label, Boolean.TRUE) == null) {
                Logger.printDebug(() -> "Hiding Shorts action button label: " + label + " path: " + path);
            }
            return "";
        } catch (Exception ex) {
            Logger.printException(() -> "onLithoTextLoaded failure", ex);
        }
        return text;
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
        private final int minCellWidth;

        /** Action buttons from top to bottom, found by the last scan. The last one is the sound button. */
        private List<WeakReference<View>> buttonRefs = new ArrayList<>();
        /**
         * Parent of the action buttons. Its top is moved up by the height of the column, which moves the buttons up
         * and keeps them inside its bounds, so they are still drawn and touched.
         */
        private WeakReference<View> containerRef = new WeakReference<>(null);
        /** Child of the container with the sound button, which is moved back down to its place. */
        private WeakReference<View> soundRef = new WeakReference<>(null);
        /** Top of the container as the app laid it out, and the top it was given. */
        private int containerTop;
        private int containerSetTop = Integer.MIN_VALUE;
        /** Translation of the sound button before it was moved, and the translation it was given. */
        private float soundBase;
        private float soundSet = Float.NaN;
        /** Bottom of the button above the sound button and the center of the buttons in the overlay, as laid out. */
        private int aboveBottom;
        private float centerX;
        private int loggedButtonCount = -1;

        Column(ViewGroup overlay) {
            Context context = overlay.getContext();
            overlayRef = new WeakReference<>(overlay);
            actionButtonEnd = dp(context, ACTION_BUTTON_END_DP);
            maxActionButtonWidth = dp(context, MAX_ACTION_BUTTON_WIDTH_DP);
            minActionButtonHeight = dp(context, MIN_ACTION_BUTTON_HEIGHT_DP);
            maxActionButtonHeight = dp(context, MAX_ACTION_BUTTON_HEIGHT_DP);
            minCellWidth = dp(context, MIN_CELL_WIDTH_DP);

            layout = new LinearLayout(context);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setGravity(Gravity.CENTER_HORIZONTAL);
            layout.setVisibility(View.GONE);

            if (showDownloadButton()) {
                layout.addView(createCell(context, ShortsDownloadButton.DOWNLOAD_ICON,
                        str("morphe_download"),
                        v -> download()));
            }
            if (showClearScreenButton()) {
                layout.addView(createCell(context, CLEAR_SCREEN_ICON,
                        str("morphe_shorts_clear_screen_button_label"),
                        v -> enterClearScreen()));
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

            if (HIDE_LABELS) {
                return cell;
            }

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

            List<View> buttons = getButtons(overlay);
            if (scan || buttons.size() < MIN_ACTION_BUTTONS) {
                // The buttons are found where the app placed them.
                restore();
                buttons = findActionButtons(overlay);
                List<WeakReference<View>> refs = new ArrayList<>(buttons.size());
                for (View button : buttons) {
                    refs.add(new WeakReference<>(button));
                }
                buttonRefs = refs;
                findContainer(overlay, buttons);
                logButtons(overlay, buttons);
            }

            final int count = buttons.size();
            final float alpha = count < MIN_ACTION_BUTTONS ? 0 : getVisibleAlpha(overlay, buttons.get(count - 1));
            if (alpha <= 0.01f) {
                if (layout.getVisibility() != View.GONE) {
                    layout.setVisibility(View.GONE);
                }
                restore();
                return;
            }

            if (layout.getVisibility() != View.VISIBLE) {
                layout.setVisibility(View.VISIBLE);
            }
            if (layout.getAlpha() != alpha) {
                layout.setAlpha(alpha);
            }

            final int height = layout.getHeight();
            View container = containerRef.get();
            View sound = soundRef.get();
            final float y;
            if (container != null && sound != null) {
                // The column takes the place between the sound button and the button above it,
                // and the other buttons move up by its height.
                final int top = container.getTop();
                if (top != containerSetTop) {
                    // Laid out again by the app.
                    containerTop = top;
                }
                final int targetTop = containerTop - height;
                if (top != targetTop) {
                    container.setTop(targetTop);
                }
                containerSetTop = targetTop;

                final float translation = sound.getTranslationY();
                if (translation != soundSet) {
                    soundBase = translation;
                }
                final float targetTranslation = soundBase + height;
                if (translation != targetTranslation) {
                    sound.setTranslationY(targetTranslation);
                }
                soundSet = targetTranslation;

                y = aboveBottom - height;
            } else {
                // Above the topmost button.
                y = getPositionInOverlay(overlay, buttons.get(0))[1] - height;
            }

            final float x = centerX - layout.getWidth() / 2f;
            if (layout.getX() != x) {
                layout.setX(x);
            }
            if (layout.getY() != y) {
                layout.setY(y);
            }
        }

        /**
         * @return The action buttons of the last scan, if they are all still in the overlay.
         */
        private List<View> getButtons(ViewGroup overlay) {
            List<View> buttons = new ArrayList<>(buttonRefs.size());
            for (WeakReference<View> ref : buttonRefs) {
                View button = ref.get();
                if (button == null || !isDescendant(overlay, button)) {
                    return new ArrayList<>();
                }
                buttons.add(button);
            }
            return buttons;
        }

        /**
         * Finds the narrow parent of all action buttons and its child with the sound button.
         * Without them, the column is placed above the topmost button.
         */
        private void findContainer(ViewGroup overlay, List<View> buttons) {
            containerRef = new WeakReference<>(null);
            soundRef = new WeakReference<>(null);
            final int count = buttons.size();
            if (count < MIN_ACTION_BUTTONS) {
                return;
            }

            View above = buttons.get(count - 2);
            final int[] abovePosition = getPositionInOverlay(overlay, above);
            aboveBottom = abovePosition[1] + above.getHeight();
            centerX = abovePosition[0] + above.getWidth() / 2f;

            // Ancestors of the first button, from the button up to the overlay.
            List<View> chain = new ArrayList<>();
            View current = buttons.get(0);
            while (current != null && current != overlay) {
                chain.add(current);
                ViewParent parent = current.getParent();
                current = parent instanceof View parentView ? parentView : null;
            }
            int commonIndex = 0;
            for (int i = 1; i < count; i++) {
                View ancestor = buttons.get(i);
                while (ancestor != null && !chain.contains(ancestor)) {
                    ViewParent parent = ancestor.getParent();
                    ancestor = parent instanceof View parentView && parentView != overlay ? parentView : null;
                }
                if (ancestor == null) {
                    return;
                }
                commonIndex = Math.max(commonIndex, chain.indexOf(ancestor));
            }
            View container = chain.get(commonIndex);
            if (buttons.contains(container) || container.getWidth() > maxActionButtonWidth * 3 / 2) {
                Logger.printDebug(() -> "Shorts action buttons have no narrow parent: "
                        + container.getClass().getName() + " " + container.getWidth() + "x" + container.getHeight());
                return;
            }

            View sound = buttons.get(count - 1);
            while (sound != null && sound.getParent() != container) {
                ViewParent parent = sound.getParent();
                sound = parent instanceof View parentView ? parentView : null;
            }
            if (sound == null || isDescendant(sound, above) || sound == above) {
                return;
            }
            containerRef = new WeakReference<>(container);
            soundRef = new WeakReference<>(sound);
            Logger.printDebug(() -> {
                int[] position = getPositionInOverlay(overlay, container);
                ViewParent parent = container.getParent();
                return "Shorts action buttons container: " + container.getClass().getName()
                        + " " + position[0] + "," + position[1] + " " + container.getWidth() + "x" + container.getHeight()
                        + " parent: " + (parent instanceof View parentView
                        ? parentView.getClass().getName() + " " + parentView.getWidth() + "x" + parentView.getHeight()
                        : parent);
            });
        }

        /**
         * Puts the action buttons back where the app placed them.
         */
        private void restore() {
            View container = containerRef.get();
            if (container != null && containerSetTop != Integer.MIN_VALUE && container.getTop() == containerSetTop) {
                container.setTop(containerTop);
            }
            containerSetTop = Integer.MIN_VALUE;

            View sound = soundRef.get();
            if (sound != null && !Float.isNaN(soundSet) && sound.getTranslationY() == soundSet) {
                sound.setTranslationY(soundBase);
            }
            soundSet = Float.NaN;
        }

        private void logButtons(ViewGroup overlay, List<View> buttons) {
            final int count = buttons.size();
            if (count == loggedButtonCount) {
                return;
            }
            loggedButtonCount = count;
            Logger.printDebug(() -> {
                StringBuilder builder = new StringBuilder("Shorts action buttons: ").append(count)
                        .append(" overlay: ").append(overlay.getWidth()).append("x").append(overlay.getHeight());
                for (View button : buttons) {
                    int[] position = getPositionInOverlay(overlay, button);
                    builder.append(" [").append(button.getContentDescription())
                            .append(" ").append(position[0]).append(",").append(position[1])
                            .append(" ").append(button.getWidth()).append("x").append(button.getHeight()).append("]");
                }
                return builder.toString();
            });
        }

        /**
         * @return The action buttons from top to bottom, or an empty list if they are not found.
         */
        private List<View> findActionButtons(ViewGroup overlay) {
            List<View> buttons = new ArrayList<>();
            final int overlayWidth = overlay.getWidth();
            final int overlayHeight = overlay.getHeight();
            if (overlayWidth <= 0 || overlayHeight <= 0) {
                return buttons;
            }
            collectActionButtons(overlay, 0, 0, overlayWidth, overlayHeight, buttons);
            if (buttons.size() < MIN_ACTION_BUTTONS) {
                buttons.clear();
                return buttons;
            }
            List<int[]> tops = new ArrayList<>();
            for (View button : buttons) {
                tops.add(new int[]{getPositionInOverlay(overlay, button)[1]});
            }
            List<Integer> order = new ArrayList<>();
            for (int i = 0; i < buttons.size(); i++) {
                order.add(i);
            }
            order.sort((a, b) -> Integer.compare(tops.get(a)[0], tops.get(b)[0]));
            List<View> sorted = new ArrayList<>(buttons.size());
            for (int index : order) {
                sorted.add(buttons.get(index));
            }
            return sorted;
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

        private static boolean isDescendant(View overlay, View view) {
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
