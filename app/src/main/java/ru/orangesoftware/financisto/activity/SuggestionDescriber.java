package ru.orangesoftware.financisto.activity;

import android.content.Context;
import android.text.format.DateFormat;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.datetime.DateUtils;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.model.TransactionStatus;
import ru.orangesoftware.financisto.suggest.Checker;
import ru.orangesoftware.financisto.suggest.Suggestion;
import ru.orangesoftware.financisto.suggest.Suggestion.Change;
import ru.orangesoftware.financisto.suggest.Suggestion.Op;
import ru.orangesoftware.financisto.utils.Utils;

/**
 * The words for a suggested change: its kind, a headline, its amount and date for the list, and
 * a line for each thing it sets for its page (an edit shows the old value struck through). All
 * text from the suggesting app is shown as plain text.
 */
class SuggestionDescriber {

    /**
     * A line on a change's page: an icon and a value, with no label on screen (the label is for
     * TalkBack). When an edit changes it, the old value shows struck through before the new one.
     */
    static final class Field {
        final int icon;
        final String label;
        /** The part that stays, such as the date when only the time changes; "" for none. */
        final String prefix;
        /** The value now, when an edit changes it; otherwise null. */
        final String before;
        final String after;
        /** Shown quieter: the reason the app gives. */
        final boolean quiet;

        Field(int icon, String label, String prefix, String before, String after, boolean quiet) {
            this.icon = icon;
            this.label = label;
            this.prefix = prefix;
            this.before = before;
            this.after = after;
            this.quiet = quiet;
        }

        boolean changed() {
            return before != null;
        }
    }

    private final Context context;
    private final Checker checker;
    private final DateTimeFormatter shortDate;
    private final DateTimeFormatter longDate;
    private final DateTimeFormatter time;

