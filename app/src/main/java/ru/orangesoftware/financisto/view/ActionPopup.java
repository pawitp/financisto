package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.GridLayout;
import android.widget.PopupWindow;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.annotation.VisibleForTesting;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.databinding.ActionPopupBinding;
import ru.orangesoftware.financisto.databinding.ActionPopupItemBinding;

/**
 * A popup of actions that opens at the view it is for, as a grid of icons over labels, three to a
 * row, in the order they were added. These are the positions of the old quick-action popup, so the
 * actions stay where people expect them, and an arrow on the popup's edge points at the view, as in
 * the old popup. The listener gets the position in the order the actions were added.
 */
public class ActionPopup {

    public interface OnActionClickListener {
        void onActionClicked(int position);
    }

    private static final int COLUMNS = 3;
    private static final int CELL_WIDTH_DP = 120;
    private static final int SCREEN_MARGIN_DP = 8;
    private static final int ARROW_WIDTH_DP = 24;
    private static final int ARROW_HEIGHT_DP = 12;
    private static final int ICON_DP = 28;
    /** Above this font scale the cells take the whole screen width, so fewer words break. */
    private static final float WIDE_FONT_SCALE = 1.3f;

    private static final class Action {
        final int iconId, titleId;

        Action(int iconId, int titleId) {
            this.iconId = iconId;
            this.titleId = titleId;
        }
    }

    private final Context context;
    private final List<Action> actions = new ArrayList<>();
    private OnActionClickListener listener;
    private PopupWindow popup;

    public ActionPopup(Context context) {
        this.context = context;
    }

    public ActionPopup add(@DrawableRes int iconId, @StringRes int titleId) {
        actions.add(new Action(iconId, titleId));
        return this;
    }

    public ActionPopup setOnActionClickListener(OnActionClickListener listener) {
        this.listener = listener;
        return this;
    }

    public int size() {
        return actions.size();
    }

    /** Opens the popup at {@code anchor}, usually the list row or button that was pressed. */
    public void show(View anchor) {
        if (popup != null && popup.isShowing()) {
            // a second tap while the popup is open
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(context);
        ActionPopupBinding content = ActionPopupBinding.inflate(inflater);
        int columns = Math.max(1, Math.min(COLUMNS, actions.size()));
        float density = context.getResources().getDisplayMetrics().density;
        float fontScale = context.getResources().getConfiguration().fontScale;
        int margin = Math.round(SCREEN_MARGIN_DP * density);
        Rect frame = visibleFrame(anchor);
        int width = fontScale > WIDE_FONT_SCALE
                ? frame.width() - 2 * margin
                : Math.min(frame.width() - 2 * margin, Math.round(CELL_WIDTH_DP * density) * columns);

        ArrowPopupBackground background = new ArrowPopupBackground(
                context.getColor(R.color.ui_popup),
                // the outline keeps the edge visible where the shadow is faint, e.g. light grey on white
                context.getColor(R.color.ui_popup_stroke), density,
                16 * density, ARROW_WIDTH_DP * density, ARROW_HEIGHT_DP * density);
        int arrowHeight = Math.round(background.getArrowHeight());
        View root = content.getRoot();
        // room for the arrow on either side: the window can move to the other side of the anchor
        root.setPadding(0, arrowHeight, 0, arrowHeight);
        root.setAccessibilityPaneTitle(context.getString(R.string.actions));

        PopupWindow p = new PopupWindow(root, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup = p;
        // the icons grow with the font, but less, so the labels still lead
        int iconSize = Math.round(ICON_DP * density * Math.max(1f, Math.min(fontScale, 1.5f)));
        addGrid(p, inflater, content.actions, columns, iconSize);
        p.setBackgroundDrawable(background);
        p.setElevation(8 * density);
        p.setOutsideTouchable(true);

        Layout layout = measure(root, content.actions, columns, width);
        Placement place = place(anchor, frame, layout, width, margin, arrowHeight);
        apply(place, layout, root, background);
        p.setHeight(place.height);
        p.showAsDropDown(anchor, place.xOffset, place.yOffset);

        // the row stays marked while its popup is open, as the arrow alone is easy to miss
        Drawable highlight = new ColorDrawable(MaterialColors.getColor(anchor,
                androidx.appcompat.R.attr.colorControlHighlight));
        highlight.setBounds(0, 0, anchor.getWidth(), anchor.getHeight());
        anchor.getOverlay().add(highlight);

        // close with the screen it belongs to instead of leaking the window or pointing at the wrong
        // place: when the row goes away, or when the window changes width, e.g. on rotation in the
        // activities that handle orientation changes themselves. When only the height changes, e.g.
        // the keyboard opens or closes, the popup is placed again for the room there is now.
        View.OnAttachStateChangeListener detach = new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                p.dismiss();
            }
        };
        Rect lastFrame = new Rect(frame);
        ViewTreeObserver.OnGlobalLayoutListener relayout = () -> {
            if (!p.isShowing()) {
                return;
            }
            Rect now = visibleFrame(anchor);
            if (now.equals(lastFrame)) {
                return;
            }
            if (now.width() != lastFrame.width()) {
                p.dismiss();
                return;
            }
            lastFrame.set(now);
            Placement again = place(anchor, now, layout, width, margin, arrowHeight);
            apply(again, layout, root, background);
            p.update(anchor, again.xOffset, again.yOffset, width, again.height);
        };
        ViewTreeObserver observer = anchor.getViewTreeObserver();
        anchor.addOnAttachStateChangeListener(detach);
        observer.addOnGlobalLayoutListener(relayout);
        p.setOnDismissListener(() -> {
            anchor.removeOnAttachStateChangeListener(detach);
            (observer.isAlive() ? observer : anchor.getViewTreeObserver()).removeOnGlobalLayoutListener(relayout);
            anchor.getOverlay().remove(highlight);
            // don't keep the closed window, and with it the screen's views, until the next show
            if (popup == p) {
                popup = null;
            }
        });
    }

