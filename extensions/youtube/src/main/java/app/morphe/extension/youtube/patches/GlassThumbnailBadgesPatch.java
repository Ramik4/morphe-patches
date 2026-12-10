/*
 * Copyright 2026 Morphe.
 *
 * See the included NOTICE file for GPLv3 Section 7 terms that apply to this code.
 */

package app.morphe.extension.youtube.patches;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import com.facebook.litho.ComponentHost;
import com.facebook.litho.TextContent;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.youtube.patches.utils.FeedVideoCardsPatch;
import app.morphe.extension.youtube.settings.Settings;

/**
 * Draws the badges on the thumbnails of feed videos as frosted glass, like the glass navigation bar and menus:
 * the duration of the app, and the view count, the like count and the Watch later button of the patches.
 * <p>
 * A badge is drawn on the overlay of its card, over the thumbnail. The part of the thumbnail behind the badge is
 * drawn again into a blurred render node, which only refers to the drawing of the thumbnail, and is clipped to
 * the shape of the badge, with a light tint, a sheen and a rim. When the thumbnail is drawn again, such as when its
 * image is loaded, the card is drawn again too, see {@link RedrawWatcher}.
 * <p>
 * The duration badge of the app is drawn by Litho below the overlay. It is covered with the thumbnail and the glass,
 * and its text and icons are drawn again over the glass, without its dark background, see {@link DurationGlass}.
 */
@SuppressWarnings("unused")
public final class GlassThumbnailBadgesPatch {

    public static final boolean ENABLED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            && isPatchIncluded() && Settings.FEED_GLASS_BADGES.get();

    private static final float BLUR_RADIUS_DP = 8;
    /** Darkens the blurred thumbnail, so the white texts can be read over a bright thumbnail. */
    private static final int TINT_COLOR = 0x4D000000;
    private static final int SHEEN_TOP_COLOR = 0x26FFFFFF;
    private static final int RIM_TOP_COLOR = 0x73FFFFFF;
    private static final int RIM_BOTTOM_COLOR = 0x1FFFFFFF;
    private static final float RIM_WIDTH_DP = 1;
    /** Shown over the glass of a pressed button. */
    public static final int PRESSED_COLOR = 0x40000000;
    /** The thumbnail behind a badge is at least this many times as large. */
    private static final int MIN_IMAGE_SIZE_OF_BADGE = 2;
    /** Depth of the views of a card that are searched for the duration badge. */
    private static final int MAX_DURATION_SEARCH_DEPTH = 10;

    /**
     * The blurred thumbnail is slightly more vivid and darker, which looks like tinted glass.
     */
    private static final ColorMatrixColorFilter BLUR_COLORS;

    /**
     * Draws a white text or icon on a dark background as white, with the background clear,
     * so only the text and the icons of the duration badge are drawn over the glass.
     * The brightness of the color becomes its alpha.
     */
    private static final ColorMatrixColorFilter WHITE_CONTENT_COLORS = new ColorMatrixColorFilter(new float[]{
            0, 0, 0, 0, 255,
            0, 0, 0, 0, 255,
            0, 0, 0, 0, 255,
            0.299f, 0.587f, 0.114f, 0, 0
    });

    static {
        ColorMatrix colors = new ColorMatrix();
        colors.setSaturation(1.3f);
        colors.postConcat(new ColorMatrix(new float[]{
                0.9f, 0, 0, 0, 0,
                0, 0.9f, 0, 0, 0,
                0, 0, 0.9f, 0, 0,
                0, 0, 0, 1, 0
        }));
        BLUR_COLORS = new ColorMatrixColorFilter(colors);
    }

    /**
     * Android 12.0 can keep showing the old blurred content after a node is recorded again,
     * until the node is given a new render effect.
     */
    private static final boolean RENEW_BLUR_AFTER_RECORDING = Build.VERSION.SDK_INT == Build.VERSION_CODES.S;

    /** How many copies of views are being drawn for the glass. Used only on the main thread. */
    private static int drawingCopies;

    /** Views whose redraws draw the cards again. Used only on the main thread. */
    private static final Map<View, RedrawWatcher> watchers = new WeakHashMap<>();

    /** Root hosts of the cards whose duration badge is glass. Used only on the main thread. */
    private static final Map<ComponentHost, DurationGlass> durationGlasses = new WeakHashMap<>();

    private GlassThumbnailBadgesPatch() {
    }

    @SuppressWarnings("SameReturnValue")
    public static boolean isPatchIncluded() {
        return false; // Modified during patching.
    }

    /**
     * @return If a copy of a view is being drawn for the glass. The badges then draw nothing,
     *         so a badge on the overlay of a thumbnail is not drawn into the glass behind it.
     */
    public static boolean isDrawingCopy() {
        return drawingCopies > 0;
    }

