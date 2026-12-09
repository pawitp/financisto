package ru.orangesoftware.financisto.suggest;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What became of one suggested change, as returned to the app that suggested it. */
public final class Outcome {

    public static final String APPLIED = "applied";
    public static final String SKIPPED = "skipped";
    public static final String INVALID = "invalid";

    public final String outcome;
    /** For an applied change: the transaction added, edited or deleted. */
    public final long transactionId;
    /** Applied after being changed in the transaction form. */
    public final boolean edited;
    /** For an invalid change: a {@link Checker} reason code. */
    public final String reason;

    private Outcome(String outcome, long transactionId, boolean edited, String reason) {
        this.outcome = outcome;
        this.transactionId = transactionId;
        this.edited = edited;
        this.reason = reason;
    }

    public static Outcome applied(long transactionId, boolean edited) {
        return new Outcome(APPLIED, transactionId, edited, null);
    }

    public static Outcome skipped() {
        return new Outcome(SKIPPED, 0, false, null);
    }

    public static Outcome invalid(String reason) {
        return new Outcome(INVALID, 0, false, reason);
    }

    public boolean isApplied() {
        return APPLIED.equals(outcome);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject().put("outcome", outcome);
        if (isApplied()) {
            o.put("transaction_id", transactionId);
            if (edited) {
                o.put("edited", true);
            }
        }
        if (reason != null) {
            o.put("reason", reason);
        }
        return o;
    }

    public static Outcome fromJson(JSONObject o) {
        return new Outcome(o.optString("outcome", SKIPPED), o.optLong("transaction_id"),
                o.optBoolean("edited"), o.has("reason") ? o.optString("reason") : null);
    }

    /** The result for the suggesting app: one entry for each change, in order. */
    public static String result(String suggestionId, Outcome[] outcomes) {
        try {
            JSONArray results = new JSONArray();
            for (Outcome o : outcomes) {
                results.put(o.toJson());
            }
            return new JSONObject().put("v", Suggestion.VERSION).put("id", suggestionId)
                    .put("results", results).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
