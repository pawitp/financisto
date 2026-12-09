package ru.orangesoftware.financisto.suggest;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import ru.orangesoftware.financisto.model.Transaction;

/**
 * Suggested transactions handed from the review screen to the transaction form. They are held
 * in this process and passed by a random key, never as intent extras, because the form is
 * exported: another app could send extras, but cannot put a draft here. A draft lost with the
 * process closes the form, and the change stays unapplied on the review screen.
 */
public final class SuggestionDrafts {

    public static final class Draft {
        public final Transaction transaction;
        /** A payee name to create when the form is saved, or null. */
        public final String newPayee;
        /**
         * For an edit, the transaction as it was when the form opened: the form refuses to save
         * if it has changed since, so as not to overwrite a newer edit. Null for an addition.
         */
        public final Transaction baseline;

        Draft(Transaction transaction, String newPayee, Transaction baseline) {
            this.transaction = transaction;
            this.newPayee = newPayee;
            this.baseline = baseline;
        }
    }

    private static final Map<String, Draft> drafts = new HashMap<>();

    private SuggestionDrafts() {
    }

    public static synchronized String put(Transaction transaction, String newPayee, Transaction baseline) {
        String key = UUID.randomUUID().toString();
        drafts.put(key, new Draft(transaction.clone(), newPayee, baseline != null ? baseline.clone() : null));
        return key;
    }

    /** A copy of the draft, which the form may change, or null if it is gone. */
    public static synchronized Draft get(String key) {
        Draft d = key != null ? drafts.get(key) : null;
        return d != null ? new Draft(d.transaction.clone(), d.newPayee, d.baseline != null ? d.baseline.clone() : null) : null;
    }

    public static synchronized void remove(String key) {
        drafts.remove(key);
    }
}