    private static void drawCopy(Canvas canvas, View view) {
        drawingCopies++;
        try {
            view.draw(canvas);
        } finally {
            drawingCopies--;
        }
    }

    private static boolean isInside(View view, View ancestor) {
        for (View current = view; current != null;
             current = current.getParent() instanceof View parent ? parent : null) {
            if (current == ancestor) {
                return true;
            }
        }
        return false;
    }

    /**
     * Sets the rect to the view, relative to an ancestor, or to itself.
     */
    private static void getRectIn(View ancestor, View view, Rect rect) {
        rect.set(0, 0, view.getWidth(), view.getHeight());
        if (view != ancestor && ancestor instanceof ViewGroup group) {
            group.offsetDescendantRectToMyCoords(view, rect);
        }
    }

    /**
     * Draws the card again when a view inside it is drawn again, such as the thumbnail when its image is loaded,
     * so the glass drawn on the card shows the view as it is now. The card itself does not draw the views inside it
     * again, so the card is drawn again only once.
     */
    private static void watch(View view, View owner) {
        if (view == owner) {
            // The glass is on the overlay of the view, which is drawn with it.
            return;
        }
        RedrawWatcher watcher = watchers.get(view);
        if (watcher == null) {
            watcher = new RedrawWatcher(view);
            watchers.put(view, watcher);
            view.getOverlay().add(watcher);
        }
        watcher.owners.add(owner);
    }

    /**
     * Drawn with a view, on its overlay, and draws nothing.
     */
    private static final class RedrawWatcher extends Drawable {
        private final WeakReference<View> viewRef;
        /** The views drawn again with the view. */
        final Set<View> owners = Collections.newSetFromMap(new WeakHashMap<>());

