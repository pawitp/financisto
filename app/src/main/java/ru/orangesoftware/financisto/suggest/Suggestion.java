package ru.orangesoftware.financisto.suggest;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import ru.orangesoftware.financisto.model.TransactionStatus;

/**
 * A batch of changes another app suggests, as parsed from its JSON (docs/suggestions.md).
 *
 * <p>A request whose outline is wrong (not JSON, another version, no changes) is refused as a
 * whole. A change that is malformed is kept with {@link Change#error}, so that the rest of the
 * batch can still be reviewed.
 */
public final class Suggestion {

    public static final int VERSION = 1;
    public static final int MAX_CHANGES = 500;
    static final int MAX_ID = 100;
    static final int MAX_TITLE = 200;
    static final int MAX_REASON = 500;
    static final int MAX_NAME = 200;
    static final int MAX_NOTE = 1000;
    static final int MAX_CURRENCY = 10;

    public final String id;
    /** Null when the request has none. */
    public final String title;
    public final List<Change> changes;

    private Suggestion(String id, String title, List<Change> changes) {
        this.id = id;
        this.title = title;
        this.changes = Collections.unmodifiableList(changes);
    }

    /** The request is not in the format at all. */
    public static class FormatException extends Exception {
        public FormatException(String message) {
            super(message);
        }
    }

    public enum Op {ADD, EDIT, DELETE}

    /** An account or category, named so that a stale id cannot pick the wrong one. */
    public static final class Ref {
        public final long id;
        public final String name;

        Ref(long id, String name) {
            this.id = id;
            this.name = name;
        }

        public boolean matches(String title) {
            return sameName(name, title);
        }
    }

    /** The values the suggesting app saw in a transaction it wants to edit or delete. */
    public static final class Expect {
        public final long amount;
        public final long datetime;
        public final Ref account;
        public final boolean hasPayee;
        /** Null for no payee. */
        public final String payee;

        Expect(long amount, long datetime, Ref account, boolean hasPayee, String payee) {
            this.amount = amount;
            this.datetime = datetime;
            this.account = account;
            this.hasPayee = hasPayee;
            this.payee = payee;
        }
    }

    public static final class Original {
        public final String currency;
        public final long amount;

        Original(String currency, long amount) {
            this.currency = currency;
            this.amount = amount;
        }
    }

    /** The fields of {@code set}. A field that is absent is not changed. */
    public static final class Fields {
        public Ref account;
        public Ref toAccount;
        public Long amount;
        public Long toAmount;
        public Original original;
        public Long datetime;
        public boolean timeEstimated;
        public boolean hasCategory;
        /** Null for no category (when {@link #hasCategory}). */
        public Ref category;
        public boolean hasPayee;
        public String payee;
        public boolean hasNote;
        public String note;
        public TransactionStatus status;

        /** Only fields that do not move money: status, note and payee. */
        public boolean onlyLabels() {
            return account == null && toAccount == null && amount == null && toAmount == null
                    && original == null && datetime == null && !hasCategory;
        }

        boolean isEmpty() {
            return onlyLabels() && !hasPayee && !hasNote && status == null;
        }
    }

    public static final class Change {
        public final Op op;
        /** Null when there is none. */
        public final String reason;
        /** For edits and deletions. */
        public final long transactionId;
        public final Expect expect;
        /** For additions and edits. */
        public final Fields set;
        /** Why the change is malformed, or null. */
        public final String error;
        /** SHA-256 of the change as sent, to recognise it if the batch comes again. */
        public String digest;

        Change(Op op, String reason, long transactionId, Expect expect, Fields set, String error) {
            this.op = op;
            this.reason = reason;
            this.transactionId = transactionId;
            this.expect = expect;
            this.set = set;
            this.error = error;
        }

        static Change malformed(Op op, String reason, String error) {
            return new Change(op, reason, -1, null, null, error);
        }
    }

