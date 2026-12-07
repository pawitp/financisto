package ru.orangesoftware.financisto.view;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

/**
 * The surface of an {@link ActionPopup}: a rounded card with an arrow on its top or bottom edge that
 * points at the view the popup is for, as the old quick-action popup had. The side follows the
 * popup window's {@code state_above_anchor}, so the arrow flips when the window moves to the other
 * side of the anchor, e.g. when the keyboard closes. The card leaves {@link #getArrowHeight()} free
 * at the top and bottom for the arrow, so the content needs that much padding on both.
 * The card and arrow are one outline, for one stroke and one shadow.
 */
final class ArrowPopupBackground extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius, arrowHalfWidth, arrowHeight;
    private final Path path = new Path();
    private boolean arrowOnTop = true;
    private boolean arrowShown = true;
    private float arrowX;
    private float arrowTipX = Float.NaN;

    ArrowPopupBackground(int fillColor, int strokeColor, float strokeWidth, float radius,
                         float arrowWidth, float arrowHeight) {
        fill.setColor(fillColor);
        stroke.setColor(strokeColor);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(strokeWidth);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        this.radius = radius;
        this.arrowHalfWidth = arrowWidth / 2;
        this.arrowHeight = arrowHeight;
    }

    float getArrowHeight() {
        return arrowHeight;
    }

    boolean isArrowOnTop() {
        return arrowOnTop;
    }

    boolean isArrowShown() {
        return arrowShown;
    }

    /** Where the tip of the arrow is drawn, from the left of the bounds, or NaN without an arrow. */
    float getArrowTipX() {
        return arrowTipX;
    }

    /** Hides the arrow, e.g. when the popup has to cover the view it would point at. */
    void setArrowShown(boolean shown) {
        if (shown != arrowShown) {
            arrowShown = shown;
            updatePath();
            invalidateSelf();
        }
    }

    /** Puts the tip of the arrow {@code x} from the left edge, e.g. at the middle of the anchor. */
    void setArrowX(float x) {
        arrowX = x;
        updatePath();
        invalidateSelf();
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        boolean onTop = true;
        for (int s : state) {
            if (s == android.R.attr.state_above_anchor) {
                // the window is above the anchor: point down at it
                onTop = false;
                break;
            }
        }
        if (onTop == arrowOnTop) {
            return false;
        }
        arrowOnTop = onTop;
        updatePath();
        // invalidating, not only returning true, makes the view rebuild the outline for the shadow
        invalidateSelf();
        return true;
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        updatePath();
    }

    private void updatePath() {
        Rect b = getBounds();
        // the stroke is centered on the path: keep its outer half inside the window
        float inset = stroke.getStrokeWidth() / 2;
        float left = b.left + inset, right = b.right - inset;
        float top = b.top + inset + arrowHeight;
        float bottom = b.bottom - inset - arrowHeight;
        path.reset();
        arrowTipX = Float.NaN;
        if (right <= left || bottom <= top) {
            return;
        }
        if (!arrowShown) {
            path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);
            return;
        }
        // the arrow keeps off the curve of the corners, but the corner beside it shrinks (down to a
        // third of the arrow's half width) so it can still reach an anchor near the screen edge
        float minCorner = Math.min(radius, arrowHalfWidth / 3);
        float min = left + minCorner + arrowHalfWidth, max = right - minCorner - arrowHalfWidth;
        if (min > max) {
            path.addRoundRect(left, top, right, bottom, radius, radius, Path.Direction.CW);
            return;
        }
        float x = Math.max(min, Math.min(b.left + arrowX, max));
        float nearLeft = Math.min(radius, x - arrowHalfWidth - left);
        float nearRight = Math.min(radius, right - x - arrowHalfWidth);
        // top-left, top-right, bottom-right, bottom-left
        float tl = arrowOnTop ? nearLeft : radius, tr = arrowOnTop ? nearRight : radius;
        float br = arrowOnTop ? radius : nearRight, bl = arrowOnTop ? radius : nearLeft;
        path.addRoundRect(left, top, right, bottom, new float[]{tl, tl, tr, tr, br, br, bl, bl},
                Path.Direction.CW);
        arrowTipX = x - b.left;
        float base = arrowOnTop ? top : bottom;
        float tip = arrowOnTop ? b.top + inset : b.bottom - inset;
        Path arrow = new Path();
        // the base goes a pixel into the card so the union leaves no seam
        float into = arrowOnTop ? 1 : -1;
        arrow.moveTo(x - arrowHalfWidth, base + into);
        arrow.lineTo(x - arrowHalfWidth, base);
        arrow.lineTo(x, tip);
        arrow.lineTo(x + arrowHalfWidth, base);
        arrow.lineTo(x + arrowHalfWidth, base + into);
        arrow.close();
        path.op(arrow, Path.Op.UNION);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        canvas.drawPath(path, fill);
        canvas.drawPath(path, stroke);
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        // for the popup's elevation shadow
        outline.setPath(path);
    }

    @Override
    public void setAlpha(int alpha) {
        fill.setAlpha(alpha);
        stroke.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fill.setColorFilter(colorFilter);
        stroke.setColorFilter(colorFilter);
        invalidateSelf();
    }

    // deprecated, but still abstract in Drawable
    @SuppressWarnings("deprecation")
    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

}