        RedrawWatcher(View view) {
            viewRef = new WeakReference<>(view);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (isDrawingCopy()) {
                return;
            }
            View view = viewRef.get();
            if (view == null) {
                return;
            }
            for (View owner : owners) {
                // A view of a pool of Litho can be in another card now.
                if (owner != null && owner.isAttachedToWindow() && isInside(view, owner)) {
                    owner.postInvalidateOnAnimation();
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Deprecated
        @Override
        public int getOpacity() {
            return PixelFormat.TRANSPARENT;
        }
    }

    /**
     * The glass of one badge.
     */
    public static final class Glass {
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect sourceRect = new Rect();
        private final Rect area = new Rect();
        private final Rect candidateRect = new Rect();
        private final RectF ownerBounds = new RectF();
        private WeakReference<ImageView> sourceRef = new WeakReference<>(null);
        @Nullable
        private RenderNode node;
        /** The top and bottom of the badge the gradients were made for. */
        private float shaderTop = Float.NaN;
        private float shaderBottom = Float.NaN;

        public Glass() {
            tintPaint.setColor(TINT_COLOR);
            rimPaint.setStyle(Paint.Style.STROKE);
        }

        /**
         * Draws the glass, in place of the dark background of a badge. The content of the badge is drawn over it.
         *
         * @param owner   The view whose overlay the badge is drawn on.
         * @param shape   The badge, relative to the canvas.
         * @param bounds  The bounds of the shape.
         * @param originX Where the canvas starts, relative to the owner, such as when it is moved to a group of badges.
         * @param alpha   How opaque the glass is, such as while the badge fades in.
         * @return If the glass was drawn. If not, the badge draws its dark background.
         */
        public boolean draw(Canvas canvas, View owner, Path shape, RectF bounds,
                            float originX, float originY, int alpha) {
            return draw(canvas, owner, shape, bounds, originX, originY, alpha, false);
        }

        /**
         * @param cover If the bounds are covered with the thumbnail first, such as to hide a badge of the app.
         */
        private boolean draw(Canvas canvas, View owner, Path shape, RectF bounds,
                             float originX, float originY, int alpha, boolean cover) {
            if (!ENABLED || !canvas.isHardwareAccelerated() || alpha <= 0
                    // The inline player shows through the thumbnail while the card plays its video.
                    || (owner instanceof ComponentHost host && FeedVideoCardsPatch.isCardPlayingInline(host))) {
                return false;
            }
            try {
                ownerBounds.set(bounds);
                ownerBounds.offset(originX, originY);
                ImageView source = findSource(owner, ownerBounds);
                if (source == null) {
                    return false;
                }
                getRectIn(owner, source, sourceRect);
                final float density = owner.getResources().getDisplayMetrics().density;
                final float blurRadius = BLUR_RADIUS_DP * density;
                // The blur near the edges of the badge also uses the thumbnail around it.
                final int margin = Math.round(blurRadius * 2);
                area.set((int) Math.floor(ownerBounds.left) - margin, (int) Math.floor(ownerBounds.top) - margin,
                        (int) Math.ceil(ownerBounds.right) + margin, (int) Math.ceil(ownerBounds.bottom) + margin);
                if (!area.intersect(sourceRect)) {
                    return false;
                }
                if (cover && source.getDrawable() == null) {
                    // The badge of the app is kept until the thumbnail is shown.
                    return false;
                }

                RenderNode blurred = record(source, blurRadius);

                final int saveCount = canvas.save();
                if (cover) {
                    // The thumbnail is the same as below, so only what the app drew over it is gone.
                    canvas.clipRect(bounds);
                    canvas.translate(sourceRect.left - originX, sourceRect.top - originY);
                    drawCopy(canvas, source);
                    canvas.restoreToCount(saveCount);
                    canvas.save();
                }
                canvas.clipPath(shape);
                canvas.translate(area.left - originX, area.top - originY);
                blurred.setAlpha(alpha / 255f);
                canvas.drawRenderNode(blurred);
                canvas.translate(originX - area.left, originY - area.top);
                drawFinish(canvas, shape, bounds, alpha, density);
                canvas.restoreToCount(saveCount);

                watch(source, owner);
                return true;
            } catch (Exception ex) {
                Logger.printException(() -> "draw failure", ex);
                return false;
            }
        }

        @RequiresApi(Build.VERSION_CODES.S)
        private RenderNode record(ImageView source, float blurRadius) {
            RenderNode blurred = node;
            if (blurred == null) {
                blurred = new RenderNode("GlassThumbnailBadge");
                node = blurred;
                setRenderEffect(blurred, blurRadius);
            }
            final int width = area.width();
            final int height = area.height();
            blurred.setPosition(0, 0, width, height);
            RecordingCanvas recording = blurred.beginRecording(width, height);
            try {
                recording.translate(sourceRect.left - area.left, sourceRect.top - area.top);
                drawCopy(recording, source);
            } finally {
                blurred.endRecording();
            }
            if (RENEW_BLUR_AFTER_RECORDING) {
                setRenderEffect(blurred, blurRadius);
            }
            return blurred;
        }

        @RequiresApi(Build.VERSION_CODES.S)
        private static void setRenderEffect(RenderNode node, float blurRadius) {
            node.setRenderEffect(RenderEffect.createChainEffect(
                    RenderEffect.createColorFilterEffect(BLUR_COLORS),
                    RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)));
        }

        /**
         * Draws the tint, the sheen at the top and the rim, inside the shape the canvas is clipped to.
         */
        private void drawFinish(Canvas canvas, Path shape, RectF bounds, int alpha, float density) {
            if (bounds.top != shaderTop || bounds.bottom != shaderBottom) {
                shaderTop = bounds.top;
                shaderBottom = bounds.bottom;
                sheenPaint.setShader(new LinearGradient(0, bounds.top, 0, bounds.centerY(),
                        SHEEN_TOP_COLOR, Color.TRANSPARENT, Shader.TileMode.CLAMP));
                rimPaint.setShader(new LinearGradient(0, bounds.top, 0, bounds.bottom,
                        RIM_TOP_COLOR, RIM_BOTTOM_COLOR, Shader.TileMode.CLAMP));
            }
            tintPaint.setAlpha(Color.alpha(TINT_COLOR) * alpha / 255);
            sheenPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
            canvas.drawPath(shape, tintPaint);
            canvas.drawRect(bounds, sheenPaint);
            // Half of the stroke is outside the shape, which the canvas is clipped to.
            rimPaint.setStrokeWidth(RIM_WIDTH_DP * density * 2);
            canvas.drawPath(shape, rimPaint);
        }

        /**
         * @param badge The badge, relative to the owner.
         * @return The thumbnail the badge is drawn on, or null if not found.
         */
        @Nullable
        private ImageView findSource(View owner, RectF badge) {
            ImageView cached = sourceRef.get();
            if (cached != null && isSource(owner, cached, badge)) {
                return cached;
            }
            ImageView found = null;
            if (owner instanceof ImageView image) {
                if (isSource(owner, image, badge)) {
                    found = image;
                }
            } else {
                // The smallest, as a background can be as large as the card.
                int foundArea = Integer.MAX_VALUE;
                ArrayDeque<View> views = new ArrayDeque<>();
                views.add(owner);
                View view;
                while ((view = views.poll()) != null) {
                    if (view instanceof ImageView image && isSource(owner, image, badge)) {
                        final int imageArea = image.getWidth() * image.getHeight();
                        if (imageArea < foundArea) {
                            found = image;
                            foundArea = imageArea;
                        }
                    }
                    if (view instanceof ViewGroup group) {
                        for (int i = 0, count = group.getChildCount(); i < count; i++) {
                            View child = group.getChildAt(i);
                            if (child.getVisibility() == View.VISIBLE && !FeedVideoCardsPatch.isHorizontalList(child)) {
                                views.add(child);
                            }
                        }
                    }
                }
            }
            sourceRef = new WeakReference<>(found);
            return found;
        }

        private boolean isSource(View owner, ImageView image, RectF badge) {
            if (!image.isShown() || image.getAlpha() <= 0 || image.getDrawable() == null
                    || !isInside(image, owner)) {
                return false;
            }
            getRectIn(owner, image, candidateRect);
            return candidateRect.contains(Math.round(badge.centerX()), Math.round(badge.centerY()))
                    && candidateRect.width() >= badge.width() * MIN_IMAGE_SIZE_OF_BADGE
                    && candidateRect.height() >= badge.height() * MIN_IMAGE_SIZE_OF_BADGE;
        }
    }

    // region duration

    /**
     * Injection point.
     * Called when the root host of a card is laid out, see {@link FeedVideoCardsPatch}.
     */
    public static void onRootLaidOut(ComponentHost root) {
        if (!ENABLED) {
            return;
        }
        try {
            ComponentHost badge = findDurationBadge(root, root, 0, new Rect());
            DurationGlass glass = durationGlasses.get(root);
            if (badge == null) {
                if (glass != null) {
                    root.getOverlay().remove(glass);
                    durationGlasses.remove(root);
                }
                return;
            }
            if (glass == null) {
                glass = new DurationGlass();
                durationGlasses.put(root, glass);
                root.getOverlay().add(glass);
            }
            glass.setBadge(root, badge);
        } catch (Exception ex) {
            Logger.printException(() -> "onRootLaidOut failure", ex);
        }
    }

    /**
     * @return The host that shows only the duration of the video, on the thumbnail, or null if not found.
     *         Not the host of the whole thumbnail, which can draw the duration too.
     */
    @Nullable
    private static ComponentHost findDurationBadge(ComponentHost root, View view, int depth, Rect rect) {
        if (view instanceof ComponentHost host && host != root && showsDuration(host)) {
            getRectIn(root, host, rect);
            Rect image = FeedVideoCardsPatch.findBadgeImage(root, rect);
            return image != null && rect.width() * MIN_IMAGE_SIZE_OF_BADGE <= image.width() ? host : null;
        }
        if (depth < MAX_DURATION_SEARCH_DEPTH && view instanceof ViewGroup group) {
            for (int i = 0, count = group.getChildCount(); i < count; i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || FeedVideoCardsPatch.isHorizontalList(child)) {
                    continue;
                }
                ComponentHost badge = findDurationBadge(root, child, depth + 1, rect);
                if (badge != null) {
                    return badge;
                }
            }
        }
        return null;
    }