    SuggestionDescriber(Context context, Checker checker) {
        this.context = context;
        this.checker = checker;
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        this.shortDate = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale);
        this.longDate = DateUtils.getLongDateFormat(context);
        this.time = DateUtils.getTimeFormat(context);
    }

    /** The transaction the change shows: as it would be after an addition or edit, as it is for a deletion. */
    static Transaction shown(Checker.Plan plan) {
        if (plan.after != null) {
            return plan.after;
        }
        return plan.before;
    }

    /** When the change happens, for sorting the list; unreadable changes last. */
    static long when(Checker.Plan plan) {
        Transaction t = shown(plan);
        if (t != null) {
            return t.dateTime;
        }
        Change c = plan.change;
        if (c.set != null && c.set.datetime != null) {
            return c.set.datetime;
        }
        if (c.expect != null) {
            return c.expect.datetime;
        }
        return Long.MAX_VALUE;
    }

    static boolean isReconcile(Change c) {
        return c.op == Op.EDIT && c.error == null && c.set.onlyLabels() && !c.set.hasNote && !c.set.hasPayee
                && c.set.status == TransactionStatus.RC;
    }

    int icon(Checker.Plan plan) {
        Change c = plan.change;
        if (c.op == Op.ADD) {
            return isTransfer(plan) ? R.drawable.ic_action_transfer : R.drawable.ic_action_add;
        } else if (c.op == Op.DELETE) {
            return R.drawable.ic_action_trash;
        } else if (isReconcile(c)) {
            return R.drawable.ic_action_double_tick;
        }
        return R.drawable.ic_action_edit;
    }

    String kind(Checker.Plan plan) {
        Change c = plan.change;
        if (c.op == null) {
            return context.getString(R.string.suggestions_unreadable);
        }
        switch (c.op) {
            case ADD:
                return context.getString(isTransfer(plan) ? R.string.suggestions_kind_transfer : R.string.suggestions_kind_add);
            case DELETE:
                return context.getString(R.string.suggestions_kind_delete);
            default:
                return context.getString(isReconcile(c) ? R.string.suggestions_kind_reconcile : R.string.suggestions_kind_edit);
        }
    }

    private static boolean isTransfer(Checker.Plan plan) {
        Transaction t = shown(plan);
        if (t != null) {
            return t.isTransfer();
        }
        return plan.change.set != null && plan.change.set.toAccount != null;
    }

    /** Who or what: the payee, else the category, else the account (or "Transfer"). */
    String headline(Checker.Plan plan) {
        Change c = plan.change;
        if (c.error != null) {
            return context.getString(R.string.suggestions_unreadable);
        }
        Transaction t = shown(plan);
        if (t != null) {
            String payee = plan.after == t && plan.newPayee != null ? plan.newPayee : checker.payeeTitle(t.payeeId);
            if (payee != null) {
                return payee;
            }
            if (t.isTransfer()) {
                return context.getString(R.string.transfer);
            }
            if (t.categoryId > 0) {
                return categoryTitle(t.categoryId);
            }
            return accountTitle(t.fromAccountId);
        }
        if (c.set != null) {
            Suggestion.Fields f = c.set;
            return f.payee != null ? f.payee : f.category != null ? f.category.name
                    : f.toAccount != null ? context.getString(R.string.transfer) : f.account != null ? f.account.name : "";
        }
        return c.expect.payee != null ? c.expect.payee : c.expect.account.name;
    }

    /** The amount in the account's currency, or null when it is not known. */
    String amount(Checker.Plan plan) {
        Transaction t = shown(plan);
        if (t != null) {
            return amount(t.fromAccountId, t.fromAmount);
        }
        Change c = plan.change;
        if (c.set != null && c.set.amount != null) {
            return plain(c.set.amount);
        }
        return c.expect != null ? plain(c.expect.amount) : null;
    }

    /** The signed amount, for its colour; 0 when not known. */
    long amountValue(Checker.Plan plan) {
        Transaction t = shown(plan);
        if (t != null) {
            return t.fromAmount;
        }
        Change c = plan.change;
        if (c.set != null && c.set.amount != null) {
            return c.set.amount;
        }
        return c.expect != null ? c.expect.amount : 0;
    }

    String shortDate(Checker.Plan plan) {
        long when = when(plan);
        return when == Long.MAX_VALUE ? "" : shortDate.format(DateUtils.toZonedDateTime(when));
    }

    /**
     * The amount before an edit that changes it (or moves it to another account), for showing
     * struck through beside the new one; otherwise null.
     */
    String amountBefore(Checker.Plan plan) {
        Transaction before = plan.before, after = plan.after;
        if (plan.change.op != Op.EDIT || before == null || after == null
                || (before.fromAmount == after.fromAmount && before.fromAccountId == after.fromAccountId)) {
            return null;
        }
        return amount(before.fromAccountId, before.fromAmount);
    }

    /** For an edit refused because the transaction changed: what the app saw that is no longer so. */
    String seen(Checker.Plan plan) {
        Change c = plan.change;
        Transaction t = plan.before;
        if (!Checker.CHANGED.equals(plan.invalid) || t == null || c.expect == null) {
            return null;
        }
        List<String> seen = new ArrayList<>();
        if (c.expect.amount != t.fromAmount || c.expect.account.id != t.fromAccountId) {
            seen.add(amount(c.expect.account.id, c.expect.amount));
        }
        if (c.expect.datetime != t.dateTime) {
            seen.add(dateTime(c.expect.datetime));
        }
        if (c.expect.account.id != t.fromAccountId || !c.expect.account.matches(accountTitle(t.fromAccountId))) {
            seen.add(c.expect.account.name);
        }
        if (c.expect.hasPayee && !Suggestion.sameName(c.expect.payee, checker.payeeTitle(t.payeeId))) {
            seen.add(c.expect.payee != null ? c.expect.payee : context.getString(R.string.suggestions_no_payee));
        }
        return seen.isEmpty() ? null : String.join(", ", seen);
    }

    /** The lines of the change's page, the app's reason last. */
    List<Field> fields(Checker.Plan plan) {
        List<Field> fields = new ArrayList<>();
        Change c = plan.change;
        if (c.error != null) {
            addReason(fields, c);
            return fields;
        }
        String headline = headline(plan);
        if (plan.after != null) {
            boolean estimated = c.set != null && c.set.timeEstimated;
            transactionFields(fields, c.op == Op.EDIT ? plan.before : null, plan.after, plan.newPayee, estimated, headline);
        } else if (plan.before != null) {
            transactionFields(fields, null, plan.before, null, false, headline);
        } else if (c.set != null) {
            rawFields(fields, c.set, headline);
        } else if (c.expect != null) {
            if (c.expect.datetime > 0) {
                dateField(fields, null, c.expect.datetime, false);
            }
            line(fields, R.drawable.ic_suggest_account, R.string.account, null, c.expect.account.name);
            if (c.expect.payee != null && !c.expect.payee.equals(headline)) {
                line(fields, R.drawable.ic_suggest_payee, R.string.payee, null, c.expect.payee);
            }
        }
        addReason(fields, c);
        return fields;
    }

    private void addReason(List<Field> fields, Change c) {
        if (c.reason != null) {
            fields.add(new Field(R.drawable.ic_suggest_reason, context.getString(R.string.suggestions_why), "", null, c.reason, true));
        }
    }

    private void transactionFields(List<Field> fields, Transaction before, Transaction after, String newPayee,
                                   boolean estimated, String headline) {
        dateField(fields, before != null ? before.dateTime : null, after.dateTime, estimated);
        if (after.isTransfer()) {
            line(fields, R.drawable.ic_suggest_transfer, R.string.account,
                    before == null ? null : transferAccounts(before), transferAccounts(after));
            boolean received = after.toAmount != -after.fromAmount || !sameCurrency(after.fromAccountId, after.toAccountId)
                    || (before != null && (before.toAmount != after.toAmount || before.toAccountId != after.toAccountId));
            if (received) {
                line(fields, R.drawable.ic_suggest_amount, R.string.amount,
                        before == null ? null : context.getString(R.string.suggestions_received, amount(before.toAccountId, before.toAmount)),
                        context.getString(R.string.suggestions_received, amount(after.toAccountId, after.toAmount)));
            }
        } else {
            line(fields, R.drawable.ic_suggest_account, R.string.account,
                    before == null ? null : accountTitle(before.fromAccountId), accountTitle(after.fromAccountId));
            String category = categoryOrNone(after.categoryId);
            String oldCategory = before == null ? null : categoryOrNone(before.categoryId);
            boolean changed = oldCategory != null && !oldCategory.equals(category);
            if (changed || (after.categoryId != 0 && !category.equals(headline))) {
                line(fields, R.drawable.ic_suggest_category, R.string.category, oldCategory, category);
            }
        }
        if (after.originalCurrencyId > 0 || (before != null && before.originalCurrencyId > 0)) {
            line(fields, R.drawable.ic_suggest_amount, R.string.suggestions_original,
                    before == null ? null : originalAmount(before), originalAmount(after));
        }
        String payee = newPayee != null ? newPayee : checker.payeeTitle(after.payeeId);
        String oldPayee = before == null ? null : checker.payeeTitle(before.payeeId);
        boolean payeeChanged = before != null && !Objects.equals(payee, oldPayee);
        if (payeeChanged || newPayee != null || (payee != null && !payee.equals(headline))) {
            String shown = payee == null ? context.getString(R.string.suggestions_no_payee)
                    : newPayee != null ? context.getString(R.string.suggestions_new_payee, payee) : payee;
            line(fields, R.drawable.ic_suggest_payee, R.string.payee,
                    before == null ? null : oldPayee != null ? oldPayee : context.getString(R.string.suggestions_no_payee), shown);
        }
        if (notEmpty(after.note) || (before != null && notEmpty(before.note))) {
            line(fields, R.drawable.ic_suggest_note, R.string.note,
                    before == null ? null : noteOrNone(before.note), noteOrNone(after.note));
        }
        if (after.status != TransactionStatus.UR || (before != null && before.status != after.status)) {
            line(fields, R.drawable.ic_suggest_status, R.string.suggestions_status,
                    before == null ? null : context.getString(before.status.titleId), context.getString(after.status.titleId));
        }
    }

    private String transferAccounts(Transaction t) {
        return context.getString(R.string.suggestions_transfer_accounts, accountTitle(t.fromAccountId), accountTitle(t.toAccountId));
    }

    /** The date and time on one line; when an edit changes only the time, the date shows once. */
    private void dateField(List<Field> fields, Long before, long after, boolean estimated) {
        ZonedDateTime to = DateUtils.toZonedDateTime(after);
        String newTime = time.format(to);
        if (estimated) {
            newTime = context.getString(R.string.suggestions_time_estimated, newTime);
        }
        String label = context.getString(R.string.date);
        String newDate = longDate.format(to);
        if (before == null || before == after) {
            fields.add(new Field(R.drawable.ic_suggest_date, label, "", null, dateTime(newDate, newTime), false));
            return;
        }
        ZonedDateTime from = DateUtils.toZonedDateTime(before);
        if (from.toLocalDate().equals(to.toLocalDate())) {
            fields.add(new Field(R.drawable.ic_suggest_date, label, newDate + ", ", time.format(from), newTime, false));
        } else {
            fields.add(new Field(R.drawable.ic_suggest_date, label, "", dateTime(before), dateTime(newDate, newTime), false));
        }
    }

    private String dateTime(long when) {
        ZonedDateTime t = DateUtils.toZonedDateTime(when);
        return dateTime(longDate.format(t), time.format(t));
    }

    private String dateTime(String date, String time) {
        return context.getString(R.string.suggestions_date_time, date, time);
    }

    /** A change that cannot be applied and has no transaction to show: what was sent. */
    private void rawFields(List<Field> fields, Suggestion.Fields f, String headline) {
        if (f.datetime != null) {
            dateField(fields, null, f.datetime, f.timeEstimated);
        }
        if (f.account != null && f.toAccount != null) {
            line(fields, R.drawable.ic_suggest_transfer, R.string.account, null,
                    context.getString(R.string.suggestions_transfer_accounts, f.account.name, f.toAccount.name));
        } else if (f.account != null) {
            line(fields, R.drawable.ic_suggest_account, R.string.account, null, f.account.name);
        }
        if (f.category != null && !f.category.name.equals(headline)) {
            line(fields, R.drawable.ic_suggest_category, R.string.category, null, f.category.name);
        }
        if (f.payee != null && !f.payee.equals(headline)) {
            line(fields, R.drawable.ic_suggest_payee, R.string.payee, null, f.payee);
        }
        if (notEmpty(f.note)) {
            line(fields, R.drawable.ic_suggest_note, R.string.note, null, f.note);
        }
    }

    /** A line; before is shown struck through only when it differs. */
    private void line(List<Field> fields, int icon, int label, String before, String after) {
        boolean changed = before != null && !Objects.equals(before, after);
        fields.add(new Field(icon, context.getString(label), "", changed ? before : null, after, false));
    }

    private boolean sameCurrency(long a, long b) {
        Account x = checker.account(a), y = checker.account(b);
        return x != null && y != null && x.currency != null && y.currency != null && x.currency.id == y.currency.id;
    }

    private String accountTitle(long id) {
        Account a = checker.account(id);
        return a != null ? a.title : "#" + id;
    }

    private String categoryTitle(long id) {
        Category c = checker.category(id);
        return c != null ? c.title : "#" + id;
    }

    private String categoryOrNone(long id) {
        if (id == Category.SPLIT_CATEGORY_ID) {
            return context.getString(R.string.suggestions_field_split);
        }
        return id > 0 ? categoryTitle(id) : context.getString(R.string.no_category);
    }

    private String amount(long accountId, long amount) {
        Account a = checker.account(accountId);
        return Utils.amountToString(a != null && a.currency != null ? a.currency : Currency.EMPTY, amount);
    }

    private String originalAmount(Transaction t) {
        if (t.originalCurrencyId <= 0) {
            return context.getString(R.string.suggestions_no_original);
        }
        Currency c = checker.currencyById(t.originalCurrencyId);
        return context.getString(R.string.suggestions_paid_as, Utils.amountToString(c != null ? c : Currency.EMPTY, Math.abs(t.originalFromAmount)));
    }

    private static String plain(long amount) {
        return BigDecimal.valueOf(amount).movePointLeft(2).toPlainString();
    }

    private String noteOrNone(String s) {
        return notEmpty(s) ? s : context.getString(R.string.suggestions_no_note);
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.isEmpty();
    }
}
