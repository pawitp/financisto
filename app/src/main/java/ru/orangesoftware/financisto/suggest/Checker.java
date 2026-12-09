package ru.orangesoftware.financisto.suggest;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.model.Account;
import ru.orangesoftware.financisto.model.Category;
import ru.orangesoftware.financisto.model.Currency;
import ru.orangesoftware.financisto.model.Payee;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.suggest.Suggestion.Change;
import ru.orangesoftware.financisto.suggest.Suggestion.Expect;
import ru.orangesoftware.financisto.suggest.Suggestion.Fields;
import ru.orangesoftware.financisto.suggest.Suggestion.Op;
import ru.orangesoftware.financisto.suggest.Suggestion.Ref;

/**
 * Checks suggested changes against the database and works out what each would write. A check
 * reads the transaction afresh, so checking again just before writing catches a transaction
 * that changed meanwhile. One checker caches accounts, categories and payees: make a new one
 * for each review or apply.
 */
public final class Checker {

    // Why a change cannot be applied: the codes of docs/suggestions.md.
    public static final String CHANGED = "changed";
    public static final String MISSING = "missing";
    public static final String ACCOUNT = "account";
    public static final String CATEGORY = "category";
    public static final String CURRENCY = "currency";
    public static final String SPLIT = "split";
    public static final String TEMPLATE = "template";
    public static final String INVALID = "invalid";

    /** What a change would do, or why it cannot be applied. */
    public static final class Plan {
        public final Change change;
        /** A reason code, or null when the change can be applied. */
        public final String invalid;
        /** For a malformed change, what is wrong with it. */
        public final String detail;
        /** The transaction as it is, for edits and deletions. */
        public final Transaction before;
        /** The transaction as it would be, for additions and edits; for an edit refused as changed, only to show. */
        public final Transaction after;
        /** A payee to create when applying (after.payeeId is then 0), or null. */
        public final String newPayee;

        private Plan(Change change, String invalid, String detail, Transaction before, Transaction after, String newPayee) {
            this.change = change;
            this.invalid = invalid;
            this.detail = detail;
            this.before = before;
            this.after = after;
            this.newPayee = newPayee;
        }

        public boolean ok() {
            return invalid == null;
        }
    }

    private final DatabaseAdapter db;
    private final Map<Long, Account> accounts = new HashMap<>();
    private final Map<Long, Category> categories = new HashMap<>();
    private Map<Long, Payee> payeesById;
    private Map<String, Payee> payeesByName;
    private Map<String, Currency> currencies;

    public Checker(DatabaseAdapter db) {
        this.db = db;
    }

    /**
     * A change already applied, to show as it was saved: before is the transaction as it was (null
     * when no longer known), saved the transaction as it is now (null for a deletion, or if gone).
     */
    public static Plan applied(Change c, Transaction before, Transaction saved) {
        return new Plan(c, null, null, before, saved, null);
    }

