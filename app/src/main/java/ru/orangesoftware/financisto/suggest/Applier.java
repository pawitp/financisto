package ru.orangesoftware.financisto.suggest;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ru.orangesoftware.financisto.db.DatabaseAdapter;
import ru.orangesoftware.financisto.db.DatabaseHelper.TransactionColumns;
import ru.orangesoftware.financisto.model.Attribute;
import ru.orangesoftware.financisto.model.Payee;
import ru.orangesoftware.financisto.model.Transaction;
import ru.orangesoftware.financisto.model.TransactionAttribute;
import ru.orangesoftware.financisto.suggest.Suggestion.Fields;

import static ru.orangesoftware.financisto.db.DatabaseHelper.TRANSACTION_TABLE;

/** Writes the selected suggested changes, all in one database transaction. */
public final class Applier {

    private final DatabaseAdapter db;

    public Applier(DatabaseAdapter db) {
        this.db = db;
    }

    /**
     * Applies the selected changes that have no outcome yet, checking each again just before
     * writing it, and records what became of each in outcomes. If writing fails, nothing is
     * written, outcomes is left as it was, and the exception is thrown.
     */
    public void apply(Suggestion suggestion, boolean[] selected, Outcome[] outcomes) {
        Outcome[] results = outcomes.clone();
        SQLiteDatabase sql = db.db();
        sql.beginTransaction();
        try {
            Checker checker = new Checker(db);
            for (int i = 0; i < results.length; i++) {
                if (!selected[i] || results[i] != null) {
                    continue;
                }
                Checker.Plan plan = checker.check(suggestion.changes.get(i));
                results[i] = plan.ok() ? Outcome.applied(write(checker, plan), false) : Outcome.invalid(plan.invalid);
            }
            sql.setTransactionSuccessful();
        } finally {
            sql.endTransaction();
        }
        System.arraycopy(results, 0, outcomes, 0, results.length);
    }

    private long write(Checker checker, Checker.Plan plan) {
        switch (plan.change.op) {
            case ADD: {
                Transaction t = plan.after;
                t.payeeId = payeeId(checker, plan);
                return db.insertOrUpdateInTransaction(t, Collections.emptyList());
            }
            case EDIT: {
                Transaction t = plan.after;
                t.payeeId = payeeId(checker, plan);
                if (plan.change.set.onlyLabels()) {
                    updateLabels(t.id, plan.change.set, t.payeeId);
                    return t.id;
                }
                return db.insertOrUpdateInTransaction(t, keptAttributes(plan.before, t));
            }
            default:
                db.deleteTransactionNoDbTransaction(plan.before.id);
                return plan.before.id;
        }
    }

    private long payeeId(Checker checker, Checker.Plan plan) {
        if (plan.newPayee == null) {
            return plan.after.payeeId;
        }
        Payee p = db.findOrInsertEntityByTitle(Payee.class, plan.newPayee);
        checker.rememberPayee(p);
        return p.id;
    }

    /**
     * Status, note and payee move no money, so they are set in place: a split keeps its parts,
     * and the status applies to the parts as well (as reconciling in the blotter does).
     */
    private void updateLabels(long id, Fields set, long payeeId) {
        ContentValues values = new ContentValues();
        if (set.hasNote) {
            values.put(TransactionColumns.note.name(), set.note);
        }
        if (set.hasPayee) {
            values.put(TransactionColumns.payee_id.name(), payeeId);
        }
        values.put("updated_on", System.currentTimeMillis());
        db.db().update(TRANSACTION_TABLE, values, TransactionColumns._id + "=?", new String[]{String.valueOf(id)});
        if (set.status != null) {
            db.updateTransactionStatus(id, set.status);
        }
    }

    /** The transaction's category attributes that still belong to its category after the edit. */
    private List<TransactionAttribute> keptAttributes(Transaction before, Transaction after) {
        Map<Long, String> values = db.getAllAttributesForTransaction(before.id);
        Set<Long> allowed = null;
        if (after.categoryId != before.categoryId) {
            allowed = new HashSet<>();
            for (Attribute a : db.getAllAttributesForCategory(after.categoryId)) {
                allowed.add(a.id);
            }
        }
        List<TransactionAttribute> kept = new ArrayList<>();
        for (Map.Entry<Long, String> e : values.entrySet()) {
            if (allowed == null || allowed.contains(e.getKey())) {
                TransactionAttribute ta = new TransactionAttribute();
                ta.attributeId = e.getKey();
                ta.value = e.getValue();
                kept.add(ta);
            }
        }
        return kept;
    }
}