    /** The part of the screen the popup may use; a test can stand in a frame of its own. */
    @VisibleForTesting
    Rect visibleFrame(View anchor) {
        Rect frame = new Rect();
        anchor.getWindowVisibleDisplayFrame(frame);
        return frame;
    }

    /** The popup's full height and the top and bottom of each grid row, from the top of the popup. */
    static final class Layout {
        final int wanted;
        final int[] rowTops, rowBottoms;

        Layout(int wanted, int[] rowTops, int[] rowBottoms) {
            this.wanted = wanted;
            this.rowTops = rowTops;
            this.rowBottoms = rowBottoms;
        }
    }

    private static Layout measure(View root, GridLayout grid, int columns, int width) {
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int wanted = root.getMeasuredHeight();
        root.layout(0, 0, width, wanted);
        int rows = (grid.getChildCount() + columns - 1) / columns;
        int[] tops = new int[rows], bottoms = new int[rows];
        for (int r = 0; r < rows; r++) {
            View first = grid.getChildAt(r * columns);
            tops[r] = grid.getTop() + first.getTop();
            bottoms[r] = grid.getTop() + first.getBottom();
        }
        return new Layout(wanted, tops, bottoms);
    }

    /** Where the popup goes and how tall it is. */
    static final class Placement {
        final boolean below, overlap;
        final int height, xOffset, yOffset;
        final float arrowX;

        Placement(boolean below, boolean overlap, int height, int xOffset, int yOffset, float arrowX) {
            this.below = below;
            this.overlap = overlap;
            this.height = height;
            this.xOffset = xOffset;
            this.yOffset = yOffset;
            this.arrowX = arrowX;
        }
    }

    private static Placement place(View anchor, Rect frame, Layout layout, int width, int margin, int arrowHeight) {
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int spaceBelow = frame.bottom - margin - (location[1] + anchor.getHeight());
        int spaceAbove = location[1] - (frame.top + margin);
        int[] side = chooseSide(layout, spaceBelow, spaceAbove, frame.height() - 2 * margin, arrowHeight);
        boolean below = side[0] == 1, overlap = side[1] == 1;
        int height = side[2];
        // centered on the anchor, but kept on screen
        int x = location[0] + (anchor.getWidth() - width) / 2;
        x = Math.max(frame.left + margin, Math.min(x, frame.right - margin - width));
        int yOffset = below || overlap ? 0 : -(anchor.getHeight() + height);
        return new Placement(below, overlap, height, x - location[0], yOffset,
                location[0] + anchor.getWidth() / 2f - x);
    }