    private static boolean showsDuration(ComponentHost host) {
        TextContent textContent = host.getTextContent();
        if (textContent == null) {
            return false;
        }
        for (CharSequence text : textContent.getTextItems()) {
            if (text != null && FeedVideoCardsPatch.isDurationText(text.toString().trim())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Draws the duration badge of the app as glass, on the overlay of the root host of the card.
     */
    private static final class DurationGlass extends Drawable {
        private final Glass glass = new Glass();
        private final Paint contentPaint = new Paint();
        private final Path path = new Path();
        private final Rect rect = new Rect();
        private final RectF rectF = new RectF();
        private WeakReference<ComponentHost> rootRef = new WeakReference<>(null);
        private WeakReference<ComponentHost> badgeRef = new WeakReference<>(null);

        DurationGlass() {
            contentPaint.setColorFilter(WHITE_CONTENT_COLORS);
        }

        void setBadge(ComponentHost root, ComponentHost badge) {
            rootRef = new WeakReference<>(root);
            badgeRef = new WeakReference<>(badge);
            // The text of the badge can change, such as when the card shows another video.
            watch(badge, root);
            getRectIn(root, badge, rect);
            setBounds(rect);
            invalidateSelf();
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (isDrawingCopy()) {
                return;
            }
            ComponentHost root = rootRef.get();
            ComponentHost badge = badgeRef.get();
            if (root == null || badge == null || !badge.isShown() || !isInside(badge, root)
                    || FeedVideoCardsPatch.isCardPlayingInline(root) || !showsDuration(badge)) {
                return;
            }
            getRectIn(root, badge, rect);
            rectF.set(rect);
            // A pill, as the other badges.
            final float radius = rectF.height() / 2;
            path.reset();
            path.addRoundRect(rectF, radius, radius, Path.Direction.CW);
            if (!glass.draw(canvas, root, path, rectF, 0, 0, 255, true)) {
                return;
            }
            final int saveCount = canvas.saveLayer(rectF, contentPaint);
            canvas.translate(rect.left - badge.getScrollX(), rect.top - badge.getScrollY());
            drawCopy(canvas, badge);
            canvas.restoreToCount(saveCount);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Deprecated
        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // endregion
}