    public static Suggestion parse(String json) throws FormatException {
        if (json == null) {
            throw new FormatException("no suggestion");
        }
        JSONObject o;
        try {
            o = new JSONObject(json);
        } catch (JSONException e) {
            throw new FormatException("not JSON");
        }
        try {
            only(o, "v", "id", "title", "changes");
            Object v = o.opt("v");
            if (!(v instanceof Integer) || (Integer) v != VERSION) {
                throw new FormatException("unsupported version");
            }
            String id = string(o, "id", MAX_ID, true);
            String title = string(o, "title", MAX_TITLE, false);
            Object list = o.opt("changes");
            if (!(list instanceof JSONArray)) {
                throw new FormatException("changes must be a list");
            }
            JSONArray array = (JSONArray) list;
            if (array.length() == 0 || array.length() > MAX_CHANGES) {
                throw new FormatException("there must be 1 to " + MAX_CHANGES + " changes");
            }
            List<Change> changes = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                Object item = array.opt(i);
                Change c = change(item);
                c.digest = digest(String.valueOf(item));
                changes.add(c);
            }
            return new Suggestion(id, title, changes);
        } catch (Invalid e) {
            throw new FormatException(e.getMessage());
        }
    }

    private static String digest(String text) {
        try {
            byte[] hash = java.security.MessageDigest.getInstance("SHA-256").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format(java.util.Locale.ROOT, "%02x", b));
            }
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Change change(Object item) {
        if (!(item instanceof JSONObject)) {
            return Change.malformed(null, null, "a change must be an object");
        }
        JSONObject o = (JSONObject) item;
        Op op = null;
        String reason = null;
        try {
            Object name = o.opt("op");
            if ("add".equals(name)) {
                op = Op.ADD;
            } else if ("edit".equals(name)) {
                op = Op.EDIT;
            } else if ("delete".equals(name)) {
                op = Op.DELETE;
            } else {
                throw new Invalid("op must be add, edit or delete");
            }
            reason = string(o, "reason", MAX_REASON, false);
            switch (op) {
                case ADD: {
                    only(o, "op", "reason", "set");
                    Fields set = fields(object(o, "set", true));
                    if (set.account == null || set.amount == null || set.datetime == null) {
                        throw new Invalid("an addition needs account, amount and datetime");
                    }
                    return new Change(op, reason, -1, null, set, null);
                }
                case EDIT: {
                    only(o, "op", "reason", "transaction", "set");
                    JSONObject t = object(o, "transaction", true);
                    Fields set = fields(object(o, "set", true));
                    if (set.isEmpty()) {
                        throw new Invalid("an edit needs at least one field");
                    }
                    return new Change(op, reason, transactionId(t), expect(t), set, null);
                }
                default: {
                    only(o, "op", "reason", "transaction");
                    JSONObject t = object(o, "transaction", true);
                    return new Change(op, reason, transactionId(t), expect(t), null, null);
                }
            }
        } catch (Invalid e) {
            return Change.malformed(op, reason, e.getMessage());
        }
    }

    private static long transactionId(JSONObject t) throws Invalid {
        only(t, "id", "expect");
        long id = number(t, "id", true);
        if (id <= 0) {
            throw new Invalid("transaction id must be positive");
        }
        return id;
    }

    private static Expect expect(JSONObject t) throws Invalid {
        JSONObject e = object(t, "expect", true);
        only(e, "amount", "datetime", "account", "payee");
        boolean hasPayee = e.has("payee");
        return new Expect(number(e, "amount", true), number(e, "datetime", true),
                ref(e, "account", true), hasPayee, hasPayee ? string(e, "payee", MAX_NAME, false) : null);
    }

    private static Fields fields(JSONObject o) throws Invalid {
        only(o, "account", "to_account", "amount", "to_amount", "original", "datetime", "time_estimated",
                "category", "payee", "note", "status");
        Fields f = new Fields();
        f.account = ref(o, "account", false);
        f.toAccount = ref(o, "to_account", false);
        if (o.has("amount")) {
            f.amount = number(o, "amount", true);
        }
        if (o.has("to_amount")) {
            f.toAmount = number(o, "to_amount", true);
        }
        JSONObject original = object(o, "original", false);
        if (original != null) {
            only(original, "currency", "amount");
            f.original = new Original(string(original, "currency", MAX_CURRENCY, true), number(original, "amount", true));
        }
        if (o.has("datetime")) {
            f.datetime = number(o, "datetime", true);
            if (f.datetime <= 0) {
                throw new Invalid("datetime must be positive");
            }
        }
        if (o.has("time_estimated")) {
            Object value = o.opt("time_estimated");
            if (!(value instanceof Boolean)) {
                throw new Invalid("time_estimated must be true or false");
            }
            f.timeEstimated = (Boolean) value;
        }
        if (o.has("category")) {
            f.hasCategory = true;
            f.category = o.isNull("category") ? null : ref(o, "category", true);
        }
        if (o.has("payee")) {
            f.hasPayee = true;
            f.payee = string(o, "payee", MAX_NAME, false);
        }
        if (o.has("note")) {
            f.hasNote = true;
            f.note = o.isNull("note") ? null : string(o, "note", MAX_NOTE, false, true);
        }
        if (o.has("status")) {
            Object status = o.opt("status");
            if ("UR".equals(status)) {
                f.status = TransactionStatus.UR;
            } else if ("RC".equals(status)) {
                f.status = TransactionStatus.RC;
            } else {
                throw new Invalid("status must be UR or RC");
            }
        }
        return f;
    }

    private static Ref ref(JSONObject o, String key, boolean required) throws Invalid {
        JSONObject r = object(o, key, required);
        if (r == null) {
            return null;
        }
        only(r, "id", "name");
        return new Ref(number(r, "id", true), string(r, "name", MAX_NAME, true));
    }

    /** A JSON value of the wrong shape: the message names it. */
    private static class Invalid extends Exception {
        Invalid(String message) {
            super(message);
        }
    }

    private static void only(JSONObject o, String... keys) throws Invalid {
        Set<String> allowed = new HashSet<>(Arrays.asList(keys));
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String key = it.next();
            if (!allowed.contains(key)) {
                throw new Invalid("unknown field " + clip(key));
            }
        }
    }

    private static JSONObject object(JSONObject o, String key, boolean required) throws Invalid {
        Object value = o.opt(key);
        if (value == null || value == JSONObject.NULL) {
            if (required) {
                throw new Invalid(key + " is required");
            }
            return null;
        }
        if (!(value instanceof JSONObject)) {
            throw new Invalid(key + " must be an object");
        }
        return (JSONObject) value;
    }

    private static long number(JSONObject o, String key, boolean required) throws Invalid {
        Object value = o.opt(key);
        if (value instanceof Integer || value instanceof Long) {
            return ((Number) value).longValue();
        }
        throw new Invalid(key + (value == null && required ? " is required" : " must be a whole number"));
    }

    private static String string(JSONObject o, String key, int max, boolean required) throws Invalid {
        return string(o, key, max, required, false);
    }

    /** A string with no control characters (but new lines when multiLine), or null when null or absent. */
    private static String string(JSONObject o, String key, int max, boolean required, boolean multiLine) throws Invalid {
        Object value = o.opt(key);
        if (value == null || value == JSONObject.NULL) {
            if (required) {
                throw new Invalid(key + " is required");
            }
            return null;
        }
        if (!(value instanceof String)) {
            throw new Invalid(key + " must be a string");
        }
        String s = ((String) value).trim();
        if (s.isEmpty()) {
            if (required) {
                throw new Invalid(key + " is empty");
            }
            return null;
        }
        if (s.length() > max) {
            throw new Invalid(key + " is longer than " + max + " characters");
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((Character.isISOControl(c) && !(multiLine && c == '\n')) || isBidiControl(c)) {
                throw new Invalid(key + " contains control characters");
            }
        }
        return s;
    }

    /** Marks that reorder text on screen, which could make a name or amount read as something else. */
    private static boolean isBidiControl(char c) {
        return c == '‎' || c == '‏' || c == '؜'
                || (c >= '‪' && c <= '‮') || (c >= '⁦' && c <= '⁩');
    }

    private static String clip(String s) {
        return s.length() > 40 ? s.substring(0, 40) + "…" : s;
    }

    /** Names match ignoring case and surrounding spaces. */
    public static boolean sameName(String a, String b) {
        String x = a == null ? "" : a.trim();
        String y = b == null ? "" : b.trim();
        return x.equalsIgnoreCase(y);
    }
}