    /**
     * Below the anchor if the popup fits there, else on the side with more room, capped to that room
     * so the popup doesn't cover its row, e.g. in landscape or at a large font size. A capped grid
     * scrolls, and is cut in the middle of a row so the cut row shows there is more. With less room
     * than a row and a half on both sides, e.g. a row as tall as the window, the popup may cover it.
     *
     * @return {below ? 1 : 0, overlap ? 1 : 0, height}
     */
    @VisibleForTesting
    static int[] chooseSide(Layout layout, int spaceBelow, int spaceAbove, int maxHeight, int arrowHeight) {
        int wanted = layout.wanted;
        boolean below = wanted <= spaceBelow || spaceBelow >= spaceAbove;
        int space = below ? spaceBelow : spaceAbove;
        if (wanted <= space) {
            return new int[]{below ? 1 : 0, 0, wanted};
        }
        int[] tops = layout.rowTops, bottoms = layout.rowBottoms;
        int minimum = wanted;
        if (tops.length > 1) {
            minimum = Math.min(wanted, bottoms[0] + (bottoms[1] - tops[1]) / 2 + arrowHeight);
        }
        if (space < minimum) {
            return new int[]{below ? 1 : 0, 1, peek(layout, Math.min(wanted, maxHeight), arrowHeight)};
        }
        return new int[]{below ? 1 : 0, 0, peek(layout, space, arrowHeight)};
    }

    /** A height of at most {@code limit} that cuts a row in the middle rather than between rows. */
    private static int peek(Layout layout, int limit, int arrowHeight) {
        if (limit >= layout.wanted) {
            return layout.wanted;
        }
        // the grid shows down to the arrow strip at the bottom
        int cut = limit - arrowHeight;
        int[] tops = layout.rowTops, bottoms = layout.rowBottoms;
        for (int r = 0; r < tops.length; r++) {
            if (cut > bottoms[r]) {
                continue;
            }
            float shown = (cut - tops[r]) / (float) Math.max(1, bottoms[r] - tops[r]);
            if (shown > 0.7f) {
                // the row looks complete and the grid finished: cut it in half instead
                return (tops[r] + bottoms[r]) / 2 + arrowHeight;
            }
            if (shown >= 0.3f || r == 0) {
                return cut + arrowHeight;
            }
            // too little of this row shows to tell there is more: cut the row before in half
            return (tops[r - 1] + bottoms[r - 1]) / 2 + arrowHeight;
        }
        return limit;
    }

    private static void apply(Placement place, Layout layout, View root, ArrowPopupBackground background) {
        // the arrow would point at a row the popup covers
        background.setArrowShown(!place.overlap);
        background.setArrowX(place.arrowX);
        // a capped grid keeps its scrollbar in view
        root.setScrollbarFadingEnabled(place.height >= layout.wanted);
    }

    private void addGrid(PopupWindow p, LayoutInflater inflater, GridLayout grid, int columns, int iconSize) {
        grid.setColumnCount(columns);
        for (int i = 0; i < actions.size(); i++) {
            Action action = actions.get(i);
            ActionPopupItemBinding item = ActionPopupItemBinding.inflate(inflater, grid, false);
            item.icon.setImageResource(action.iconId);
            item.icon.getLayoutParams().width = iconSize;
            item.icon.getLayoutParams().height = iconSize;
            item.label.setText(action.titleId);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / columns), GridLayout.spec(i % columns, GridLayout.FILL, 1f));
            lp.width = 0;
            item.getRoot().setLayoutParams(lp);
            int position = i;
            item.getRoot().setOnClickListener(v -> {
                p.dismiss();
                if (listener != null) {
                    listener.onActionClicked(position);
                }
            });
            grid.addView(item.getRoot());
        }
    }

    /** The popup on screen, or null once it is closed; for tests. */
    public PopupWindow getPopup() {
        return popup;
    }

}
