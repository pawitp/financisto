package ru.orangesoftware.financisto.icons;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ImageSpan;
import android.util.LongSparseArray;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.db.MyEntityManager;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Project;
import ru.orangesoftware.financisto.utils.Utils;

/** Stored as stable text keys. A null choice follows the entity default or category parent. */
public record EntityIcon(Symbol symbol, IconColor color) {
    public static final EntityIcon DEFAULT_CATEGORY = new EntityIcon(Symbol.LABEL, IconColor.SLATE);
    public static final EntityIcon DEFAULT_PROJECT = new EntityIcon(Symbol.WORK, IconColor.INDIGO);

    private static final Map<String, Symbol> SYMBOLS = new HashMap<>();
    private static final Map<String, IconColor> COLORS = new HashMap<>();

    static {
        for (Symbol symbol : Symbol.values()) SYMBOLS.put(symbol.key, symbol);
        for (IconColor color : IconColor.values()) COLORS.put(color.key, color);
    }

    public String key() {
        return symbol.key + ":" + color.key;
    }

    public static EntityIcon resolve(String key, EntityIcon fallback) {
        if (key == null) return fallback;
        int colon = key.indexOf(':');
        if (colon < 0) return fallback;
        Symbol symbol = SYMBOLS.get(key.substring(0, colon));
        IconColor color = COLORS.get(key.substring(colon + 1));
        return symbol == null || color == null ? fallback : new EntityIcon(symbol, color);
    }

    public static EntityIcon project(Project project) {
        return project == null || project.id <= 0 ? null : resolve(project.iconStyle, DEFAULT_PROJECT);
    }

    public static EntityIcon account(Account account) {
        return resolve(account.iconStyle, accountDefault(account.type));
    }

    public static EntityIcon accountDefault(String type) {
        return switch (type == null ? "" : type) {
            case "CASH" -> new EntityIcon(Symbol.WALLET, IconColor.GOLD);
            case "BANK" -> new EntityIcon(Symbol.ACCOUNT_BALANCE, IconColor.MINT);
            case "CREDIT_CARD" -> new EntityIcon(Symbol.CREDIT_CARD, IconColor.BLUE);
            case "DEBIT_CARD" -> new EntityIcon(Symbol.CREDIT_CARD, IconColor.VIOLET);
            case "ELECTRONIC" -> new EntityIcon(Symbol.CONTACTLESS, IconColor.TEAL);
            case "ASSET" -> new EntityIcon(Symbol.SHOW_CHART, IconColor.AQUA);
            case "LIABILITY" -> new EntityIcon(Symbol.RECEIPT_LONG, IconColor.ROSE);
            default -> new EntityIcon(Symbol.ACCOUNT_BALANCE_WALLET, IconColor.SLATE);
        };
    }

    /** For nodes in a fully linked CategoryTree. */
    public static EntityIcon category(Category category) {
        if (category == null || category.id <= 0) return null;
        EntityIcon own = resolve(category.iconStyle, null);
        if (own != null) return own;
        return category.getParentId() > 0 ? category(category.parent) : DEFAULT_CATEGORY;
    }

    /** Resolve ancestry in one ordered read, including parents omitted from filtered lists. */
    public static LongSparseArray<EntityIcon> categories(MyEntityManager db) {
        LongSparseArray<EntityIcon> icons = new LongSparseArray<>();
        loadCategories(db, icons);
        return icons;
    }

    public static void loadCategories(MyEntityManager db, LongSparseArray<EntityIcon> icons) {
        icons.clear();
        record Ancestor(int right, EntityIcon icon) {}
        ArrayDeque<Ancestor> parents = new ArrayDeque<>();
        try (Cursor c = db.db().rawQuery(
                "SELECT _id, icon_style, [left], [right] FROM category WHERE _id > 0 ORDER BY [left]", null)) {
            while (c.moveToNext()) {
                while (!parents.isEmpty() && c.getInt(2) > parents.peek().right()) parents.pop();
                EntityIcon fallback = parents.isEmpty() ? DEFAULT_CATEGORY : parents.peek().icon();
                EntityIcon icon = resolve(c.getString(1), fallback);
                icons.put(c.getLong(0), icon);
                parents.push(new Ancestor(c.getInt(3), icon));
            }
        }
    }

    public Drawable drawable(Context context) {
        Drawable drawable = context.getDrawable(symbol.drawable).mutate();
        symbol.tint(drawable, context.getColor(color.color));
        return drawable;
    }

    public static void bind(TextView view, EntityIcon icon) {
        Drawable[] current = view.getCompoundDrawablesRelative();
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(
                icon == null ? null : icon.drawable(view.getContext()), current[1], current[2], current[3]);
        view.setCompoundDrawablePadding(dp(view.getContext(), 8));
    }

    public static void bindTransfer(TextView view, EntityIcon from, String fromTitle, EntityIcon to, String toTitle) {
        bind(view, from);
        view.setText(TextUtils.concat(fromTitle, Utils.TRANSFER_DELIMITER, label(view.getContext(), to, toTitle)));
    }

    /** Inline icons leave the row's radio button or checkbox intact. */
    public static CharSequence label(Context context, EntityIcon icon, CharSequence title) {
        if (icon == null) return title;
        SpannableStringBuilder text = new SpannableStringBuilder("\uFFFC\u2002");
        ImageSpan span = new ImageSpan(icon.inlineDrawable(context), ImageSpan.ALIGN_CENTER) {
            @Override
            public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
                // ALIGN_CENTER affects drawing only. ImageSpan normally reserves all its
                // height above the baseline, pushing the label down as the icon grows.
                if (fm != null) {
                    paint.getFontMetricsInt(fm);
                    int extra = getDrawable().getBounds().height() - (fm.descent - fm.ascent);
                    if (extra > 0) {
                        fm.ascent -= extra / 2;
                        fm.descent += extra - extra / 2;
                        fm.top = Math.min(fm.top, fm.ascent);
                        fm.bottom = Math.max(fm.bottom, fm.descent);
                    }
                }
                return getDrawable().getBounds().width();
            }
        };
        span.setContentDescription("");
        text.setSpan(span, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text.append(title);
    }

    private Drawable inlineDrawable(Context context) {
        Drawable drawable = drawable(context);
        drawable.setBounds(0, 0, drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight());
        return drawable;
    }

    Drawable largeDrawable(Context context) {
        Drawable drawable = drawable(context);
        int size = context.getResources().getDimensionPixelSize(R.dimen.entity_icon_large);
        drawable.setBounds(0, 0, size, size);
        return drawable;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