    /** Whether a transaction has the same values as before, in every field a suggestion or the form can change. */
    public static boolean unchanged(Transaction before, Transaction now) {
        return now.id == before.id && now.fromAccountId == before.fromAccountId && now.toAccountId == before.toAccountId
                && now.fromAmount == before.fromAmount && now.toAmount == before.toAmount
                && now.dateTime == before.dateTime && now.categoryId == before.categoryId
                && now.payeeId == before.payeeId && now.projectId == before.projectId
                && now.locationId == before.locationId && now.status == before.status
                && now.originalCurrencyId == before.originalCurrencyId && now.originalFromAmount == before.originalFromAmount
                && java.util.Objects.equals(emptyToNull(now.note), emptyToNull(before.note));
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    public Plan check(Change c) {
        if (c.error != null) {
            return invalid(c, INVALID, c.error, null);
        }
        if (c.op == Op.ADD) {
            Transaction after = new Transaction();
            after.toAccountId = 0;
            return build(c, null, after, c.set.toAccount != null, true);
        }
        Transaction before = db.getTransaction(c.transactionId);
        if (before.id <= 0) {
            return invalid(c, MISSING, null, null);
        }
        if (before.isTemplateLike()) {
            return invalid(c, TEMPLATE, null, before);
        }
        if (before.isSplitChild()) {
            return invalid(c, SPLIT, null, before);
        }
        if (!matches(c.expect, before)) {
            // Refused, but an edit still shows what it would have done to the transaction as it is now.
            Plan proposal = c.op == Op.EDIT && !before.isSplitParent() ? build(c, before, before.clone(), before.isTransfer(), false) : null;
            return proposal != null && proposal.ok()
                    ? new Plan(c, CHANGED, null, before, proposal.after, proposal.newPayee)
                    : invalid(c, CHANGED, null, before);
        }
        if (c.op == Op.DELETE) {
            return new Plan(c, null, null, before, null, null);
        }
        if (before.isSplitParent() && !c.set.onlyLabels()) {
            return invalid(c, SPLIT, null, before);
        }
        return build(c, before, before.clone(), before.isTransfer(), false);
    }

    private Plan build(Change c, Transaction before, Transaction t, boolean transfer, boolean isAdd) {
        Fields s = c.set;
        if (s.account != null) {
            Account a = openAccount(s.account);
            if (a == null) {
                return invalid(c, ACCOUNT, null, before);
            }
            t.fromAccountId = a.id;
        }
        if (transfer) {
            if (s.hasCategory || s.original != null) {
                return invalid(c, INVALID, "a transfer has no category or original amount", before);
            }
            if (s.toAccount != null) {
                Account a = openAccount(s.toAccount);
                if (a == null) {
                    return invalid(c, ACCOUNT, null, before);
                }
                t.toAccountId = a.id;
            }
            if (t.fromAccountId == t.toAccountId) {
                return invalid(c, ACCOUNT, null, before);
            }
            if (s.amount != null) {
                t.fromAmount = s.amount;
            }
            if (s.toAmount != null) {
                t.toAmount = s.toAmount;
            } else if (s.amount != null || s.account != null || s.toAccount != null) {
                // The amount arriving follows the amount leaving only when both accounts use one currency.
                if (sameCurrency(t.fromAccountId, t.toAccountId)) {
                    t.toAmount = -t.fromAmount;
                } else if (s.amount != null || isAdd) {
                    return invalid(c, CURRENCY, null, before);
                }
            }
            if (t.fromAmount >= 0 || t.toAmount <= 0) {
                return invalid(c, INVALID, "a transfer's amount must be negative and to_amount positive", before);
            }
        } else {
            if (s.toAccount != null || s.toAmount != null) {
                return invalid(c, INVALID, "to_account and to_amount are only for transfers", before);
            }
            if (s.amount != null) {
                t.fromAmount = s.amount;
            }
            if (t.fromAmount == 0) {
                return invalid(c, INVALID, "the amount is 0", before);
            }
            if (s.hasCategory) {
                if (s.category == null) {
                    t.categoryId = Category.NO_CATEGORY_ID;
                } else {
                    Category category = category(s.category);
                    if (category == null) {
                        return invalid(c, CATEGORY, null, before);
                    }
                    t.categoryId = category.id;
                }
            }
            if (s.original != null) {
                Currency currency = currency(s.original.currency);
                if (currency == null) {
                    return invalid(c, CURRENCY, null, before);
                }
                Account a = account(t.fromAccountId);
                if (a != null && a.currency != null && a.currency.id == currency.id) {
                    t.originalCurrencyId = 0;
                    t.originalFromAmount = 0;
                } else if (Long.signum(s.original.amount) != Long.signum(t.fromAmount)) {
                    return invalid(c, INVALID, "the original amount's sign differs from the amount's", before);
                } else {
                    t.originalCurrencyId = currency.id;
                    t.originalFromAmount = s.original.amount;
                }
            }
        }
        if (s.datetime != null) {
            t.dateTime = s.datetime;
        }
        String newPayee = null;
        if (s.hasPayee) {
            Payee p = s.payee == null ? null : payee(s.payee);
            t.payeeId = p != null ? p.id : 0;
            if (s.payee != null && p == null) {
                newPayee = s.payee;
            }
        }
        if (s.hasNote) {
            t.note = s.note;
        }
        if (s.status != null) {
            t.status = s.status;
        }
        return new Plan(c, null, null, before, t, newPayee);
    }

    private boolean matches(Expect e, Transaction t) {
        if (t.fromAmount != e.amount || t.dateTime != e.datetime || t.fromAccountId != e.account.id) {
            return false;
        }
        Account a = account(t.fromAccountId);
        if (a == null || !e.account.matches(a.title)) {
            return false;
        }
        return !e.hasPayee || Suggestion.sameName(e.payee, payeeTitle(t.payeeId));
    }

    private static Plan invalid(Change c, String reason, String detail, Transaction before) {
        return new Plan(c, reason, detail, before, null, null);
    }

    private Account openAccount(Ref ref) {
        Account a = account(ref.id);
        return a != null && a.isActive && ref.matches(a.title) ? a : null;
    }

    private boolean sameCurrency(long fromAccountId, long toAccountId) {
        Account from = account(fromAccountId);
        Account to = account(toAccountId);
        return from != null && to != null && from.currency != null && to.currency != null
                && from.currency.id == to.currency.id;
    }

    private Category category(Ref ref) {
        if (ref.id <= 0) {
            return null;
        }
        Category category = category(ref.id);
        return category != null && ref.matches(category.title) ? category : null;
    }

    private Currency currency(String name) {
        if (currencies == null) {
            currencies = new HashMap<>();
            for (Currency c : db.getAllCurrenciesList()) {
                currencies.put(key(c.name), c);
            }
        }
        return currencies.get(key(name));
    }

    private Payee payee(String name) {
        loadPayees();
        return payeesByName.get(key(name));
    }

    /** A payee created while applying: later changes in the batch use it rather than make another. */
    void rememberPayee(Payee p) {
        loadPayees();
        payeesById.put(p.id, p);
        payeesByName.putIfAbsent(key(p.title), p);
    }

    private void loadPayees() {
        if (payeesById == null) {
            payeesById = new HashMap<>();
            payeesByName = new HashMap<>();
            for (Payee p : db.getAllPayeeList()) {
                if (p.id > 0) {
                    payeesById.put(p.id, p);
                    payeesByName.putIfAbsent(key(p.title), p);
                }
            }
        }
    }

    private static String key(String name) {
        return name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
    }

    // For showing a plan.

    public Account account(long id) {
        if (id <= 0) {
            return null;
        }
        if (!accounts.containsKey(id)) {
            accounts.put(id, db.getAccount(id));
        }
        return accounts.get(id);
    }

    public Category category(long id) {
        if (!categories.containsKey(id)) {
            categories.put(id, db.getCategory(id));
        }
        return categories.get(id);
    }

    public Currency currencyById(long id) {
        return db.get(Currency.class, id);
    }

    /** The payee's name, or null for none. */
    public String payeeTitle(long id) {
        if (id <= 0) {
            return null;
        }
        loadPayees();
        Payee p = payeesById.get(id);
        return p != null ? p.title : null;
    }
}
