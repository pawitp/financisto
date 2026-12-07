package ru.orangesoftware.financisto.view;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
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
    /** Space between the grid and the card's edge, which keeps the scrollbar off the corners. */
    private static final int INNER_PADDING_DP = 8;
    /** A cut row shows its icons and this much below them, above the label. */
    private static final int ICON_CUT_GAP_DP = 4;
    /** How long a popup waits for the keyboard to close if the window doesn't resize for it. */
    static final int KEYBOARD_WAIT_MS = 500;
    /** How many such waits, at most, while the keyboard still says it is open. */
    static final int KEYBOARD_WAITS = 2;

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
    private AfterKeyboard pending;
    /** The mark on the anchor while the popup is open or about to open; for tests. */
    @VisibleForTesting
    Drawable highlight;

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
        if (popup != null && popup.isShowing() || pending != null) {
            // a second tap while the popup is open, or about to open
            return;
        }
        // the row is marked from the tap, also while the popup waits for the keyboard, and while
        // the popup is open, as the arrow alone is easy to miss
        Drawable mark = new ColorDrawable(MaterialColors.getColor(anchor,
                androidx.appcompat.R.attr.colorControlHighlight));
        mark.setBounds(0, 0, anchor.getWidth(), anchor.getHeight());
        anchor.getOverlay().add(mark);
        highlight = mark;
        if (!keyboardShown(anchor)) {
            open(anchor, mark);
            return;
        }
        // the window grows when the keyboard closes, which would move a popup that is already open:
        // close the keyboard first and open the popup in the room there is then
        InputMethodManager imm = context.getSystemService(InputMethodManager.class);
        if (imm != null) {
            imm.hideSoftInputFromWindow(anchor.getWindowToken(), 0);
        }
        pending = new AfterKeyboard(anchor, mark);
    }

    /**
     * Opens the popup once the keyboard has closed. A window that doesn't resize for the keyboard,
     * e.g. under a floating one, gets a short wait instead, and a second one if the keyboard is still
     * closing. The popup doesn't open if the row goes away, the window loses focus, or the keyboard
     * is open again by then.
     */
    private final class AfterKeyboard implements Runnable, ViewTreeObserver.OnGlobalLayoutListener,
            View.OnAttachStateChangeListener {
        private final View anchor;
        private final Drawable mark;
        private final ViewTreeObserver observer;
        private final Rect frameWithKeyboard;
        private boolean closed;
        private int waits;

        AfterKeyboard(View anchor, Drawable mark) {
            this.anchor = anchor;
            this.mark = mark;
            frameWithKeyboard = visibleFrame(anchor);
            observer = anchor.getViewTreeObserver();
            observer.addOnGlobalLayoutListener(this);
            anchor.addOnAttachStateChangeListener(this);
            anchor.postDelayed(this, KEYBOARD_WAIT_MS);
        }

        @Override
        public void onGlobalLayout() {
            boolean shown = keyboardShown(anchor);
            if (!shown && !visibleFrame(anchor).equals(frameWithKeyboard)) {
                finish(true);
            } else if (!shown) {
                closed = true;
            } else if (closed) {
                // open again, e.g. the field was tapped: the popup would close it once more
                finish(false);
            }
        }

        @Override
        public void run() {
            boolean shown = keyboardShown(anchor);
            if (shown && ++waits < KEYBOARD_WAITS) {
                anchor.postDelayed(this, KEYBOARD_WAIT_MS);
                return;
            }
            // still open, e.g. the field was tapped again before a layout saw the keyboard close:
            // a popup over the field would take its focus, so the row waits for another tap
            finish(!shown);
        }

        @Override
        public void onViewAttachedToWindow(View v) {
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            finish(false);
        }

        private void finish(boolean open) {
            if (pending != this) {
                return;
            }
            pending = null;
            (observer.isAlive() ? observer : anchor.getViewTreeObserver()).removeOnGlobalLayoutListener(this);
            anchor.removeOnAttachStateChangeListener(this);
            anchor.removeCallbacks(this);
            if (open && anchor.isAttachedToWindow() && anchor.hasWindowFocus()) {
                open(anchor, mark);
            } else {
                anchor.getOverlay().remove(mark);
            }
        }
    }

    private void open(View anchor, Drawable mark) {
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
        // room for the arrow on either side, as the window can move to the other side of the anchor,
        // and a margin inside the card, which also keeps the scrollbar of a capped grid inside it
        int inner = Math.round(INNER_PADDING_DP * density);
        root.setPadding(inner / 2, arrowHeight + inner, inner / 2, arrowHeight + inner);
        root.setAccessibilityPaneTitle(context.getString(R.string.actions));

        PopupWindow p = new PopupWindow(root, width, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup = p;
        // the icons grow with the font, but less, so the labels still lead
        int iconSize = Math.round(ICON_DP * density * Math.max(1f, Math.min(fontScale, 1.5f)));
        addGrid(p, inflater, content.actions, columns, iconSize);
        p.setBackgroundDrawable(background);
        p.setElevation(8 * density);
        p.setOutsideTouchable(true);

        Layout layout = measure(root, content.actions, columns, width,
                Math.round(ICON_CUT_GAP_DP * density));
        Placement place = place(anchor, frame, layout, width, margin);
        apply(place, layout, root, background);
        p.setHeight(place.height);
        p.showAsDropDown(anchor, place.xOffset, place.yOffset);

        // close with the screen it belongs to instead of leaking the window or pointing at the wrong
        // place: when the row goes away, or when the window changes width, e.g. on rotation in the
        // activities that handle orientation changes themselves. When only the height changes, e.g.
        // the keyboard opens or closes, or the anchor moves, e.g. the list above it changed, the popup
        // is placed again for the room there is now.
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
        int[] lastAnchorY = {anchorY(anchor)};
        ViewTreeObserver.OnGlobalLayoutListener relayout = () -> {
            if (!p.isShowing()) {
                return;
            }
            Rect now = visibleFrame(anchor);
            int y = anchorY(anchor);
            if (now.equals(lastFrame) && y == lastAnchorY[0]) {
                return;
            }
            if (now.width() != lastFrame.width()) {
                p.dismiss();
                return;
            }
            lastFrame.set(now);
            lastAnchorY[0] = y;
            Placement again = place(anchor, now, layout, width, margin);
            apply(again, layout, root, background);
            p.update(anchor, again.xOffset, again.yOffset, width, again.height);
        };
        ViewTreeObserver observer = anchor.getViewTreeObserver();
        anchor.addOnAttachStateChangeListener(detach);
        observer.addOnGlobalLayoutListener(relayout);
        p.setOnDismissListener(() -> {
            anchor.removeOnAttachStateChangeListener(detach);
            (observer.isAlive() ? observer : anchor.getViewTreeObserver()).removeOnGlobalLayoutListener(relayout);
            anchor.getOverlay().remove(mark);
            // don't keep the closed window, and with it the screen's views, until the next show
            if (popup == p) {
                popup = null;
            }
        });
    }

    private static int anchorY(View anchor) {
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        return location[1];
    }

    /** Whether the keyboard is open; a test can stand in an answer of its own. */
    @VisibleForTesting
    boolean keyboardShown(View anchor) {
        WindowInsets insets = anchor.getRootWindowInsets();
        return insets != null && insets.isVisible(WindowInsets.Type.ime());
    }

    /** The part of the screen the popup may use; a test can stand in a frame of its own. */
    @VisibleForTesting
    Rect visibleFrame(View anchor) {
        Rect frame = new Rect();
        anchor.getWindowVisibleDisplayFrame(frame);
        return frame;
    }

    /**
     * The popup's full height, the room below the grid (the arrow strip and the card's margin), and
     * for each grid row its bottom and where to cut it below the icons, and the bottom of
     * the last labels, all from the top of the popup.
     */
    static final class Layout {
        final int wanted, bottomInset, lastLabelBottom;
        final int[] rowBottoms, iconCuts;

        Layout(int wanted, int bottomInset, int[] rowBottoms, int[] iconCuts, int lastLabelBottom) {
            this.wanted = wanted;
            this.bottomInset = bottomInset;
            this.rowBottoms = rowBottoms;
            this.iconCuts = iconCuts;
            this.lastLabelBottom = lastLabelBottom;
        }

        /** Whether a popup this tall shows every label in full. */
        boolean showsAll(int height) {
            return height - bottomInset >= lastLabelBottom;
        }
    }

    private static Layout measure(View root, GridLayout grid, int columns, int width, int gap) {
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int wanted = root.getMeasuredHeight();
        root.layout(0, 0, width, wanted);
        int rows = (grid.getChildCount() + columns - 1) / columns;
        int[] bottoms = new int[rows], icons = new int[rows];
        int lastLabel = 0;
        for (int r = 0; r < rows; r++) {
            for (int i = r * columns; i < Math.min(grid.getChildCount(), (r + 1) * columns); i++) {
                View cell = grid.getChildAt(i);
                View icon = cell.findViewById(R.id.icon);
                bottoms[r] = Math.max(bottoms[r], grid.getTop() + cell.getBottom());
                icons[r] = Math.max(icons[r], grid.getTop() + cell.getTop() + icon.getBottom() + gap);
                if (r == rows - 1) {
                    View label = cell.findViewById(R.id.label);
                    lastLabel = Math.max(lastLabel, grid.getTop() + cell.getTop() + label.getBottom());
                }
            }
            icons[r] = Math.min(icons[r], bottoms[r]);
        }
        return new Layout(wanted, root.getPaddingBottom(), bottoms, icons, lastLabel);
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

    private static Placement place(View anchor, Rect frame, Layout layout, int width, int margin) {
        int[] location = new int[2];
        anchor.getLocationOnScreen(location);
        int spaceBelow = frame.bottom - margin - (location[1] + anchor.getHeight());
        int spaceAbove = location[1] - (frame.top + margin);
        int[] side = chooseSide(layout, spaceBelow, spaceAbove, frame.height() - 2 * margin);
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
     * scrolls, and is cut below the icons of a row, so the icons show there is more and no label is
     * sliced. With room on neither side for the first row and the icons of the second, e.g. a row as
     * tall as the window, the popup may cover the row.
     *
     * @return {below ? 1 : 0, overlap ? 1 : 0, height}
     */
    @VisibleForTesting
    static int[] chooseSide(Layout layout, int spaceBelow, int spaceAbove, int maxHeight) {
        int wanted = layout.wanted;
        boolean below = wanted <= spaceBelow || spaceBelow >= spaceAbove;
        int space = below ? spaceBelow : spaceAbove;
        if (wanted <= space) {
            return new int[]{below ? 1 : 0, 0, wanted};
        }
        int minimum = wanted;
        if (layout.iconCuts.length > 1) {
            minimum = Math.min(wanted, layout.iconCuts[1] + layout.bottomInset);
        }
        if (space < minimum) {
            return new int[]{below ? 1 : 0, 1, peek(layout, Math.min(wanted, maxHeight))};
        }
        return new int[]{below ? 1 : 0, 0, peek(layout, space)};
    }

    /** A height of at most {@code limit} that cuts a row below its icons rather than between rows. */
    private static int peek(Layout layout, int limit) {
        if (limit >= layout.wanted) {
            return layout.wanted;
        }
        // the grid shows down to the room below it
        int cut = limit - layout.bottomInset;
        if (cut >= layout.lastLabelBottom) {
            // only the space below the last labels is cut
            return limit;
        }
        int[] bottoms = layout.rowBottoms, icons = layout.iconCuts;
        for (int r = 0; r < bottoms.length; r++) {
            if (cut >= bottoms[r]) {
                continue;
            }
            if (cut >= icons[r]) {
                return icons[r] + layout.bottomInset;
            }
            if (r == 0) {
                // not even the first icons fit: show what there is room for
                return limit;
            }
            if (r == 1) {
                // the first row fits with its labels: better than its icons alone
                return bottoms[0] + layout.bottomInset;
            }
            // the icons of this row would be sliced: show those of the row before instead
            return icons[r - 1] + layout.bottomInset;
        }
        return limit;
    }

    private static void apply(Placement place, Layout layout, View root, ArrowPopupBackground background) {
        // the arrow would point at a row the popup covers
        background.setArrowShown(!place.overlap);
        background.setArrowX(place.arrowX);
        // a capped grid keeps its scrollbar in view
        root.setScrollbarFadingEnabled(layout.showsAll(place.height));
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
